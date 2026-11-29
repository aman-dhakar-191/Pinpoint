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

        fun parse(text: String?): DailyQuota {
            val parts = text?.split('|') ?: return DailyQuota("", 0)
            return DailyQuota(parts.getOrElse(0) { "" }, parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }
    }

    fun encode(): String = "$day|$used"
}
