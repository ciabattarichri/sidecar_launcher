package dev.vq.sidecarlauncher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.UserHandle
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class AppEntry(val key: String, val label: String, val component: ComponentName, val user: UserHandle)

/**
 * Search, shared by the list and the drawer: custom or original name contains [q]; most likely first
 * (name starts with it, then a word starts with it, then anywhere), alphabetical within each group.
 */
fun searchApps(apps: List<AppEntry>, q: String, cfg: LauncherConfig): List<AppEntry> {
    val col = Collator.getInstance().apply { strength = Collator.PRIMARY }
    fun rank(e: AppEntry): Int {
        val names = listOf(cfg.labelOf(e), e.label)
        return when {
            names.any { it.startsWith(q, ignoreCase = true) } -> 0
            names.any { n -> n.split(' ', '-', '.').any { w -> w.startsWith(q, ignoreCase = true) } } -> 1
            else -> 2
        }
    }
    return apps.filter { q.isEmpty() || cfg.labelOf(it).contains(q, ignoreCase = true) || it.label.contains(q, ignoreCase = true) }
        .sortedWith(compareBy<AppEntry> { if (q.isEmpty()) 0 else rank(it) }.thenComparator { a, b -> col.compare(cfg.labelOf(a), cfg.labelOf(b)) })
}

/** Launchable apps of every profile (incl. work), kept fresh via LauncherApps callbacks. */
object Apps {
    val list = MutableStateFlow<List<AppEntry>>(emptyList())
    private lateinit var la: LauncherApps
    private lateinit var app: Context
    private val icons = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun init(context: Context) {
        if (::la.isInitialized) return
        app = context.applicationContext
        la = app.getSystemService(LauncherApps::class.java)
        la.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) = reloadAsync()
            override fun onPackageAdded(p: String, u: UserHandle) = reloadAsync()
            override fun onPackageChanged(p: String, u: UserHandle) = reloadAsync()
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = reloadAsync()
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = reloadAsync()
        })
        // Started right after boot, before the first unlock, Android lists only the preinstalled (direct boot) apps,
        // and no package callback fires when the rest appear: reload on unlock (and, if that broadcast was missed,
        // on the next return home, see MainActivity.onResume) so the list can't stay stuck with the system apps only.
        app.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) = reloadAsync()
        }, android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_USER_UNLOCKED)
            addAction(android.content.Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(android.content.Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
        }, Context.RECEIVER_EXPORTED)
        reload()
    }

    private fun keyOf(i: LauncherActivityInfo) = "${i.componentName.flattenToShortString()}#${i.user.hashCode()}"

    private val loader = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val pending = java.util.concurrent.atomic.AtomicBoolean(false)

    /** The list was read before the first unlock after boot (system apps only): read it again once unlocked. */
    @Volatile private var loadedLocked = false

    /** Off the main thread and coalesced. Reloads happen only when something changed: an app installed, removed or
     *  updated (LauncherApps callbacks), the first unlock after boot, or a list read while still locked. */
    fun reloadAsync() {
        if (!::la.isInitialized || !pending.compareAndSet(false, true)) return
        loader.execute { pending.set(false); runCatching { reload() } }
    }

    /** On return home: nothing to do unless the list was read while locked (a flag check, no package manager call). */
    fun reloadIfLoadedLocked() {
        if (loadedLocked && app.getSystemService(android.os.UserManager::class.java).isUserUnlocked) reloadAsync()
    }

    fun reload() {
        if (!::la.isInitialized) return
        loadedLocked = !app.getSystemService(android.os.UserManager::class.java).isUserUnlocked
        val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
        // Same list as before = same value: the StateFlow doesn't emit, nothing recomposes.
        list.value = la.profiles.flatMap { u -> runCatching { la.getActivityList(null, u) }.getOrDefault(emptyList()) }
            .filter { it.componentName.packageName != app.packageName }
            .map { AppEntry(keyOf(it), it.label.toString(), it.componentName, it.user) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    /** App icon; with [themed] the adaptive monochrome layer is tinted [fg] on a [bg] circle (Pixel "themed icons"). */
    suspend fun icon(e: AppEntry, sizePx: Int, themed: Boolean = false, fg: Int = 0, bg: Int = 0): Bitmap? {
        val key = "${e.key}|$sizePx|$themed|$fg|$bg"
        return icons.get(key) ?: withContext(Dispatchers.IO) {
            runCatching {
                val d = la.resolveActivity(android.content.Intent().setComponent(e.component), e.user)?.getIcon(0) ?: return@runCatching null
                val mono = (d as? android.graphics.drawable.AdaptiveIconDrawable)?.monochrome
                if (themed && mono != null) {
                    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(bmp)
                    c.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = bg })
                    val m = mono.mutate()
                    m.setTint(fg)
                    // The adaptive layers are 108 dp with a 72 dp safe zone: draw them 1.5x to fill the circle.
                    m.setBounds(-sizePx / 4, -sizePx / 4, sizePx * 5 / 4, sizePx * 5 / 4)
                    m.draw(c)
                    bmp
                } else d.toBitmap(sizePx, sizePx)
            }.getOrNull()?.also { icons.put(key, it) }
        }
    }

    fun launch(e: AppEntry) = runCatching { la.startMainActivity(e.component, e.user, null, null); Settings.noteLaunch(e.key) }
    fun info(e: AppEntry) = runCatching { la.startAppDetailsActivity(e.component, e.user, null, null) }

    /** System apps (preinstalled, not updatable-away) can't be uninstalled, only disabled from app info. */
    fun removable(e: AppEntry) = runCatching {
        la.getApplicationInfo(e.component.packageName, 0, e.user).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0
    }.getOrDefault(false)

    /** System uninstall confirmation (needs REQUEST_DELETE_PACKAGES). */
    fun uninstall(e: AppEntry) = runCatching {
        app.startActivity(
            android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.fromParts("package", e.component.packageName, null))
                .putExtra(android.content.Intent.EXTRA_USER, e.user)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
