package com.mahjongpur.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

class Sounds(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build(),
    ).build()
    private val picks = Variants(
        listOf(R.raw.pick1, R.raw.pick2, R.raw.pick3, R.raw.pick4, R.raw.pick5).map { pool.load(context, it, 1) },
    )
    private val matches = Variants(
        listOf(R.raw.match1, R.raw.match2, R.raw.match3).map { pool.load(context, it, 1) },
    )
    private val lose = pool.load(context, R.raw.lose, 1)
    private val win = pool.load(context, R.raw.win, 1)
    var enabled = true

    fun pick() = play(picks.next())

    /** Rises a little with the combo. */
    fun match(combo: Int) = play(matches.next(), 1f + 0.02f * combo.coerceAtMost(15))
    fun lose() = play(lose)
    fun win() = play(win)
    fun release() = pool.release()

    private fun play(id: Int, rate: Float = 1f) {
        if (enabled) pool.play(id, 0.7f, 0.7f, 1, 0, rate)
    }
}

/** Hands out its items (at least two) in random order, never the same one twice in a row. */
internal class Variants<T>(private val items: List<T>, private val random: Random = Random) {
    private var last = random.nextInt(items.size)

    fun next(): T {
        last = (last + random.nextInt(1, items.size)) % items.size
        return items[last]
    }
}
