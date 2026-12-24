package dev.vq.sidecarlauncher

// New release notice. At most once a day, on return home and only with a network, one small request to GitHub's
// public API (latest release of this repository: no account, no personal data, no background work or timers).
// A newer version shows a card on the home once (Download / Later) and a row in Settings → About until installed.

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val url: String)

object Updates {
    private const val API = "https://api.github.com/repos/ciabattarichri/sidecar_launcher/releases/latest"
    private const val EVERY_MS = 24 * 3600_000L
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("updates", 0)
    @Volatile private var running = false

    /** A release newer than this build (null = up to date or unknown). */
    val available = MutableStateFlow<UpdateInfo?>(null)
    /** The home card for [available], until Download or Later. */
    val showCard = MutableStateFlow(false)

    private val current get() = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        publish() // what the last check found, without asking again
    }

    /** Manual check (Settings → About): "checking" / "latest" / "new" / "error"; null = not asked yet. */
    val manual = MutableStateFlow<String?>(null)

    /** On return home: asks GitHub only if enabled, online and the last check is a day old. */
    fun maybeCheck() {
        if (!::app.isInitialized || !Settings.state.value.checkUpdates) return
        if (System.currentTimeMillis() - prefs.getLong("checked", 0L) < EVERY_MS) return
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        if (cm?.activeNetwork == null) return
        start(manualCheck = false)
    }

    /** "Check now": right away, whatever the setting and the last check. */
    fun checkNow() {
        if (!::app.isInitialized) return
        manual.value = "checking"
        start(manualCheck = true)
    }

    private fun start(manualCheck: Boolean) {
        if (running) return
        running = true
        Thread({
            val ok = try { fetch() } catch (_: Exception) { false } finally { running = false }
            if (manualCheck) manual.value = if (!ok) "error" else if (available.value != null) "new" else "latest"
        }, "update-check").apply { isDaemon = true; start() }
    }

    /** true when GitHub answered. */
    private fun fetch(): Boolean {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000; c.readTimeout = 8_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "SidecarLauncher")
            if (c.responseCode != 200) return false
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = j.optString("tag_name").removePrefix("v")
            // The APK itself when attached (the browser downloads it, one tap to install), else the release page.
            val assets = j.optJSONArray("assets")
            val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
            prefs.edit().putLong("checked", System.currentTimeMillis())
                .putString("latest", tag).putString("url", apk ?: j.optString("html_url")).apply()
            publish()
            return true
        } finally { c.disconnect() }
    }

    private fun publish() {
        val tag = prefs.getString("latest", null) ?: return
        val url = prefs.getString("url", null) ?: return
        if (!newer(tag, current)) { available.value = null; showCard.value = false; return }
        available.value = UpdateInfo(tag, url)
        showCard.value = Settings.state.value.checkUpdates && prefs.getString("dismissed", null) != tag
    }

    /** "0.6.10" > "0.6.9"; suffixes like "-log" ignored. */
    fun newer(a: String, b: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    fun open(context: Context) {
        val u = available.value ?: return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Card closed (downloaded or "later"): not shown again for this version. */
    fun dismissCard() {
        available.value?.let { prefs.edit().putString("dismissed", it.version).apply() }
        showCard.value = false
    }
}

/** Small card at the bottom of the home, no scrim: the home stays usable. */
@Composable
fun UpdateCard() {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val show by Updates.showCard.collectAsState()
    val u = Updates.available.collectAsState().value
    if (!show || u == null) return
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.surfaceContainerHigh).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Sidecar Launcher ${u.version} disponibile", "Sidecar Launcher ${u.version} available"), style = textStyle(17, p.onSurface, 700))
            Text(tr("Scaricala e tocca il file per installarla sopra questa: impostazioni e app restano.",
                    "Download it and tap the file to install it over this one: settings and apps stay."),
                style = textStyle(13, p.onSurfaceVariant, 500))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Pill(Modifier.clickable { Updates.dismissCard() }, background = p.surfaceContainerHighest) {
                    Text(tr("Più tardi", "Later"), style = textStyle(15, p.onSurface, 600))
                }
                Pill(Modifier.clickable { Updates.open(ctx); Updates.dismissCard() }, background = p.primary) {
                    Text(tr("Scarica", "Download"), style = textStyle(15, p.onPrimary, 700))
                }
            }
        }
    }
}
