package dev.vq.sidecarlauncher

// Widgets added with the landscape layout: Timer (kitchen), Navigation (car), Standby (desk / bedside).

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private fun Int.sp() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

// ---- Battery (shared: standby, keep-screen-on) ---------------------------------------------------

object Battery {
    val charging = MutableStateFlow(false)
    val level = MutableStateFlow(-1)
    private var registered = false

    fun init(ctx: Context) {
        if (registered) return
        registered = true
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val l = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val sc = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
                level.value = if (l >= 0 && sc > 0) l * 100 / sc else -1
                charging.value = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
        }
        val app = ctx.applicationContext
        app.registerReceiver(r, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { r.onReceive(app, it) }
    }
}

// ---- Timers ------------------------------------------------------------------------------------
// The Clock app runs (and rings) the timers: reliable even with the phone locked, no alarm permissions,
// no background service. The launcher keeps a copy to show big countdowns.

data class KTimer(val id: Long, val label: String, val durationMs: Long, val endAt: Long)

object Timers {
    val list = MutableStateFlow<List<KTimer>>(emptyList())
    private lateinit var sp: android.content.SharedPreferences

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("timers", Context.MODE_PRIVATE)
        list.value = runCatching {
            val a = JSONArray(sp.getString("list", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map { KTimer(it.getLong("id"), it.getString("label"), it.getLong("d"), it.getLong("end")) }
        }.getOrDefault(emptyList())
        prune()
    }

    private fun save() {
        sp.edit().putString("list", JSONArray(list.value.map { JSONObject().put("id", it.id).put("label", it.label).put("d", it.durationMs).put("end", it.endAt) }).toString()).apply()
    }

    /** Finished timers stay one minute ("Done"), then go. */
    fun prune() {
        val now = System.currentTimeMillis()
        val l = list.value.filter { now < it.endAt + 60_000 }
        if (l.size != list.value.size) { list.value = l; save() }
    }

    fun running(now: Long = System.currentTimeMillis()) = list.value.any { it.endAt > now }

    fun start(ctx: Context, seconds: Int) {
        if (seconds <= 0) return
        val label = if (seconds % 60 == 0) "${seconds / 60} min" else "%d:%02d".format(seconds / 60, seconds % 60)
        val ok = runCatching {
            ctx.startActivity(
                Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!ok) return
        val now = System.currentTimeMillis()
        list.value = (list.value + KTimer(now, label, seconds * 1000L, now + seconds * 1000L)).sortedBy { it.endAt }
        save()
    }

    /** Pause / stop / ring live in the Clock app. */
    fun openClock(ctx: Context) {
        runCatching { ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Intents.clock(ctx) }
    }

    fun forget(id: Long) { list.value = list.value.filter { it.id != id }; save() }
}

private fun mmss(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Timer tab: a dial (drag round to pick minutes, tap the centre to start), quick presets, running timers. */
@Composable
fun TimerPage(modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val timers by Timers.list.collectAsState()
    var minutes by remember { mutableIntStateOf(5) }
    // 1 s tick only while this tab is on screen and something runs.
    val now by produceState(System.currentTimeMillis(), timers) {
        while (true) {
            value = System.currentTimeMillis()
            Timers.prune()
            delay(if (timers.isEmpty()) 30_000 else 1_000 - System.currentTimeMillis() % 1_000)
        }
    }
    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight * 1.3f
        val dialSize = (if (wide) maxHeight else minOf(maxHeight * 0.55f, maxWidth * 0.7f)).coerceAtMost(240.dp)
        @Composable
        fun Controls(m: Modifier) = Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 3, 5, 10, 15, 30).forEach { m ->
                    Pill(Modifier.noDoubleTap().clickable { Timers.start(ctx, m * 60) }, background = p.surfaceContainerHigh, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                        Text("$m min", style = textStyle(15, p.onSurface, 600))
                    }
                }
            }
            if (timers.isEmpty()) Text(tr("Gira la rotella e tocca il centro, o scegli un tempo. Suona l'app Orologio.",
                "Turn the dial and tap the centre, or pick a time. The Clock app rings."), style = textStyle(14, p.onSurfaceVariant, 400))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(timers, key = { it.id }) { t -> TimerRow(t, now) }
            }
            if (timers.any { it.endAt > now }) Text(tr("Pausa e stop si fanno nell'Orologio: tocca il timer, o ✕ per toglierlo e fermarlo lì.",
                "Pause and stop happen in the Clock app: tap the timer, or ✕ to remove it and stop it there."), style = textStyle(12, p.onSurfaceVariant, 400))
        }
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Dial(minutes, { minutes = it }, { Timers.start(ctx, minutes * 60) }, Modifier.size(dialSize))
            Controls(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Dial(minutes, { minutes = it }, { Timers.start(ctx, minutes * 60) }, Modifier.size(dialSize))
            Controls(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@Composable
private fun TimerRow(t: KTimer, now: Long) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val left = t.endAt - now
    val done = left <= 0
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (done) p.primaryContainer else p.surfaceContainerHigh)
            .noDoubleTap().clickable { Timers.openClock(ctx) }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val frac = if (done) 1f else 1f - left.toFloat() / t.durationMs
        val track = p.surfaceContainerHighest
        val arc = p.primary
        Canvas(Modifier.size(34.dp)) {
            val w = 5.dp.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(w))
            drawArc(arc, -90f, 360f * frac, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(if (done) tr("Finito", "Done") else mmss(left), style = textStyle(30, if (done) p.onPrimaryContainer else p.onSurface, 700).copy(fontFamily = ClockFont))
        Text(t.label, style = textStyle(14, p.onSurfaceVariant, 500), modifier = Modifier.weight(1f), maxLines = 1)
        // Other apps can't stop the Clock's timers: ✕ drops it here and opens the Clock's timers to stop it there.
        Box(Modifier.size(30.dp).clip(CircleShape).noDoubleTap().clickable { Timers.forget(t.id); if (!done) Timers.openClock(ctx) }, contentAlignment = Alignment.Center) {
            MIcon(Sym.CLOSE, 18.dp, p.onSurfaceVariant)
        }
    }
}

/** Round dial, 1–60 minutes: drag around the ring; the centre starts the timer. */
@Composable
private fun Dial(minutes: Int, onChange: (Int) -> Unit, onStart: () -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val track = p.surfaceContainerHigh
    val arc = p.primary
    val knob = p.onPrimary
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun pick(o: Offset) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = (o - c).getDistance()
                    if (r < minOf(size.width, size.height) * 0.28f) return // centre = start button
                    var a = Math.toDegrees(atan2((o.x - c.x).toDouble(), (c.y - o.y).toDouble()))
                    if (a < 0) a += 360.0
                    onChange((a / 6.0).roundToInt().coerceIn(1, 60))
                }
                pick(down.position)
                while (true) {
                    val e = awaitPointerEvent()
                    val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    pick(ch.position); ch.consume()
                }
            }
        }) {
            val w = size.minDimension * 0.09f
            val r = size.minDimension / 2f - w
            val tl = Offset(center.x - r, center.y - r)
            drawArc(track, 0f, 360f, false, tl, Size(r * 2, r * 2), style = Stroke(w))
            val sweep = minutes * 6f
            drawArc(arc, -90f, sweep, false, tl, Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
            val rad = Math.toRadians((sweep - 90).toDouble())
            drawCircle(knob, w * 0.32f, Offset(center.x + r * cos(rad).toFloat(), center.y + r * sin(rad).toFloat()))
        }
        Column(
            Modifier.fillMaxSize(0.52f).clip(CircleShape).background(p.primaryContainer).noDoubleTap().clickable(onClick = onStart),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text("$minutes", style = textStyle(40, p.onPrimaryContainer, 800).copy(fontFamily = ClockFont, lineHeight = 42.sp()))
            Text(tr("min · Avvia", "min · Start"), style = textStyle(12, p.onPrimaryContainer, 600))
        }
    }
}

// ---- Navigation --------------------------------------------------------------------------------

/** Turn-by-turn from the Maps/Waze notification: big arrow, distance, street, ETA. Tap = back to Maps. */
@Composable
fun NavPage(modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val nav by PhoneListener.navigation.collectAsState()
    val n = nav
    if (n == null) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            MIcon(Sym.NAVIGATION, 44.dp, p.primary, filled = true)
            Text(tr("Nessuna navigazione in corso", "No navigation running"), style = textStyle(17, p.onSurface, 600))
            Text(tr("Avvia la navigazione in Maps: qui compaiono le indicazioni. Tornando alla home Maps resta anche in una finestrella.",
                "Start navigating in Maps: directions show up here. Back on the home screen Maps also stays in a small window."),
                style = textStyle(14, p.onSurfaceVariant, 400), textAlign = TextAlign.Center)
            Pill(Modifier.noDoubleTap().clickable { Intents.openFor(ctx, "nav", Settings.state.value) }, background = p.primary) {
                MIcon(Sym.NAVIGATION, 18.dp, p.onPrimary, filled = true)
                Text(tr("Apri Maps", "Open Maps"), style = textStyle(15, p.onPrimary, 600))
            }
        }
        return
    }
    val arrow by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, n.icon) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                n.icon?.loadDrawable(ctx)?.let { d ->
                    val px = 256
                    val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, px, px); d.draw(android.graphics.Canvas(b)); b.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).clickable {
            if (!PhoneListener.send(ctx, n.intent)) Intents.openFor(ctx, "nav", Settings.state.value)
        },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.size(120.dp).clip(RoundedCornerShape(28.dp)).background(p.primaryContainer), contentAlignment = Alignment.Center) {
            val a = arrow
            if (a != null) Image(a, null, Modifier.size(96.dp)) else MIcon(Sym.NAVIGATION, 64.dp, p.onPrimaryContainer, filled = true)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(n.title, style = textStyle(30, p.onSurface, 700), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (n.text.isNotBlank()) Text(n.text, style = textStyle(19, p.onSurface, 500), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (n.sub.isNotBlank()) Text(n.sub, style = textStyle(16, p.primary, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Standby -----------------------------------------------------------------------------------

object Standby {
    val lastTouch = MutableStateFlow(System.currentTimeMillis())
    val active = MutableStateFlow(false)
    /** Night: very low brightness (applied by MainActivity). */
    val dim = MutableStateFlow(false)
    fun touched() { lastTouch.value = System.currentTimeMillis(); active.value = false }
}

/** Landscape + charging + untouched for a while: big clock (or the photo frame); a tap goes back. */
@Composable
fun StandbyLayer(now: LocalDateTime, weather: Weather?, agenda: List<CalEvent>, landscape: Boolean, track: NowPlaying?) {
    val cfg by Settings.state.collectAsState()
    val charging by Battery.charging.collectAsState()
    val resumed by AppState.resumed.collectAsState()
    val touch by Standby.lastTouch.collectAsState()
    val active by Standby.active.collectAsState()
    // Never over turn-by-turn navigation (car) or a running timer (kitchen): those screens matter more.
    val navigating = PhoneListener.navigation.collectAsState().value != null
    val timers by Timers.list.collectAsState()
    val timerRunning = timers.isNotEmpty() && Timers.running()
    LaunchedEffect(cfg.standby, cfg.standbyDelaySec, cfg.standbyOnBattery, charging, landscape, resumed, touch, navigating, timerRunning) {
        Standby.active.value = false
        if (cfg.standby != "off" && (charging || cfg.standbyOnBattery) && landscape && resumed && !navigating && !timerRunning) {
            delay(cfg.standbyDelaySec * 1000L)
            Standby.active.value = true
        }
    }
    val night = now.hour >= 22 || now.hour < 7
    LaunchedEffect(active, night) { Standby.dim.value = active && night }
    if (!active) return
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { Standby.touched() } }) {
        if (cfg.standby == "photos" && !night) {
            PhotoPage(Modifier.fillMaxSize(), fullscreen = true)
            FrameOverlay(now, weather, track?.takeIf { it.playing }, cfg)
        } else StandbyClock(now, weather, agenda, night)
    }
}

@Composable
private fun StandbyClock(now: LocalDateTime, weather: Weather?, agenda: List<CalEvent>, night: Boolean) {
    val p = LocalPalette.current
    // At night everything dims (the screen is also turned almost all the way down).
    val main = if (night) p.onSurfaceVariant.copy(alpha = 0.6f) else p.onSurface
    val accent = if (night) p.primary.copy(alpha = 0.5f) else p.primary
    val level by Battery.level.collectAsState()
    val plugged by Battery.charging.collectAsState()
    Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicText(
            now.format(DateTimeFormatter.ofPattern("HH:mm")),
            style = textStyle(190, main, 800).copy(fontFamily = ClockFont),
            maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 60.sp(), maxFontSize = 220.sp(), stepSize = 4.sp()),
            modifier = Modifier.weight(1.4f),
        )
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(now.format(DateTimeFormatter.ofPattern(if (I18n.en) "EEEE, MMMM d" else "EEEE d MMMM", I18n.locale)).replaceFirstChar { it.uppercase() },
                style = textStyle(24, main, 600))
            weather?.let { w ->
                val (icon, label) = WeatherRepo.describe(w.code, w.isDay)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MIcon(icon, 30.dp, accent, filled = true)
                    Text("${w.temperature.roundToInt()}° $label", style = textStyle(20, main, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            agenda.firstOrNull { it.allDay || it.end.isAfter(now) }?.let { e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MIcon(Sym.EVENT, 26.dp, accent)
                    Text((if (e.allDay) "" else e.start.format(DateTimeFormatter.ofPattern("HH:mm")) + "  ") + e.title,
                        style = textStyle(18, main, 500), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (level >= 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MIcon(if (plugged) Sym.BATTERY_BOLT else Sym.BATTERY, 24.dp, accent, filled = true)
                Text("$level%", style = textStyle(18, main, 600))
            }
        }
    }
}
