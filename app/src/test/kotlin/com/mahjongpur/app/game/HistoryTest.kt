package com.mahjongpur.app.game

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryTest {
    private fun days(vararg days: Long) = History(days.associateWith { 1 })

    @Test fun `nothing won means no streak`() {
        assertEquals(0, days().streak(100))
        assertEquals(0, days().bestStreak)
    }

    @Test fun `streak counts back from today`() = assertEquals(3, days(95, 98, 99, 100).streak(100))

    @Test fun `streak survives until today is over`() {
        assertEquals(2, days(98, 99).streak(100))
        assertEquals(0, days(98, 99).streak(101))
    }

    @Test fun `best streak is the longest run, in any order`() =
        assertEquals(3, days(100, 11, 50, 10, 99, 12).bestStreak)

    @Test fun `several wins on one day count as one day`() {
        val h = History(mapOf(100L to 5))
        assertEquals(5, h.wins(100))
        assertEquals(1, h.streak(100))
        assertEquals(1, h.bestStreak)
    }
}
