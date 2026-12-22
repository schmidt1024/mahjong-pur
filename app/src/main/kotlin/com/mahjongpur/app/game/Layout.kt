package com.mahjongpur.app.game

import kotlin.math.abs
import kotlin.random.Random

/** Top-left corner of a tile in half-tile units (a tile covers 2x2) plus its layer. */
data class Pos(val x: Int, val y: Int, val z: Int)

class Layout(val positions: List<Pos>) {
    val size: Int get() = positions.size
    private val above = Array(size) { Bits(size) }
    private val left = Array(size) { Bits(size) }
    private val right = Array(size) { Bits(size) }

    /** For each tile, the tiles that may come free when it is removed. */
    private val unlocks: Array<IntArray>

    init {
        for (i in positions.indices) for (j in positions.indices) {
            if (i == j) continue
            val a = positions[i]
            val b = positions[j]
            if (abs(a.y - b.y) >= 2) continue
            if (b.z > a.z && abs(a.x - b.x) < 2) above[i].set(j)
            if (b.z == a.z && b.x == a.x - 2) left[i].set(j)
            if (b.z == a.z && b.x == a.x + 2) right[i].set(j)
        }
        unlocks = Array(size) { j ->
            positions.indices.filter { above[it][j] || left[it][j] || right[it][j] }.toIntArray()
        }
    }

    /**
     * Classic solitaire rule: nothing on top, and the left or right side open.
     * Removing more tiles never blocks a free one; dealer and solver rely on that.
     */
    fun isFree(i: Int, removed: Bits): Boolean =
        !removed[i] && above[i].isSubsetOf(removed) &&
            (left[i].isSubsetOf(removed) || right[i].isSubsetOf(removed))

    fun freeTiles(removed: Bits): IntArray {
        val out = IntArray(size)
        var n = 0
        for (i in 0 until size) if (isFree(i, removed)) out[n++] = i
        return out.copyOf(n)
    }

    /** Calls [action] for every tile that became free through the removal of [tile]. */
    inline fun forEachFreedBy(tile: Int, removed: Bits, action: (Int) -> Unit) {
        for (t in unlockedBy(tile)) if (isFree(t, removed)) {
            removed.clear(tile)
            val before = isFree(t, removed)
            removed.set(tile)
            if (!before) action(t)
        }
    }

    fun unlockedBy(tile: Int): IntArray = unlocks[tile]

    fun coveredBy(i: Int, removed: Bits): Int = above[i].countMissingIn(removed)
}

object LayoutGenerator {
    const val COLS = 8
    const val ROWS = 10

    private enum class Shape(val contains: (u: Double, v: Double) -> Boolean) {
        TEMPLE({ u, v -> u <= 1 && v <= 1 }),
        DIAMOND({ u, v -> u + v <= 1.5 }),
        HOURGLASS({ u, v -> u <= 0.6 + 0.4 * v && v <= 1 }),
        CROSS({ u, v -> (u <= 0.65 && v <= 1) || (v <= 0.5 && u <= 1) }),
        BUTTERFLY({ u, v -> u <= 1 && v <= 1 && (u >= 0.25 || v <= 0.35) }),
        FORTRESS({ u, v -> u <= 1 && v <= 1 && (u >= 0.5 || v >= 0.55 || (u <= 0.25 && v <= 0.25)) }),
        TERRACES({ u, v -> u <= 1 && v <= 1 && (v !in 0.25..0.45 || u <= 0.5) }),
    }

    private val offsets = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)

    /** Builds a mirror-symmetric stack with an even number of tiles close to [target]. */
    fun generate(target: Int, layers: Int, rng: Random): Layout {
        val shape = Shape.entries.random(rng)
        val shifts = ArrayList<Pair<Int, Int>>().apply { add(0 to 0) }
        while (shifts.size < layers) shifts += offsets.filter { it != shifts.last() }.random(rng)

        for (s in listOf(shape, Shape.TEMPLE)) for (shrink in listOf(0.10, 0.07, 0.04, 0.02, 0.0)) {
            val tiles = build(s, shifts, shrink)
            if (tiles.size >= target) return Layout(trim(tiles, target, rng))
        }
        error("No layout with $target tiles in $layers layers")
    }

    private fun build(shape: Shape, shifts: List<Pair<Int, Int>>, shrink: Double): MutableList<Pos> {
        val out = ArrayList<Pos>()
        var below = emptySet<Pair<Int, Int>>()
        shifts.forEachIndexed { z, (dx, dy) ->
            val cells = HashSet<Pair<Int, Int>>()
            val scale = 1 - z * shrink
            for (row in 0 until ROWS - dy) for (col in 0 until COLS - dx) {
                val x = col * 2 + dx
                val y = row * 2 + dy
                val u = abs((x + 1.0) / COLS - 1) / scale
                val v = abs((y + 1.0) / ROWS - 1) / scale
                val quarters = listOf(x to y, x + 1 to y, x to y + 1, x + 1 to y + 1)
                if (shape.contains(u, v) && (z == 0 || quarters.count { it in below } >= 2)) {
                    out += Pos(x, y, z)
                    cells += quarters
                }
            }
            below = cells
        }
        return out
    }

    /** Takes tiles off the top, in mirrored pairs, so nothing ever floats. */
    private fun trim(tiles: MutableList<Pos>, target: Int, rng: Random): List<Pos> {
        while (tiles.size > target) {
            val top = tiles.maxOf { it.z }
            val t = tiles.filter { it.z == top }.random(rng)
            tiles -= t
            tiles -= t.copy(x = (COLS - 1) * 2 - t.x)
        }
        if (tiles.size % 2 != 0) {
            val top = tiles.maxOf { it.z }
            tiles -= tiles.last { it.z == top }
        }
        return tiles
    }
}
