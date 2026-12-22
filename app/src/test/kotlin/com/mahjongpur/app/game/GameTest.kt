package com.mahjongpur.app.game

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameTest {
    private fun candidate(tier: Tier, seed: Int) = Dealer.candidate(tier, Random(seed))

    private fun row(vararg faces: Int): Game {
        val layout = Layout(faces.indices.map { Pos(it * 2, 0, 0) })
        return Game.of(Tier.CLASSIC, Deal(layout, faces, BooleanArray(faces.size), IntArray(0)))
    }

    @Test fun `layouts are even, near target, symmetric in size limits and supported`() {
        for (tier in Tier.entries) for (seed in 0 until 60) {
            val p = candidate(tier, seed).layout.positions
            assertEquals(0, p.size % 2)
            assertTrue("$tier ${p.size}", p.size in tier.tiles - 2..tier.tiles)
            assertEquals(p.size, p.toSet().size)
            assertTrue(p.all { it.x in 0..14 && it.y in 0..18 })
            for (t in p.filter { it.z > 0 }) assertTrue(p.any {
                it.z == t.z - 1 && kotlin.math.abs(it.x - t.x) < 2 && kotlin.math.abs(it.y - t.y) < 2
            })
        }
    }

    @Test fun `every deal can be won by following its solution`() {
        for (tier in Tier.entries) for (seed in 0 until 60) {
            val d = candidate(tier, seed)
            val g = Game.of(tier, d)
            for (t in d.solution) assertTrue(g.pick(t) != PickResult.Blocked)
            assertEquals(Status.WON, g.status)
        }
    }

    @Test fun `same seed gives same puzzle`() {
        val a = Dealer.deal(Tier.CLASSIC, 7)
        val b = Dealer.deal(Tier.CLASSIC, 7)
        assertArrayEquals(a.faces, b.faces)
        assertEquals(a.layout.positions, b.layout.positions)
    }

    @Test fun `tile between two neighbours is blocked, covered tile is blocked`() {
        val g = row(0, 1, 0, 1)
        assertEquals(PickResult.Blocked, g.pick(1))
        val stacked = Layout(listOf(Pos(0, 0, 0), Pos(1, 1, 1)))
        assertFalse(stacked.isFree(0, Bits(2)))
        assertTrue(stacked.isFree(1, Bits(2)))
    }

    @Test fun `pairs clear, four singles lose, undo rescues`() {
        val g = row(0, 1, 2, 3, 0, 1, 2, 3)
        repeat(4) { g.pick(it) }
        assertEquals(Status.LOST, g.status)
        assertEquals(PickResult.Blocked, g.pick(4))
        assertTrue(g.undo())
        assertEquals(Status.PLAYING, g.status)
        val h = row(0, 1, 1, 0)
        h.pick(0)
        assertEquals(PickResult.Matched(3, 0), h.pick(3))
        assertTrue(h.tray.isEmpty())
    }

    @Test fun `shuffle and magnet keep the game winnable`() {
        for (seed in 0 until 40) {
            val rng = Random(seed)
            val g = Game.of(Tier.EXPERT, candidate(Tier.EXPERT, seed))
            repeat(rng.nextInt(1, 4)) { g.pick(g.layout.freeTiles(g.removed).random(rng)) }
            if (g.status != Status.PLAYING) continue
            g.magnets = 1
            g.shuffles = 1
            g.magnet(rng)
            g.shuffle(rng)
            while (g.status == Status.PLAYING) {
                val hint = g.findHint()
                assertNotNull("seed $seed", hint)
                assertTrue(g.pick(hint!!) != PickResult.Blocked)
            }
            assertEquals(Status.WON, g.status)
        }
    }

    /** Follows the solution until the combo is reached. */
    private fun Game.playTo(combo: Int, d: Deal): Game {
        for (t in d.solution) if (this.combo < combo) pick(t)
        assertEquals(combo, this.combo)
        return this
    }

    @Test fun `combos earn magnet and shuffle once per puzzle`() {
        val d = candidate(Tier.HARD, 1)
        val g = Game.of(Tier.HARD, d)
        assertTrue(g.magnet().isEmpty())
        g.playTo(9, d)
        assertEquals(0, g.magnets)
        g.playTo(10, d)
        assertEquals(1 to 0, g.magnets to g.shuffles)
        val saved = Game.load(g.save())!!
        assertEquals(10, saved.bestCombo)
        g.playTo(20, d)
        assertEquals(1 to 1, g.magnets to g.shuffles)
        g.restart()
        assertEquals(0 to 0, g.magnets to g.shuffles)
        g.playTo(10, d)
        assertEquals(1, g.magnets)
        // Breaking the combo and building it again earns nothing new.
        g.magnet()
        while (g.undo()) Unit
        g.playTo(10, d)
        assertEquals(0, g.magnets)
    }

    @Test fun `saves from 0_1_1 keep their gifts only when already played`() {
        fun old(g: Game) = g.save().lines().toMutableList()
            .also { it[1] = it[1].split(",").take(5).joinToString(",") + ",1,1" }.joinToString("\n")
        val g = Game.of(Tier.HARD, candidate(Tier.HARD, 1))
        val fresh = Game.load(old(g))!!
        assertEquals(0 to 0, fresh.magnets to fresh.shuffles)
        g.pick(g.layout.freeTiles(g.removed)[0])
        val running = Game.load(old(g))!!
        assertEquals(1 to 1, running.magnets to running.shuffles)
    }

    @Test fun `magnet and shuffle work once per puzzle, undo does not refund`() {
        val g = Game.of(Tier.HARD, candidate(Tier.HARD, 1))
        g.magnets = 1
        g.shuffles = 1
        assertEquals(2, g.magnet().size)
        g.undo()
        assertTrue(g.magnet().isEmpty())
        g.shuffle()
        val once = g.faces
        g.shuffle()
        assertTrue(once === g.faces)
    }

    @Test fun `save and load round trip, garbage is rejected`() {
        val g = Game.of(Tier.MASTER, candidate(Tier.MASTER, 3))
        g.pick(g.layout.freeTiles(g.removed)[0])
        g.shuffles = 1
        g.shuffle(Random(1))
        g.pick(g.layout.freeTiles(g.removed)[0])
        g.seconds = 77
        val copy = Game.load(g.save())!!
        assertEquals(g.save(), copy.save())
        while (copy.undo()) Unit
        assertEquals(copy.layout.size, copy.remaining)
        assertNull(Game.load("nonsense"))
        assertNull(Game.load(""))
    }

    @Test fun `hard tiers open gently and then rarely hand out ready-made pairs`() {
        fun rate(tier: Tier) = (0 until 10).map { QuickPlayer.rate(Dealer.deal(tier, it.toLong()), 40, Random(it)) }
        for (tier in Tier.entries) {
            val r = rate(tier)
            val gifts = r.map { it.gifts }.average()
            val opening = r.map { it.openingGifts }.average()
            println("REPORT $tier opening=%.2f later=%.2f win=%.2f tray=%.2f".format(opening, gifts, r.map { it.winRate }.average(), r.map { it.tray }.average()))
            if (tier >= Tier.EXPERT) {
                assertTrue(opening > gifts)
                assertTrue(gifts < 0.75)
            }
        }
    }

    @Test fun `face-down tiles are never on top and mostly deep`() {
        for (seed in 0 until 20) {
            val d = candidate(Tier.MASTER, seed)
            val z = d.layout.positions.map { it.z }
            assertTrue(z.indices.none { d.concealed[it] && z[it] == z.max() })
            val share = d.concealed.count { it } / d.layout.size.toDouble()
            assertTrue("$share", share in 0.2..0.45)
        }
    }

    @Test fun `difficulty report`() {
        val rates = Tier.entries.map { tier ->
            val raw = (0 until 30).map { QuickPlayer.rate(candidate(tier, it), 24, Random(it)).winRate }
            val t0 = System.nanoTime()
            val dealt = (0 until 6).map { QuickPlayer.rate(Dealer.deal(tier, it.toLong()), 60, Random(it)).winRate }
            val ms = (System.nanoTime() - t0) / 6_000_000
            var solved = 0
            var worst = 0L
            for (s in 0 until 15) {
                val d = candidate(tier, 100 + s)
                val t1 = System.nanoTime()
                if (Solver.solve(d.layout, d.faces, Bits(d.layout.size), IntArray(0)) != null) solved++
                worst = maxOf(worst, (System.nanoTime() - t1) / 1_000_000)
            }
            println("REPORT $tier raw=${raw.average()} min=${raw.min()} max=${raw.max()} dealt=${dealt.average()} dealMs=$ms beam=$solved/15 worstMs=$worst")
            dealt.average()
        }
        assertEquals(rates, rates.sortedDescending())
    }
}
