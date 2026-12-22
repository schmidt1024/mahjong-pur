package com.mahjongpur.app.game

import kotlin.random.Random

enum class Status { PLAYING, WON, LOST }

sealed interface PickResult {
    data object Blocked : PickResult
    data class Placed(val tile: Int) : PickResult
    data class Matched(val tile: Int, val partner: Int) : PickResult
}

class Game private constructor(
    val tier: Tier,
    /** Epoch day for the daily puzzle, null for a free game. */
    val daily: Long?,
    val layout: Layout,
    private val dealtFaces: IntArray,
    private val concealed: BooleanArray,
    private val dealtSolution: IntArray,
) {
    private class Snapshot(val removed: Bits, val tray: List<Int>, val faces: IntArray, val solution: IntArray)

    var faces = dealtFaces; private set
    var removed = Bits(layout.size); private set
    var tray: List<Int> = emptyList(); private set
    private var solution = dealtSolution
    private var revealed = BooleanArray(layout.size) { !concealed[it] }
    private val history = ArrayDeque<Snapshot>()

    var seconds = 0
    /** Undo, hint, magnet and shuffle uses. Zero means a win without help. */
    var aids = 0; private set
    var combo = 0; private set
    /** Magnet and shuffle can rescue any board, so a combo earns each of them once per puzzle. Undo does not refund them. */
    var magnets = 0; internal set
    var shuffles = 0; internal set
    /** Longest combo in this puzzle; decides what has been earned. */
    var bestCombo = 0; private set

    init { reveal() }

    val remaining: Int get() = layout.size - removed.count()
    val canUndo: Boolean get() = history.isNotEmpty()
    val status: Status
        get() = when {
            tray.size >= TRAY_SIZE -> Status.LOST
            remaining == 0 -> Status.WON
            else -> Status.PLAYING
        }

    fun isFree(tile: Int) = layout.isFree(tile, removed)
    fun isVisible(tile: Int) = revealed[tile]

    fun pick(tile: Int): PickResult {
        if (status != Status.PLAYING || !isFree(tile)) {
            combo = 0
            return PickResult.Blocked
        }
        remember()
        return take(tile)
    }

    fun undo(): Boolean {
        val s = history.removeLastOrNull() ?: return false
        removed = s.removed
        tray = s.tray
        faces = s.faces
        solution = s.solution
        combo = 0
        aids++
        return true
    }

    /** The next pick of a line that finishes the board, or null if none was found. Slow. */
    fun findHint(): Int? = Solver.solve(layout, faces, removed, solution)?.firstOrNull()

    fun countHint() { aids++; combo = 0 }

    /** Pulls a waiting single's partner from anywhere, or a whole pair if the tray is empty. */
    fun magnet(rng: Random = Random.Default): List<PickResult> {
        if (status != Status.PLAYING || magnets == 0) return emptyList()
        remember()
        magnets--
        aids++
        val left = faces.indices.filter { !removed[it] }
        val waiting = tray.lastOrNull()
        val face = if (waiting != null) faces[waiting] else faces[left.random(rng)]
        return left.filter { faces[it] == face }
            .sortedBy { layout.coveredBy(it, removed) }
            .take(if (waiting != null) 1 else 2)
            .map { take(it) }
    }

    /** Redistributes the remaining faces so that the board is solvable from here. */
    fun shuffle(rng: Random = Random.Default) {
        if (status != Status.PLAYING || shuffles == 0) return
        remember()
        shuffles--
        aids++
        combo = 0
        val pairs = faces.indices.filter { !removed[it] }.groupingBy { faces[it] }.eachCount()
            .flatMap { (face, n) -> List(n / 2) { face } }
        val next = faces.copyOf()
        solution = Dealer.arrange(layout, removed, tray.map { faces[it] }, pairs, tier.spread, rng, next)
        faces = next
    }

    fun restart() {
        removed = Bits(layout.size)
        tray = emptyList()
        faces = dealtFaces
        solution = dealtSolution
        revealed = BooleanArray(layout.size) { !concealed[it] }
        history.clear()
        seconds = 0
        aids = 0
        combo = 0
        magnets = 0
        shuffles = 0
        bestCombo = 0
        reveal()
    }

    private fun remember() {
        history.addLast(Snapshot(removed, tray, faces, solution))
    }

    private fun take(tile: Int): PickResult {
        removed = removed.copy().apply { set(tile) }
        revealed[tile] = true
        val partner = tray.firstOrNull { faces[it] == faces[tile] }
        reveal()
        return if (partner != null) {
            tray = tray - partner
            combo++
            earn()
            PickResult.Matched(tile, partner)
        } else {
            tray = tray + tile
            PickResult.Placed(tile)
        }
    }

    private fun earn() {
        if (combo <= bestCombo) return
        bestCombo = combo
        if (bestCombo == MAGNET_COMBO) magnets++
        if (bestCombo == SHUFFLE_COMBO) shuffles++
    }

    /** Concealed tiles turn over once they are free, and stay known even after an undo. */
    private fun reveal() {
        for (i in revealed.indices) if (!revealed[i] && isFree(i)) revealed[i] = true
    }

    fun save(): String = buildString {
        appendLine(VERSION)
        appendLine(listOf(tier.name, daily ?: "-", seconds, aids, combo, magnets, shuffles, bestCombo).joinToString(","))
        appendLine(layout.positions.joinToString(";") { "${it.x},${it.y},${it.z}" })
        appendLine(dealtFaces.joinToString(","))
        appendLine(concealed.joinToString("") { if (it) "1" else "0" })
        appendLine(dealtSolution.joinToString(","))
        appendLine(revealed.joinToString("") { if (it) "1" else "0" })
        for (s in history + Snapshot(removed, tray, faces, solution)) {
            appendLine(
                listOf(
                    s.removed.words.joinToString(","),
                    s.tray.joinToString(","),
                    if (s.faces === dealtFaces) "" else s.faces.joinToString(","),
                    if (s.solution === dealtSolution) "" else s.solution.joinToString(","),
                ).joinToString("|"),
            )
        }
    }

    companion object {
        private const val VERSION = "1"
        const val MAGNET_COMBO = 10
        const val SHUFFLE_COMBO = 20

        fun new(tier: Tier, seed: Long, daily: Long? = null): Game {
            val d = Dealer.deal(tier, seed)
            return Game(tier, daily, d.layout, d.faces, d.concealed, d.solution)
        }

        internal fun of(tier: Tier, d: Deal) = Game(tier, null, d.layout, d.faces, d.concealed, d.solution)

        /** Null for anything unreadable: a broken save must never keep the app from starting. */
        fun load(text: String): Game? = runCatching {
            val lines = text.trimEnd().lines()
            require(lines[0] == VERSION)
            val head = lines[1].split(",")
            val layout = Layout(lines[2].split(";").map { p ->
                val (x, y, z) = p.split(",").map(String::toInt)
                Pos(x, y, z)
            })
            val game = Game(
                Tier.valueOf(head[0]), head[1].toLongOrNull(), layout,
                ints(lines[3]), flags(lines[4]), ints(lines[5]),
            )
            game.seconds = head[2].toInt()
            game.aids = head[3].toInt()
            game.combo = head[4].toInt()
            game.magnets = head[5].toInt()
            game.shuffles = head[6].toInt()
            game.revealed = flags(lines[6])
            val states = lines.drop(7).map { line ->
                val (r, t, f, s) = line.split("|")
                Snapshot(
                    Bits(r.split(",").map(String::toLong).toLongArray()),
                    ints(t).toList(),
                    if (f.isEmpty()) game.dealtFaces else ints(f),
                    if (s.isEmpty()) game.dealtSolution else ints(s),
                )
            }
            val now = states.last()
            game.history.addAll(states.dropLast(1))
            game.removed = now.removed
            game.tray = now.tray
            game.faces = now.faces
            game.solution = now.solution
            // Up to 0.1.1 magnet and shuffle were a gift: a running game keeps them, a fresh one follows the new rule.
            game.bestCombo = head.getOrNull(7)?.toInt() ?: if (game.canUndo) Int.MAX_VALUE else 0
            if (head.size < 8 && !game.canUndo) {
                game.magnets = 0
                game.shuffles = 0
            }
            game
        }.getOrNull()

        private fun ints(s: String) = if (s.isEmpty()) IntArray(0) else s.split(",").map(String::toInt).toIntArray()
        private fun flags(s: String) = BooleanArray(s.length) { s[it] == '1' }
    }
}
