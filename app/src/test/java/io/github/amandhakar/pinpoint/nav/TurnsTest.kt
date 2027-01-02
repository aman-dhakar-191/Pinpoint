package io.github.amandhakar.pinpoint.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnsTest {
    @Test
    fun laneAdviceSaysWhichSideToKeepTo() {
        assertEquals(LaneAdvice(LaneSide.LEFT, 1), laneAdvice(listOf(true, false)))
        assertEquals(LaneAdvice(LaneSide.RIGHT, 2), laneAdvice(listOf(false, true, true)))
        assertEquals(LaneAdvice(LaneSide.MIDDLE, 1), laneAdvice(listOf(false, true, false)))
    }

    @Test
    fun noLaneAdviceWhenItWouldBeAGuess() {
        assertNull(laneAdvice(emptyList()))
        assertNull(laneAdvice(listOf(false, false)))
        assertNull(laneAdvice(listOf(true, true)))
        assertNull(laneAdvice(listOf(true, false, true)))
    }

    @Test
    fun roundsDistancesForSpeech() {
        assertEquals(SpokenDistance(130, null), spokenDistance(128))
        assertEquals(SpokenDistance(10, null), spokenDistance(3))
        assertEquals(SpokenDistance(350, null), spokenDistance(340))
        assertEquals(SpokenDistance(700, null), spokenDistance(680))
        assertEquals(SpokenDistance(null, 1.0), spokenDistance(970))
        assertEquals(SpokenDistance(null, 1.5), spokenDistance(1_400))
        assertEquals(SpokenDistance(null, 12.0), spokenDistance(12_300))
    }

    @Test
    fun kindsFromManeuverNames() {
        assertEquals(TurnKind.LEFT, TurnKind.ofName("TURN_LEFT"))
        assertEquals(TurnKind.SLIGHT_RIGHT, TurnKind.ofName("TURN_SLIGHT_RIGHT"))
        assertEquals(TurnKind.SHARP_LEFT, TurnKind.ofName("TURN_SHARP_LEFT"))
        assertEquals(TurnKind.U_TURN, TurnKind.ofName("TURN_U_TURN_COUNTERCLOCKWISE"))
        assertEquals(TurnKind.ROUNDABOUT, TurnKind.ofName("ROUNDABOUT_RIGHT_CLOCKWISE"))
        assertEquals(TurnKind.SLIGHT_LEFT, TurnKind.ofName("FORK_LEFT"))
        assertEquals(TurnKind.DESTINATION_RIGHT, TurnKind.ofName("DESTINATION_RIGHT"))
        assertEquals(TurnKind.DEPART, TurnKind.ofName("DEPART"))
        assertEquals(TurnKind.OTHER, TurnKind.ofName(null))
    }

    @Test
    fun shortStepSaysDistanceThenNow() {
        val a = TurnAnnouncer()
        // The 130 m turn onto Road No. 2.
        assertEquals(Announcement.Ahead(130, null), a.update("Turn left onto Road No. 2", TurnKind.LEFT, 130, walking = false))
        assertNull(a.update("Turn left onto Road No. 2", TurnKind.LEFT, 100, walking = false))
        assertTrue(a.update("Turn left onto Road No. 2", TurnKind.LEFT, 55, walking = false) is Announcement.Now)
        assertNull(a.update("Turn left onto Road No. 2", TurnKind.LEFT, 20, walking = false))
    }

    @Test
    fun longStepWaitsForReminders() {
        val a = TurnAnnouncer()
        val key = "Turn right onto NH 65"
        assertNull(a.update(key, TurnKind.RIGHT, 5_000, walking = false))
        assertNull(a.update(key, TurnKind.RIGHT, 1_200, walking = false))
        assertEquals(Announcement.Ahead(990, null, true), a.update(key, TurnKind.RIGHT, 990, walking = false))
        assertNull(a.update(key, TurnKind.RIGHT, 600, walking = false))
        assertEquals(Announcement.Ahead(295, null), a.update(key, TurnKind.RIGHT, 295, walking = false))
        assertNull(a.update(key, TurnKind.RIGHT, 200, walking = false))
        assertTrue(a.update(key, TurnKind.RIGHT, 50, walking = false) is Announcement.Now)
    }

    @Test
    fun theEarlyWarningComesAMinuteBeforeAtYourSpeed() {
        val a = TurnAnnouncer()
        val key = "Turn left"
        // 80 km/h: one at 2 km, then the early one about 1.3 km out.
        assertNull(a.update(key, TurnKind.LEFT, 5_000, walking = false, speed = 22.0))
        assertEquals(Announcement.Ahead(1990, null), a.update(key, TurnKind.LEFT, 1990, walking = false, speed = 22.0))
        assertEquals(Announcement.Ahead(1310, null, true), a.update(key, TurnKind.LEFT, 1310, walking = false, speed = 22.0))
        // Speeding up doesn't say it again.
        assertNull(a.update(key, TurnKind.LEFT, 1200, walking = false, speed = 30.0))
        assertEquals(Announcement.Ahead(295, null), a.update(key, TurnKind.LEFT, 295, walking = false, speed = 22.0))
    }

    @Test
    fun atHighSpeedTheEarlyWarningReplacesTheTwoKilometreOne() {
        val a = TurnAnnouncer()
        assertNull(a.update("Exit", TurnKind.SLIGHT_LEFT, 5_000, walking = false, speed = 30.0))
        assertNull(a.update("Exit", TurnKind.SLIGHT_LEFT, 2_000, walking = false, speed = 30.0))
        assertEquals(Announcement.Ahead(1790, null, true), a.update("Exit", TurnKind.SLIGHT_LEFT, 1790, walking = false, speed = 30.0))
    }

    @Test
    fun slowTrafficStillWarnsFromHalfAKilometre() {
        val a = TurnAnnouncer()
        assertNull(a.update("Turn right", TurnKind.RIGHT, 2_000, walking = false, speed = 5.0))
        assertNull(a.update("Turn right", TurnKind.RIGHT, 600, walking = false, speed = 5.0))
        assertEquals(Announcement.Ahead(495, null, true), a.update("Turn right", TurnKind.RIGHT, 495, walking = false, speed = 5.0))
        assertEquals(Announcement.Ahead(295, null), a.update("Turn right", TurnKind.RIGHT, 295, walking = false, speed = 5.0))
    }

    @Test
    fun speedComesFromHowFastTheDistanceShrinks() {
        val speeds = SpeedTracker()
        assertNull(speeds.add(1000, 0))
        assertNull(speeds.add(980, 1_000))
        assertEquals(20.0, speeds.add(900, 5_000)!!, 0.01)
        // The next step starts further off; the speed holds until there's more to go on.
        assertEquals(20.0, speeds.add(3000, 6_000)!!, 0.01)
    }

    @Test
    fun noRepeatWhenStartingNearAReminder() {
        val a = TurnAnnouncer()
        val key = "Turn left"
        assertEquals(Announcement.Ahead(400, null, true), a.update(key, TurnKind.LEFT, 400, walking = false))
        assertNull(a.update(key, TurnKind.LEFT, 290, walking = false))
        assertTrue(a.update(key, TurnKind.LEFT, 40, walking = false) is Announcement.Now)
    }

    @Test
    fun veryShortStepSkipsNow() {
        val a = TurnAnnouncer()
        assertEquals(Announcement.Ahead(80, null), a.update("Turn right", TurnKind.RIGHT, 80, walking = false))
        assertNull(a.update("Turn right", TurnKind.RIGHT, 50, walking = false))
    }

    @Test
    fun departIsSaidPlainOnce() {
        val a = TurnAnnouncer()
        assertEquals(Announcement.Plain, a.update("Head north", TurnKind.DEPART, 300, walking = false))
        assertNull(a.update("Head north", TurnKind.DEPART, 50, walking = false))
    }

    @Test
    fun closeNextTurnIsMentioned() {
        val a = TurnAnnouncer()
        assertEquals(
            Announcement.Ahead(150, TurnKind.RIGHT),
            a.update("Turn left", TurnKind.LEFT, 150, walking = false, nextKind = TurnKind.RIGHT, nextGap = 70),
        )
        assertEquals(
            Announcement.Ahead(150, null),
            TurnAnnouncer().update("Turn left", TurnKind.LEFT, 150, walking = false, nextKind = TurnKind.RIGHT, nextGap = 400),
        )
    }

    @Test
    fun walkingUsesShorterDistances() {
        val a = TurnAnnouncer()
        assertNull(a.update("Turn left", TurnKind.LEFT, 500, walking = true))
        assertEquals(Announcement.Ahead(190, null), a.update("Turn left", TurnKind.LEFT, 190, walking = true))
        assertTrue(a.update("Turn left", TurnKind.LEFT, 15, walking = true) is Announcement.Now)
    }

    @Test
    fun sameWordsFurtherOnAreANewStep() {
        val a = TurnAnnouncer()
        assertEquals(Announcement.Ahead(130, null), a.update("Turn left", TurnKind.LEFT, 130, walking = false))
        assertTrue(a.update("Turn left", TurnKind.LEFT, 50, walking = false) is Announcement.Now)
        assertEquals(Announcement.Ahead(250, null), a.update("Turn left", TurnKind.LEFT, 250, walking = false))
    }
}
