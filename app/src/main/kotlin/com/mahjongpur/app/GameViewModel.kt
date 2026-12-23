package com.mahjongpur.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mahjongpur.app.game.Game
import com.mahjongpur.app.game.PickResult
import com.mahjongpur.app.game.Status
import com.mahjongpur.app.game.Tier
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.random.Random

/** Things the board animates. Game state itself is always already up to date. */
sealed interface BoardEvent {
    data class Picked(val result: PickResult) : BoardEvent
    data class Refused(val tile: Int) : BoardEvent
    data object Reset : BoardEvent
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    private val sounds = Sounds(app)

    var settings by mutableStateOf(store.settings)
        private set
    var game by mutableStateOf(store.loadGame())
        private set
    var playing by mutableStateOf(false)
        private set
    var dealing by mutableStateOf(false)
        private set
    var hint by mutableStateOf<Int?>(null)
        private set
    /** Face whose visible copies are highlighted while the player plans. */
    var twins by mutableStateOf<Int?>(null)
        private set
    var thinking by mutableStateOf(false)
        private set
    var noWayOut by mutableStateOf(false)
        private set

    /** Best time of this tier before the last win, null if that was the first win. */
    var previousBest by mutableStateOf<Int?>(null)
        private set

    /** Game is a plain mutable object; reading this makes a composable follow its changes. */
    var revision by mutableIntStateOf(0)
        private set

    val events = Channel<BoardEvent>(Channel.UNLIMITED)
    private var hintJob: Job? = null
    private val ready = HashMap<String, Deferred<Game>>()
    private var warmUp: Job? = null

    init {
        sounds.enabled = settings.sound
        store.checkReadyVersion()
        prepareAll()
    }

    private fun key(tier: Tier, daily: Long?) = if (daily != null) "daily" else tier.name

    /** The next puzzle of this kind: from memory, from storage, or built now. */
    private fun next(tier: Tier, daily: Long?): Deferred<Game> = ready.getOrPut(key(tier, daily)) {
        viewModelScope.async(Dispatchers.Default) {
            val key = key(tier, daily)
            store.loadReady(key)?.takeIf { it.daily == daily }
                ?: Game.new(tier, daily ?: Random.nextLong(), daily).also { store.saveReady(key, it) }
        }
    }

    /** One after the other, to leave the processor to the game that is being played. */
    private fun prepareAll() {
        warmUp?.cancel()
        warmUp = viewModelScope.launch {
            for (tier in Tier.entries) next(tier, null).join()
            if (store.dailyDone != today()) next(Tier.EXPERT, today()).join()
        }
    }

    fun updateSettings(s: Settings) {
        settings = s
        store.settings = s
        sounds.enabled = s.sound
    }

    fun today(): Long = LocalDate.now().toEpochDay()

    fun start(tier: Tier, daily: Long? = null) {
        if (dealing) return
        dealing = true
        viewModelScope.launch {
            var fresh = next(tier, daily).await()
            ready.remove(key(tier, daily))
            // The app stayed open past midnight: yesterday's daily is of no use.
            if (fresh.daily != daily) {
                store.saveReady(key(tier, daily), null)
                fresh = next(tier, daily).await()
                ready.remove(key(tier, daily))
            }
            store.saveReady(key(tier, daily), null)
            store.countStart(tier)
            game = fresh
            save()
            changed()
            dealing = false
            playing = true
            prepareAll()
        }
    }

    fun resume() { if (game != null) playing = true }

    fun leave() {
        save()
        changed()
        playing = false
    }

    fun save() = store.saveGame(game?.takeIf { it.status != Status.WON })

    fun tick() {
        val g = game ?: return
        if (g.status != Status.PLAYING) return
        g.seconds++
        revision++
    }

    fun tap(tile: Int) {
        val g = game ?: return
        if (g.status != Status.PLAYING) return
        val result = g.pick(tile)
        if (result == PickResult.Blocked) {
            events.trySend(BoardEvent.Refused(tile))
            revision++
        } else {
            picked(listOf(result))
        }
    }

    fun magnet() {
        game?.magnet()?.let { if (it.isNotEmpty()) picked(it) }
    }

    private fun picked(results: List<PickResult>) {
        val g = game ?: return
        results.forEach { events.trySend(BoardEvent.Picked(it)) }
        if (results.last() is PickResult.Matched) sounds.match(g.combo) else sounds.pick()
        when (g.status) {
            Status.LOST -> sounds.lose()
            Status.WON -> {
                sounds.win()
                previousBest = store.stats(g.tier).bestSeconds
                store.countWin(g.tier, g.seconds, clean = g.aids == 0, day = today())
                g.daily?.let { store.dailyDone = it }
                store.saveGame(null)
            }
            Status.PLAYING -> Unit
        }
        changed()
    }

    fun undo() {
        val g = game ?: return
        if (g.status != Status.WON && g.undo()) reset()
    }

    fun restart() {
        val g = game ?: return
        store.countStart(g.tier)
        g.restart()
        reset()
    }

    fun shuffle() {
        game?.shuffle()
        reset()
    }

    fun findHint() {
        val g = game ?: return
        if (thinking || hint != null || g.status != Status.PLAYING) return
        thinking = true
        hintJob = viewModelScope.launch {
            val tile = withContext(Dispatchers.Default) { g.findHint() }
            thinking = false
            if (tile == null) {
                noWayOut = true
            } else {
                g.countHint()
                hint = tile
            }
            revision++
        }
    }

    /** Only saves searching, reveals nothing hidden, and so does not count as help. */
    fun showTwins(tile: Int): Boolean {
        val g = game ?: return false
        if (!g.isVisible(tile)) return false
        twins = g.faces[tile]
        store.twinsUsed = true
        return true
    }

    fun hideTwins() { twins = null }

    fun dismissNoWayOut() { noWayOut = false }

    private fun reset() {
        events.trySend(BoardEvent.Reset)
        changed()
    }

    private fun changed() {
        hintJob?.cancel()
        thinking = false
        hint = null
        twins = null
        noWayOut = false
        revision++
    }

    override fun onCleared() = sounds.release()
}
