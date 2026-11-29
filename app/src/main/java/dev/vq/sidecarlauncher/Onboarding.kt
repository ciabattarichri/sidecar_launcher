package dev.vq.sidecarlauncher

// First-run tour: a few swipeable cards that show the gestures, let you pick widgets (with a live
// sketch), bars and colours, introduce landscape (desk / car / kitchen) and end on "pinch for settings".
// Skippable; Settings → System → Launcher tour shows it again. Every choice applies live.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Tour pages; an update starts with "What's new" (see [CHANGES]). */
private val TOUR = listOf("welcome", "gestures", "widgets", "layout", "look", "landscape", "permissions", "ready")

/** Sketches shrink in landscape, where the card is low. */
private val LocalSketch = compositionLocalOf { 1f }

@Composable
fun Onboarding() {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    if (cfg.setupVersion >= LauncherConfig.SETUP_VERSION) return
    // Seen before (an update): "What's new" first, with everything since the version last seen.
    val seen = remember { cfg.setupVersion }
    // Every release after the last one whose tour this user saw (none on a first install).
    val news = remember {
        if (seen <= 0) emptyList()
        else CHANGELOG.drop(CHANGELOG.indexOfLast { (it.tour ?: 0) in 1..seen } + 1).flatMap { it.items }
    }
    val pages = remember { (if (news.isNotEmpty()) listOf("new") else emptyList()) + TOUR }
    val pager = rememberPagerState { pages.size }
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    fun done() = Settings.update { it.copy(setupVersion = LauncherConfig.SETUP_VERSION) }
    androidx.activity.compose.BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(16.dp).widthIn(max = if (landscape) 820.dp else 560.dp).fillMaxHeight(0.94f).clip(RoundedCornerShape(32.dp)).background(p.surfaceContainer),
        ) {
            CompositionLocalProvider(LocalSketch provides if (landscape) 0.62f else 1f) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (pages[page]) {
                        "new" -> WhatsNewPage(news)
                        "welcome" -> WelcomePage()
                        "gestures" -> GesturesPage()
                        "widgets" -> WidgetsPage(cfg)
                        "layout" -> LayoutPage(cfg)
                        "look" -> LookPage(cfg)
                        "landscape" -> LandscapePage(cfg)
                        "permissions" -> PermissionsPage()
                        else -> ReadyPage()
                    }
                }
            }
            }
            // Bottom bar: skip · dots · next / start
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                val last = pager.currentPage == pages.size - 1
                Text(if (last) "" else tr("Salta", "Skip"), style = textStyle(15, p.onSurfaceVariant, 600),
                    modifier = Modifier.clip(CircleShape).clickable(enabled = !last) { done() }.padding(horizontal = 12.dp, vertical = 8.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    repeat(pages.size) { i ->
                        val on = i == pager.currentPage
                        Box(Modifier.size(width = if (on) 18.dp else 7.dp, height = 7.dp).clip(CircleShape).background(if (on) p.primary else p.outlineVariant))
                    }
                }
                Pill(Modifier.clickable { if (last) done() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, background = p.primary) {
                    Text(if (last) tr("Inizia", "Start") else tr("Avanti", "Next"), style = textStyle(15, p.onPrimary, 700))
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, sub: String? = null) {
    val p = LocalPalette.current
    Text(text, style = textStyle(26, p.onSurface, 800))
    sub?.let { Text(it, style = textStyle(15, p.onSurfaceVariant, 400)) }
}

@Composable
private fun WhatsNewPage(news: List<Pair<String, String>>) {
    val p = LocalPalette.current
    Title(tr("Novità", "What's new"), tr("Cosa è cambiato dall'ultima volta. Poi un ripasso veloce della guida (puoi saltarlo).",
        "What changed since last time. Then a quick run through the tour (you can skip it)."))
    news.forEach { (it_, en) ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceContainerHigh).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(p.primary))
            Text(tr(it_, en), style = textStyle(15, p.onSurface, 500), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun WelcomePage() {
    val p = LocalPalette.current
    Title(tr("Benvenuto", "Welcome"), tr("Un launcher leggero, tutto in una schermata: widget, orologio e app. Ti mostro come si usa in un minuto.",
        "A light launcher, all on one screen: widgets, clock and apps. Here's how it works, in a minute."))
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneSketch(false, LauncherConfig.DEFAULT_TABS, 84.dp)
            Text(tr("Verticale\nogni giorno", "Portrait\nevery day"), style = textStyle(13, p.onSurfaceVariant, 600), textAlign = TextAlign.Center)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneSketch(true, listOf("agenda", "timer", "nav"), 84.dp)
            Text(tr("Orizzontale\nscrivania, auto, cucina", "Landscape\ndesk, car, kitchen"), style = textStyle(13, p.onSurfaceVariant, 600), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun GestureRow(icon: Char, title: String, text: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(p.primaryContainer), contentAlignment = Alignment.Center) {
            MIcon(icon, 24.dp, p.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = textStyle(16, p.onSurface, 700))
            Text(text, style = textStyle(14, p.onSurfaceVariant, 400))
        }
    }
}

@Composable
private fun GesturesPage() {
    Title(tr("I gesti", "Gestures"), tr("Niente pulsanti fissi: si fa tutto con le dita.", "No permanent buttons: it's all in your fingers."))
    GestureRow(Sym.TUNE, tr("Pizzica con due dita", "Pinch with two fingers"), tr("Ovunque: apre le impostazioni.", "Anywhere: opens the settings."))
    GestureRow(Sym.NOTIFICATIONS, tr("Scorri verso il basso", "Swipe down"), tr("Apre la tendina delle notifiche.", "Opens the notification shade."))
    GestureRow(Sym.MUSIC_NOTE, tr("Doppio tap sui widget", "Double tap the widgets"), tr("Mostra o nasconde il player musicale; compare da solo quando c'è musica.", "Shows or hides the music player; it also appears by itself when music plays."))
    GestureRow(Sym.EVENT, tr("Tieni premuto un widget", "Long press a widget"), tr("Apre l'app collegata: Calendar, Maps, Meteo… le Foto vanno a schermo intero.", "Opens its app: Calendar, Maps, Weather… Photos go full screen."))
    GestureRow(Sym.PIN, tr("Scorri un'app di lato", "Swipe an app sideways"), tr("A destra la fissi in cima, a sinistra la nascondi.", "Right pins it on top, left hides it."))
    GestureRow(Sym.EDIT, tr("Tieni premuta un'app", "Long press an app"), tr("Info app, oppure un menu per rinominarla o disinstallarla (Impostazioni → App).", "App info, or a menu to rename or uninstall it (Settings → Apps)."))
}

@Composable
private fun WidgetsPage(cfg: LauncherConfig) {
    val p = LocalPalette.current
    Title(tr("I tuoi widget", "Your widgets"), tr("Scegli cosa vedere in alto. Si scorrono di lato; l'ordine si cambia nelle impostazioni.",
        "Pick what to see at the top. Swipe between them; reorder them in the settings."))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PhoneSketch(false, cfg.tabs, 96.dp) }
    LauncherConfig.ALL_TABS.forEach { k ->
        val on = k in cfg.tabs
        val (icon, _) = TAB_INFO.getValue(k)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) p.primaryContainer else p.surfaceContainerHigh)
                .clickable { Settings.update { c -> c.copy(tabs = if (on) c.tabs - k else c.tabs + k) } }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MIcon(icon, 22.dp, if (on) p.onPrimaryContainer else p.onSurfaceVariant, filled = on)
            Text(tabName(k), style = textStyle(15, if (on) p.onPrimaryContainer else p.onSurface, 600), modifier = Modifier.weight(1f))
            Text(if (on) "✓" else "", style = textStyle(16, p.onPrimaryContainer, 800))
        }
    }
    if (cfg.tabs.isEmpty()) Hint(tr("Senza widget l'orologio va in alto, grande.", "With no widgets the clock moves to the top, big."))
    Choice(tr("Le app, in verticale", "Apps, in portrait"), listOf(tr("Lista completa", "Full list"), tr("Fissate + tutte le app", "Pinned + all apps")),
        if (cfg.appListMode == "pinned") 1 else 0) { i -> Settings.update { it.copy(appListMode = if (i == 1) "pinned" else "list") } }
}

@Composable
private fun LayoutPage(cfg: LauncherConfig) {
    Title(tr("Disposizione", "Layout"), tr("Tieni premuto un pezzo e trascinalo dove lo vuoi; in «Nascosti» per toglierlo. Si cambia quando vuoi in Impostazioni → Disposizione.",
        "Long press a piece and drag it where you want it; into «Hidden» to remove it. Change it any time in Settings → Layout."))
    LayoutEditor(cfg, landscape = false)
}

@Composable
private fun LookPage(cfg: LauncherConfig) {
    Title(tr("Barre e colori", "Bars and colours"), tr("Puoi cambiare tutto quando vuoi in Impostazioni → Aspetto.", "Change any of it later in Settings → Look."))
    Choice(tr("Colori", "Colours"), listOf(tr("Dallo sfondo del telefono", "From the phone's wallpaper"), "Palette"),
        if (cfg.palette == "dms" || cfg.palette == "seed") 1 else 0) { i -> Settings.update { it.copy(palette = if (i == 1) "seed" else "dynamic") } }
    if (cfg.palette == "dms" || cfg.palette == "seed") PalettePicker(cfg)
    Choice(tr("Sfondo", "Background"), listOf(tr("Nero (risparmia batteria)", "Black (saves battery)"), tr("Scuro tenue", "Soft dark")),
        if (cfg.background == "surface") 1 else 0) { i -> Settings.update { it.copy(background = if (i == 1) "surface" else "black") } }
    StatusBarGroup(cfg)
    NavBarChoice(cfg)
}

@Composable
private fun LandscapePage(cfg: LauncherConfig) {
    val p = LocalPalette.current
    Title(tr("Giralo in orizzontale", "Turn it sideways"), tr("Con la rotazione automatica attiva il launcher cambia disposizione: widget al centro, app fissate sulla destra, tutte le app con un gesto.",
        "With auto-rotate on the layout changes: widgets in the middle, pinned apps on the right, all apps one gesture away."))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PhoneSketch(true, cfg.tabsFor(true), 96.dp) }
    GestureRow(Sym.CALENDAR, tr("Scrivania e comodino", "Desk and bedside"), tr("In carica e senza tocchi: orologio grande o foto (Standby).", "Charging and untouched: big clock or photos (Standby)."))
    GestureRow(Sym.NAVIGATION, tr("In auto", "In the car"), tr("Il widget Navigazione mostra le indicazioni di Maps in grande.", "The Navigation widget shows Maps directions, big."))
    GestureRow(Sym.TIMER, tr("In cucina", "In the kitchen"), tr("Il widget Timer: gira la rotella e via, lo schermo resta acceso.", "The Timer widget: turn the dial and go, the screen stays on."))
    val extra = listOf("timer", "nav")
    val land = cfg.tabsFor(true)
    val hasExtra = extra.all { it in land }
    Choice(tr("Timer e Navigazione in orizzontale", "Timer and Navigation in landscape"), listOf(tr("Aggiungi", "Add"), tr("No", "No")), if (hasExtra) 0 else 1) { i ->
        Settings.update { c ->
            val base = c.tabsLandscape ?: c.tabs
            c.copy(tabsLandscape = if (i == 0) base + extra.filter { it !in base } else base - extra.toSet())
        }
    }
    val modes = listOf("off", "clock", "photos")
    Choice("Standby", listOf("Off", tr("Orologio grande", "Big clock"), tr("Foto", "Photos")), modes.indexOf(cfg.standby).coerceAtLeast(0)) { i ->
        Settings.update { it.copy(standby = modes[i]) }
    }
    Text(tr("Per vederlo subito: attiva la rotazione automatica dalle impostazioni rapide.", "To try it now: turn on auto-rotate in quick settings."),
        style = textStyle(13, p.onSurfaceVariant, 400))
}

/** Notification access, explained; never forced: skipping just says what won't work. */
@Composable
private fun PermissionsPage() {
    val p = LocalPalette.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val resumed by AppState.resumed.collectAsState()
    // Re-checked whenever you come back from the system settings.
    val granted = remember(resumed) { androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    Title(tr("Notifiche e musica", "Notifications and music"), tr("Per il player, le notifiche e le indicazioni di Maps il launcher deve poter leggere le notifiche. Restano sul telefono, non vanno da nessuna parte.",
        "For the player, notifications and Maps directions the launcher needs to read notifications. They stay on the phone and go nowhere."))
    if (granted) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.primaryContainer).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("✓", style = textStyle(20, p.onPrimaryContainer, 800))
        Text(tr("Accesso già attivo, tutto a posto.", "Access is on, all good."), style = textStyle(15, p.onPrimaryContainer, 600))
    } else {
        GestureRow(Sym.SETTINGS, tr("1 · Sblocca l'impostazione", "1 · Unlock the setting"),
            tr("Se l'hai installato da un file APK, Android la blocca: nelle info dell'app tocca ⋮ in alto a destra → «Consenti impostazioni con restrizioni».",
                "Installed from an APK file? Android locks it: in the app info tap ⋮ top right → «Allow restricted settings»."))
        Pill(Modifier.clickable {
            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, background = p.surfaceContainerHigh) { Text(tr("Apri le info dell'app", "Open app info"), style = textStyle(15, p.onSurface, 600)) }
        GestureRow(Sym.NOTIFICATIONS, tr("2 · Attiva l'accesso", "2 · Turn access on"), tr("Accesso alle notifiche → Sidecar Launcher → attiva.", "Notification access → Sidecar Launcher → on."))
        Pill(Modifier.clickable {
            val cn = android.content.ComponentName(ctx, PhoneListener::class.java).flattenToString()
            runCatching {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }, background = p.primary) { Text(tr("Apri accesso notifiche", "Open notification access"), style = textStyle(15, p.onPrimary, 600)) }
        Text(tr("Puoi anche saltarlo: il launcher funziona lo stesso, ma senza player musicale, senza notifiche (barra di stato e widget) e senza indicazioni di Maps. Lo attivi quando vuoi da Impostazioni → Sistema.",
            "You can skip it: the launcher still works, but without the music player, notifications (status bar and widget) or Maps directions. Turn it on any time from Settings → System."),
            style = textStyle(13, p.onSurfaceVariant, 400))
    }
}

@Composable
private fun ReadyPage() {
    val p = LocalPalette.current
    Title(tr("Tutto pronto", "All set"))
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(110.dp).clip(CircleShape).background(p.primaryContainer), contentAlignment = Alignment.Center) {
            MIcon(Sym.TUNE, 54.dp, p.onPrimaryContainer)
        }
    }
    Text(tr("Ricorda: pizzica con due dita per le impostazioni. Lì trovi anche Casa (Google Home o Home Assistant), calendari, foto, nomi e icone delle app.",
        "Remember: pinch with two fingers for the settings. You'll also find Home (Google Home or Home Assistant), calendars, photos, app names and icons there."),
        style = textStyle(16, p.onSurface, 500), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(tr("Per rivedere questa guida: Impostazioni → Sistema → Guida al launcher.", "To see this tour again: Settings → System → Launcher tour."),
        style = textStyle(13, p.onSurfaceVariant, 400), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

/** Tiny phone drawing of the layout, with the chosen widget tabs as icons (live preview). */
@Composable
private fun PhoneSketch(landscape: Boolean, tabs: List<String>, short: Dp) {
    val p = LocalPalette.current
    val scale = LocalSketch.current
    val long = short * 2.1f * scale
    @Suppress("NAME_SHADOWING") val short = short * scale
    val block = Modifier.clip(RoundedCornerShape(6.dp)).background(p.surfaceContainerHigh)
    Box(
        Modifier.size(if (landscape) long else short, if (landscape) short else long).clip(RoundedCornerShape(14.dp))
            .background(Color.Black).border(2.dp, p.outlineVariant, RoundedCornerShape(14.dp)).padding(6.dp),
    ) {
        @Composable
        fun TabsBlock(m: Modifier) = Column(m.then(block).padding(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                tabs.take(7).forEach { k -> TAB_INFO[k]?.let { MIcon(it.first, 9.dp, p.primary) } }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(0.34f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("12:30", style = textStyle(13, p.onSurface, 800).copy(fontFamily = ClockFont))
                Box(Modifier.fillMaxWidth().weight(1f).then(block))
            }
            TabsBlock(Modifier.weight(0.52f).fillMaxHeight())
            Box(Modifier.weight(0.14f).fillMaxHeight().then(block))
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (tabs.isNotEmpty()) TabsBlock(Modifier.fillMaxWidth().weight(1f))
            else Text("12:30", style = textStyle(20, p.onSurface, 800).copy(fontFamily = ClockFont), modifier = Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(0.44f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    if (tabs.isNotEmpty()) {
                        Text("12", style = textStyle(16, p.onSurface, 800).copy(fontFamily = ClockFont))
                        Text("30", style = textStyle(16, p.primary, 800).copy(fontFamily = ClockFont))
                    }
                }
                Column(Modifier.weight(0.56f).fillMaxHeight().then(block).padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(6) { Box(Modifier.fillMaxWidth(0.8f).height(3.dp).clip(CircleShape).background(p.outlineVariant)) }
                }
            }
        }
    }
}
