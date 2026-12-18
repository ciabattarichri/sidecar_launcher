package dev.vq.sidecarlauncher

// Crash log: uncaught exceptions are saved to a file; Settings → About offers a report to share (exceptions, the
// system's record of why the process ended — crash, ANR, native crash, killed for memory — and this process's
// recent log). After [PROMPT_AFTER] crashes within a day a message offers to share it, at most once per batch
// of crashes, and can be muted until the next update. Nothing leaves the phone unless the user shares it.

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Diagnostics {
    /** Crashes (java, native, ANR) within [WINDOW_MS] that bring up the message. */
    private const val PROMPT_AFTER = 2
    private const val WINDOW_MS = 24 * 3600_000L
    private lateinit var app: Context
    private val file get() = File(app.filesDir, "crash-log.txt")
    private val prefs get() = app.getSharedPreferences("diagnostics", 0)
    private fun now(ms: Long = System.currentTimeMillis()) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(ms))
    private val versionCode get() = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode }.getOrDefault(0L)

    /** Number of recent crashes when the message is due, else 0. */
    val prompt = MutableStateFlow(0)

    fun install(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                // Keep the file small: the last ~200 KB.
                if (file.length() > 200_000) file.writeText(file.readText().takeLast(100_000))
                file.appendText("=== ${now()} — thread ${t.name}\n${e.stackTraceToString()}\n")
            }
            previous?.uncaughtException(t, e)
        }
        runCatching { check() }
    }

    /** New crashes in the system's record since the last start → count them, maybe ask to share. */
    private fun check() {
        val seen = prefs.getLong("seen", 0L)
        val all = exits()
        val latest = all.maxOfOrNull { it.timestamp } ?: return
        val crashes = (prefs.getString("crashes", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toMutableList()
        if (seen != 0L) crashes += all.filter { it.timestamp > seen && it.reason in CRASHES }.map { it.timestamp }
        val cutoff = System.currentTimeMillis() - WINDOW_MS
        val kept = crashes.filter { it > cutoff }.sorted().takeLast(20)
        prefs.edit().putLong("seen", maxOf(seen, latest)).putString("crashes", kept.joinToString(",")).apply()
        // Only crashes after the last message count, so one bad day doesn't bring it up at every start.
        val pending = kept.count { it > prefs.getLong("prompted", 0L) }
        if (pending >= PROMPT_AFTER && prefs.getLong("muted_version", -1L) != versionCode) prompt.value = pending
    }

    /** Message closed (shared or not); [mute] = not again until the next update. */
    fun dismiss(mute: Boolean) {
        val e = prefs.edit().putLong("prompted", System.currentTimeMillis())
        if (mute) e.putLong("muted_version", versionCode)
        e.apply()
        prompt.value = 0
    }

    private val CRASHES = setOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)

    private fun exits(): List<ApplicationExitInfo> = runCatching {
        app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(app.packageName, 0, 15)
    }.getOrDefault(emptyList())

    private fun reasonName(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH (java)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH (native)"
        ApplicationExitInfo.REASON_ANR -> "ANR (not responding)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "reason $r"
    }

    fun report(): String = buildString {
        val pi = app.packageManager.getPackageInfo(app.packageName, 0)
        appendLine("Sidecar Launcher ${pi.versionName} (${pi.longVersionCode})")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL} — Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.DISPLAY}")
        appendLine("Report: ${now()}")
        val um = app.getSystemService(android.os.UserManager::class.java)
        appendLine("User unlocked: ${um.isUserUnlocked}; apps listed: ${Apps.list.value.size}")
        appendLine()
        appendLine("## Exceptions saved by the launcher")
        appendLine(runCatching { file.readText().takeLast(60_000) }.getOrNull()?.ifBlank { null } ?: "(none)")
        appendLine()
        appendLine("## How the launcher process ended (system record, newest first)")
        exits().forEach { e ->
            appendLine("- ${now(e.timestamp)}  ${reasonName(e.reason)}  importance=${e.importance}  ${e.description ?: ""}")
            if (e.reason == ApplicationExitInfo.REASON_ANR || e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE)
                runCatching { e.traceInputStream?.bufferedReader()?.useLines { l -> l.take(150).forEach { appendLine("    $it") } } }
        }
        appendLine()
        appendLine("## Log of this process (last 400 lines)")
        runCatching {
            val p = ProcessBuilder("logcat", "-d", "-t", "400", "--pid=${android.os.Process.myPid()}").redirectErrorStream(true).start()
            append(p.inputStream.bufferedReader().readText().takeLast(80_000))
        }.onFailure { appendLine("(logcat unavailable: $it)") }
    }

    fun share(context: Context) {
        val text = runCatching { report() }.getOrElse { "report failed: ${it.stackTraceToString()}" }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Sidecar Launcher log")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, tr("Invia il log a chi ti ha dato il launcher", "Send the log to whoever gave you the launcher"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun clear() { runCatching { file.delete() } }
}

/** "The launcher closed N times today": share the log, or close; the tick mutes it until the next update. */
@Composable
fun CrashPrompt() {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val count by Diagnostics.prompt.collectAsState()
    if (count == 0) return
    var mute by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { Diagnostics.dismiss(mute) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(28.dp)).background(p.surfaceContainerHigh).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Il launcher si è chiuso per un errore", "The launcher closed with an error"), style = textStyle(20, p.onSurface, 700))
            Text(tr("È successo $count volte nelle ultime 24 ore. Se mandi il log a chi ti ha dato il launcher, si può capire e correggere. Il log contiene solo i dati tecnici del launcher e parte solo se lo condividi tu.",
                    "It happened $count times in the last 24 hours. Sending the log to whoever gave you the launcher helps find and fix it. The log only holds the launcher's technical data and leaves the phone only if you share it."),
                style = textStyle(14, p.onSurfaceVariant, 500))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { mute = !mute }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TickBox(mute)
                Text(tr("Non mostrare più fino al prossimo aggiornamento", "Don't show again until the next update"),
                    style = textStyle(14, p.onSurface, 500), modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Pill(Modifier.clickable { Diagnostics.dismiss(mute) }, background = p.surfaceContainerHighest) {
                    Text(tr("Chiudi", "Close"), style = textStyle(15, p.onSurface, 600))
                }
                Pill(Modifier.clickable { Diagnostics.dismiss(mute); Diagnostics.share(ctx) }, background = p.primary) {
                    Text(tr("Condividi il log", "Share the log"), style = textStyle(15, p.onPrimary, 700))
                }
            }
        }
    }
}

/** Checkbox drawn by hand (the icon font is subset and has no check mark). */
@Composable
private fun TickBox(checked: Boolean) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.size(22.dp).clip(shape).then(if (checked) Modifier.background(p.primary) else Modifier.border(2.dp, p.onSurfaceVariant, shape))) {
        if (checked) androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.08f, size.height * 0.52f)
                lineTo(size.width * 0.40f, size.height * 0.82f)
                lineTo(size.width * 0.94f, size.height * 0.18f)
            }
            drawPath(path, p.onPrimary, style = Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
