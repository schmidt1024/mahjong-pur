package com.mahjongpur.app.game

import kotlin.random.Random

/** Finds a way to finish from any position, or null if none turned up. Null is not a proof. */
object Solver {
    private class Node(val removed: Bits, val tray: Long, val hash: Long, val parent: Node?, val pick: Int) {
        var score = 0.0
    }

    fun solve(layout: Layout, faces: IntArray, removed: Bits, known: IntArray, width: Int = 150): IntArray? =
        followKnown(faces, removed, known) ?: beam(layout, faces, removed, width)

    private fun trayOf(faces: IntArray, removed: Bits): Long {
        var tray = 0L
        for (i in faces.indices) if (removed[i]) tray = tray xor (1L shl faces[i])
        return tray
    }

    /** The dealer's order often still works after detours; skip what is already gone. */
    private fun followKnown(faces: IntArray, removed: Bits, known: IntArray): IntArray? {
        val rest = known.filter { !removed[it] }
        if (rest.size != faces.size - removed.count()) return null
        var tray = trayOf(faces, removed)
        for (i in rest) {
            tray = tray xor (1L shl faces[i])
            if (tray.countOneBits() >= TRAY_SIZE) return null
        }
        return rest.toIntArray()
    }

    private fun beam(layout: Layout, faces: IntArray, start: Bits, width: Int): IntArray? {
        val rng = Random(1)
        val keys = LongArray(faces.size) { rng.nextLong() }
        val copies = Array(FACE_COUNT) { f -> faces.indices.filter { faces[it] == f }.toIntArray() }
        var level = listOf(Node(start.copy(), trayOf(faces, start), 0L, null, -1))
        if (level[0].tray.countOneBits() >= TRAY_SIZE) return null

        repeat(faces.size - start.count()) {
            val next = HashMap<Long, Node>()
            for (node in level) {
                val free = layout.freeTiles(node.removed)
                val matches = free.filter { node.tray and (1L shl faces[it]) != 0L }
                val picks = when {
                    matches.isNotEmpty() -> matches
                    node.tray.countOneBits() == TRAY_SIZE - 1 -> emptyList()
                    else -> free.asList()
                }
                for (p in picks) {
                    val hash = node.hash xor keys[p]
                    if (hash in next) continue
                    val removed = node.removed.copy().apply { set(p) }
                    val tray = node.tray xor (1L shl faces[p])
                    next[hash] = Node(removed, tray, hash, node, p).apply {
                        score = score(layout, copies, removed, tray)
                    }
                }
            }
            if (next.isEmpty()) return null
            level = next.values.sortedByDescending { it.score }.take(width)
        }

        val path = ArrayList<Int>()
        var node: Node? = level.first()
        while (node?.parent != null) {
            path += node.pick
            node = node.parent
        }
        return path.reversed().toIntArray()
    }

    /** Few singles, partners close to the surface, many options. */
    private fun score(layout: Layout, copies: Array<IntArray>, removed: Bits, tray: Long): Double {
        var score = 0.25 * layout.freeTiles(removed).size
        var rest = tray
        while (rest != 0L) {
            val face = rest.countTrailingZeroBits()
            rest = rest and (rest - 1)
            val dig = copies[face].filter { !removed[it] }.minOfOrNull {
                if (layout.isFree(it, removed)) 0 else 1 + layout.coveredBy(it, removed)
            } ?: 0
            score -= 2.0 + dig
        }
        return score
    }
}
