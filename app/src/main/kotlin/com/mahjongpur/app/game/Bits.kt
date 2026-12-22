package com.mahjongpur.app.game

/** Small fixed-size bit set. Boards are at most a few hundred tiles, so this stays in a few longs. */
class Bits(val words: LongArray) {
    constructor(size: Int) : this(LongArray((size + 63) / 64))

    operator fun get(i: Int): Boolean = (words[i shr 6] ushr (i and 63)) and 1L != 0L
    fun set(i: Int) { words[i shr 6] = words[i shr 6] or (1L shl (i and 63)) }
    fun clear(i: Int) { words[i shr 6] = words[i shr 6] and (1L shl (i and 63)).inv() }
    fun copy() = Bits(words.copyOf())
    fun count(): Int = words.sumOf { it.countOneBits() }

    /** Number of bits set here that are not set in [other]. */
    fun countMissingIn(other: Bits): Int {
        var n = 0
        for (w in words.indices) n += (words[w] and other.words[w].inv()).countOneBits()
        return n
    }

    fun isSubsetOf(other: Bits): Boolean {
        for (w in words.indices) if (words[w] and other.words[w].inv() != 0L) return false
        return true
    }
}
