package com.mahjongpur.app

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VariantsTest {
    @Test
    fun usesEveryItemButNeverTheSameTwiceInARow() {
        val variants = Variants(listOf("a", "b", "c"), Random(1))
        val drawn = List(300) { variants.next() }
        assertEquals(setOf("a", "b", "c"), drawn.toSet())
        assertTrue(drawn.zipWithNext().all { (a, b) -> a != b })
    }
}
