package com.mahjongpur.app.game

/** Won puzzles per day; days are counted as in LocalDate.toEpochDay. */
class History(private val wins: Map<Long, Int>) {
    fun wins(day: Long): Int = wins[day] ?: 0

    /** Days in a row with a win. A day without one only breaks the streak once it is over. */
    fun streak(today: Long): Int {
        val last = if (wins(today) > 0) today else today - 1
        return generateSequence(last) { it - 1 }.takeWhile { wins(it) > 0 }.count()
    }

    val bestStreak: Int
        get() {
            var best = 0
            var run = 0
            var previous: Long? = null
            for (day in wins.filterValues { it > 0 }.keys.sorted()) {
                run = if (previous == day - 1) run + 1 else 1
                best = maxOf(best, run)
                previous = day
            }
            return best
        }
}
