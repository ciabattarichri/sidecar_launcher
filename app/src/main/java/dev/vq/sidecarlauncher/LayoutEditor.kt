package dev.vq.sidecarlauncher

// Layout editor: a sketch of the phone with zones; long press a piece (Clock, App list, Big widget,
// Search, Pinned apps bar) and drag it to another zone, or to "Hidden". Behind it there are only a few
// options (clockPlace, searchPlace, leftHanded, tabs, landClock, landMirror): free-feeling, always tidy.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private enum class Zone { STATUS, TOP, WIDGET, SIDE_L, SIDE_R, ROW_L, ROW_R, LAND_L, LAND_C, LAND_R, TRAY }
private enum class Piece { CLOCK, LIST, WIDGET, SEARCH, RAIL }

/** Zone rectangles as fractions of the phone sketch (x, y, w, h). */
private val PORTRAIT = mapOf(
    Zone.STATUS to floatArrayOf(0.04f, 0.015f, 0.92f, 0.04f),
    Zone.TOP to floatArrayOf(0.04f, 0.065f, 0.92f, 0.075f),
    Zone.WIDGET to floatArrayOf(0.04f, 0.15f, 0.92f, 0.30f),
    Zone.SIDE_L to floatArrayOf(0.04f, 0.535f, 0.43f, 0.36f),
    Zone.SIDE_R to floatArrayOf(0.49f, 0.535f, 0.47f, 0.36f),
    Zone.ROW_L to floatArrayOf(0.04f, 0.905f, 0.43f, 0.075f),
    Zone.ROW_R to floatArrayOf(0.49f, 0.905f, 0.47f, 0.075f),
)
private val PLAYER_STRIP = floatArrayOf(0.04f, 0.46f, 0.92f, 0.065f)
private val LANDSCAPE = mapOf(
    Zone.STATUS to floatArrayOf(0.02f, 0.03f, 0.96f, 0.09f),
    Zone.LAND_L to floatArrayOf(0.02f, 0.15f, 0.30f, 0.81f),
    Zone.LAND_C to floatArrayOf(0.34f, 0.15f, 0.48f, 0.81f),
    Zone.LAND_R to floatArrayOf(0.84f, 0.15f, 0.14f, 0.81f),
)

private fun pieceName(p: Piece) = when (p) {
    Piece.CLOCK -> tr("Orologio", "Clock"); Piece.LIST -> tr("Lista app", "App list"); Piece.WIDGET -> tr("Widget grande", "Big widget")
    Piece.SEARCH -> tr("Cerca", "Search"); Piece.RAIL -> tr("App fissate", "Pinned apps")
}
private fun pieceIcon(p: Piece) = when (p) {
    Piece.CLOCK -> Sym.SCHEDULE; Piece.LIST -> Sym.APPS; Piece.WIDGET -> Sym.WIDGETS; Piece.SEARCH -> Sym.SEARCH; Piece.RAIL -> Sym.PIN
}

/** Where each piece is now, read from the config. */
private fun placements(c: LauncherConfig, landscape: Boolean): Map<Piece, Zone> = if (landscape) mapOf(
    Piece.CLOCK to when (c.landClock) { "status" -> Zone.STATUS; "hidden" -> Zone.TRAY; else -> if (c.landMirror) Zone.LAND_R else Zone.LAND_L },
    Piece.RAIL to if (c.landMirror) Zone.LAND_L else Zone.LAND_R,
) else {
    val listZone = if (c.leftHanded) Zone.SIDE_L else Zone.SIDE_R
    val sideZone = if (c.leftHanded) Zone.SIDE_R else Zone.SIDE_L
    mapOf(
        Piece.CLOCK to when (c.clockPlace) {
            "status" -> Zone.STATUS; "top" -> Zone.TOP; "hidden" -> Zone.TRAY
            else -> if (c.tabs.isEmpty()) Zone.TOP else sideZone
        },
        Piece.LIST to listZone,
        Piece.WIDGET to if (c.tabs.isEmpty()) Zone.TRAY else Zone.WIDGET,
        Piece.SEARCH to when {
            !c.searchBar && !c.cameraButton -> Zone.TRAY
            c.searchPlace == "list" -> if (c.leftHanded) Zone.ROW_L else Zone.ROW_R
            else -> if (c.leftHanded) Zone.ROW_R else Zone.ROW_L
        },
    )
}

/** Zones a piece may go to (the others dim while dragging). */
private fun valid(p: Piece, c: LauncherConfig): Set<Zone> = when (p) {
    Piece.CLOCK -> setOfNotNull(Zone.TOP, Zone.SIDE_L, Zone.SIDE_R, Zone.TRAY, Zone.LAND_L, Zone.LAND_R, Zone.STATUS.takeIf { c.statusBar == "hidden" })
    Piece.LIST -> setOf(Zone.SIDE_L, Zone.SIDE_R)
    Piece.WIDGET -> setOf(Zone.WIDGET, Zone.TRAY)
    Piece.SEARCH -> setOf(Zone.ROW_L, Zone.ROW_R, Zone.TRAY)
    Piece.RAIL -> setOf(Zone.LAND_L, Zone.LAND_R)
}

/** Applies a drop; invalid drops just snap back. */
private fun drop(p: Piece, z: Zone, landscape: Boolean) = Settings.update { c ->
    if (z !in valid(p, c)) return@update c
    if (landscape) when (p) {
        Piece.CLOCK -> when (z) {
            Zone.STATUS -> c.copy(landClock = "status")
            Zone.TRAY -> c.copy(landClock = "hidden")
            // Dropped on the rail's side: the sides swap.
            else -> c.copy(landClock = "column", landMirror = z == Zone.LAND_R)
        }
        Piece.RAIL -> c.copy(landMirror = z == Zone.LAND_L)
        else -> c
    } else when (p) {
        Piece.CLOCK -> when (z) {
            // Out of the column: if nothing else sits beside the list, it takes the whole width.
            Zone.STATUS -> c.copy(clockPlace = "status", appListWidth = "full")
            Zone.TOP -> c.copy(clockPlace = "top", appListWidth = "full")
            Zone.TRAY -> c.copy(clockPlace = "hidden", appListWidth = "full")
            // A column beside the list; dropped on the list's side, the list moves over.
            else -> c.copy(clockPlace = "column", leftHanded = z == Zone.SIDE_R)
        }
        Piece.LIST -> c.copy(leftHanded = z == Zone.SIDE_L)
        Piece.WIDGET -> if (z == Zone.TRAY) c.copy(tabsAside = c.tabs.ifEmpty { c.tabsAside }, tabs = emptyList())
            else c.copy(tabs = c.tabs.ifEmpty { c.tabsAside.ifEmpty { LauncherConfig.DEFAULT_TABS } })
        Piece.SEARCH -> if (z == Zone.TRAY) c.copy(searchBar = false, cameraButton = false) else {
            val underList = (z == Zone.ROW_L) == c.leftHanded
            c.copy(searchPlace = if (underList) "list" else "column", searchBar = if (!c.searchBar && !c.cameraButton) true else c.searchBar)
        }
        else -> c
    }
}

fun resetLayout(landscape: Boolean) = Settings.update { c ->
    if (landscape) c.copy(landClock = "column", landMirror = false)
    else c.copy(clockPlace = "column", searchPlace = "column", leftHanded = false, searchBar = true,
        tabs = c.tabs.ifEmpty { c.tabsAside.ifEmpty { LauncherConfig.DEFAULT_TABS } })
}

@Composable
fun LayoutEditor(cfg: LauncherConfig, landscape: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<Piece?>(null) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val w: Dp = if (landscape) minOf(maxWidth, 440.dp) else minOf(maxWidth, 230.dp)
        val h: Dp = if (landscape) w * 0.52f else w * 2.1f
        val trayH = 58.dp
        val gap = 14.dp
        val zones = if (landscape) LANDSCAPE else PORTRAIT
        fun rect(z: Zone, trayIndex: Int = 0, trayCount: Int = 1): FloatArray = if (z == Zone.TRAY) {
            val tw = 1f / trayCount.coerceAtLeast(1)
            floatArrayOf(trayIndex * tw, 0f, tw, 0f)
        } else zones.getValue(z)
        // Dp rect of a zone in the editor box (phone on top, tray under it).
        fun dpRect(z: Zone, i: Int = 0, n: Int = 1): Array<Dp> {
            val r = rect(z, i, n)
            return if (z == Zone.TRAY) arrayOf(w * r[0], h + gap, w * r[2], trayH) else arrayOf(w * r[0], h * r[1], w * r[2], h * r[3])
        }
        val place = placements(cfg, landscape)
        val inTray = place.filterValues { it == Zone.TRAY }.keys.toList()
        val ok = dragging?.let { valid(it, cfg) } ?: emptySet()
        fun zoneAt(pt: Offset): Zone? {
            val (x, y) = with(density) { pt.x.toDp() to pt.y.toDp() }
            if (y > h + gap / 2) return Zone.TRAY
            return zones.entries.firstOrNull { (z, r) -> x >= w * r[0] && x <= w * (r[0] + r[2]) && y >= h * r[1] && y <= h * (r[1] + r[3]) }?.key
        }
        Box(Modifier.size(w, h + gap + trayH)) {
            // Phone body + zones.
            Box(Modifier.size(w, h).clip(RoundedCornerShape(22.dp)).background(Color.Black).border(2.dp, p.outlineVariant, RoundedCornerShape(22.dp)))
            zones.forEach { (z, _) ->
                val (x, y, zw, zh) = dpRect(z)
                val active = dragging != null && z in ok
                Box(Modifier.offset(x, y).size(zw, zh).alpha(if (dragging != null && !active) 0.35f else 1f).clip(RoundedCornerShape(10.dp))
                    .background(p.surfaceContainerHigh.copy(alpha = 0.6f))
                    .then(if (active) Modifier.border(2.dp, p.primary, RoundedCornerShape(10.dp)) else Modifier))
            }
            // Fixed parts, as labels.
            @Composable
            fun Label(r: FloatArray, text: String) = Box(Modifier.offset(w * r[0], h * r[1]).size(w * r[2], h * r[3]), contentAlignment = Alignment.Center) {
                Text(text, style = textStyle(11, p.onSurfaceVariant, 600), textAlign = TextAlign.Center)
            }
            if (landscape) Label(LANDSCAPE.getValue(Zone.LAND_C), tr("Widget grande", "Big widget"))
            else Label(PLAYER_STRIP, "Player")
            // "Hidden" tray.
            Box(Modifier.offset(0.dp, h + gap).size(w, trayH).clip(RoundedCornerShape(18.dp))
                .border(2.dp, if (dragging != null && Zone.TRAY in ok) p.primary else p.outlineVariant, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center) {
                if (inTray.isEmpty()) Text(tr("Nascosti: trascina qui per nascondere", "Hidden: drag here to hide"), style = textStyle(12, p.onSurfaceVariant, 500))
            }
            // Pieces.
            place.forEach { (piece, z) ->
                val (x, y, zw, zh) = if (z == Zone.TRAY) dpRect(z, inTray.indexOf(piece), inTray.size) else dpRect(z)
                val me = dragging == piece
                Box(Modifier.offset(x, y).size(zw, zh), contentAlignment = Alignment.Center) {
                    // Narrow zones (the landscape rail, the side columns): icon above the name.
                    val narrow = zw < 96.dp
                    val chipMod = Modifier.graphicsLayer { if (me) { translationX = drag.x; translationY = drag.y; scaleX = 1.08f; scaleY = 1.08f } }
                    val gesture = Modifier.pointerInput(piece, landscape, z, x, y) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragging = piece; drag = Offset.Zero; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                                    onDragEnd = {
                                        val c = with(density) { Offset((x + zw / 2).toPx(), (y + zh / 2).toPx()) } + drag
                                        zoneAt(c)?.let { drop(piece, it, landscape) }
                                        dragging = null; drag = Offset.Zero
                                    },
                                    onDragCancel = { dragging = null; drag = Offset.Zero },
                                ) { ch, d -> ch.consume(); drag += d }
                            }
                    val fg = if (me) p.onPrimary else p.onPrimaryContainer
                    val bg = if (me) p.primary else p.primaryContainer
                    if (narrow) Column(chipMod.then(gesture).widthIn(max = zw - 4.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MIcon(pieceIcon(piece), 16.dp, fg)
                        Text(pieceName(piece), style = textStyle(10, fg, 700), textAlign = TextAlign.Center, maxLines = 2)
                    } else Pill(chipMod.then(gesture), background = bg, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        MIcon(pieceIcon(piece), 14.dp, fg)
                        Text(pieceName(piece), style = textStyle(11, fg, 700), maxLines = 1)
                    }
                }
            }
        }
    }
}
