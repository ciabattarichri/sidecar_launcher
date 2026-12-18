package dev.vq.sidecarlauncher

// Landscape home: clock / weather / player on the left, the widget tabs in the middle, a rail of pinned
// apps on the right and the full app drawer sliding in over the widgets. Built to need the keyboard as
// little as possible (letter index, recent apps); search shows its results above the keyboard.

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.height
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.roundToInt

private fun Int.sp() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

@Composable
fun LandscapeHome(
    now: LocalDateTime,
    agenda: List<CalEvent>,
    weather: Weather?,
    player: @Composable () -> Unit,
    playerVisible: Boolean,
    togglePlayer: () -> Unit,
    onTouch: () -> Unit,
    onSettings: () -> Unit,
    onPhotos: () -> Unit,
) {
    val cfg by Settings.state.collectAsState()
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().onPinchIn(onSettings).onSwipeDown { Intents.notificationShade(ctx) }.stableBarsPadding(cfg)
            // The camera hole sits on the left or right side in landscape.
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (cfg.statusBar == "hidden") StatusLine(cfg.statusNotifs, cfg.statusStyle == "mono", cfg.statusPill, onTap = { Intents.notificationShade(ctx) }, wide = true,
            clock = now.takeIf { cfg.landClock == "status" })
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Left: clock, date + weather, then the next days or the player. Double tap = player.
            // The layout editor can swap the sides (rail on the left) and move/hide the big clock.
            @Composable
            fun LeftColumn() = Column(Modifier.weight(0.36f).fillMaxHeight().onDoubleTapAnywhere(togglePlayer), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LandscapeClock(now, weather, showTime = cfg.landClock == "column")
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                    Crossfade(playerVisible, label = "left-bottom") { on ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                            if (on) player() else weather?.let { ForecastTiles(it, 2, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
            @Composable
            fun Center() = WidgetCard(agenda, weather, onSettings, onPhotos,
                Modifier.weight(0.64f).fillMaxHeight().pointerInput(Unit) { detectTapGestures(onPress = { onTouch() }) })
            @Composable
            fun Rail() = AppRail(Modifier.width(80.dp).fillMaxHeight()) { search -> DrawerUi.open(search) }
            if (cfg.landMirror) { Rail(); Center(); LeftColumn() } else { LeftColumn(); Center(); Rail() }
        }
    }
}

@Composable
private fun LandscapeClock(now: LocalDateTime, weather: Weather?, showTime: Boolean = true) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onLongPress = { Intents.clock(ctx) }) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showTime) Row(Modifier.cropVertical(18.dp, 16.dp)) {
            Text(now.format(HOUR_FMT) + ":", style = textStyle(84, p.onSurface, 800).copy(fontFamily = ClockFont), maxLines = 1, softWrap = false)
            Text(now.format(MIN_FMT), style = textStyle(84, p.primary, 800).copy(fontFamily = ClockFont), maxLines = 1, softWrap = false)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DatePill(now)
            weather?.let { w ->
                val (icon, label) = WeatherRepo.describe(w.code, w.isDay)
                Pill {
                    MIcon(icon, 18.dp, p.primary, filled = true)
                    Text("${w.temperature.roundToInt()}°", style = textStyle(15, p.onSurface, 600), maxLines = 1)
                    Text(label, style = textStyle(15, p.onSurfaceVariant), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The next [count] days as tiles filling the space; when tall they grow and add humidity and wind. */
@Composable
private fun ForecastTiles(w: Weather, count: Int, modifier: Modifier) {
    val p = LocalPalette.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        w.days.drop(1).take(count).forEach { d ->
            val rain = d.rainProb ?: 0
            val rainColor = if (rain >= 30) Color(0xFF6FA8DC) else p.onSurfaceVariant
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(p.surfaceContainer)) {
                val tall = maxHeight > 140.dp
                Column(Modifier.fillMaxSize().padding(horizontal = if (tall) 12.dp else 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.date.format(java.time.format.DateTimeFormatter.ofPattern("EEE", I18n.locale)).replaceFirstChar { it.uppercase() }.replace(".", ""),
                            style = textStyle(if (tall) 19 else 16, p.onSurface, 700), modifier = Modifier.weight(1f))
                        MIcon(Sym.UMBRELLA, if (tall) 16.dp else 14.dp, rainColor)
                        Text("$rain%", style = textStyle(if (tall) 16 else 14, rainColor, 600))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(WeatherRepo.describe(d.code).first, if (tall) 52.dp else 40.dp, p.primary)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${d.tMax.roundToInt()}°", style = textStyle(if (tall) 30 else 24, p.onSurface, 700))
                            Text("${d.tMin.roundToInt()}°", style = textStyle(if (tall) 19 else 16, p.onSurfaceVariant, 500))
                        }
                    }
                    if (tall && (d.humidity != null || d.windKmh != null)) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        d.humidity?.let {
                            MIcon(Sym.HUMIDITY, 13.dp, p.onSurfaceVariant)
                            Text("$it%", style = textStyle(12, p.onSurfaceVariant, 600), maxLines = 1, softWrap = false)
                            Spacer(Modifier.weight(1f))
                        }
                        d.windKmh?.let {
                            MIcon(Sym.AIR, 13.dp, p.onSurfaceVariant)
                            Text("${it.roundToInt()} km/h", style = textStyle(12, p.onSurfaceVariant, 600), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// ---- Right rail: pinned apps ---------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRail(modifier: Modifier, onOpen: (search: Boolean) -> Unit) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val all by Apps.list.collectAsState()
    val byKey = remember(all) { all.associateBy { it.key } }
    val pinned = cfg.pinned.mapNotNull { byKey[it] }.filter { it.key !in cfg.hidden }
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(p.surfaceContainerLow)
            // Swipe left on the rail = open the drawer.
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -40.dp.toPx()) onOpen(false) }) { c, d -> c.consume(); dx += d }
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RailButton(Sym.SEARCH) { onOpen(true) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (pinned.isEmpty()) item {
                Text(tr("Fissa app dal menu delle app", "Pin apps from the app menu"), style = textStyle(11, p.onSurfaceVariant, 500),
                    textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
            }
            items(pinned, key = { it.key }) { a -> AppTile(a, 44.dp, cfg.showLabels, 11) }
        }
        RailButton(Sym.APPS) { onOpen(false) }
    }
}

@Composable
private fun RailButton(sym: Char, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(52.dp).clip(CircleShape).background(p.surfaceContainerHigh).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        MIcon(sym, 24.dp, p.primary)
    }
}

/** Icon + name; tap opens, long press = app menu (rename, pin, hide, info, uninstall). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppTile(app: AppEntry, icon: Dp, label: Boolean, labelSp: Int, onLaunched: () -> Unit = {}) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val bmp = rememberAppIcon(app, icon)
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = { Apps.launch(app); onLaunched() }, onLongClick = { menu = true })
                .padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(icon)) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
            if (label) Text(cfg.labelOf(app), style = textStyle(labelSp, p.onSurface, 500), maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
        if (menu) AppMenu(app, cfg, onDismiss = { menu = false })
    }
}

// ---- Drawer ------------------------------------------------------------------------------------


/** Drawer open/closed, shared by landscape (rail) and portrait ("Pinned + all apps"). */
object DrawerUi {
    val visible = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Typing in the drawer (portrait folds the widgets away to make room above the keyboard). */
    val searching = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Portrait: the drawer as big as when searching, without the keyboard and with the hidden apps too (round button beside "Search apps"). */
    val full = kotlinx.coroutines.flow.MutableStateFlow(false)
    var startSearch = false
    fun open(search: Boolean) { startSearch = search; visible.value = true }
    fun close() { visible.value = false; searching.value = false; full.value = false }
}

/** Landscape: drawn at the root of the home, sliding in over the widgets. */
@Composable
fun AppDrawerLayer() {
    if (androidx.compose.ui.platform.LocalConfiguration.current.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE) return
    val visible by DrawerUi.visible.collectAsState()
    androidx.activity.compose.BackHandler(enabled = visible) { DrawerUi.close() }
    AppDrawer(visible, DrawerUi.startSearch) { DrawerUi.close() }
}

/**
 * Portrait: grows out of the app list across the bottom half (towards the left, or the right when
 * left-handed), so it's usable with one hand. Same look as the app list; no web/camera buttons (they're
 * already at the bottom).
 */
@Composable
/** [closeBar]: share of the width the list card takes (1 = full), to put a Close pill where its "All apps" button is. */
fun PortraitDrawer(modifier: Modifier, fromStart: Boolean, closeBar: Float? = null, listOnRight: Boolean = true) {
    val visible by DrawerUi.visible.collectAsState()
    androidx.activity.compose.BackHandler(enabled = visible) { DrawerUi.close() }
    AnimatedVisibility(
        visible, modifier,
        // Slow-ish, decelerating: it should glide out of the list, not snap.
        enter = androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(460, easing = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)),
            expandFrom = if (fromStart) Alignment.Start else Alignment.End) + fadeIn(androidx.compose.animation.core.tween(260)),
        exit = androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(360, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)),
            shrinkTowards = if (fromStart) Alignment.Start else Alignment.End) + fadeOut(androidx.compose.animation.core.tween(300)),
    ) {
        DrawerPanel(portrait = true, startSearch = DrawerUi.startSearch, onClose = { DrawerUi.close() }, Modifier.fillMaxSize(), closeBar = closeBar, listOnRight = listOnRight)
    }
}

@Composable
private fun AppDrawer(visible: Boolean, startSearch: Boolean, onClose: () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = slideInHorizontally(androidx.compose.animation.core.tween(260)) { it / 2 } + fadeIn(androidx.compose.animation.core.tween(200)),
        exit = slideOutHorizontally(androidx.compose.animation.core.tween(220)) { it / 2 } + fadeOut(androidx.compose.animation.core.tween(180)),
    ) {
        val cfg by Settings.state.collectAsState()
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
            DrawerPanel(portrait = false, startSearch = startSearch, onClose = onClose,
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.84f).stableBarsPadding(cfg).imePadding().padding(8.dp))
        }
    }
}

/** The drawer itself: header (search), recents, A–Z grid + letter index, or search results. */
@Composable
private fun DrawerPanel(portrait: Boolean, startSearch: Boolean, onClose: () -> Unit, modifier: Modifier, closeBar: Float? = null, listOnRight: Boolean = true) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf(if (startSearch) "" else null) }
    LaunchedEffect(query != null) { DrawerUi.searching.value = query != null }
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(if (portrait) p.surfaceContainerLow else p.surfaceContainer)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            // Swipe towards the edge it came from closes it.
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx > 60.dp.toPx()) onClose() }) { _, d -> dx += d }
            }
            // Landscape searching: the keyboard leaves ~100 dp, so everything gets tight.
            .padding(if (portrait) 8.dp else if (query == null) 12.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (query == null) 10.dp else 6.dp),
    ) {
        DrawerHeader(query, { query = it }, onClose, extras = !portrait, portrait = portrait)
        val q = query
        if (q == null) DrawerBrowse(Modifier.weight(1f), onClose, withHidden = portrait && DrawerUi.full.collectAsState().value)
        else DrawerResults(q, onClose, if (portrait) Modifier.weight(1f) else null)
        // Same place and size as the list card's "All apps" pill (card: Row 0.44/0.56 with a 10 dp gap, pill inset 8 dp;
        // this panel is inset 8 dp too, so the offsets line up). Not while searching: the keyboard is up.
        if (closeBar != null && q == null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(42.dp)) {
            val w = maxWidth + 16.dp
            val other = if (closeBar >= 1f) 0.dp else (w - 10.dp) * (1f - closeBar) + 10.dp
            Pill(Modifier.fillMaxSize().padding(start = if (listOnRight) other else 0.dp, end = if (listOnRight) 0.dp else other)
                .clickable(onClick = onClose), background = p.surfaceContainerHigh) {
                MIcon(Sym.CLOSE, 18.dp, p.primary)
                Text(tr("Chiudi", "Close"), style = textStyle(14, p.onSurfaceVariant, 500), maxLines = 1)
            }
        }
    }
}

@Composable
private fun DrawerHeader(query: String?, onQuery: (String?) -> Unit, onClose: () -> Unit, extras: Boolean = true, portrait: Boolean = false) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by Settings.state.collectAsState()
    val focus = remember { FocusRequester() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(Modifier.weight(1f).then(if (query == null) Modifier.clickable { onQuery("") } else Modifier), background = p.surfaceContainerHigh) {
            MIcon(Sym.SEARCH, 18.dp, p.primary)
            if (query == null) Text(tr("Cerca app", "Search apps"), style = textStyle(if (portrait) 14 else 15, p.onSurfaceVariant, 500), maxLines = 1)
            else {
                androidx.compose.foundation.text.BasicTextField(
                    value = query, onValueChange = { onQuery(it) }, singleLine = true,
                    textStyle = textStyle(16, p.onSurface, 500), cursorBrush = SolidColor(p.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { DrawerState.submit?.invoke() }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                LaunchedEffect(Unit) { safeFocus(focus) }
                Box(Modifier.size(24.dp).clip(CircleShape).clickable { onQuery(null) }, contentAlignment = Alignment.Center) {
                    MIcon(Sym.CLOSE, 16.dp, p.onSurfaceVariant)
                }
            }
        }
        if (extras && cfg.searchBar) HeaderButton(Sym.SEARCH, "Web") { Intents.search(ctx, cfg.searchApp) }
        if (extras && cfg.cameraButton) HeaderButton(Sym.CAMERA, null) { Intents.camera(ctx) }
        // Portrait: a round button grows the drawer to full height without the keyboard (and back).
        if (portrait && query == null) {
            val full by DrawerUi.full.collectAsState()
            Box(Modifier.size(40.dp).clip(CircleShape).background(p.surfaceContainerHigh).clickable { DrawerUi.full.value = !full },
                contentAlignment = Alignment.Center) {
                MIcon(if (full) Sym.CLOSE_FULLSCREEN else Sym.OPEN_IN_FULL, 20.dp, p.primary)
            }
        }
        // Portrait closes with the Close pill at the bottom (where "All apps" is).
        if (!portrait) HeaderButton(Sym.CLOSE, null, onClose)
    }
}

/** Shared with the text field's "Go" key. */
private object DrawerState { var submit: (() -> Unit)? = null }

@Composable
private fun HeaderButton(sym: Char, label: String?, onClick: () -> Unit) {
    val p = LocalPalette.current
    Pill(Modifier.clickable(onClick = onClick), background = p.surfaceContainerHigh, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        MIcon(sym, 20.dp, p.primary)
        label?.let { Text(it, style = textStyle(14, p.onSurface, 600)) }
    }
}

/** Recents row + A–Z grid with a letter index on the side: no keyboard needed. */
@Composable
/** [withHidden]: the full-size drawer (round button) also lists the hidden apps, dimmed. */
private fun DrawerBrowse(modifier: Modifier, onClose: () -> Unit, withHidden: Boolean = false) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val raw by Apps.list.collectAsState()
    val recentKeys by Settings.recent.collectAsState()
    val apps = remember(raw, cfg.renamed, cfg.hidden, withHidden) {
        val col = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
        raw.filter { withHidden || it.key !in cfg.hidden }.sortedWith { a, b -> col.compare(cfg.labelOf(a), cfg.labelOf(b)) }
    }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val recents = recentKeys.mapNotNull { byKey[it] }.take(8)
    val grid = rememberLazyGridState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recents.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MIcon(Sym.HISTORY, 18.dp, p.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(recents, key = { "r" + it.key }) { a -> Box(Modifier.width(64.dp)) { AppTile(a, 36.dp, false, 11, onClose) } }
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.weight(1f).fillMaxWidth(), state = grid,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(apps, key = { it.key }) { a ->
                Box(if (a.key in cfg.hidden) Modifier.graphicsLayer { alpha = 0.45f } else Modifier) { AppTile(a, 48.dp, true, 12, onClose) }
            }
        }
    }
}

/** Search results as one row of big icons right under the field, so they stay above the keyboard. */
/** [grid] (portrait): results fill the space as a grid growing up from the keyboard, best match nearest to it;
 *  with `searchTopDown` A–Z from the top instead, like the full list. */
@Composable
private fun DrawerResults(query: String, onClose: () -> Unit, grid: Modifier? = null) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val raw by Apps.list.collectAsState()
    val q = query.trim()
    val matches = remember(raw, q, cfg.renamed, cfg.searchTopDown, grid != null) {
        val m = searchApps(raw, q, cfg)
        if (cfg.searchTopDown && grid != null) {
            val col = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
            m.sortedWith { a, b -> col.compare(cfg.labelOf(a), cfg.labelOf(b)) }
        } else m
    }
    DisposableEffect(matches) {
        DrawerState.submit = { matches.firstOrNull()?.let { Apps.launch(it); onClose() } }
        onDispose { DrawerState.submit = null }
    }
    val single = matches.singleOrNull()?.takeIf { cfg.autoOpenSingle && q.isNotEmpty() }
    LaunchedEffect(single?.key, q) {
        if (single != null) { kotlinx.coroutines.delay(cfg.autoOpenDelayMs.toLong()); Apps.launch(single); onClose() }
    }
    if (matches.isEmpty()) Text(tr("Nessuna app", "No apps"), style = textStyle(15, p.onSurfaceVariant, 500), modifier = Modifier.padding(start = 8.dp))
    else if (grid != null) LazyVerticalGrid(GridCells.Adaptive(84.dp), grid.fillMaxWidth(), reverseLayout = !cfg.searchTopDown,
        verticalArrangement = if (cfg.searchTopDown) Arrangement.spacedBy(2.dp) else Arrangement.Top) {
        items(matches, key = { "g" + it.key }) { a -> AppTile(a, 48.dp, true, 12, onClose) }
    }
    else LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(matches, key = { "s" + it.key }) { a -> ResultChip(a, onClose) }
    }
}

/** Low one-line result (icon + name): fits in the strip left above a landscape keyboard. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultChip(app: AppEntry, onLaunched: () -> Unit) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val bmp = rememberAppIcon(app, 30.dp)
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(CircleShape).background(p.surfaceContainerHigh)
                .combinedClickable(onClick = { Apps.launch(app); onLaunched() }, onLongClick = { menu = true })
                .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(30.dp)) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
            Text(cfg.labelOf(app), style = textStyle(15, p.onSurface, 600), maxLines = 1)
        }
        if (menu) AppMenu(app, cfg, onDismiss = { menu = false })
    }
}
