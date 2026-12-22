package com.mahjongpur.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

class Sounds(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build(),
    ).build()
    private val pick = pool.load(context, R.raw.pick, 1)
    private val match = pool.load(context, R.raw.match, 1)
    private val lose = pool.load(context, R.raw.lose, 1)
    private val win = pool.load(context, R.raw.win, 1)
    var enabled = true

    fun pick() = play(pick)

    /** Rises a little with the combo. */
    fun match(combo: Int) = play(match, 1f + 0.02f * combo.coerceAtMost(15))
    fun lose() = play(lose)
    fun win() = play(win)
    fun release() = pool.release()

    private fun play(id: Int, rate: Float = 1f) {
        if (enabled) pool.play(id, 0.7f, 0.7f, 1, 0, rate)
    }
}
