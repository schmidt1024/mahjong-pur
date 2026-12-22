package com.mahjongpur.app.game

import kotlin.math.abs
import kotlin.random.Random

const val TRAY_SIZE = 4
const val FACE_COUNT = 42

/**
 * [target] is the share of games a quick, non-planning player should win. The dealer measures
 * candidates against it instead of guessing difficulty from tile count. [pressure] is how much
 * it also prefers boards that rarely show a ready-made pair; [spread] see [Dealer.arrange].
 */
enum class Tier(val tiles: Int, val layers: Int, val concealed: Double, val spread: Double, val target: Double, val pressure: Double) {
    CLASSIC(96, 3, 0.0, 0.25, 0.75, 0.0),
    HARD(144, 5, 0.12, 0.85, 0.35, 0.5),
    EXPERT(200, 6, 0.22, 0.95, 0.12, 0.35),
    MASTER(260, 7, 0.32, 1.0, 0.03, 1.0),
}

/** [solution] is one complete pick order that never overfills the tray. */
class Deal(val layout: Layout, val faces: IntArray, val concealed: BooleanArray, val solution: IntArray)

object Dealer {
    /** Raise when dealing changes, so puzzles prepared by an older version are thrown away. */
    const val VERSION = 3

    private const val CANDIDATES = 24
    private const val TRIALS = 16

    fun deal(tier: Tier, seed: Long): Deal {
        val rng = Random(seed)
        var best: Deal? = null
        var bestError = Double.MAX_VALUE
        repeat(CANDIDATES) {
            val candidate = candidate(tier, rng)
            val rating = QuickPlayer.rate(candidate, TRIALS, rng)
            val error = abs(rating.winRate - tier.target) + tier.pressure * (rating.gifts + 1 - rating.openingGifts)
            if (error < bestError) {
                best = candidate
                bestError = error
            }
        }
        return best!!
    }

    fun candidate(tier: Tier, rng: Random): Deal {
        val layout = LayoutGenerator.generate(tier.tiles, tier.layers, rng)
        val order = (0 until FACE_COUNT).shuffled(rng)
        val pairs = List(layout.size / 2) { order[it % FACE_COUNT] }
        val faces = IntArray(layout.size)
        val solution = arrange(layout, Bits(layout.size), emptyList(), pairs, tier.spread, rng, faces)
        return Deal(layout, faces, conceal(layout, tier.concealed, rng), solution)
    }

    /** Hides [share] of all tiles, mostly deep down: the opening should allow planning. */
    private fun conceal(layout: Layout, share: Double, rng: Random): BooleanArray {
        val top = layout.positions.maxOf { it.z }
        val total = layout.positions.sumOf { top - it.z }
        return BooleanArray(layout.size) {
            rng.nextDouble() < share * layout.size * (top - layout.positions[it].z) / total
        }
    }

    /** Eases the first part of a solution in, so a board does not start as a wall. */
    private fun ramp(step: Int, steps: Int): Double = (step / (OPENING * steps)).coerceIn(0.15, 1.0)

    /**
     * Plays the board on blank tiles, then colours the pairs, so the pick order is a valid
     * solution by construction. Also used to reshuffle a running game, where [trayFaces] are
     * the singles already waiting for a partner.
     *
     * [spread] is how consistently pairs are pulled apart: a partner should only come free after
     * its twin was picked, and equal faces should not lie open together. Otherwise the board
     * hands out pairs for free and the tray never fills up.
     */
    fun arrange(
        layout: Layout, removedAtStart: Bits, trayFaces: List<Int>, pairs: List<Int>,
        spread: Double, rng: Random, faces: IntArray,
    ): IntArray {
        class Open(val pair: Int, val since: Int)

        val removed = removedAtStart.copy()
        val order = IntArray(trayFaces.size + 2 * pairs.size)
        val freeSince = IntArray(layout.size) { -1 }
        val pickedAt = IntArray(layout.size) { -1 }
        // Pair numbers: tray singles first, then the new pairs in the order they are opened.
        val pairOf = IntArray(layout.size) { -1 }
        val open = trayFaces.indices.map { Open(it, -1) }.toMutableList()
        var nextPair = trayFaces.size
        val pairCount = trayFaces.size + pairs.size

        for (step in order.indices) {
            val free = layout.freeTiles(removed)
            for (t in free) if (freeSince[t] < 0) freeSince[t] = step
            val strict = rng.nextDouble() < spread * ramp(step, order.size)
            val mayOpen = nextPair < pairCount && open.size < TRAY_SIZE - 1
            var tile = -1
            var closing: Open? = null
            if (open.isNotEmpty() && !(mayOpen && rng.nextDouble() < OPEN_BIAS)) {
                closing = open.random(rng)
                if (strict) {
                    val (o, t) = open.shuffled(rng).firstNotNullOfOrNull { o ->
                        free.filter { freeSince[it] > o.since }.randomOrNull(rng)?.let { o to it }
                    } ?: (null to -1)
                    if (o != null || mayOpen) closing = o
                    tile = t
                }
            }
            if (tile < 0) tile = free.random(rng)
            if (closing == null) {
                pairOf[tile] = nextPair
                open += Open(nextPair++, step)
            } else {
                pairOf[tile] = closing.pair
                open -= closing
            }
            pickedAt[tile] = step
            order[step] = tile
            removed.set(tile)
        }
        colour(order, pairOf, freeSince, pickedAt, trayFaces, pairs, spread, rng, faces)
        return order
    }

    private const val OPEN_BIAS = 0.6

    /** Share of the board that counts as its opening. */
    const val OPENING = 0.2

    /** Gives every pair a face, avoiding faces that would lie open at the same time. */
    private fun colour(
        order: IntArray, pairOf: IntArray, freeSince: IntArray, pickedAt: IntArray,
        trayFaces: List<Int>, pairs: List<Int>, spread: Double, rng: Random, faces: IntArray,
    ) {
        val tiles = order.groupBy { pairOf[it] }
        val stock = pairs.groupingBy { it }.eachCount().toMutableMap()
        val placed = Array(FACE_COUNT) { ArrayList<Int>() }
        fun clashes(face: Int, mine: List<Int>) = placed[face].sumOf { other ->
            mine.count { freeSince[it] <= pickedAt[other] && freeSince[other] <= pickedAt[it] }
        }
        for (pair in tiles.keys.sorted()) {
            val mine = tiles.getValue(pair)
            val face = when {
                pair < trayFaces.size -> trayFaces[pair]
                rng.nextDouble() < spread * ramp(pickedAt[mine[0]], order.size) -> stock.keys.shuffled(rng).minBy { clashes(it, mine) }
                else -> stock.keys.random(rng)
            }
            if (pair >= trayFaces.size && stock.merge(face, -1, Int::plus) == 0) stock.remove(face)
            for (t in mine) {
                faces[t] = face
                placed[face] += t
            }
        }
    }
}

/** What a puzzle felt like to [QuickPlayer], averaged over many attempts. */
class Rating(
    val winRate: Double,
    /** Share of turns after the opening on which a complete pair lay open, so no planning was needed. */
    val gifts: Double,
    /** The same for the opening, where such pairs are welcome. */
    val openingGifts: Double,
    /** Average number of singles waiting in the tray. */
    val tray: Double,
)

/** Estimates difficulty: takes every visible match, otherwise digs where most tiles come free. */
object QuickPlayer {
    fun rate(deal: Deal, trials: Int, rng: Random): Rating {
        var wins = 0
        // Index 0 is the opening, 1 the rest.
        val turns = IntArray(2)
        val gifts = IntArray(2)
        var singles = 0
        var steps = 0
        val layout = deal.layout
        val start = layout.freeTiles(Bits(layout.size))
        val free = IntArray(layout.size)
        repeat(trials) {
            val removed = Bits(layout.size)
            start.copyInto(free)
            var count = start.size
            var tray = 0L
            while (true) {
                if (count == 0) {
                    wins++
                    break
                }
                free.shuffle(rng, count)
                steps++
                singles += tray.countOneBits()
                var at = -1
                for (i in 0 until count) if (tray and (1L shl deal.faces[free[i]]) != 0L) at = i
                if (at < 0) {
                    if (tray.countOneBits() == TRAY_SIZE - 1) break
                    val phase = if (removed.count() < Dealer.OPENING * layout.size) 0 else 1
                    turns[phase]++
                    var seen = 0L
                    for (i in 0 until count) {
                        val bit = 1L shl deal.faces[free[i]]
                        if (seen and bit != 0L) at = i
                        seen = seen or bit
                    }
                    if (at >= 0) gifts[phase]++ else at = digAt(layout, free, count, removed)
                }
                val pick = free[at]
                free[at] = free[--count]
                removed.set(pick)
                layout.forEachFreedBy(pick, removed) { free[count++] = it }
                tray = tray xor (1L shl deal.faces[pick])
            }
        }
        fun share(phase: Int) = gifts[phase] / turns[phase].coerceAtLeast(1).toDouble()
        return Rating(wins / trials.toDouble(), share(1), share(0), singles / steps.toDouble())
    }

    /** Index in [free] of the tile that opens up the most others. */
    private fun digAt(layout: Layout, free: IntArray, count: Int, removed: Bits): Int {
        var best = 0
        var bestGain = -1
        for (i in 0 until count) {
            var gain = 0
            removed.set(free[i])
            layout.forEachFreedBy(free[i], removed) { gain++ }
            removed.clear(free[i])
            if (gain > bestGain) {
                best = i
                bestGain = gain
            }
        }
        return best
    }

    private fun IntArray.shuffle(rng: Random, count: Int) {
        for (i in count - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val t = this[i]
            this[i] = this[j]
            this[j] = t
        }
    }
}
