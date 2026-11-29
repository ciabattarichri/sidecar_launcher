package dev.vq.sidecarlauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow


data class NowPlaying(
    val title: String,
    /** Label of the app that owns the session, e.g. "Spotify". */
    val appName: String,
    val artist: String,
    val album: String,
    val art: Bitmap?,
    val playing: Boolean,
    val durationMs: Long,
    /** Position at [positionAtElapsed] (SystemClock.elapsedRealtime). */
    val positionMs: Long,
    val positionAtElapsed: Long,
    val speed: Float,
    /** Wall clock time the playback was paused, 0 if playing. */
    val pausedAtMs: Long,
    /** Owning app and a stable id of the session (several players can be up at once). */
    val pkg: String = "",
    val key: String = "",
) {
    fun currentPositionMs(): Long {
        if (!playing) return positionMs
        val elapsed = SystemClock.elapsedRealtime() - positionAtElapsed
        return (positionMs + elapsed * speed).toLong().coerceIn(0, durationMs.coerceAtLeast(0))
    }
}

/**
 * Follows the media sessions (Spotify, a podcast app, YouTube…). [sessions] lists them all; [state] is the
 * one shown. The choice is sticky: a player starting to play takes over, a short buffering pause doesn't
 * hand the card to another (paused) app, and a session picked by hand stays until something else starts.
 */
class NowPlayingSource(private val context: Context) {
    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state
    val sessions = MutableStateFlow<List<NowPlaying>>(emptyList())
    private var selected: String? = null
    private var userPicked = false
    private var wasActive: Set<String> = emptySet()
    private var byKey: Map<String, MediaController> = emptyMap()

    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, PhoneListener::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null
    private var pausedAt = 0L
    private var started = false
    private val labels = mutableMapOf<String, String>()

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onSessionDestroyed() = bind(msm.getActiveSessions(listenerComponent))
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bind(list.orEmpty())
    }

    fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun start() {
        if (started || !hasAccess()) return
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            bind(msm.getActiveSessions(listenerComponent))
            started = true
        } catch (_: SecurityException) {
            // Access revoked between check and call.
        }
    }

    fun stop() {
        if (!started) return
        msm.removeOnActiveSessionsChangedListener(sessionsListener)
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = emptyList()
        started = false
    }

    /** Swipe on the player: next / previous session. */
    /** Pager settled on another session. */
    fun selectKey(key: String) {
        if (key == selected) return
        selected = key
        userPicked = true
        refresh()
    }

    /** Long press on the player: the app behind the shown session (its own player screen if it has one). */
    fun openApp() {
        val c = current ?: return
        // Sent with the launcher's permission to start activities (Android 14+ blocks it otherwise).
        if (!PhoneListener.send(context, c.sessionActivity)) context.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            runCatching { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun togglePlayPause() {
        val c = current ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() {
        current?.transportControls?.skipToNext()
    }

    fun previous() {
        current?.transportControls?.skipToPrevious()
    }

    private fun bind(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list
        list.forEach { it.registerCallback(callback, handler) }
        refresh()
    }

    private fun keyOf(c: MediaController) = c.packageName + "/" + c.tag

    /** Playing, or about to (buffering a podcast, seeking, skipping): counts as "playing" for the choice. */
    private fun active(c: MediaController) = when (c.playbackState?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true
        else -> false
    }

    private fun refresh() {
        val usable = controllers.filter { it.metadata != null && it.playbackState != null && it.playbackState?.state != PlaybackState.STATE_NONE }
        byKey = usable.associateBy(::keyOf)
        val activeNow = usable.filter(::active).map(::keyOf).toSet()
        val started = activeNow - wasActive
        wasActive = activeNow
        val sel = selected?.let { byKey[it] }
        val c = when {
            started.isNotEmpty() -> { userPicked = false; byKey.getValue(started.first()) } // something just started playing
            sel != null && (userPicked || active(sel)) -> sel
            activeNow.isNotEmpty() -> byKey.getValue(activeNow.first())
            sel != null -> sel // paused: keep what was shown
            else -> usable.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED } ?: usable.firstOrNull()
        }
        selected = c?.let(::keyOf)
        current = c
        // Every session, playing ones first, for the dots / swipe.
        sessions.value = usable.sortedByDescending { active(it) }.mapNotNull { toNowPlaying(it, it === c) }
        _state.value = c?.let { toNowPlaying(it, true) }
    }

    private fun toNowPlaying(c: MediaController, shown: Boolean): NowPlaying? {
        val meta = c.metadata ?: return null
        val ps = c.playbackState ?: return null
        val isPlaying = ps.state == PlaybackState.STATE_PLAYING || ps.state == PlaybackState.STATE_BUFFERING
        if (shown) pausedAt = when {
            isPlaying -> 0L
            pausedAt == 0L -> System.currentTimeMillis()
            else -> pausedAt
        }
        val pkg = c.packageName
        if (shown) LastMusic.remember(context, pkg)
        val appName = labels.getOrPut(pkg) {
            runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)
        }
        return NowPlaying(
            appName = appName,
            title = meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
            album = meta.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            playing = isPlaying,
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = ps.position,
            positionAtElapsed = ps.lastPositionUpdateTime,
            speed = if (ps.playbackSpeed > 0f) ps.playbackSpeed else 1f,
            pausedAtMs = if (shown) pausedAt else 0L,
            pkg = pkg,
            key = keyOf(c),
        )
    }
}

/** The last app that had a media session, so the empty player can reopen it. */
object LastMusic {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private var cached: String? = null

    fun remember(ctx: Context, pkg: String) {
        if (pkg == cached) return
        cached = pkg
        prefs(ctx).edit().putString("lastMusicPkg", pkg).apply()
    }

    private fun pkg(ctx: Context) = prefs(ctx).getString("lastMusicPkg", null)
        ?.takeIf { ctx.packageManager.getLaunchIntentForPackage(it) != null }

    fun label(ctx: Context): String? = pkg(ctx)?.let { p ->
        runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(p, 0)).toString() } }.getOrNull()
    }

    fun open(ctx: Context) {
        val i = pkg(ctx)?.let { ctx.packageManager.getLaunchIntentForPackage(it) }
            ?: android.content.Intent.makeMainSelectorActivity(android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_MUSIC)
        runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
