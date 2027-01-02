package io.github.amandhakar.pinpoint.live

/**
 * A cap on paid Google requests per phone per day, so a busy day (or a bug) can't run past the
 * free monthly allowance. [day] is the local date, like "2026-11-29"; the count starts again
 * each day.
 */
data class DailyQuota(val day: String, val used: Int) {
    /** Whether [n] more requests fit under [cap] on [today]. */
    fun allows(today: String, n: Int, cap: Int): Boolean = usedOn(today) + n <= cap

    /** The quota after spending [n] on [today]. */
    fun spend(today: String, n: Int): DailyQuota = DailyQuota(today, usedOn(today) + n)

    fun usedOn(today: String): Int = if (day == today) used else 0

    companion object {
        /**
         * Each person's route is one Compute Routes request. 60 a day is about 1,800 a month a
         * phone, under the 10,000 free Essentials requests even for a few phones.
         */
        const val ROUTES_PER_DAY = 60

        /**
         * Nearby searches with ratings bill as Nearby Search Enterprise, 1,000 free a month.
         * 10 a day is at most 300 a month a phone.
         */
        const val SPOT_SEARCHES_PER_DAY = 10

        /**
         * Tell the driver's Google searches also bill as Nearby Search Enterprise. Each covers a
         * cell of about 220 m and is kept for 30 days, so repeat trips cost nothing. 20 a day plus
         * Meetup's 10 is at most 900 a month a phone, under the 1,000 free.
         */
        const val LANDMARK_SEARCHES_PER_DAY = 20

        /**
         * Metro pillar lookups (searching a pillar number, and the pillars near a Tell the driver
         * destination by a metro line) bill as Text Search Pro. A search is one request and a
         * destination's pillars are three. 60 a day is at most 1,800 a month a phone.
         */
        const val PILLAR_SEARCHES_PER_DAY = 60

        /**
         * Place details on the pin card bill as Place Details Enterprise + Atmosphere, 1,000 free a
         * month. Each place is asked once per app run. 30 a day is at most 900 a month a phone.
         */
        const val PLACE_DETAILS_PER_DAY = 30

        /**
         * Each photo shown is one Place Photo request (Place Details Photos, 1,000 free a month).
         * A photo is fetched once, at a size that serves both the card and full screen.
         */
        const val PLACE_PHOTOS_PER_DAY = 30

        /**
         * Searching for stops along a route bills as Text Search Enterprise + Atmosphere, 1,000 free
         * a month. 20 a day is at most 620 a month a phone.
         */
        const val STOP_SEARCHES_PER_DAY = 20

        fun parse(text: String?): DailyQuota {
            val parts = text?.split('|') ?: return DailyQuota("", 0)
            return DailyQuota(parts.getOrElse(0) { "" }, parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }
    }

    fun encode(): String = "$day|$used"
}
