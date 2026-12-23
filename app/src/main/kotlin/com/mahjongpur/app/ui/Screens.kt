package com.mahjongpur.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.mahjongpur.app.GameViewModel
import com.mahjongpur.app.R
import com.mahjongpur.app.game.Game
import com.mahjongpur.app.game.History
import com.mahjongpur.app.game.Status
import com.mahjongpur.app.game.Tier
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

object Palette {
    val Ink = Color(0xFF101B24)
    val Lacquer = Color(0xFF263B4B)
    val Ivory = Color(0xFFF6EEDF)
    val Muted = Color(0xFFA3B1BC)
    val Vermilion = Color(0xFFE5583A)
    val Brass = Color(0xFFE3B341)
}

private val scheme = darkColorScheme(
    primary = Palette.Brass, onPrimary = Palette.Ink,
    background = Palette.Ink, onBackground = Palette.Ivory,
    surface = Palette.Lacquer, onSurface = Palette.Ivory, onSurfaceVariant = Palette.Muted,
    surfaceContainerHigh = Palette.Lacquer,
)

private val Tier.label: Int
    @StringRes get() = when (this) {
        Tier.CLASSIC -> R.string.tier_classic
        Tier.HARD -> R.string.tier_hard
        Tier.EXPERT -> R.string.tier_expert
        Tier.MASTER -> R.string.tier_master
    }

private fun clock(seconds: Int): String =
    if (seconds >= 3600) String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)

@Composable
fun App(vm: GameViewModel) {
    MaterialTheme(colorScheme = scheme) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1C3140), Palette.Ink)))
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val game = vm.game
            if (vm.playing && game != null) GameScreen(vm, game) else HomeScreen(vm)
            if (vm.dealing) Dealing()
        }
    }
}

@Composable
private fun Dealing() {
    Column(
        // Swallows taps so nothing underneath reacts while the puzzle is being built.
        Modifier.fillMaxSize().background(Palette.Ink.copy(alpha = .9f)).pointerInput(Unit) { detectTapGestures { } },
        Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.dealing), color = Palette.Ivory)
    }
}

@Composable
private fun HomeScreen(vm: GameViewModel) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var statistics by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Tier, Long?>?>(null) }
    val saved = vm.game?.takeIf { it.status != Status.WON }
    val today = vm.today()
    fun start(tier: Tier, daily: Long?) {
        if (saved != null && saved.canUndo) pending = tier to daily else vm.start(tier, daily)
    }

    Column(
        Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            IconButton({ statistics = true }) {
                Icon(painterResource(R.drawable.ic_stats), stringResource(R.string.statistics), tint = Palette.Muted)
            }
            IconButton({ settings = true }) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), tint = Palette.Muted)
            }
        }
        TileRow()
        Text(
            stringResource(R.string.app_name), Modifier.align(Alignment.CenterHorizontally),
            color = Palette.Ivory, fontSize = 42.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.tagline), Modifier.align(Alignment.CenterHorizontally), color = Palette.Muted, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))

        if (saved != null) {
            val detail = stringResource(R.string.resume_detail, stringResource(saved.tier.label), saved.remaining)
            Choice(stringResource(R.string.resume), detail, strong = true) { vm.resume() }
        }
        val dailyDone = vm.store.dailyDone == today
        Choice(
            stringResource(R.string.daily),
            stringResource(if (dailyDone) R.string.daily_done else R.string.daily_open),
            enabled = !dailyDone,
        ) {
            if (saved?.daily == today) vm.resume() else start(Tier.EXPERT, today)
        }
        Spacer(Modifier.height(8.dp))
        for (tier in Tier.entries) {
            val stats = vm.store.stats(tier)
            val detail =
                if (stats.bestSeconds != null) stringResource(R.string.stats_best, stats.won, stats.played, clock(stats.bestSeconds))
                else if (stats.played > 0) stringResource(R.string.stats, stats.won, stats.played)
                else stringResource(R.string.tier_tiles, tier.tiles, tier.layers)
            Choice(stringResource(tier.label), detail, pips = tier.ordinal + 1) { start(tier, null) }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (settings) SettingsDialog(vm) { settings = false }
    if (statistics) StatisticsDialog(vm) { statistics = false }
    pending?.let { (tier, daily) ->
        Ask(R.string.discard_title, R.string.discard_text, R.string.discard, { pending = null; vm.start(tier, daily) }) { pending = null }
    }
}

@Composable
private fun TileRow() {
    val art = with(LocalDensity.current) { 56.dp.toPx() }.let { remember(it) { TileArt(it) } }
    Canvas(Modifier.fillMaxWidth().height(84.dp)) {
        val faces = listOf(31, 13, 36, 0)
        val gap = art.width * 1.12f
        faces.forEachIndexed { i, f ->
            drawImage(art.face(f), Offset(center.x + (i - faces.size / 2f) * gap + gap * .05f, if (i % 2 == 0) 0f else 6.dp.toPx()))
        }
    }
}

@Composable
private fun Choice(
    title: String, detail: String, strong: Boolean = false, enabled: Boolean = true, pips: Int = 0, onClick: () -> Unit,
) {
    Surface(
        onClick, Modifier.fillMaxWidth().alpha(if (enabled) 1f else .6f), enabled,
        shape = RoundedCornerShape(14.dp), color = if (strong) Palette.Brass else Palette.Lacquer,
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = if (strong) Palette.Ink else Palette.Ivory, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(detail, color = if (strong) Palette.Ink.copy(alpha = .75f) else Palette.Muted, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pips) { Box(Modifier.size(7.dp, 9.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Vermilion)) }
            }
        }
    }
}

@Composable
private fun GameScreen(vm: GameViewModel, game: Game) {
    var askRestart by rememberSaveable { mutableStateOf(false) }
    var outcome by remember(game) { mutableStateOf(Status.PLAYING) }
    // Reading the revision ties this screen to changes inside the mutable game.
    val status = if (vm.revision >= 0) game.status else Status.PLAYING
    BackHandler { vm.leave() }
    // Let the last tile land before a dialog covers the board.
    LaunchedEffect(game, status) {
        if (status != Status.PLAYING) delay(if (status == Status.WON) 1000 else 600)
        outcome = status
    }

    Column(Modifier.widthIn(max = 700.dp).fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton({ vm.leave() }) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = Palette.Ivory) }
            Text(stringResource(R.string.tiles_left, game.remaining), color = Palette.Ivory)
            Text(
                stringResource(R.string.combo, game.combo), Modifier.alpha(if (game.combo >= 3) 1f else 0f),
                color = Palette.Brass, fontWeight = FontWeight.Bold,
            )
            Text(clock(game.seconds), color = Palette.Muted)
            IconButton({ askRestart = true }) {
                Icon(painterResource(R.drawable.ic_restart), stringResource(R.string.restart), tint = Palette.Ivory)
            }
        }
        Board(vm, game, Modifier.weight(1f).fillMaxWidth())
        val explainTwins = remember(game) { !vm.store.twinsUsed }
        if (explainTwins) {
            Text(
                stringResource(R.string.twins_tip), Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp),
                color = Palette.Muted, fontSize = 13.sp,
            )
        }
        val open = status == Status.PLAYING
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceEvenly) {
            Tool(R.drawable.ic_undo, R.string.undo, game.canUndo && status != Status.WON) { vm.undo() }
            Tool(R.drawable.ic_hint, R.string.hint, open && !vm.thinking) { vm.findHint() }
            Tool(R.drawable.ic_magnet, R.string.magnet, open && game.magnets > 0, game.magnets, Game.MAGNET_COMBO.takeIf { game.bestCombo < it }) { vm.magnet() }
            Tool(R.drawable.ic_shuffle, R.string.shuffle, open && game.shuffles > 0, game.shuffles, Game.SHUFFLE_COMBO.takeIf { game.bestCombo < it }) { vm.shuffle() }
        }
    }

    if (askRestart) {
        Ask(R.string.restart_title, R.string.restart_text, R.string.restart, { askRestart = false; vm.restart() }) { askRestart = false }
    }
    if (vm.noWayOut) {
        AlertDialog(
            onDismissRequest = vm::dismissNoWayOut,
            text = { Text(stringResource(R.string.no_way_out)) },
            confirmButton = { TextButton(vm::dismissNoWayOut) { Text(stringResource(R.string.close)) } },
        )
    }
    if (outcome == status && status == Status.LOST) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.lost_title)) },
            text = { Text(stringResource(R.string.lost_text)) },
            confirmButton = { TextButton(vm::undo) { Text(stringResource(R.string.undo)) } },
            dismissButton = { TextButton(vm::restart) { Text(stringResource(R.string.restart)) } },
        )
    }
    if (outcome == status && status == Status.WON) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.won_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.won_text, clock(game.seconds)), color = Palette.Ivory, fontSize = 20.sp)
                    vm.previousBest?.let { best ->
                        if (game.seconds < best) {
                            Text(stringResource(R.string.won_record, clock(best)), color = Palette.Brass, fontWeight = FontWeight.Bold)
                        } else {
                            Text(stringResource(R.string.won_behind, clock(game.seconds - best)))
                        }
                    }
                    Text(if (game.aids == 0) stringResource(R.string.won_clean) else stringResource(R.string.won_aids, game.aids))
                }
            },
            confirmButton = { TextButton({ vm.start(game.tier) }) { Text(stringResource(R.string.new_game)) } },
            dismissButton = { TextButton(vm::leave) { Text(stringResource(R.string.home)) } },
        )
    }
}

/** [count] is how many uses are left, null if unlimited. [earnedAt] is the combo that unlocks the tool, null once reached. */
@Composable
private fun Tool(
    @DrawableRes icon: Int, @StringRes label: Int, enabled: Boolean,
    count: Int? = null, earnedAt: Int? = null, onClick: () -> Unit,
) {
    val name = stringResource(label)
    val alpha = if (enabled) 1f else .35f
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgedBox(
            badge = {
                if (count != null) {
                    Badge(containerColor = if (count > 0) Palette.Vermilion else Palette.Lacquer, contentColor = Palette.Ivory) {
                        Text(String.format(LocalConfiguration.current.locales[0], "%d", count))
                    }
                }
            },
        ) {
            Icon(painterResource(icon), name.takeIf { earnedAt != null }, Modifier.size(26.dp).alpha(alpha), tint = Palette.Brass)
        }
        // How to earn the tool stays readable; only a tool that is used up or not applicable fades.
        Text(
            earnedAt?.let { stringResource(R.string.combo, it) } ?: name,
            Modifier.alpha(if (earnedAt != null) 1f else alpha), color = Palette.Muted, fontSize = 12.sp,
        )
    }
}

@Composable
private fun Ask(@StringRes title: Int, @StringRes text: Int, @StringRes yes: Int, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onYes) { Text(stringResource(yes)) } },
        dismissButton = { TextButton(onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val WEEKS = 16
private const val TOP_LEVEL = 4

private fun shade(wins: Int): Color =
    if (wins == 0) Palette.Ink else lerp(Palette.Lacquer, Palette.Brass, .1f + .9f * wins.coerceAtMost(TOP_LEVEL) / TOP_LEVEL)

@Composable
private fun StatisticsDialog(vm: GameViewModel, onClose: () -> Unit) {
    val history = remember { vm.store.history() }
    val today = vm.today()
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.statistics)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.streak, history.streak(today)), color = Palette.Ivory, fontSize = 20.sp)
                Text(stringResource(R.string.best_streak, history.bestStreak))
                Text(stringResource(R.string.clean_wins, vm.store.cleanWins))
                Spacer(Modifier.height(16.dp))
                WinMatrix(history, today)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.matrix_caption, WEEKS), fontSize = 13.sp)
                Row(
                    Modifier.padding(top = 6.dp).clearAndSetSemantics { },
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Text(String.format(locale, "%d", 0), fontSize = 12.sp)
                    for (wins in 0..TOP_LEVEL) Box(Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(shade(wins)))
                    Text(String.format(locale, "%d+", TOP_LEVEL), fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** One column per week, one row per weekday, the current week last. */
@Composable
private fun WinMatrix(history: History, today: Long) {
    val locale = LocalConfiguration.current.locales[0]
    val first = LocalDate.ofEpochDay(today)
        .with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
        .minusWeeks(WEEKS - 1L)
    // The streak above says it in words; 112 squares would only be noise for a screen reader.
    Column(Modifier.clearAndSetSemantics { }, Arrangement.spacedBy(2.dp)) {
        for (weekday in 0L..6L) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                val start = first.plusDays(weekday)
                Text(
                    if (weekday % 2 == 0L) start.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale) else "",
                    Modifier.width(18.dp), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
                )
                for (week in 0L until WEEKS) {
                    val day = start.plusWeeks(week).toEpochDay()
                    val shape = RoundedCornerShape(2.dp)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f)
                            .background(if (day > today) Color.Transparent else shade(history.wins(day)), shape)
                            .border(1.dp, if (day == today) Palette.Ivory else Color.Transparent, shape),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(vm: GameViewModel, onClose: () -> Unit) {
    val s = vm.settings
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Toggle(R.string.sound, s.sound) { vm.updateSettings(s.copy(sound = it)) }
                Toggle(R.string.haptics, s.haptics) { vm.updateSettings(s.copy(haptics = it)) }
                Toggle(R.string.shade, s.shade) { vm.updateSettings(s.copy(shade = it)) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LanguageRow()
                Section(R.string.rules_title, R.string.rules)
                Section(R.string.privacy_title, R.string.privacy)
                Section(R.string.donate_title, R.string.donate)
                MoneroAddress()
                Version()
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun Toggle(@StringRes label: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = Palette.Ivory)
        Switch(on, null)
    }
}

/** Android keeps the language per app; this opens its picker. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val current = LocalConfiguration.current.locales[0]
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) {
            val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
            runCatching { context.startActivity(intent) }
        }.padding(vertical = 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.language), Modifier.weight(1f), color = Palette.Ivory)
        Text(current.getDisplayLanguage(current), color = Palette.Brass)
    }
}

@Composable
private fun Section(@StringRes title: Int, @StringRes text: Int) {
    Text(stringResource(title), Modifier.padding(top = 14.dp), color = Palette.Ivory, fontWeight = FontWeight.SemiBold)
    Text(stringResource(text), fontSize = 14.sp)
}

@Composable
private fun Version() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Text("${stringResource(R.string.app_name)} $version", Modifier.padding(top = 14.dp), fontSize = 13.sp)
}

/** Tapping the address copies it. The wallet button only shows where an installed app opens monero: links. */
@Composable
private fun MoneroAddress() {
    val context = LocalContext.current
    val address = stringResource(R.string.monero_address)
    var copied by remember { mutableStateOf(false) }
    val payment = remember(address) { Intent(Intent.ACTION_VIEW, "monero:$address".toUri()) }
    val hasWallet = remember(payment) { payment.resolveActivity(context.packageManager) != null }
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Monero", address))
            copied = true
        }.padding(vertical = 8.dp),
    ) {
        Text(address, color = Palette.Brass, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Text(stringResource(if (copied) R.string.donate_copied else R.string.donate_copy), fontSize = 13.sp)
    }
    if (hasWallet) {
        // Not a TextButton: its inner padding would indent the label against the text above.
        Text(
            stringResource(R.string.donate_open),
            Modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { context.startActivity(payment) } }
                .padding(vertical = 14.dp),
            color = Palette.Brass, fontWeight = FontWeight.Medium,
        )
    }
}
