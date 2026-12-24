package dev.vq.sidecarlauncher

// "App widgets" tab: real Android home-screen widgets of other apps (Google Tasks, Keep, Todoist…),
// hosted the official way (AppWidgetHost). They draw themselves; the launcher only frames them.

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow

object AppWidgets {
    private const val HOST_ID = 7041
    const val REQ_CONFIGURE = 7042
    lateinit var host: AppWidgetHost
    lateinit var manager: AppWidgetManager
    /** Picker overlay open. */
    val picking = MutableStateFlow(false)
    /** Edit mode (arrows / delete on each widget), turned on by a long press on the Widgets tab pill. */
    val editing = MutableStateFlow(false)
    /** Widget waiting for its configuration screen to answer. */
    private var configuring: Int? = null

    fun init(ctx: Context) {
        if (::host.isInitialized) return
        val app = ctx.applicationContext
        manager = AppWidgetManager.getInstance(app)
        host = AppWidgetHost(app, HOST_ID)
    }

    // Widgets only update while the home is visible (battery).
    fun start() = runCatching { host.startListening() }
    fun stop() = runCatching { host.stopListening() }

    fun providers(ctx: Context): List<AppWidgetProviderInfo> {
        val pm = ctx.packageManager
        return manager.installedProviders.sortedWith(compareBy({ appLabel(ctx, it).lowercase() }, { it.loadLabel(pm).lowercase() }))
    }

    fun appLabel(ctx: Context, info: AppWidgetProviderInfo) = runCatching {
        ctx.packageManager.run { getApplicationLabel(getApplicationInfo(info.provider.packageName, 0)).toString() }
    }.getOrDefault(info.provider.packageName)

    fun add(id: Int) = Settings.update { it.copy(appWidgets = it.appWidgets - id + id) }

    fun remove(id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
        Settings.update { it.copy(appWidgets = it.appWidgets - id, appWidgetHeights = it.appWidgetHeights - id) }
    }

    /** Taller / shorter, in steps, between a compact minimum and the whole tab. */
    fun resize(id: Int, currentDp: Int, delta: Int, maxDp: Int) = Settings.update { c ->
        c.copy(appWidgetHeights = c.appWidgetHeights + (id to (currentDp + delta).coerceIn(72, maxOf(72, maxDp))))
    }

    fun move(id: Int, delta: Int) = Settings.update { c ->
        val l = c.appWidgets.toMutableList(); val i = l.indexOf(id); val j = i + delta
        if (i < 0 || j !in l.indices) c else c.copy(appWidgets = l.apply { add(j, removeAt(i)) })
    }

    /** After binding: the widget's own setup screen if it needs one, otherwise straight in. */
    fun configureOrAdd(activity: android.app.Activity, id: Int) {
        val info = manager.getAppWidgetInfo(id) ?: return remove(id)
        val needsSetup = info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0
        if (!needsSetup) { add(id); return }
        configuring = id
        runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQ_CONFIGURE, null) }
            .onFailure { configuring = null; add(id) }
    }

    /** From MainActivity.onActivityResult. */
    fun onConfigured(ok: Boolean) {
        val id = configuring ?: return
        configuring = null
        if (ok) add(id) else runCatching { host.deleteAppWidgetId(id) }
    }
}

/** The tab: hosted widgets (one fills the tab; several stack and scroll); long press its tab pill to edit. */
@Composable
fun AppWidgetsPage(modifier: Modifier) {
    val p = LocalPalette.current
    val cfg by Settings.state.collectAsState()
    val editing by AppWidgets.editing.collectAsState()
    val ids = cfg.appWidgets
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ids.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Text(tr("Qui puoi mettere i widget delle tue app: Google Tasks, Keep, Todoist, il meteo…", "Put your apps' widgets here: Google Tasks, Keep, Todoist, weather…"),
                    style = textStyle(15, p.onSurfaceVariant, 400), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
                Pill(Modifier.clickable { AppWidgets.picking.value = true }, background = p.primary) {
                    MIcon(Sym.ADD, 18.dp, p.onPrimary)
                    Text(tr("Aggiungi un widget", "Add a widget"), style = textStyle(15, p.onPrimary, 600))
                }
            }
            return@Column
        }
        // Edit mode (long press on the Widgets pill): add and done on top, the per-widget buttons below.
        if (editing) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Pill(Modifier.noDoubleTap().clickable { AppWidgets.picking.value = true }, background = p.surfaceContainerHigh,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                MIcon(Sym.ADD, 16.dp, p.primary)
                Text(tr("Aggiungi", "Add"), style = textStyle(14, p.onSurface, 600))
            }
            Pill(Modifier.noDoubleTap().clickable { AppWidgets.editing.value = false }, background = p.primary,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                Text(tr("Fatto", "Done"), style = textStyle(14, p.onPrimary, 600))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val one = ids.size == 1
            // Never below the 72 dp minimum: while the home relayouts (keyboard, rotation, drawer) the tab can be
            // momentarily 0 dp tall, and coerceIn(72.dp, 0.dp) crashed the launcher (0.6.4).
            val h = maxHeight.coerceAtLeast(72.dp)
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = !one) {
                items(ids, key = { it }) { id ->
                    val info = remember(id) { AppWidgets.manager.getAppWidgetInfo(id) }
                    // Several: the height you chose, else its own minimum (at least a third of the tab).
                    val auto = maxOf(h / 3, with(LocalDensity.current) { (info?.minHeight ?: 0).toDp() })
                    val height = if (one) h else (cfg.appWidgetHeights[id]?.dp ?: auto).coerceIn(72.dp, h)
                    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(20.dp))) {
                        if (info == null) Text(tr("Widget non più disponibile", "Widget no longer available"), style = textStyle(14, p.onSurfaceVariant, 400), modifier = Modifier.align(Alignment.Center))
                        else HostedWidget(id, info, Modifier.fillMaxSize())
                        if (editing || info == null) Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (ids.size > 1) {
                                // Height: − / + in 48 dp steps (one widget alone always fills the tab).
                                EditButton(Sym.REMOVE) { AppWidgets.resize(id, height.value.toInt(), -48, h.value.toInt()) }
                                EditButton(Sym.ADD) { AppWidgets.resize(id, height.value.toInt(), 48, h.value.toInt()) }
                                EditButton(Sym.ARROW_UP) { AppWidgets.move(id, -1) }
                                EditButton(Sym.ARROW_DOWN) { AppWidgets.move(id, 1) }
                            }
                            EditButton(Sym.DELETE) { AppWidgets.remove(id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditButton(sym: Char, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(34.dp).clip(CircleShape).background(p.surfaceContainerHighest).noDoubleTap().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        MIcon(sym, 18.dp, p.onSurface)
    }
}

/** The widget's own view, told the size it has so it lays itself out for it. */
@Composable
private fun HostedWidget(id: Int, info: AppWidgetProviderInfo, modifier: Modifier) {
    val density = LocalDensity.current
    var view by remember { mutableStateOf<AppWidgetHostView?>(null) }
    AndroidView(
        factory = { c -> AppWidgets.host.createView(c, id, info).also { it.setPadding(0, 0, 0, 0); view = it } },
        modifier = modifier.onSizeChanged { s ->
            val w = with(density) { s.width.toDp().value }
            val h = with(density) { s.height.toDp().value }
            view?.updateAppWidgetSize(android.os.Bundle(), listOf(android.util.SizeF(w, h)))
        },
    )
}

/** Full-screen list of every widget the installed apps offer; picking one binds it (Android asks once). */
@Composable
fun AppWidgetPicker() {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val open by AppWidgets.picking.collectAsState()
    var pending by remember { mutableStateOf<Int?>(null) }
    val bind = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (r.resultCode == android.app.Activity.RESULT_OK) (ctx as? android.app.Activity)?.let { AppWidgets.configureOrAdd(it, id) }
        else runCatching { AppWidgets.host.deleteAppWidgetId(id) }
    }
    if (!open) return
    androidx.activity.compose.BackHandler { AppWidgets.picking.value = false }
    val providers = remember { AppWidgets.providers(ctx) }
    fun pick(info: AppWidgetProviderInfo) {
        AppWidgets.picking.value = false
        val id = AppWidgets.host.allocateAppWidgetId()
        val opts = android.os.Bundle()
        if (AppWidgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, opts)) {
            (ctx as? android.app.Activity)?.let { AppWidgets.configureOrAdd(it, id) }
        } else {
            // Android's own "Allow Sidecar to create widgets?" dialog.
            pending = id
            bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile))
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).clickable(remember { MutableInteractionSource() }, indication = null) { AppWidgets.picking.value = false }
        .windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(16.dp).widthIn(max = 620.dp).fillMaxHeight(0.9f).clip(RoundedCornerShape(28.dp)).background(p.surfaceContainer)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Scegli un widget", "Pick a widget"), style = textStyle(20, p.onSurface, 700), modifier = Modifier.weight(1f))
                Box(Modifier.size(36.dp).clip(CircleShape).background(p.surfaceContainerHigh).clickable { AppWidgets.picking.value = false }, contentAlignment = Alignment.Center) {
                    MIcon(Sym.CLOSE, 20.dp, p.onSurface)
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(providers, key = { it.provider.flattenToString() + it.profile.hashCode() }) { info ->
                    val icon by produceState<android.graphics.Bitmap?>(null, info) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { info.loadIcon(ctx, ctx.resources.displayMetrics.densityDpi)?.toBitmap(96, 96) }.getOrNull()
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceContainerHigh).clickable { pick(info) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp)) { icon?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
                        Column(Modifier.weight(1f)) {
                            Text(info.loadLabel(ctx.packageManager), style = textStyle(15, p.onSurface, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(AppWidgets.appLabel(ctx, info), style = textStyle(13, p.onSurfaceVariant, 400), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
