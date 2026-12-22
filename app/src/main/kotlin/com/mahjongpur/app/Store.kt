package com.mahjongpur.app

import android.content.Context
import android.content.SharedPreferences
import com.mahjongpur.app.game.Dealer
import com.mahjongpur.app.game.Game
import com.mahjongpur.app.game.History
import com.mahjongpur.app.game.Tier

data class Stats(val played: Int, val won: Int, val bestSeconds: Int?)

data class Settings(val sound: Boolean = true, val haptics: Boolean = true, val shade: Boolean = true)

/** Everything the app remembers, in private app storage only. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("mahjongpur", Context.MODE_PRIVATE)

    private fun edit(change: SharedPreferences.Editor.() -> Unit) = prefs.edit().apply(change).apply()

    var settings: Settings
        get() = Settings(prefs.getBoolean("sound", true), prefs.getBoolean("haptics", true), prefs.getBoolean("shade", true))
        set(s) = edit {
            putBoolean("sound", s.sound)
            putBoolean("haptics", s.haptics)
            putBoolean("shade", s.shade)
        }

    /** Whether the player has discovered holding a tile; until then the game explains it. */
    var twinsUsed: Boolean
        get() = prefs.getBoolean("twinsUsed", false)
        set(used) = edit { putBoolean("twinsUsed", used) }

    var dailyDone: Long
        get() = prefs.getLong("dailyDone", -1)
        set(day) = edit { putLong("dailyDone", day) }

    fun loadGame(): Game? = prefs.getString("game", null)?.let(Game::load)
    fun saveGame(game: Game?) = edit { if (game == null) remove("game") else putString("game", game.save()) }

    /** Puzzles built ahead of time, so starting one needs no waiting. */
    fun loadReady(key: String): Game? = prefs.getString("ready.$key", null)?.let(Game::load)
    fun saveReady(key: String, game: Game?) = edit {
        if (game == null) remove("ready.$key") else putString("ready.$key", game.save())
    }

    /** Forgets puzzles prepared by an older generator. Call once at start. */
    fun checkReadyVersion() {
        if (prefs.getInt("readyVersion", 0) == Dealer.VERSION) return
        edit {
            prefs.all.keys.filter { it.startsWith("ready.") }.forEach(::remove)
            putInt("readyVersion", Dealer.VERSION)
        }
    }

    fun stats(tier: Tier) = Stats(
        prefs.getInt("${tier.name}.played", 0),
        prefs.getInt("${tier.name}.won", 0),
        prefs.getInt("${tier.name}.best", 0).takeIf { it > 0 },
    )

    fun countStart(tier: Tier) = edit { putInt("${tier.name}.played", stats(tier).played + 1) }

    /** Wins without any help, counted since 0.1.2. */
    val cleanWins: Int get() = prefs.getInt("cleanWins", 0)

    fun history() = History(
        prefs.all.filterKeys { it.startsWith("wins.") }.entries.associate { (key, wins) -> key.removePrefix("wins.").toLong() to wins as Int },
    )

    fun countWin(tier: Tier, seconds: Int, clean: Boolean, day: Long) {
        val s = stats(tier)
        edit {
            putInt("wins.$day", prefs.getInt("wins.$day", 0) + 1)
            if (clean) putInt("cleanWins", cleanWins + 1)
            putInt("${tier.name}.won", s.won + 1)
            putInt("${tier.name}.best", minOf(s.bestSeconds ?: Int.MAX_VALUE, seconds.coerceAtLeast(1)))
        }
    }
}
