package com.mahjongpur.app.ui

import android.provider.Settings.Global
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mahjongpur.app.BoardEvent
import com.mahjongpur.app.GameViewModel
import com.mahjongpur.app.R
import com.mahjongpur.app.game.Game
import com.mahjongpur.app.game.Layout
import com.mahjongpur.app.game.PickResult
import com.mahjongpur.app.game.Status
import com.mahjongpur.app.game.TRAY_SIZE
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Pixel positions of the tray and of every tile, scaled to use the space available. */
private class Geometry(private val layout: Layout, size: Size, dp: Float) {
    val slot = min(50 * dp, size.width / 7)
    val slotHeight = slot * TILE_RATIO
    val pad = 7 * dp
    private val step = slot + 5 * dp
    val traySize = Size(step * TRAY_SIZE - 5 * dp + 2 * pad, slotHeight + 2 * pad)
    val trayPos = Offset((size.width - traySize.width) / 2, 4 * dp)

    private val minX = layout.positions.minOf { it.x }
    private val minY = layout.positions.minOf { it.y }
    val maxZ = layout.positions.maxOf { it.z }
    private val spanX = (layout.positions.maxOf { it.x } - minX) / 2f + 1 + (maxZ + 1) * EDGE_X
    private val spanY = ((layout.positions.maxOf { it.y } - minY) / 2f + 1) * TILE_RATIO + (maxZ + 1) * EDGE_Y
    private val top = trayPos.y + traySize.height + 14 * dp
    private val room = size.height - top - 6 * dp
    val tile = min(min((size.width - 12 * dp) / spanX, room / spanY), 64 * dp).coerceAtLeast(8f)
    val art = TileArt(tile)

    private val origin = Offset((size.width - spanX * tile) / 2, top + (room - spanY * tile) / 2)
    val tiles = layout.positions.map { p ->
        origin + Offset(
            ((p.x - minX) / 2f + (maxZ - p.z) * EDGE_X) * tile,
            ((p.y - minY) / 2f * TILE_RATIO + (maxZ - p.z) * EDGE_Y) * tile,
        )
    }

    /** Back to front: lower layers first, then towards the lower right where the edges show. */
    val drawOrder = layout.positions.indices.sortedWith(
        compareBy({ layout.positions[it].z }, { layout.positions[it].x + layout.positions[it].y }),
    )

    fun seat(index: Float) = trayPos + Offset(pad + index * step, pad)

    /**
     * Whether enough of a tile shows to tell what it is. Highlighting must not give away more
     * than a careful look would; on number tiles that means the upper half with the numeral.
     */
    fun isRecognisable(tile: Int, game: Game): Boolean {
        if (!game.isVisible(tile)) return false
        val p = tiles[tile]
        val covers = drawOrder.drop(drawOrder.indexOf(tile) + 1).filter {
            !game.removed[it] && abs(tiles[it].x - p.x) < art.width && abs(tiles[it].y - p.y) < art.height
        }.map { tiles[it] }
        val rows = if (game.faces[tile] in CHARACTER_FACES) 0 until 4 else 0 until 8
        var open = 0
        for (row in rows) for (col in 0 until 6) {
            val x = p.x + art.width * (col + .5f) / 6
            val y = p.y + art.height * (row + .5f) / 8
            if (covers.none { x >= it.x && x < it.x + art.width && y >= it.y && y < it.y + art.height }) open++
        }
        return open >= rows.count() * 6 * .4f
    }

    fun hitTray(at: Offset, game: Game): Int? = game.tray.filterIndexed { i, _ ->
        val p = seat(i.toFloat())
        at.x >= p.x && at.x < p.x + slot && at.y >= p.y && at.y < p.y + slotHeight
    }.firstOrNull()

    fun hit(at: Offset, game: Game): Int? = drawOrder.lastOrNull {
        val p = tiles[it]
        !game.removed[it] && at.x >= p.x && at.x < p.x + art.width && at.y >= p.y && at.y < p.y + art.height
    }
}

private const val FLIGHT = 240e6f
private const val SHAKE = 260e6f
private const val INTRO = 620e6f
private const val SHARD_LIFE = 750e6f

/** Purely visual state. It trails the game, which never waits for an animation. */
private class Effects {
    class Seat(val tile: Int, var index: Float, val from: Offset?, val start: Long, val partner: Int?) {
        var landed = from == null
    }

    class Shard(val at: Offset, val v: Offset, val spin: Float, val size: Float, val color: Color, val start: Long)

    val seats = ArrayList<Seat>()
    val shards = ArrayList<Shard>()
    val shakes = HashMap<Int, Long>()
    val intro = System.nanoTime()
    var pressed: Int? = null
    private var last = 0L

    fun reset(game: Game) {
        seats.clear()
        game.tray.forEachIndexed { i, t -> seats += Seat(t, i.toFloat(), null, 0, null) }
    }

    fun picked(result: PickResult, game: Game, geometry: Geometry) {
        val now = System.nanoTime()
        when (result) {
            is PickResult.Placed -> {
                val index = game.tray.indexOf(result.tile).coerceAtLeast(0).toFloat()
                seats += Seat(result.tile, index, geometry.tiles[result.tile], now, null)
            }
            is PickResult.Matched -> {
                val index = seats.firstOrNull { it.tile == result.partner }?.index ?: 0f
                seats += Seat(result.tile, index + .3f, geometry.tiles[result.tile], now, result.partner)
            }
            PickResult.Blocked -> Unit
        }
    }

    fun active(game: Game): Boolean = shards.isNotEmpty() || shakes.isNotEmpty() ||
        System.nanoTime() - intro < INTRO * 1.1f || seats.any { !it.landed || it.index != target(it, game) }

    fun pause() { last = 0L }

    /** Tiles already matched keep their place until they burst; the others close ranks. */
    private fun target(seat: Seat, game: Game): Float =
        game.tray.indexOf(seat.tile).let { if (it >= 0) it.toFloat() else seat.index }

    fun step(game: Game, geometry: Geometry, particles: Boolean) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f)
        last = now
        shards.removeAll { now - it.start > SHARD_LIFE }
        shakes.values.removeAll { now - it > SHAKE }
        for (s in seats.toList()) {
            if (!s.landed && now - s.start >= FLIGHT) {
                s.landed = true
                if (s.partner != null) {
                    seats.remove(s)
                    seats.removeAll { it.tile == s.partner }
                    if (particles) burst(geometry.seat(s.index) + Offset(geometry.slot * .35f, geometry.slotHeight / 2), geometry.slot, now)
                }
            }
            val t = target(s, game)
            val d = t - s.index
            s.index = if (abs(d) < .01f) t else s.index + d * (dt * 16).coerceAtMost(1f)
        }
    }

    private fun burst(at: Offset, unit: Float, now: Long) {
        fun spread() = Random.nextFloat() - .5f
        repeat(26) {
            shards += Shard(
                at + Offset(spread() * unit, spread() * unit),
                Offset(spread() * unit * 13, -Random.nextFloat() * unit * 8),
                spread() * 900,
                unit * (.07f + Random.nextFloat() * .13f),
                SHARD_COLORS.random(),
                now,
            )
        }
    }

    private companion object {
        val SHARD_COLORS = listOf(Color(0xFFFFFBF2), Color(0xFFF1E6D0), Color(0xFFD8CBB2), Color(0xFF2F7D6B))
    }
}

@Composable
fun Board(vm: GameViewModel, game: Game, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val label = stringResource(R.string.board)
    BoxWithConstraints(modifier) {
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val geometry = remember(game, size) { Geometry(game.layout, size, density) }
        val currentGeometry by rememberUpdatedState(geometry)
        val effects = remember(game) { Effects().apply { reset(game) } }
        val wake = remember(game) { Channel<Unit>(Channel.CONFLATED) }
        var frame by remember { mutableIntStateOf(0) }
        // Honours the system-wide "remove animations" setting.
        val animate = remember {
            Global.getFloat(view.context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
        val hint = vm.hint

        // Hard puzzles need thinking time; do not let the display switch off meanwhile.
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        LaunchedEffect(game) {
            for (event in vm.events) {
                when (event) {
                    is BoardEvent.Picked -> {
                        effects.picked(event.result, game, currentGeometry)
                        val matched = event.result is PickResult.Matched
                        vibrate(view, vm, if (matched) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    is BoardEvent.Refused -> {
                        effects.shakes[event.tile] = System.nanoTime()
                        vibrate(view, vm, HapticFeedbackConstants.CLOCK_TICK)
                    }
                    BoardEvent.Reset -> effects.reset(game)
                }
                frame++
                wake.trySend(Unit)
            }
        }
        // Runs only while something moves, so an idle board costs no battery.
        LaunchedEffect(game, hint) {
            while (true) {
                if (hint != null || effects.active(game)) {
                    withFrameNanos {
                        effects.step(game, currentGeometry, animate)
                        frame++
                    }
                } else {
                    effects.pause()
                    wake.receive()
                }
            }
        }

        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = label }.pointerInput(game) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    vm.hideTwins()
                    val onBoard = currentGeometry.hit(down.position, game)
                    val tile = onBoard ?: currentGeometry.hitTray(down.position, game) ?: return@awaitEachGesture
                    down.consume()
                    // The tile lifts at once, so waiting for the finger to leave does not feel slow.
                    effects.pressed = onBoard
                    frame++
                    try {
                        val up = withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                        effects.pressed = null
                        if (up != null && onBoard != null) vm.tap(onBoard)
                    } catch (_: PointerEventTimeoutCancellationException) {
                        effects.pressed = null
                        if (vm.showTwins(tile)) vibrate(view, vm, HapticFeedbackConstants.LONG_PRESS)
                    }
                    frame++
                }
            },
        ) {
            // Both are read here so that either one triggers a redraw.
            if (frame >= 0 && vm.revision >= 0) {
                drawBoard(game, geometry, effects, System.nanoTime(), hint, vm.twins, vm.settings.shade, animate)
            }
        }
    }
}

private fun vibrate(view: View, vm: GameViewModel, effect: Int) {
    if (vm.settings.haptics) view.performHapticFeedback(effect)
}

private val faded = ColorFilter.tint(Color(0xFF4A535E), BlendMode.Modulate)
private val shaded = ColorFilter.tint(Color(0xFF7F8A97), BlendMode.Modulate)

private fun DrawScope.drawBoard(
    game: Game, g: Geometry, fx: Effects, now: Long, hint: Int?, twins: Int?, shade: Boolean, animate: Boolean,
) {
    val corner = CornerRadius(g.pad * 1.6f)
    drawRoundRect(Color(0xFF0A1218), g.trayPos, g.traySize, corner)
    val rim = when {
        game.status == Status.LOST -> Palette.Vermilion
        game.tray.size == TRAY_SIZE - 1 -> Palette.Brass
        else -> Color(0xFF33485A)
    }
    drawRoundRect(rim, g.trayPos, g.traySize, corner, Stroke(g.pad * .3f))
    for (i in 0 until TRAY_SIZE) {
        drawRoundRect(Color(0xFF16232E), g.seat(i.toFloat()), Size(g.slot, g.slotHeight), CornerRadius(g.slot * .13f))
    }

    val intro = if (animate) (now - fx.intro) / INTRO else 1f
    for (i in g.drawOrder) {
        if (game.removed[i]) continue
        var at = g.tiles[i]
        if (intro < 1f) {
            // Layers drop in one after the other.
            val p = (intro * (g.maxZ + 3) - game.layout.positions[i].z) / 2
            if (p <= 0) continue
            val left = 1 - p.coerceAtMost(1f)
            at -= Offset(0f, left * left * g.tile * 3)
        }
        fx.shakes[i]?.let { at += Offset(sin((now - it) / SHAKE * 4 * PI.toFloat()) * g.tile * .06f, 0f) }
        val image = if (game.isVisible(i)) g.art.face(game.faces[i]) else g.art.back
        val twin = twins != null && game.faces[i] == twins && g.isRecognisable(i, game)
        val free = game.isFree(i)
        if (i == fx.pressed && free) at -= Offset(0f, g.tile * .08f)
        val filter = when {
            twin -> null
            twins != null -> if (free) shaded else faded
            shade && !free -> shaded
            else -> null
        }
        drawImage(image, at, colorFilter = filter)
        if (twin) {
            // Solid frame: can be taken now. Thin frame: still blocked.
            drawRoundRect(
                Palette.Brass, at, Size(g.art.width, g.art.height), CornerRadius(g.tile * .13f),
                Stroke(g.tile * if (free) .1f else .04f),
            )
        }
        if (i == hint) {
            val pulse = .75f + .25f * sin(now / 1.6e8).toFloat()
            drawRoundRect(Palette.Vermilion.copy(alpha = pulse), at, Size(g.art.width, g.art.height), CornerRadius(g.tile * .13f), Stroke(g.tile * .1f))
        }
    }

    for (s in fx.seats) {
        val seat = g.seat(s.index)
        val image = g.art.face(game.faces[s.tile])
        if (s.landed || s.from == null) {
            tile(image, seat, g.slot, g)
        } else {
            val t = ((now - s.start) / FLIGHT).coerceIn(0f, 1f)
            val ease = 1 - (1 - t) * (1 - t)
            val arc = sin(t * PI.toFloat()) * g.tile
            tile(image, s.from + (seat - s.from) * ease + Offset(arc * .5f, 0f), g.tile + (g.slot - g.tile) * ease + arc * .15f, g)
        }
    }

    for (s in fx.shards) {
        val t = (now - s.start) / 1e9f
        val at = s.at + s.v * t + Offset(0f, 850f * density * t * t)
        rotate(s.spin * t, at) {
            drawRect(
                s.color, at - Offset(s.size / 2, s.size / 2), Size(s.size, s.size * .8f),
                alpha = (1 - (now - s.start) / SHARD_LIFE).coerceIn(0f, 1f),
            )
        }
    }
}

private fun DrawScope.tile(image: ImageBitmap, at: Offset, width: Float, g: Geometry) {
    val scale = width / g.tile
    drawImage(
        image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset(at.x.toInt(), at.y.toInt()),
        IntSize((image.width * scale).toInt(), (image.height * scale).toInt()),
    )
}
