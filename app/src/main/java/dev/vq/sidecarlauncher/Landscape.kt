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
import kotlinx.coroutines.launch
import java.text.Normalizer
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
    var drawer by remember { mutableStateOf(false) }
    var drawerSearch by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = drawer) { drawer = false }
    Column(
        Modifier.fillMaxSize().onPinchIn(onSettings).onSwipeDown { Intents.notificationShade(ctx) }.stableBarsPadding(cfg)
            // The camera hole sits on the left or right side in landscape.
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (cfg.statusBar == "hidden") StatusLine(cfg.statusNotifs, cfg.statusStyle == "mono", cfg.statusPill, onTap = { Intents.notificationShade(ctx) }, wide = true)
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Left: clock, date + weather, then the next days or the player. Double tap = player.
            Column(Modifier.weight(0.36f).fillMaxHeight().onDoubleTapAnywhere(togglePlayer), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LandscapeClock(now, weather)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                    Crossfade(playerVisible, label = "left-bottom") { on ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                            if (on) player() else weather?.let { ForecastTiles(it, 2, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
            WidgetCard(agenda, weather, onSettings, onPhotos,
                Modifier.weight(0.64f).fillMaxHeight().pointerInput(Unit) { detectTapGestures(onPress = { onTouch() }) })
            AppRail(Modifier.width(80.dp).fillMaxHeight()) { search -> drawerSearch = search; drawer = true }
        }
    }
    AppDrawer(drawer, drawerSearch) { drawer = false }
}

@Composable
private fun LandscapeClock(now: LocalDateTime, weather: Weather?) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onLongPress = { Intents.clock(ctx) }) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.cropVertical(18.dp, 16.dp)) {
            Text(now.format(HOUR_FMT) + ":", style = textStyle(84, p.onSurface, 800).copy(fontFamily = ClockFont), maxLines = 1, softWrap = false)
            Text(now.format(MIN_FMT), style = textStyle(84, p.primary, 800).copy(fontFamily = ClockFont), maxLines = 1, softWrap = false)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill {
                MIcon(Sym.CALENDAR, 18.dp, p.primary)
                Text(now.format(SHORT_DATE).split(" ").joinToString(" ") { s -> s.replaceFirstChar { it.uppercase() } }.replace(".", ""),
                    style = textStyle(15, p.onSurface), maxLines = 1)
            }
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
private fun AppTile(app: AppEntry, icon: Dp, label: Boolean, labelSp: Int, onLaunched: () -> Unit = {}) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val px = with(LocalDensity.current) { icon.roundToPx() }
    val fg = p.primary.toArgbInt()
    val bg = p.primaryContainer.toArgbInt()
    val bmp by produceState<android.graphics.Bitmap?>(null, app.key, px, cfg.themedIcons, fg, bg) { value = Apps.icon(app, px, cfg.themedIcons, fg, bg) }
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

private fun initial(label: String): Char {
    val c = Normalizer.normalize(label.trim().take(1), Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

@Composable
private fun AppDrawer(visible: Boolean, startSearch: Boolean, onClose: () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = slideInHorizontally(androidx.compose.animation.core.tween(260)) { it / 2 } + fadeIn(androidx.compose.animation.core.tween(200)),
        exit = slideOutHorizontally(androidx.compose.animation.core.tween(220)) { it / 2 } + fadeOut(androidx.compose.animation.core.tween(180)),
    ) {
        val p = LocalPalette.current
        val cfg by Settings.state.collectAsState()
        var query by remember { mutableStateOf(if (startSearch) "" else null) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
            Column(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.84f).stableBarsPadding(cfg).imePadding()
                    .padding(if (query == null) 8.dp else 4.dp).clip(RoundedCornerShape(28.dp)).background(p.surfaceContainer)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    // Swipe right closes it again.
                    .pointerInput(Unit) {
                        var dx = 0f
                        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx > 60.dp.toPx()) onClose() }) { _, d -> dx += d }
                    }
                    // Searching: the keyboard leaves ~100 dp, so everything gets tight.
                    .padding(if (query == null) 12.dp else 6.dp),
                verticalArrangement = Arrangement.spacedBy(if (query == null) 10.dp else 6.dp),
            ) {
                DrawerHeader(query, { query = it }, onClose)
                val q = query
                if (q == null) DrawerBrowse(Modifier.weight(1f), onClose) else DrawerResults(q, onClose)
            }
        }
    }
}

@Composable
private fun DrawerHeader(query: String?, onQuery: (String?) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val cfg by Settings.state.collectAsState()
    val focus = remember { FocusRequester() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(Modifier.weight(1f).then(if (query == null) Modifier.clickable { onQuery("") } else Modifier), background = p.surfaceContainerHigh) {
            MIcon(Sym.SEARCH, 18.dp, p.primary)
            if (query == null) Text(tr("Cerca app", "Search apps"), style = textStyle(15, p.onSurfaceVariant, 500), maxLines = 1)
            else {
                androidx.compose.foundation.text.BasicTextField(
                    value = query, onValueChange = { onQuery(it) }, singleLine = true,
                    textStyle = textStyle(16, p.onSurface, 500), cursorBrush = SolidColor(p.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { DrawerState.submit?.invoke() }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
                Box(Modifier.size(24.dp).clip(CircleShape).clickable { onQuery(null) }, contentAlignment = Alignment.Center) {
                    MIcon(Sym.CLOSE, 16.dp, p.onSurfaceVariant)
                }
            }
        }
        if (cfg.searchBar) HeaderButton(Sym.SEARCH, "Web") { Intents.search(ctx, cfg.searchApp) }
        if (cfg.cameraButton) HeaderButton(Sym.CAMERA, null) { Intents.camera(ctx) }
        HeaderButton(Sym.CLOSE, null, onClose)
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
private fun DrawerBrowse(modifier: Modifier, onClose: () -> Unit) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val raw by Apps.list.collectAsState()
    val recentKeys by Settings.recent.collectAsState()
    val apps = remember(raw, cfg.renamed, cfg.hidden) {
        val col = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
        raw.filter { it.key !in cfg.hidden }.sortedWith { a, b -> col.compare(cfg.labelOf(a), cfg.labelOf(b)) }
    }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val recents = recentKeys.mapNotNull { byKey[it] }.take(8)
    val firstIndex = remember(apps) {
        val m = LinkedHashMap<Char, Int>()
        apps.forEachIndexed { i, a -> m.putIfAbsent(initial(cfg.labelOf(a)), i) }
        m
    }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recents.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MIcon(Sym.HISTORY, 18.dp, p.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(recents, key = { "r" + it.key }) { a -> Box(Modifier.width(64.dp)) { AppTile(a, 36.dp, false, 11, onClose) } }
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.weight(1f).fillMaxHeight(), state = grid,
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(apps, key = { it.key }) { a -> AppTile(a, 48.dp, true, 12, onClose) }
            }
            LetterIndex(firstIndex.keys.toList(), Modifier.width(26.dp).fillMaxHeight()) { c ->
                firstIndex[c]?.let { scope.launch { grid.scrollToItem(it) } }
            }
        }
    }
}

/** Tap or slide along the letters: the grid jumps there. */
@Composable
private fun LetterIndex(letters: List<Char>, modifier: Modifier, onLetter: (Char) -> Unit) {
    val p = LocalPalette.current
    var current by remember { mutableStateOf<Char?>(null) }
    Column(
        modifier.clip(CircleShape).background(p.surfaceContainerHigh).pointerInput(letters) {
            awaitEachGesture {
                fun pick(y: Float) {
                    if (letters.isEmpty()) return
                    val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                    if (letters[i] != current) { current = letters[i]; onLetter(letters[i]) }
                }
                val down = awaitFirstDown()
                pick(down.position.y)
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    pick(c.position.y); c.consume()
                }
                current = null
            }
        }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { c ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(c.toString(), style = textStyle(11, if (c == current) p.primary else p.onSurfaceVariant, if (c == current) 800 else 600))
            }
        }
    }
}

/** Search results as one row of big icons right under the field, so they stay above the keyboard. */
@Composable
private fun DrawerResults(query: String, onClose: () -> Unit) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val raw by Apps.list.collectAsState()
    val q = query.trim()
    val matches = remember(raw, q, cfg.renamed) {
        val col = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
        raw.filter { q.isEmpty() || cfg.labelOf(it).contains(q, ignoreCase = true) || it.label.contains(q, ignoreCase = true) }
            .sortedWith { a, b -> col.compare(cfg.labelOf(a), cfg.labelOf(b)) }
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
    val px = with(LocalDensity.current) { 30.dp.roundToPx() }
    val fg = p.primary.toArgbInt()
    val bg = p.primaryContainer.toArgbInt()
    val bmp by produceState<android.graphics.Bitmap?>(null, app.key, px, cfg.themedIcons, fg, bg) { value = Apps.icon(app, px, cfg.themedIcons, fg, bg) }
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
