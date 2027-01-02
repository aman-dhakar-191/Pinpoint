package io.github.amandhakar.pinpoint.nav

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import com.google.android.libraries.mapsplatform.turnbyturn.model.StepInfo
import io.github.amandhakar.pinpoint.R
import java.util.Locale

/**
 * Pinpoint's own spoken turns, in place of the Navigation SDK's turn voice, so each turn says
 * how far away it is ("In 130 metres, turn left onto Road No. 2") and then "Turn left now" at
 * the turn. [TurnAnnouncer] decides when. The Navigation SDK keeps its voice alerts (traffic,
 * new routes).
 *
 * Speaks in the phone's language, as the Navigation SDK writes the instructions in it.
 * Lowers other audio (music) while it speaks.
 */
class VoiceGuide private constructor(private val app: Application) {
    private val main = Handler(Looper.getMainLooper())
    private val announcer = TurnAnnouncer()
    private val speeds = SpeedTracker()
    private var retry: Runnable? = null
    private val audio = app.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var unavailable = false
    private var pending: String? = null

    /** Whether guidance is on, so updates are listened to. Main thread. */
    private var active = false

    /** Set from the mute button. Main thread. */
    var muted = false
        set(value) {
            field = value
            if (value) stopSpeaking()
        }

    /** Used for the distances: walking turns are announced closer. */
    @Volatile var travelMode: TravelMode = TravelMode.CAR

    /** Whether the next arrival is at a stop on the way, not the destination. */
    @Volatile var towardsStop: () -> Boolean = { false }

    /** Called if the phone has no voice, so the Navigation SDK's own voice can take over. */
    var onUnavailable: (() -> Unit)? = null

    private val listener: (NavInfo?) -> Unit = { info -> main.post { onInfo(info) } }

    /** Starts listening for turns, for a new guidance. */
    fun start() {
        announcer.reset()
        speeds.reset()
        unavailable = false
        if (active) return
        active = true
        NavInfoService.listen(listener)
        engine()
    }

    /** Guidance ended. */
    fun stop() {
        active = false
        NavInfoService.stopListening(listener)
        announcer.reset()
        stopSpeaking()
    }

    /** A new route (rerouted, or a new destination): announce the next turn afresh. */
    fun routeChanged() = forgetStep()

    /** The old route's distances and any line still waiting its turn no longer hold. */
    private fun forgetStep() {
        retry?.let(main::removeCallbacks)
        announcer.reset()
        speeds.reset()
    }

    private fun onInfo(info: NavInfo?) {
        if (!active) return
        if (info == null) {
            announcer.reset()
            return
        }
        if (info.navState == NavState.REROUTING) {
            forgetStep()
            return
        }
        if (info.navState != NavState.ENROUTE) return
        val step = info.currentStep ?: return
        val distance = info.distanceToCurrentStepMeters ?: return
        val instruction = step.fullInstructionText?.takeIf { it.isNotBlank() } ?: return
        val kind = TurnKind.ofManeuver(step.maneuver)
        val next = runCatching { info.remainingSteps?.firstOrNull() }.getOrNull()
        val nextKind = next?.let { TurnKind.ofManeuver(it.maneuver) }
        val nextGap = next?.let { runCatching { it.distanceFromPrevStepMeters }.getOrNull() }
        // How fast you're really going; standing still, how fast this stretch usually goes.
        val riding = speeds.add(distance, SystemClock.elapsedRealtime())?.takeIf { it >= MOVING_MPS }
        val usual = info.timeToCurrentStepSeconds?.takeIf { it > 0 }?.let { distance.toDouble() / it }
        val announcement = announcer.update(
            key = instruction,
            kind = kind,
            distance = distance,
            walking = travelMode == TravelMode.WALK,
            nextKind = nextKind,
            nextGap = nextGap,
            speed = riding ?: usual,
        ) ?: return
        if (muted) return
        var line = words(announcement, kind, instruction)
        // With the reminders on the way to a turn, early enough to move over. Walkers have no lanes.
        if (announcement is Announcement.Ahead && travelMode != TravelMode.WALK) {
            // Google's lanes when it marks them; else, on the early warning, the turn's side.
            val lanes = if (announcement.meters <= TurnAnnouncer.LANES_WITHIN_M) laneWords(step) else null
            val hint = lanes ?: if (announcement.changeLane) sideWords(kind, instruction) else null
            hint?.let { line = app.getString(R.string.voice_with_lane, line, it) }
        }
        // "Turn left now" can't wait; a reminder can, so as not to talk over Google's alerts.
        speak(line, canWait = announcement !is Announcement.Now)
    }

    /** "Keep left" or "Keep right", for a turn off to one side. */
    private fun sideWords(kind: TurnKind, instruction: String): String? {
        val words = when (kind) {
            TurnKind.LEFT, TurnKind.SLIGHT_LEFT, TurnKind.SHARP_LEFT -> app.getString(R.string.voice_keep_left)
            TurnKind.RIGHT, TurnKind.SLIGHT_RIGHT, TurnKind.SHARP_RIGHT -> app.getString(R.string.voice_keep_right)
            else -> return null
        }
        // A fork's own words may already say it.
        return words.takeUnless { instruction.contains(it, ignoreCase = true) }
    }

    /** "Keep to the left lane", from the lanes Google marks for this turn, or null if it marks none. */
    private fun laneWords(step: StepInfo): String? {
        // The lane data is a preview feature of the Navigation SDK: never let it stop the turn being said.
        val recommended = runCatching {
            step.lanes?.map { lane -> lane.laneDirections().any { it.isRecommended == true } }
        }.getOrNull() ?: return null
        val advice = laneAdvice(recommended) ?: return null
        return when (advice.side) {
            LaneSide.LEFT -> app.resources.getQuantityString(R.plurals.voice_lanes_left, advice.lanes, advice.lanes)
            LaneSide.RIGHT -> app.resources.getQuantityString(R.plurals.voice_lanes_right, advice.lanes, advice.lanes)
            LaneSide.MIDDLE -> app.resources.getQuantityString(R.plurals.voice_lanes_middle, advice.lanes, advice.lanes)
        }
    }

    private fun words(announcement: Announcement, kind: TurnKind, instruction: String): String = when (announcement) {
        is Announcement.Plain -> instruction
        is Announcement.Ahead -> {
            val what = if (kind.isDestination) destinationWords(kind) else instruction
            val line = app.getString(R.string.voice_in_distance, distanceWords(announcement.meters), lower(what))
            withThen(line, announcement.thenKind)
        }
        is Announcement.Now -> withThen(nowWords(kind, instruction), announcement.thenKind)
    }

    private fun destinationWords(kind: TurnKind): String {
        val stop = towardsStop()
        return app.getString(
            when (kind) {
                TurnKind.DESTINATION_LEFT -> if (stop) R.string.voice_stop_left else R.string.voice_destination_left
                TurnKind.DESTINATION_RIGHT -> if (stop) R.string.voice_stop_right else R.string.voice_destination_right
                else -> if (stop) R.string.voice_stop_ahead else R.string.voice_destination_ahead
            },
        )
    }

    private fun nowWords(kind: TurnKind, instruction: String): String = when (kind) {
        TurnKind.LEFT -> app.getString(R.string.voice_now_left)
        TurnKind.RIGHT -> app.getString(R.string.voice_now_right)
        TurnKind.SLIGHT_LEFT -> app.getString(R.string.voice_now_slight_left)
        TurnKind.SLIGHT_RIGHT -> app.getString(R.string.voice_now_slight_right)
        TurnKind.SHARP_LEFT -> app.getString(R.string.voice_now_sharp_left)
        TurnKind.SHARP_RIGHT -> app.getString(R.string.voice_now_sharp_right)
        TurnKind.U_TURN -> app.getString(R.string.voice_now_u_turn)
        TurnKind.DESTINATION, TurnKind.DESTINATION_LEFT, TurnKind.DESTINATION_RIGHT -> destinationWords(kind)
        // A roundabout's exit or a named ramp: Google's words say which.
        else -> instruction
    }

    private fun withThen(line: String, then: TurnKind?): String {
        val word = when (then) {
            TurnKind.LEFT, TurnKind.SHARP_LEFT -> R.string.voice_then_left
            TurnKind.RIGHT, TurnKind.SHARP_RIGHT -> R.string.voice_then_right
            TurnKind.SLIGHT_LEFT -> R.string.voice_then_slight_left
            TurnKind.SLIGHT_RIGHT -> R.string.voice_then_slight_right
            TurnKind.U_TURN -> R.string.voice_then_u_turn
            else -> return line
        }
        return app.getString(R.string.voice_with_then, line, app.getString(word))
    }

    private fun distanceWords(meters: Int): String {
        val d = spokenDistance(meters)
        val m = d.metres
        if (m != null) return app.getString(R.string.voice_metres, m)
        val km = d.km ?: 1.0
        if (km == 1.0) return app.getString(R.string.voice_one_km)
        val text = if (km % 1.0 == 0.0) km.toInt().toString() else km.toString()
        return app.getString(R.string.voice_km, text)
    }

    private fun lower(text: String) = text.replaceFirstChar { it.lowercase(Locale.getDefault()) }

    private fun speak(text: String, canWait: Boolean = false, waits: Int = 0) {
        retry?.let(main::removeCallbacks)
        val engine = engine()
        if (!ready || engine == null) {
            pending = text // Said once the voice is ready; a newer line replaces it.
            return
        }
        if (canWait && waits < MAX_WAITS && !engine.isSpeaking && otherPromptPlaying()) {
            retry = Runnable { if (active && !muted) speak(text, canWait, waits + 1) }.also { main.postDelayed(it, WAIT_MS) }
            return
        }
        audio?.requestAudioFocus(focus)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "turn-${System.nanoTime()}")
    }

    /** Whether other navigation speech is on, such as the Navigation SDK's traffic alert. */
    private fun otherPromptPlaying(): Boolean =
        audio?.activePlaybackConfigurations?.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
        } == true

    private fun stopSpeaking() {
        retry?.let(main::removeCallbacks)
        pending = null
        tts?.stop()
        audio?.abandonAudioFocusRequest(focus)
    }

    private fun engine(): TextToSpeech? {
        tts?.let { return it }
        if (unavailable) return null
        val created = TextToSpeech(app) { status -> main.post { onEngine(status) } }
        tts = created
        return created
    }

    private fun onEngine(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "No text-to-speech engine: $status")
            tts = null
            unavailable = true
            engine.shutdown()
            onUnavailable?.invoke()
            return
        }
        val language = engine.setLanguage(Locale.getDefault())
        if (language < TextToSpeech.LANG_AVAILABLE) {
            // Not this language: English (India) still reads the road names well.
            if (engine.setLanguage(Locale.forLanguageTag("en-IN")) < TextToSpeech.LANG_AVAILABLE) {
                Log.w(TAG, "No voice for ${Locale.getDefault()} or en-IN")
                tts = null
                unavailable = true
                engine.shutdown()
                onUnavailable?.invoke()
                return
            }
        }
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                if (engine.isSpeaking) return
                audio?.abandonAudioFocusRequest(focus)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                audio?.abandonAudioFocusRequest(focus)
            }
        })
        ready = true
        pending?.let {
            pending = null
            if (active && !muted) speak(it)
        }
    }

    companion object {
        private const val TAG = "PinpointVoice"
        /** Slower than this is standing, not a speed to time warnings by. */
        private const val MOVING_MPS = 4.0
        private const val WAIT_MS = 1_500L
        private const val MAX_WAITS = 2

        // Guidance runs in the process, so the voice outlives an activity that Android rebuilds.
        @Volatile private var instance: VoiceGuide? = null

        fun get(app: Application): VoiceGuide =
            instance ?: synchronized(this) { instance ?: VoiceGuide(app).also { instance = it } }
    }
}
