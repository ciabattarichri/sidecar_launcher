package dev.vq.sidecarlauncher

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Full-screen settings (long press on the widgets). Every change is saved immediately. */
@Composable
fun SettingsScreen(onClose: () -> Unit, requestPhotos: () -> Unit, initialPage: String? = null) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val apps by Apps.list.collectAsState()
    val home by GoogleHome.ui.collectAsState()
    val calendars by produceState(emptyList<AgendaRepo.CalendarInfo>()) { value = AgendaRepo.calendars(ctx) }
    val albums by produceState(emptyList<String>()) { value = PhotoSource.albums(ctx) }
    fun open(action: String) = runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    var page by remember(initialPage) { mutableStateOf(initialPage) }
    // Background image: Android photo picker (no permission), copied and scaled into the app's files.
    val wallpaperScope = rememberCoroutineScope()
    val wallpaperPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) wallpaperScope.launch { if (Wallpaper.import(ctx, uri)) Settings.update { it.copy(background = "image") } }
    }
    fun pickWallpaper() = wallpaperPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    // The release history is a sub-page of About.
    androidx.activity.compose.BackHandler(enabled = page != null) { page = if (page == "changelog") "about" else null }

    LazyColumn(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .stableBarsPadding(cfg)
            // With the status bar hidden, keep the header clear of the camera punch-hole (cutout inset never changes).
            .then(if (cfg.statusBar == "hidden") Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page == null) MIcon(Sym.TUNE, 26.dp, p.primary)
                else Box(Modifier.size(40.dp).clip(CircleShape).background(p.surfaceContainer).clickable { page = if (page == "changelog") "about" else null }, contentAlignment = Alignment.Center) {
                    MIcon(Sym.ARROW_UP, 22.dp, p.onSurface, modifier = Modifier.graphicsLayer { rotationZ = -90f })
                }
                Spacer(Modifier.width(10.dp))
                Text(if (page == "changelog") tr("Novità", "What's new") else categories(ctx, cfg).firstOrNull { it.key == page }?.let { tr(it.it, it.en) } ?: tr("Impostazioni launcher", "Launcher settings"),
                    style = textStyle(22, p.onSurface, 700), modifier = Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(p.surfaceContainer).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    MIcon(Sym.CLOSE, 22.dp, p.onSurface)
                }
            }
        }

        if (page == null) {
            categories(ctx, cfg).forEach { c ->
                item("cat:${c.key}") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceContainer).clickable { page = c.key }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(p.primaryContainer), contentAlignment = Alignment.Center) {
                            MIcon(c.icon, 22.dp, p.onPrimaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(tr(c.it, c.en), style = textStyle(17, p.onSurface, 600))
                            Text(tr(c.subIt, c.subEn), style = textStyle(13, p.onSurfaceVariant, 400), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        MIcon(Sym.ARROW_UP, 20.dp, p.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = 90f })
                    }
                }
            }
        }
        if (page == "look") {
            section(tr("Colori e sfondo", "Colours and background"))
            item {
                // "From the PC" only when paired with phonedash; built-in DMS amber and seed colours are "Palette".
                val pals = listOfNotNull("dynamic", "pc".takeIf { cfg.pcPaired }, "palette")
                val names = listOfNotNull(tr("Dal sistema (sfondo)", "System (wallpaper)"), tr("Dal PC (DMS)", "From the PC (DMS)").takeIf { cfg.pcPaired }, "Palette")
                val cur = when (cfg.palette) { "dms", "seed" -> "palette"; "pc" -> if (cfg.pcPaired) "pc" else "dynamic"; else -> "dynamic" }
                Group(tr("Colori", "Colours"), names, pals.indexOf(cur).coerceAtLeast(0),
                    onSelect = { i -> Settings.update { it.copy(palette = if (pals[i] == "palette") (if (it.palette == "dms") "dms" else "seed") else pals[i]) } },
                    subEnabled = cur == "palette", disabledNote = tr("Scegli «Palette» per usare questi colori", "Choose «Palette» to use these colours"),
                ) { PalettePicker(cfg, card = false) }
            }
            item {
                val bgs = listOf("black", "surface", "image")
                Group(tr("Sfondo", "Background"), listOf(tr("Nero (risparmio)", "Black (saves power)"), tr("Scuro tenue", "Soft dark"), tr("Immagine", "Image")),
                    bgs.indexOf(cfg.background).coerceAtLeast(0),
                    onSelect = { i -> if (bgs[i] == "image" && !Wallpaper.exists(ctx)) pickWallpaper() else Settings.update { it.copy(background = bgs[i]) } },
                    subEnabled = cfg.background == "image", disabledNote = tr("Solo con «Immagine»", "Only with «Image»"),
                ) { WallpaperSettings(cfg, card = false, onPick = ::pickWallpaper) }
            }
            section(tr("Barre di sistema", "System bars"))
            item { StatusBarGroup(cfg) }
            item { NavBarChoice(cfg) }
            section(tr("Animazioni", "Animations"))
            item {
                val modes = listOf("off", "30s", "always")
                Choice(tr("Player (onda e copertina)", "Player (wave and cover)"), listOf("Off", "30 s", tr("Sempre", "Always")), modes.indexOf(cfg.playerAnimation).coerceAtLeast(0)) { i ->
                    Settings.update { it.copy(playerAnimation = modes[i]) }
                }
            }
            item { Choice(tr("Zoom lento delle foto", "Slow photo zoom"), listOf("On", "Off"), if (cfg.photoMotion) 0 else 1) { i -> Settings.update { it.copy(photoMotion = i == 0) } } }

            section(tr("Lingua", "Language"))
            item {
                val langs = listOf("system", "it", "en")
                Choice(tr("Lingua", "Language"), listOf(tr("Sistema", "System"), "Italiano", "English"), langs.indexOf(cfg.language).coerceAtLeast(0)) { i -> Settings.update { it.copy(language = langs[i]) } }
            }
        }
        if (page == "layout") {
            item {
                var land by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(tr("Schema", "Sketch"), listOf(tr("Verticale", "Portrait"), tr("Orizzontale", "Landscape")), if (land) 1 else 0, card = false) { land = it == 1 }
                    Hint(tr("Tieni premuto un pezzo e trascinalo in un'altra zona; in «Nascosti» per toglierlo. Le zone dove può andare si illuminano.",
                        "Long press a piece and drag it to another zone; into «Hidden» to remove it. Zones it can go to light up."))
                    LayoutEditor(cfg, land)
                    if (cfg.statusBar != "hidden") Hint(tr("L'orologio nella barra di stato richiede la barra personalizzata (Aspetto).", "The clock in the status bar needs the custom bar (Look)."))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Pill(Modifier.clickable { resetLayout(land) }, background = p.surfaceContainerHigh) { Text(tr("Ripristina", "Reset"), style = textStyle(14, p.onSurface, 600)) }
                    }
                }
            }
        }
        if (page == "home") {
            section(tr("Widget in verticale", "Widgets in portrait"))
            orderedList(cfg.tabs, LauncherConfig.ALL_TABS, ::tabName) { Settings.update { c -> c.copy(tabs = it) } }

            section(tr("Widget in orizzontale", "Widgets in landscape"))
            item {
                Choice(tr("In orizzontale", "In landscape"), listOf(tr("Uguali al verticale", "Same as portrait"), tr("Scelti a parte", "Chosen separately")),
                    if (cfg.tabsLandscape == null) 0 else 1) { i -> Settings.update { it.copy(tabsLandscape = if (i == 0) null else it.tabsLandscape ?: it.tabs) } }
            }
            cfg.tabsLandscape?.let { land ->
                orderedList(land, LauncherConfig.ALL_TABS, ::tabName, keyPrefix = "land") { Settings.update { c -> c.copy(tabsLandscape = it) } }
            }

            section(tr("Orologio", "Clock"))
            item { Hint(tr("Dove sta l'orologio (in alto, accanto alla lista, nella barra di stato o nascosto) si sceglie in Disposizione.",
                "Where the clock goes (top, beside the list, status bar or hidden) is set in Layout.")) }
            if (Pebble.billableAvailable(ctx, cfg)) item {
                Choice(tr("Ore lavorate (Pebble) sotto l'orologio", "Hours worked (Pebble) under the clock"), listOf(tr("Mostra", "Show"), tr("Nascondi", "Hide")),
                    if ("billable" in cfg.clockPages) 0 else 1) { i -> Settings.update { c -> c.copy(clockPages = if (i == 0) (c.clockPages - "billable") + "billable" else c.clockPages - "billable") } }
            }
            item {
                val aligns = listOf("start", "center", "end")
                Dimmed(cfg.tabs.isEmpty() || cfg.clockPlace == "top", tr("Solo con l'orologio in alto", "Only with the clock at the top")) {
                    Choice(tr("Orologio in alto", "Clock at the top"), listOf(tr("A sinistra", "Left"), tr("Al centro", "Centre"), tr("A destra", "Right")),
                        aligns.indexOf(cfg.topClockAlign).coerceAtLeast(0)) { i -> Settings.update { it.copy(topClockAlign = aligns[i]) } }
                }
            }

            section(tr("Gesti", "Gestures"))
            item {
                // Needs the left area: the clock column (or the hours page) beside the list, in portrait.
                val sideBusy = (cfg.clockPlace == "column" && cfg.tabs.isNotEmpty()) || ("billable" in cfg.clockPages && Pebble.billableAvailable(ctx, cfg))
                val leftArea = sideBusy || cfg.appListWidth != "full" || !cfg.showLabels
                Dimmed(leftArea, tr("Serve l'area accanto alla lista (orologio in colonna o lista a metà larghezza)", "Needs the area beside the list (clock column or half-width list)")) {
                    Column(Modifier.fillMaxWidth().then(cardModifier(true)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice(tr("Doppio tocco sull'area dell'orologio per spegnere lo schermo", "Double tap the clock area to turn the screen off"),
                            listOf("Off", "On"), if (cfg.doubleTapSleep) 1 else 0, card = false) { i -> Settings.update { it.copy(doubleTapSleep = i == 1) } }
                        if (cfg.doubleTapSleep) {
                            var on by remember { mutableStateOf(SleepService.enabled) }
                            val resumed by AppState.resumed.collectAsState()
                            LaunchedEffect(resumed) { on = SleepService.enabled }
                            if (on) Text(tr("✓ Servizio attivo", "✓ Service on"), style = textStyle(14, p.primary, 600))
                            else {
                                Hint(tr("Android permette di spegnere lo schermo solo tramite l'accessibilità: attiva «Sidecar Launcher: doppio tocco per spegnere». Non legge niente a schermo. Se è in grigio, prima Info app → ⋮ → Consenti impostazioni con restrizioni.",
                                    "Android only lets apps turn the screen off through Accessibility: enable «Sidecar Launcher: double tap to sleep». It reads nothing on screen. If it's greyed out, first App info → ⋮ → Allow restricted settings."))
                                Pill(Modifier.clickable { open(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS) }, background = p.primary) {
                                    Text(tr("Apri accessibilità", "Open Accessibility"), style = textStyle(14, p.onPrimary, 600))
                                }
                            }
                        }
                    }
                }
            }

            section(tr("In basso: ricerca e fotocamera", "Bottom: search and camera"))
            item { Choice(tr("Barra di ricerca", "Search bar"), listOf(tr("Mostra", "Show"), tr("Nascondi", "Hide")), if (cfg.searchBar) 0 else 1) { i -> Settings.update { it.copy(searchBar = i == 0) } } }
            item {
                val browsers = remember { Intents.browsers(ctx) }
                val keys = listOf("") + browsers.map { it.first }
                Dimmed(cfg.searchBar, tr("Solo con la barra di ricerca", "Only with the search bar")) {
                    Choice(tr("La ricerca apre", "Search opens"), listOf("Google") + browsers.map { it.second }, keys.indexOf(cfg.searchApp).coerceAtLeast(0)) { i ->
                        Settings.update { it.copy(searchApp = keys[i]) }
                    }
                }
            }
            item { Choice(tr("Pulsante fotocamera", "Camera button"), listOf(tr("Mostra", "Show"), tr("Nascondi", "Hide")), if (cfg.cameraButton) 0 else 1) { i -> Settings.update { it.copy(cameraButton = i == 0) } } }

            section(tr("Meteo", "Weather"))
            item { Field(tr("Città (vuoto = posizione)", "City (blank = location)"), cfg.city) { v -> Settings.update { it.copy(city = v.trim()) } } }

            section(tr("Standby (in orizzontale, in carica)", "Standby (landscape, charging)"))
            item {
                val modes = listOf("off", "clock", "photos")
                Choice(tr("Dopo un po' senza tocchi", "After a while untouched"), listOf("Off", tr("Orologio grande", "Big clock"), tr("Foto", "Photos")),
                    modes.indexOf(cfg.standby).coerceAtLeast(0)) { i -> Settings.update { it.copy(standby = modes[i]) } }
            }
            item {
                val delays = listOf(30, 60, 300, 900)
                Dimmed(cfg.standby != "off", tr("Solo con lo standby attivo", "Only with standby on")) {
                    Choice(tr("Dopo", "After"), listOf("30 s", "1 min", "5 min", "15 min"), delays.indexOf(cfg.standbyDelaySec).let { if (it < 0) 1 else it }) { i ->
                        Settings.update { it.copy(standbyDelaySec = delays[i]) }
                    }
                }
            }
            item {
                Dimmed(cfg.standby != "off", tr("Solo con lo standby attivo", "Only with standby on")) {
                    Choice(tr("Quando", "When"), listOf(tr("Solo in carica", "Only while charging"), tr("Anche a batteria", "On battery too")),
                        if (cfg.standbyOnBattery) 1 else 0) { i -> Settings.update { it.copy(standbyOnBattery = i == 1) } }
                }
            }
            item { Hint(
                (if (cfg.standbyOnBattery) tr("A batteria lo schermo resta acceso finché il telefono è in orizzontale: consuma. ", "On battery the screen stays on while the phone is in landscape: it drains it. ") else "") +
                tr("Non parte durante una navigazione (auto) o con un timer attivo (cucina). Di notte (22–7) l'orologio si scurisce; un tocco torna al launcher.",
                    "It never starts during navigation (car) or with a timer running (kitchen). At night (22–7) the clock dims; a tap goes back to the launcher.")) }

        }
        if (page == "apps") {
            section(tr("Lista", "List"))
            item {
                Choice(tr("In verticale", "In portrait"), listOf(tr("Lista completa", "Full list"), tr("Fissate + tutte le app", "Pinned + all apps")),
                    if (cfg.appListMode == "pinned") 1 else 0) { i -> Settings.update { it.copy(appListMode = if (i == 1) "pinned" else "list") } }
            }
            if (cfg.appListMode == "pinned") item { Hint(tr("Le app fissate restano sempre visibili (2 per riga con solo icone); «Tutte le app» apre il drawer.",
                "Pinned apps always stay visible (2 per row with icons only); «All apps» opens the drawer.")) }
            item { Choice(tr("Lato della lista", "List side"), listOf(tr("A destra", "Right"), tr("A sinistra (mancini)", "Left (left-handed)")), if (cfg.leftHanded) 1 else 0) { i -> Settings.update { it.copy(leftHanded = i == 1) } } }
            item {
                val cur = when { !cfg.showLabels -> 1; !cfg.showIcons -> 2; else -> 0 }
                Choice(tr("Mostra", "Shows"), listOf(tr("Icone e nomi", "Icons and names"), tr("Solo icone", "Icons only"), tr("Solo nomi", "Names only")), cur) { i ->
                    Settings.update { it.copy(showLabels = i != 1, showIcons = i != 2) }
                }
            }
            item {
                val sizes = listOf("normal", "large", "xl")
                Dimmed(cfg.showIcons, tr("Solo con le icone visibili", "Only with icons shown")) { Choice(tr("Dimensione icone", "Icon size"), listOf("Normali", tr("Grandi", "Large"), tr("Molto grandi", "Extra large")).let { if (I18n.en) listOf("Normal", "Large", "Extra large") else it },
                    sizes.indexOf(cfg.iconSize).coerceAtLeast(0)) { i -> Settings.update { it.copy(iconSize = sizes[i]) } } }
            }
            item {
                val sizes = listOf("small", "normal", "large", "xl")
                Dimmed(cfg.showLabels, tr("Solo con i nomi visibili", "Only with names shown")) {
                    Choice(tr("Dimensione nomi", "Name size"), listOf(tr("Piccola", "Small"), tr("Normale", "Normal"), tr("Grande", "Large"), tr("Molto grande", "Extra large")),
                        sizes.indexOf(cfg.labelSize).coerceAtLeast(0)) { i -> Settings.update { it.copy(labelSize = sizes[i]) } }
                }
            }
            item {
                Dimmed(cfg.showIcons, tr("Solo con le icone visibili", "Only with icons shown")) {
                    Choice(tr("Icone a tema", "Themed icons"), listOf("Off", "On"), if (cfg.themedIcons) 1 else 0) { i -> Settings.update { it.copy(themedIcons = i == 1) } }
                }
            }
            item {
                val note = if (!cfg.showLabels) tr("Con solo icone la lista resta a metà", "With icons only the list stays half width")
                    else tr("Vale quando accanto alla lista non c'è niente", "Applies when nothing sits beside the list")
                // Something sits beside the list: the clock column (layout editor) or the hours page.
                val sideBusy = (cfg.clockPlace == "column" && cfg.tabs.isNotEmpty()) || ("billable" in cfg.clockPages && Pebble.billableAvailable(ctx, cfg))
                Dimmed(cfg.showLabels && !sideBusy, note) {
                    Choice(tr("Larghezza (in verticale)", "Width (portrait)"), listOf(tr("Metà", "Half"), tr("Tutta la larghezza", "Full width")),
                        if (cfg.appListWidth == "full" && cfg.showLabels) 1 else 0) { i -> Settings.update { it.copy(appListWidth = if (i == 1) "full" else "half") } }
                }
            }
            section(tr("Comportamento", "Behaviour"))
            item {
                Choice(tr("Pressione lunga su un'app", "Long press on an app"), listOf(tr("Info app", "App info"), tr("Menu (rinomina, disinstalla…)", "Menu (rename, uninstall…)")),
                    if (cfg.appLongPress == "menu") 1 else 0) { i -> Settings.update { it.copy(appLongPress = if (i == 1) "menu" else "info") } }
            }
            item {
                Choice(tr("Ricerca: ordine dei risultati (in verticale)", "Search: results order (portrait)"),
                    listOf(tr("Dal basso, vicino alla tastiera", "From the bottom, near the keyboard"), tr("A–Z dall'alto, come la lista", "A–Z from the top, like the list")),
                    if (cfg.searchTopDown) 1 else 0) { i -> Settings.update { it.copy(searchTopDown = i == 1) } }
            }
            item {
                Choice(tr("Ricerca: se resta una sola app, aprila subito", "Search: open the app when only one is left"), listOf("Off", "On"),
                    if (cfg.autoOpenSingle) 1 else 0) { i -> Settings.update { it.copy(autoOpenSingle = i == 1) } }
            }
            item {
                // Moves locally, saved on release (one write instead of one per frame).
                var ms by remember(cfg.autoOpenDelayMs) { mutableFloatStateOf(cfg.autoOpenDelayMs.toFloat()) }
                Dimmed(cfg.autoOpenSingle, tr("Solo con l'apertura automatica attiva", "Only with auto-open on")) {
                    Column(Modifier.fillMaxWidth().then(cardModifier(true))) {
                        Text(tr("Attesa prima di aprire: ", "Wait before opening: ") + (if (ms < 1f) tr("subito", "instant") else "%.2f s".format(ms / 1000f)),
                            style = textStyle(15, p.onSurface, 500))
                        androidx.compose.material3.Slider(
                            value = ms, onValueChange = { ms = it }, valueRange = 0f..1000f, steps = 19,
                            onValueChangeFinished = { Settings.update { it.copy(autoOpenDelayMs = ms.toInt()) } },
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = p.primary, activeTrackColor = p.primary, inactiveTrackColor = p.surfaceContainerHighest,
                                activeTickColor = p.onPrimary, inactiveTickColor = p.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }

            section(tr("App fissate (in cima)", "Pinned apps (on top)"))
            val byKey = apps.associateBy { it.key }
            val pinned = cfg.pinned.filter { it in byKey }
            if (pinned.isEmpty()) item { Hint(tr("Nessuno. Scorri un'app verso destra per fissarla in cima.", "None. Swipe an app to the right to pin it.")) }
            pinned.forEachIndexed { i, k ->
                item("pin:$k") {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(cfg.labelOf(byKey.getValue(k)), style = textStyle(15, p.onSurface, 500), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconBtn(Sym.ARROW_UP, i > 0) { Settings.movePinned(k, -1) }
                        IconBtn(Sym.ARROW_DOWN, i < pinned.lastIndex) { Settings.movePinned(k, 1) }
                        IconBtn(Sym.CLOSE, true) { Settings.togglePin(k) }
                    }
                }
            }

            section(tr("App rinominate", "Renamed apps"))
            val renamed = apps.filter { it.key in cfg.renamed }
            if (renamed.isEmpty()) item { Hint(tr("Nessuna. Con «Pressione lunga → Menu» puoi rinominare un'app.", "None. With «Long press → Menu» you can rename an app.")) }
            renamed.forEach { a -> item("ren:" + a.key) { RowAction("${cfg.labelOf(a)} (${a.label})", tr("Ripristina", "Restore")) { Settings.rename(a.key, null) } } }

            section(tr("App nascoste", "Hidden apps"))
            val hidden = apps.filter { it.key in cfg.hidden }
            if (hidden.isEmpty()) item { Hint(tr("Nessuna. Scorri un'app verso sinistra per nasconderla.", "None. Swipe an app to the left to hide it.")) }
            hidden.forEach { a -> item(a.key) { RowAction(cfg.labelOf(a), tr("Mostra", "Show")) { Settings.toggleHidden(a.key) } } }

        }
        if (page == "calendars") {
            item {
                Choice(tr("Vista", "View"), listOf(tr("Agenda (prossimi 7 giorni)", "Agenda (next 7 days)"), tr("Calendario del mese", "Month calendar")),
                    if (cfg.agendaView == "month") 1 else 0) { i -> Settings.update { it.copy(agendaView = if (i == 1) "month" else "list") } }
            }
            if (cfg.agendaView == "month") item { Hint(tr("Frecce o swipe verticale sulla griglia per cambiare mese; tocca il titolo per tornare a oggi.",
                "Arrows or a vertical swipe on the grid change month; tap the title to go back to today.")) }
            section(tr("Calendari mostrati", "Calendars shown"))
            calendars.forEach { c ->
                item("cal${c.id}") {
                    val on = c.id !in cfg.hiddenCalendars
                    RowAction("${c.name} · ${c.account}", if (on) tr("Visibile", "Visible") else tr("Nascosto", "Hidden"), highlighted = on) { Settings.toggleCalendar(c.id) }
                }
            }

        }
        if (page == "services") {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.tertiaryContainer).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Sperimentale", "Experimental"), style = textStyle(15, p.onTertiaryContainer, 700))
                    Text(tr("Questi servizi non sono fatti per essere usati da altre app: il launcher ci parla come fa l'app ufficiale. Funziona, ma un aggiornamento di Google, Home Assistant o Amazon può farlo smettere di funzionare da un giorno all'altro. I tuoi dispositivi non corrono rischi: al massimo il widget Casa non li mostra.",
                        "These services aren't meant for other apps: the launcher talks to them the way the official app does. It works, but an update by Google, Home Assistant or Amazon can stop it overnight. Your devices are never at risk: at worst the Home widget won't show them."),
                        style = textStyle(13, p.onTertiaryContainer, 400))
                }
            }
            item {
                val provs = listOf("google", "ha", "alexa")
                Choice(tr("Widget Casa", "Home widget"), listOf("Google Home", "Home Assistant", "Alexa"), provs.indexOf(cfg.homeProvider).coerceAtLeast(0)) { i ->
                    Settings.update { it.copy(homeProvider = provs[i]) }
                }
            }
            if (cfg.homeProvider == "alexa") {
                item { Hint(tr("Accedi con il tuo account Amazon nella pagina di Amazon (anche con la verifica in due passaggi). Il launcher mostra luci, prese, interruttori e termostati collegati ad Alexa.",
                    "Sign in with your Amazon account on Amazon's page (two-step verification works). The launcher shows lights, plugs, switches and thermostats linked to Alexa.")) }
                item {
                    var dom by remember { mutableStateOf(Alexa.domain) }
                    Choice(tr("Sito Amazon del tuo account", "Your account's Amazon site"), Alexa.DOMAINS.map { "amazon.$it" }, Alexa.DOMAINS.indexOf(dom).coerceAtLeast(0)) { i -> dom = Alexa.DOMAINS[i] }
                    val a by Alexa.ui.collectAsState()
                    val scope = rememberCoroutineScope()
                    Spacer(Modifier.height(8.dp))
                    val st by Alexa.status.collectAsState()
                    if (a.signedIn) RowAction(st ?: tr("Collegata: tocca Prova per verificare", "Connected: tap Test to check"),
                        tr("Prova", "Test")) { scope.launch { Alexa.refresh() } }
                    Spacer(Modifier.height(8.dp))
                    if (a.signedIn) RowAction(tr("Account Amazon collegato", "Amazon account connected"), tr("Scollega", "Disconnect")) { Alexa.signOut() }
                    else RowAction(tr("Non collegata", "Not connected"), tr("Collega", "Connect"), highlighted = true) {
                        ctx.startActivity(Intent(ctx, AlexaLoginActivity::class.java).putExtra("domain", dom))
                    }
                }
            }
            if (cfg.homeProvider == "alexa") { } else if (cfg.homeProvider == "ha") {
                item { Hint(tr("Indirizzo (es. http://homeassistant.local:8123) e un token di accesso a lunga durata (Home Assistant → Profilo → Sicurezza).",
                    "Address (e.g. http://homeassistant.local:8123) and a long-lived access token (Home Assistant → Profile → Security).")) }
                item { Field(tr("Indirizzo Home Assistant", "Home Assistant address"), cfg.haUrl) { v -> Settings.update { it.copy(haUrl = v.trim()) } } }
                item { Field(tr("Token di accesso", "Access token"), cfg.haToken, secret = true) { v -> Settings.update { it.copy(haToken = v.trim()) } } }
                item {
                    val scope = rememberCoroutineScope()
                    val st by HomeAssistant.status.collectAsState()
                    val status = st ?: if (cfg.haUrl.isBlank() || cfg.haToken.isBlank()) tr("Non configurato", "Not set up") else tr("Tocca Prova per verificare", "Tap Test to check")
                    RowAction(status, tr("Prova", "Test")) { scope.launch { HomeAssistant.refresh(cfg.haUrl, cfg.haToken) } }
                }
            } else item {
                if (home.signedIn) RowAction(tr("Collegato", "Connected"), tr("Scollega", "Disconnect")) { GoogleHome.signOut() }
                else RowAction(tr("Non collegato", "Not connected"), tr("Collega", "Connect"), highlighted = true) { ctx.startActivity(Intent(ctx, LoginActivity::class.java)) }
            }
            if (cfg.hiddenDevices.isNotEmpty()) item { RowAction(tr("${cfg.hiddenDevices.size} dispositivi nascosti", "${cfg.hiddenDevices.size} hidden devices"), tr("Mostra tutti", "Show all")) { Settings.update { it.copy(hiddenDevices = emptySet()) } } }

        }
        if (page == "work") {
            item { Hint(tr("Ore lavorate registrate con la watchapp Pebble «Billable Hours»: incolla l'URL e la parola segreta del suo backup web per vederle sotto l'orologio.",
                "Hours tracked with the «Billable Hours» Pebble watchapp: paste its web backup URL and secret word to see them under the clock.")) }
            item { Field(tr("URL web app backup", "Backup web app URL"), cfg.billableUrl) { v -> Settings.update { it.copy(billableUrl = v.trim()) } } }
            item { Field(tr("Parola segreta", "Secret word"), cfg.billableToken, secret = true) { v -> Settings.update { it.copy(billableToken = v.trim()) } } }
            item {
                val st by Billable.status.collectAsState()
                val scope = rememberCoroutineScope()
                RowAction(if (st.isEmpty()) tr("Non ancora aggiornato", "Not refreshed yet") else st, tr("Aggiorna", "Refresh")) {
                    scope.launch { Billable.refresh(cfg.billableUrl, cfg.billableToken) }
                }
            }
        }
        if (page == "photos") {
            // PC folder (phonedash) only when paired; otherwise the gallery, without mentioning the PC.
            if (cfg.pcPaired) {
                item { Choice(tr("Origine", "Source"), listOf(tr("Cartella del PC", "PC folder"), tr("Galleria del telefono", "Phone gallery")), if (cfg.photoSource == "phone") 1 else 0) { i -> Settings.update { it.copy(photoSource = if (i == 1) "phone" else "pc") } } }
                item {
                    val scope = rememberCoroutineScope()
                    RowAction("PC: ${cfg.pcHost.substringBefore(",")}", tr("Sincronizza ora", "Sync now")) { scope.launch { PcLink.syncPhotos(ctx, force = true) } }
                }
            }
            if (!cfg.photosFromPc && !PhotoSource.allowed(ctx)) item { RowAction(tr("Accesso alle foto", "Photo access"), tr("Consenti", "Allow"), highlighted = true) { requestPhotos() } }
            item {
                if (!cfg.photosFromPc) Choice(tr("Album", "Album"), listOf(tr("Tutte", "All")) + albums, (albums.indexOf(cfg.photoAlbum) + 1).coerceAtLeast(0)) { i ->
                    Settings.update { it.copy(photoAlbum = if (i == 0) "" else albums[i - 1]) }
                }
            }
            item { Choice(tr("Testi delle canzoni (slideshow a schermo intero)", "Song lyrics (full-screen slideshow)"), listOf("On", "Off"), if (cfg.lyrics) 0 else 1) { i -> Settings.update { it.copy(lyrics = i == 0) } } }
            item {
                val opts = listOf(10, 20, 30, 60, 120)
                Choice(tr("Durata foto", "Time per photo"), opts.map { "$it s" }, opts.indexOf(cfg.slideshowSeconds).coerceAtLeast(0)) { i ->
                    Settings.update { it.copy(slideshowSeconds = opts[i]) }
                }
            }

        }
        if (page == "about") {
            item {
                val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.primaryContainer).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sidecar Launcher", style = textStyle(24, p.onPrimaryContainer, 800))
                    Text(tr("Versione $version (beta)", "Version $version (beta)"), style = textStyle(14, p.onPrimaryContainer, 600))
                    Text(tr("Un launcher leggero in stile Material 3, per il verticale di tutti i giorni e l'orizzontale su scrivania, auto e cucina. Gratuito per uso non commerciale (PolyForm Noncommercial 1.0.0).",
                        "A light Material 3 launcher, portrait for every day and landscape for desk, car and kitchen. Free for noncommercial use (PolyForm Noncommercial 1.0.0)."),
                        style = textStyle(14, p.onPrimaryContainer, 400))
                    Spacer(Modifier.height(4.dp))
                    Pill(Modifier.clickable { openUrl(ctx, "https://github.com/ciabattarichri/sidecar_launcher") }, background = p.primary) {
                        Text(tr("Codice sorgente su GitHub", "Source code on GitHub"), style = textStyle(14, p.onPrimary, 700))
                    }
                }
            }
            item {
                val u by Updates.available.collectAsState()
                val m by Updates.manual.collectAsState()
                val up = u
                if (up != null) RowAction(tr("Disponibile la versione ${up.version}", "Version ${up.version} available"), tr("Scarica", "Download"), highlighted = true) { Updates.open(ctx) }
                else RowAction(when (m) {
                    "checking" -> tr("Controllo in corso…", "Checking…")
                    "latest" -> tr("Hai già l'ultima versione", "You have the latest version")
                    "error" -> tr("GitHub non risponde: riprova più tardi", "GitHub doesn't answer: try again later")
                    else -> tr("Aggiornamenti", "Updates")
                }, tr("Controlla ora", "Check now")) { if (m != "checking") Updates.checkNow() }
            }
            item {
                Choice(tr("Controlla se ci sono aggiornamenti (una volta al giorno)", "Check for updates (once a day)"), listOf("Off", "On"),
                    if (cfg.checkUpdates) 1 else 0) { i -> Settings.update { it.copy(checkUpdates = i == 1) } }
            }
            item { RowAction(tr("Log errori e chiusure", "Error and exit log"), tr("Condividi", "Share")) { Diagnostics.share(ctx) } }
            item {
                var cleared by remember { mutableStateOf(false) }
                RowAction(if (cleared) tr("Errori salvati cancellati", "Saved errors cleared") else tr("Cancella gli errori salvati", "Clear saved errors"),
                    tr("Cancella", "Clear")) { Diagnostics.clear(); cleared = true }
            }
            section(tr("Grazie ai beta tester", "Thanks to the beta testers"))
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Giulia T · Matteo B · Mirco T · Nicola M", style = textStyle(17, p.primary, 700))
                    Text(tr("Grazie per le prove e per le idee: tanta parte di questo launcher, dall'orizzontale al player con più app, dal drawer alla disposizione, viene dai vostri suggerimenti.",
                        "Thank you for testing and for your ideas: a lot of this launcher, from landscape to the multi-app player, the drawer and the layout editor, comes from your suggestions."),
                        style = textStyle(14, p.onSurface, 400))
                    Text(tr("— gli sviluppatori, ciabattarichri e Claude", "— the developers, ciabattarichri and Claude"), style = textStyle(13, p.onSurfaceVariant, 600))
                }
            }
            section(tr("Ringraziamenti", "Credits"))
            listOf(
                Triple("DankMaterialShell", tr("lo stile da cui nasce l'aspetto del launcher", "the style the launcher's look comes from"), "https://github.com/AvengeMedia/DankMaterialShell"),
                Triple("desk_sidecar", tr("il progetto gemello per la scrivania, con cui condivide widget e player", "the twin desk project it shares widgets and player with"), "https://github.com/ciabattarichri/desk_sidecar"),
                Triple("Core Devices", tr("i plugin Pebble che documentano Google Home e Google Tasks/Keep", "the Pebble plugins documenting Google Home and Google Tasks/Keep"), "https://github.com/coredevices/pebble-apps"),
                Triple("Home Assistant · alexa_media_player", tr("l'API di Home Assistant e l'approccio per Alexa", "the Home Assistant API and the approach for Alexa"), "https://github.com/alandtse/alexa_media_player"),
                Triple("Open-Meteo", tr("le previsioni del tempo (dati CC BY 4.0)", "the weather forecast (CC BY 4.0 data)"), "https://open-meteo.com"),
                Triple("LRCLIB", tr("i testi delle canzoni sincronizzati", "the synced song lyrics"), "https://lrclib.net"),
                Triple("Google Sans Flex · Material Symbols", tr("i caratteri e le icone (OFL 1.1, Apache 2.0)", "the typeface and icons (OFL 1.1, Apache 2.0)"), "https://fonts.google.com"),
                Triple("Jetpack Compose · Kotlin · Material Components", tr("le librerie con cui è costruito (Apache 2.0)", "the libraries it's built with (Apache 2.0)"), "https://developer.android.com/compose"),
            ).forEach { (name, what, url) ->
                item("credit:$name") {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceContainer).clickable { openUrl(ctx, url) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = textStyle(15, p.onSurface, 600))
                            Text(what, style = textStyle(13, p.onSurfaceVariant, 400))
                        }
                        MIcon(Sym.ARROW_UP, 18.dp, p.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = 45f })
                    }
                }
            }
            item { RowAction(tr("Novità e cronologia delle versioni", "What's new and release history"), tr("Apri", "Open"), highlighted = true) { page = "changelog" } }
            item { RowAction(tr("Licenze complete", "Full licences"), tr("Apri", "Open")) { openUrl(ctx, "https://github.com/ciabattarichri/sidecar_launcher/blob/main/THIRD_PARTY_NOTICES.md") } }
        }
        if (page == "changelog") {
            item { Hint(tr("Tutto quello che il launcher ha imparato a fare, versione per versione.", "Everything the launcher learned to do, release by release.")) }
            CHANGELOG.reversed().forEachIndexed { i, r ->
                item("rel:${r.version}") {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (i == 0) p.primaryContainer else p.surfaceContainer).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val fg = if (i == 0) p.onPrimaryContainer else p.onSurface
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("v${r.version}", style = textStyle(18, fg, 800), modifier = Modifier.weight(1f))
                            Text(r.date, style = textStyle(13, if (i == 0) p.onPrimaryContainer else p.onSurfaceVariant, 500))
                        }
                        r.items.forEach { (it_, en) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("•", style = textStyle(14, if (i == 0) p.onPrimaryContainer else p.primary, 800))
                                Text(tr(it_, en), style = textStyle(14, fg, 400))
                            }
                        }
                    }
                }
            }
        }
        if (page == "system") {
            item { RowAction(tr("Accesso notifiche e musica", "Notification & media access"), tr("Apri", "Open")) { open(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS) } }
            item { RowAction(tr("Launcher predefinito", "Default launcher"), tr("Apri", "Open")) { open(AndroidSettings.ACTION_HOME_SETTINGS) } }
            item {
                var done by remember { mutableStateOf(false) }
                RowAction(
                    if (done) tr("Sfondo home impostato a nero", "Home wallpaper set to black") else tr("Sfondo di sistema nero (solo home)", "Black system wallpaper (home only)"),
                    tr("Imposta", "Set"), highlighted = !done,
                ) {
                    // Solid black home-screen wallpaper so it never flashes through transitions; lock screen untouched.
                    runCatching {
                        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
                        android.app.WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_SYSTEM)
                        done = true
                    }
                }
            }
            item { Hint(tr("I colori Material You derivano dallo sfondo: con il nero scegli un colore di base in Sfondo e stile, o qui Colori → Dal PC.", "Material You colours come from the wallpaper: with black, pick a basic colour in Wallpaper & style, or Colours → From the PC here.")) }
            item { RowAction(tr("Guida al launcher", "Launcher tour"), tr("Rivedi", "Show again")) { Settings.update { it.copy(setupVersion = LauncherConfig.SETUP_VERSION - 1) }; onClose() } }
            item { RowAction(tr("Impostazioni Android", "Android settings"), tr("Apri", "Open")) { open(AndroidSettings.ACTION_SETTINGS) } }
        }
    }
}

private data class Category(val key: String, val icon: Char, val it: String, val en: String, val subIt: String, val subEn: String)

/** Settings home. Hours tracking only shows up with a Pebble app (or when already set up). */
private fun categories(ctx: android.content.Context, cfg: LauncherConfig) = listOfNotNull(
    Category("look", Sym.PALETTE, "Aspetto", "Look", "Colori, sfondo, barre di sistema, animazioni, lingua", "Colours, background, system bars, animations, language"),
    Category("layout", Sym.DASHBOARD, "Disposizione", "Layout", "Trascina orologio, lista app, widget grande e ricerca dove li vuoi", "Drag clock, app list, big widget and search where you want them"),
    Category("home", Sym.WIDGETS, "Schermata home", "Home screen", "Widget, orologio, ricerca, meteo, orizzontale e standby", "Widgets, clock, search, weather, landscape and standby"),
    Category("apps", Sym.APPS, "App", "Apps", "Lista, icone, app fissate, rinominate e nascoste", "List, icons, pinned, renamed and hidden"),
    Category("calendars", Sym.EVENT, "Agenda e calendari", "Agenda and calendars", "Vista lista o mese, calendari mostrati", "List or month view, calendars shown"),
    Category("services", Sym.HOME, "Casa (sperimentale)", "Home (experimental)", "Google Home, Home Assistant o Alexa", "Google Home, Home Assistant or Alexa"),
    Category("photos", Sym.PHOTO, "Foto", "Photos", "Origine, album, durata, testi delle canzoni", "Source, album, duration, song lyrics"),
    Category("work", Sym.WORK, "Ore lavorate", "Hours worked", "Dalla watchapp Pebble, sotto l'orologio", "From the Pebble watchapp, under the clock").takeIf { Pebble.billableAvailable(ctx, cfg) },
    Category("about", Sym.INFO, "Informazioni", "About", "Versione, codice sorgente, ringraziamenti", "Version, source code, thanks"),
    Category("system", Sym.SETTINGS, "Sistema", "System", "Permessi, launcher predefinito, sfondo di sistema", "Permissions, default launcher, system wallpaper"),
)

internal fun tabName(k: String) = when (k) {
    "notifications" -> tr("Notifiche", "Notifications"); "agenda" -> "Agenda"; "home" -> tr("Casa", "Home")
    "weather" -> tr("Meteo", "Weather"); "timer" -> tr("Timer (cucina)", "Timer (kitchen)")
    "nav" -> tr("Navigazione (Maps)", "Navigation (Maps)"); "widgets" -> tr("Widget Android (di altre app)", "App widgets (from other apps)"); else -> tr("Foto", "Photos")
}


private fun LazyListScope.section(title: String) = item(title) {
    Text(title, style = textStyle(14, LocalPalette.current.primary, 700), modifier = Modifier.padding(top = 10.dp, start = 4.dp))
}

/** Visible items in order (with up/down), then the hidden ones. */
private fun LazyListScope.orderedList(current: List<String>, all: List<String>, name: (String) -> String, keyPrefix: String = "ord", onChange: (List<String>) -> Unit) {
    val rows = current + all.filter { it !in current }
    rows.forEach { k ->
        item("$keyPrefix:$k") {
            val p = LocalPalette.current
            val on = k in current
            val i = current.indexOf(k)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(name(k), style = textStyle(15, if (on) p.onSurface else p.outline, 500), modifier = Modifier.weight(1f))
                if (on) {
                    IconBtn(Sym.ARROW_UP, i > 0) { onChange(current.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                    IconBtn(Sym.ARROW_DOWN, i < current.lastIndex) { onChange(current.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                }
                Pill(Modifier.clickable { onChange(if (on) current - k else current + k) }, background = if (on) p.primaryContainer else p.surfaceContainerHigh,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) {
                    Text(if (on) tr("Visibile", "Visible") else tr("Nascosto", "Hidden"), style = textStyle(13, if (on) p.onPrimaryContainer else p.onSurfaceVariant, 600))
                }
            }
        }
    }
}

@Composable
private fun IconBtn(sym: Char, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        MIcon(sym, 20.dp, if (enabled) p.onSurface else p.outlineVariant)
    }
}

@Composable
internal fun Hint(text: String) = Text(text, style = textStyle(14, LocalPalette.current.onSurfaceVariant, 400), modifier = Modifier.padding(start = 4.dp))

@Composable
internal fun Choice(label: String, options: List<String>, selected: Int, card: Boolean = true, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().then(cardModifier(card)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = textStyle(15, p.onSurface, 500))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Pill(Modifier.clickable { onSelect(i) }, background = if (on) p.primaryContainer else p.surfaceContainerHigh,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    Text(o, style = textStyle(14, if (on) p.onPrimaryContainer else p.onSurfaceVariant, 600), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun cardModifier(card: Boolean) =
    if (card) Modifier.clip(RoundedCornerShape(20.dp)).background(LocalPalette.current.surfaceContainer).padding(12.dp) else Modifier

/**
 * A main choice with its sub-options in the same card. The sub-options are always shown (so you can see
 * what the launcher can do) but greyed out and inert when the main choice doesn't use them, with a note why.
 */
@Composable
private fun Group(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, subEnabled: Boolean, disabledNote: String, sub: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Choice(label, options, selected, card = false, onSelect = onSelect)
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.outlineVariant.copy(alpha = 0.5f)))
        Box {
            Column(Modifier.padding(start = 12.dp).alpha(if (subEnabled) 1f else 0.38f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!subEnabled) Text(disabledNote, style = textStyle(13, p.onSurfaceVariant, 500))
                sub()
            }
            // Greyed out: swallow every touch so nothing underneath reacts.
            if (!subEnabled) Box(Modifier.matchParentSize().inert())
        }
    }
}

/** Shows [content] greyed out and inert (with [note] above it) when not [enabled]. */
@Composable
private fun Dimmed(enabled: Boolean, note: String, content: @Composable () -> Unit) {
    Box {
        Column(Modifier.alpha(if (enabled) 1f else 0.38f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!enabled) Hint(note)
            content()
        }
        if (!enabled) Box(Modifier.matchParentSize().inert())
    }
}

/** Background image (preview + "Change") and how see-through the widgets over it are (DMS-style). */
@Composable
private fun WallpaperSettings(cfg: LauncherConfig, card: Boolean = true, onPick: () -> Unit) {
    val p = LocalPalette.current
    // Sliders move locally (live preview); saved when released (one write instead of one per frame).
    var cards by remember(cfg.cardOpacity) { mutableFloatStateOf(cfg.cardOpacity.toFloat()) }
    var pills by remember(cfg.pillOpacity) { mutableFloatStateOf(cfg.pillOpacity.toFloat()) }
    Column(Modifier.fillMaxWidth().then(cardModifier(card)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Mini home: image, a card and a pill at the chosen opacities.
            Box(Modifier.size(64.dp, 140.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
                WallpaperImage(modifier = Modifier.fillMaxSize())
                Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(p.surfaceContainer.copy(alpha = cards / 100f)).padding(5.dp)) {
                        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.surfaceContainerHigh.copy(alpha = pills / 100f)))
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(p.surfaceContainer.copy(alpha = cards / 100f)).padding(5.dp)) {
                        Box(Modifier.width(24.dp).height(5.dp).clip(CircleShape).background(p.onSurface))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Immagine di sfondo", "Background image"), style = textStyle(15, p.onSurface, 500))
                Pill(Modifier.clickable(onClick = onPick), background = p.surfaceContainerHigh, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                    Text(tr("Cambia", "Change"), style = textStyle(13, p.onSurface, 600))
                }
            }
        }
        @Composable
        fun slider(label: String, value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
            Text("$label ${value.toInt()}%", style = textStyle(14, p.onSurfaceVariant, 500))
            androidx.compose.material3.Slider(
                value = value, onValueChange = onChange, valueRange = 0f..100f, steps = 19, onValueChangeFinished = onDone,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = p.primary, activeTrackColor = p.primary, inactiveTrackColor = p.surfaceContainerHighest,
                    activeTickColor = p.onPrimary, inactiveTickColor = p.onSurfaceVariant,
                ),
            )
        }
        slider(tr("Opacità riquadri", "Card opacity"), cards, { cards = it }) { Settings.update { it.copy(cardOpacity = cards.toInt()) } }
        slider(tr("Opacità pulsanti e pillole", "Button and pill opacity"), pills, { pills = it }) { Settings.update { it.copy(pillOpacity = pills.toInt()) } }
        Hint(tr("Testi e icone restano sempre pieni.", "Text and icons always stay solid."))
    }
}

@Composable
private fun RowAction(label: String, action: String, highlighted: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = textStyle(15, p.onSurface, 500), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Pill(Modifier.clickable(onClick = onClick), background = if (highlighted) p.primary else p.surfaceContainerHigh,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
            Text(action, style = textStyle(13, if (highlighted) p.onPrimary else p.onSurface, 600))
        }
    }
}

@Composable
private fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember(value) { mutableStateOf(value) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surfaceContainer).padding(12.dp)) {
        Text(label, style = textStyle(13, p.onSurfaceVariant, 500))
        BasicTextField(
            value = text, onValueChange = { text = it; onChange(it) }, singleLine = true,
            textStyle = textStyle(15, p.onSurface, 500), cursorBrush = SolidColor(p.primary),
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

/** Status bar on the home, with the custom bar's options nested under it. */
@Composable
internal fun StatusBarGroup(cfg: LauncherConfig) {
    val custom = cfg.statusBar == "hidden"
    Group(
        tr("Barra di stato in home", "Status bar on home"), listOf(tr("Personalizzata", "Custom"), tr("Di sistema", "System")), if (custom) 0 else 1,
        onSelect = { i -> Settings.update { it.copy(statusBar = if (i == 1) "visible" else "hidden") } },
        subEnabled = custom, disabledNote = tr("Solo con la barra personalizzata", "Only with the custom bar"),
    ) {
        Hint(tr("Batteria a destra e, se vuoi, le notifiche a sinistra. Tocca la barra per aprire la tendina.",
            "Battery on the right and, if you like, notifications on the left. Tap the bar to open the shade."))
        val modes = listOf("off", "dots", "carousel")
        Choice(tr("Notifiche", "Notifications"), listOf("Off", tr("Pallini", "Dots"), tr("Carosello (icona + app)", "Carousel (icon + app)")),
            modes.indexOf(cfg.statusNotifs).coerceAtLeast(0), card = false) { i -> Settings.update { it.copy(statusNotifs = modes[i]) } }
        Choice(tr("Colori", "Colours"), listOf(tr("Del tema", "Theme"), tr("Bianco su nero", "White on black")),
            if (cfg.statusStyle == "mono") 1 else 0, card = false) { i -> Settings.update { it.copy(statusStyle = if (i == 1) "mono" else "theme") } }
        Choice(tr("Sfondo", "Background"), listOf(tr("Nessuno", "None"), tr("Pillola (più leggibile su immagini chiare)", "Pill (easier to read on bright images)")),
            if (cfg.statusPill) 1 else 0, card = false) { i -> Settings.update { it.copy(statusPill = i == 1) } }
    }
}

private val PRESETS = listOf(
    0 to ("Ambra (DMS)" to "Amber (DMS)"), // built-in hand-made palette
    0xFF3F6FD8.toInt() to ("Blu" to "Blue"),
    0xFF1E9AA0.toInt() to ("Turchese" to "Teal"),
    0xFF3E9B5B.toInt() to ("Verde" to "Green"),
    0xFF7E57C2.toInt() to ("Viola" to "Purple"),
    0xFFD8578A.toInt() to ("Rosa" to "Pink"),
    0xFFD04A3A.toInt() to ("Rosso" to "Red"),
    0xFF808890.toInt() to ("Neutro" to "Neutral"),
)

/** Preset swatches + custom hue slider / hex code, all generated with the Material You algorithm. */
@Composable
internal fun PalettePicker(cfg: LauncherConfig, card: Boolean = true) {
    val p = LocalPalette.current
    val presetSeeds = PRESETS.map { it.first }
    val custom = cfg.palette == "seed" && cfg.paletteSeed !in presetSeeds
    var hue by remember(cfg.paletteSeed) { mutableFloatStateOf(hueOf(cfg.paletteSeed)) }
    Column(Modifier.fillMaxWidth().then(cardModifier(card)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Palette predefinite", "Preset palettes"), style = textStyle(15, p.onSurface, 500))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PRESETS.forEach { (seed, names) ->
                val on = if (seed == 0) cfg.palette == "dms" else cfg.palette == "seed" && cfg.paletteSeed == seed
                val swatch = remember(seed) { if (seed == 0) Palette() else seedPalette(seed) }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) p.onSurface else Color.Transparent).padding(3.dp)
                        .clip(CircleShape).background(swatch.primaryContainer)
                        .clickable { Settings.update { it.copy(palette = if (seed == 0) "dms" else "seed", paletteSeed = if (seed == 0) it.paletteSeed else seed) } },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(16.dp).clip(CircleShape).background(swatch.primary)) }
            }
        }
        Text(PRESETS.firstOrNull { (seed, _) -> if (seed == 0) cfg.palette == "dms" else cfg.palette == "seed" && cfg.paletteSeed == seed }
            ?.second?.let { tr(it.first, it.second) } ?: tr("Personalizzato", "Custom"), style = textStyle(13, p.onSurfaceVariant, 500))
        Text(tr("Colore personalizzato", "Custom colour"), style = textStyle(15, p.onSurface, 500))
        // Rainbow track: drag to pick the hue; saved when released.
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.horizontalGradient(
            (0..12).map { androidx.compose.ui.graphics.Color(seedFromHue(it * 30f)) })))
        androidx.compose.material3.Slider(
            value = hue, onValueChange = { hue = it }, valueRange = 0f..360f,
            onValueChangeFinished = { Settings.update { it.copy(palette = "seed", paletteSeed = seedFromHue(hue)) } },
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = androidx.compose.ui.graphics.Color(seedFromHue(hue)), activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
            ),
        )
        val hex = "#%06X".format(cfg.paletteSeed and 0xFFFFFF)
        Field(tr("Codice colore (es. #3F6FD8)", "Colour code (e.g. #3F6FD8)"), if (custom || cfg.palette == "seed") hex else "") { v ->
            val t = v.trim().removePrefix("#")
            if (t.length == 6) t.toLongOrNull(16)?.let { c -> Settings.update { it.copy(palette = "seed", paletteSeed = (0xFF000000 or c).toInt()) } }
        }
    }
}

@Composable
internal fun NavBarChoice(cfg: LauncherConfig) =
    Choice(tr("Barra gesture", "Gesture bar"), listOf(tr("Visibile", "Visible"), tr("Nascosta", "Hidden")),
        if (cfg.navBar == "hidden") 1 else 0) { i -> Settings.update { it.copy(navBar = if (i == 1) "hidden" else "visible") } }

/** "Pair with this PC?" confirmation for `phonedash pair-launcher`. */
@Composable
fun PairingPrompt() {
    val p = LocalPalette.current
    val pending by PcLink.pendingPairing.collectAsState()
    val j = pending ?: return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(28.dp)).background(p.surfaceContainerHigh).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Collegare questo PC?", "Pair with this PC?"), style = textStyle(20, p.onSurface, 700))
            Text(j.optString("host").substringBefore(","), style = textStyle(15, p.primary, 600))
            Text(tr("Foto, colori e ore lavorate (Pebble) arriveranno da questo PC (phonedash).", "Photos, colours and hours worked (Pebble) will come from this PC (phonedash)."),
                style = textStyle(14, p.onSurfaceVariant, 400))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Pill(Modifier.clickable { PcLink.confirmPairing(false) }, background = p.surfaceContainerHighest) { Text(tr("Annulla", "Cancel"), style = textStyle(15, p.onSurface, 600)) }
                Pill(Modifier.clickable { PcLink.confirmPairing(true) }, background = p.primary) { Text(tr("Collega", "Pair"), style = textStyle(15, p.onPrimary, 600)) }
            }
        }
    }
}

/**
 * Greyed-out options: taps and sideways drags (buttons, sliders) are swallowed, but vertical moves pass
 * through so the settings list still scrolls when the finger starts on a grey area.
 */
private fun Modifier.inert() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            e.changes.forEach { c ->
                val d = c.position - c.previousPosition
                val sideways = kotlin.math.abs(d.x) > kotlin.math.abs(d.y)
                if (c.pressed != c.previousPressed || (c.pressed && sideways)) c.consume()
            }
        }
    }
}

private fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
