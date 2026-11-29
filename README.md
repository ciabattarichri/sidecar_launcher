# sidecar_launcher

<p align="center"><img src="docs/img/hero.jpg" alt="Sidecar Launcher: landscape home with weather, portrait homes in two palettes"></p>

**Sidecar Launcher** — a light Android launcher with the look of
[desk_sidecar](https://github.com/ciabattarichri/desk_sidecar) and the PC's
[DankMaterialShell](https://github.com/AvengeMedia/DankMaterialShell): black AMOLED background,
rounded pills, Material 3 colours from your wallpaper or a palette. In portrait widgets, clock and the
full app list share one screen; turn the phone sideways for a home made for a desk, a car mount or the
kitchen counter. A short tour on first start shows the gestures.

> **Beta (v0.x).** Built and tested on a Pixel 8 (Android 17), also tried on Pixel 9 and 9a. Other phones work but the layout is
> tuned for 20:9 screens.

### Portrait

<p align="center">
  <img src="docs/img/portrait.jpg" width="200" alt="Wallpaper colours: month calendar widget, clock pager, app list">
  <img src="docs/img/portrait-green.jpg" width="200" alt="Green palette, icons-only app column">
  <img src="docs/img/portrait-pink.jpg" width="200" alt="Pink palette, soft dark background, no widgets: big clock on top, full-width list">
</p>
<p align="center"><sub>Wallpaper colours, month calendar · green palette, icons only · pink, soft dark, no widgets</sub></p>

### Landscape

<p align="center">
  <img src="docs/img/landscape-weather.jpg" width="49%" alt="Landscape: clock, two-day forecast, hourly weather widget, pinned apps rail">
  <img src="docs/img/landscape-timer.jpg" width="49%" alt="Landscape, blue palette: kitchen timer with dial and presets">
  <img src="docs/img/landscape-drawer.jpg" width="49%" alt="Landscape, purple palette: app drawer with recents, A–Z grid and letter index">
  <img src="docs/img/landscape-standby.jpg" width="49%" alt="Standby while charging: big clock, date, weather, battery">
</p>
<p align="center"><sub>Weather · timer (blue) · app drawer (purple) · standby while charging</sub></p>

### Tour and settings

<p align="center">
  <img src="docs/img/tour.jpg" width="200" alt="First-run tour: gestures">
  <img src="docs/img/settings.jpg" width="200" alt="Settings home: look, home screen, apps, agenda, home, photos, system">
</p>

## Install (APK)

1. Download `sidecar_launcher-<version>.apk` from [Releases](../../releases) and open it; allow your browser or
   file manager to *install unknown apps* when asked.
2. **Play Protect** may say the app is unknown or block it: tap **More details → Install anyway** (the app
   isn't on the Play Store, so Google can't vouch for it; the source is all here).
3. Open it: a short tour shows the gestures. To get the music player, notifications and Maps
   directions, allow **notification access**. Android blocks it for apps installed from a file, so first
   *Settings → Apps → Sidecar Launcher → ⋮ (top right) → Allow restricted settings*, then
   *Notification access → Sidecar Launcher → on*. The tour has buttons that open both pages; you can also
   skip it (no player, notifications or directions then).
4. Make it your home: *Settings → Apps → Default apps → Home app → Sidecar Launcher*.

## Layout

```
┌───────────────────────────────┐
│                    ⚡ 100%     │  battery (system status bar hidden by default)
│ ┌───────────────────────────┐ │
│ │ 🔔 📅 Agenda 🏠 ☀ 🖼        │ │  widgets: notifications · agenda or month calendar
│ │                           │ │           Google Home or Home Assistant · weather · photos
│ └───────────────────────────┘ │
│ ┌───────────────────────────┐ │  player (only while something plays,
│ │ ◎ title · artist  ⏮ ⏯ ⏭   │ │  or double-tap the widgets)
│ └───────────────────────────┘ │
│   17      ┌────────────────┐  │
│   42      │ 🔍 Search apps │  │  clock (swipe: billable hours, rolling)
│ [Tue 24]  │ ★ pinned apps  │  │  app list A–Z, pinned on top
│ [🔍][📷]  │ A … Z          │  │  search (Google or a browser) · camera, both optional
└───────────────────────────────┘
```

The app list moves to the left in left-handed mode.

### Landscape

Follows the phone's auto-rotate setting (locked rotation keeps portrait).

```
┌─ 🔔 Telegram · Marco: arrivo tra 5 min                       ⚡ 82% ─┐
│ 17:42            │ [🔔][📅][🏠][☀][🖼][⏱][🧭]          │  🔍      │
│ [Fri 28] [☀ 7°]  │                                      │  ◉ app   │  rail: pinned apps
│ ┌ Sat ┐┌ Sun ┐   │          widget tabs                 │  ◉ app   │
│ └─────┘└─────┘   │                                      │  ⋮ all   │  → app drawer
└──────────────────────────────────────────────────────────────────────┘
```

* Left: clock, date and weather, the next two days — or the player while music plays.
* Right: a rail of pinned apps; **⋮** (or a swipe left on the rail) slides in the **app drawer**: recent
  apps, an A–Z grid and a letter index to jump without typing; 🔍 searches, with the results in one row
  right above the keyboard.
* The status bar also shows the latest notification's text.
* The widget tabs can be the same as in portrait or chosen separately (*Widgets and clock*).
* **Standby** (optional): landscape and untouched for a while — only while charging, or on battery too
  — → a big clock (dimmed at night) or the photo frame; a tap goes back. Never during navigation (car)
  or with a timer running (kitchen).

### Extra widget tabs (opt-in, *Widgets and clock*)

* **Timer** — dial (drag round, tap the centre) and 1/3/5/10/15/30-minute presets, big countdowns. The
  timers run and ring in the Clock app, so they work with the phone locked; the screen stays on while
  one runs.
* **Navigation** — turn-by-turn from the Google Maps / Waze notification: big arrow, distance, street,
  ETA; the tab opens by itself when navigation starts, a tap goes back to Maps (which also keeps a
  picture-in-picture window over the home).

## Gestures

| Where | Gesture | Action |
|---|---|---|
| anywhere | pinch in (two fingers) | launcher settings |
| anywhere not scrolling | swipe down | notification shade |
| custom status bar | tap | notification shade |
| app | tap / long press | open / app info, or a menu: rename, pin, hide, app info, uninstall |
| app | swipe right / left | pin–unpin / hide |
| "Search apps" | type | search (custom and original names), hidden apps included; Enter opens the first, or optionally the only match opens by itself |
| clock | long press / swipe | Clock app / next page (billable hours) |
| widgets (or the top half with the clock on top) | double tap, also over lists and buttons | show/hide the player; with no media session, an empty player that opens the last music app |
| widget | long press | Calendar, Google Home, Weather, notification history; **Photos → full-screen slideshow** with clock, now playing and synced lyrics |
| month calendar | arrows or vertical swipe / tap a day / tap the title | change month / that day's events / back to today |
| Home widget device | tap / long press | toggle / hide |
| player | swipe sideways / long press | switch between media apps playing in the background (dots show how many) / open that app (Spotify, a podcast app, YouTube…) |

## Settings

Pinch with two fingers anywhere. Each category says what's inside:

| Category | What's in it |
|---|---|
| **Look** | colours (wallpaper, the PC when paired, or a palette: 8 presets or any colour, Material You algorithm) · background (black, soft dark, or an image with DMS-style card/pill transparency) · custom status bar (battery + notifications as dots or carousel) or the system one · gesture bar · animations · language |
| **Layout** | a sketch of the phone: long press and drag the clock (beside the list, above the big widget, in the status bar, hidden), the app list (left/right), the big widget (shown/hidden) and the search row (under the clock column, under the list, hidden); in landscape the clock and which side the pinned-apps bar is on |
| **Home screen** | widget tabs for portrait and (optionally different) for landscape, including **App widgets** (real widgets of other apps: Google Tasks, Keep, Todoist…) · clock pages, clock on top when there are no widgets · search pill (Google or a browser) and camera · weather city · landscape standby |
| **Apps** | list side, icons and/or names, sizes, themed icons, width · long press (info or menu) · auto-open the only search match (0–1 s) · pinned, renamed and hidden apps |
| **Agenda and calendars** | list or month view · which calendars |
| **Home (experimental)** | Google Home, Home Assistant (URL + long-lived token) or Alexa (Amazon sign-in; lights, plugs, switches, thermostats). These services aren't meant for third-party apps: the launcher talks to them like the official app does, so an update on their side can break the widget overnight (your devices are never at risk) |
| **Photos** | gallery or the PC folder (when paired) · album · duration · lyrics on the slideshow |
| **Hours worked** | the «Billable Hours» Pebble watchapp backup — only shown with a Pebble app installed |
| **System** | notification access · default launcher · black system wallpaper · the tour again |

Options that depend on another choice stay visible but greyed out, with a note (the list still scrolls
over them).

## With the PC (optional)

Photos from the PC slideshow folder, the PC's matugen palette and the Billable Hours settings come
from `phonedash` in desk_sidecar (pull server on port 8766, token-protected, Tailscale or LAN):

```sh
phonedash pair-launcher     # phone on USB; confirm "Pair with this PC?" on the phone
```

## Power

Built to do nothing while you don't look at it: minute-precision clock, every refresh loop paused
when the launcher isn't on screen, stepped player animations (30 s window by default), black
background. Measured on the Pixel 8: ~0.2% of one core and 1 frame per minute idle, no alarms, jobs
or wakelocks.

## Build and install

```sh
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell cmd notification allow_listener dev.vq.sidecarlauncher/dev.vq.sidecarlauncher.PhoneListener
adb shell cmd package compile -m speed-profile -f dev.vq.sidecarlauncher   # precompile (faster, lighter)
```

Then *Settings → Apps → Default apps → Home app → Sidecar Launcher*. Without adb, notification
access needs *App info → ⋮ → Allow restricted settings* first. Quick guide in Italian:
[`release/GUIDA.md`](release/GUIDA.md). Releases: `scripts/make-release.sh` → [release/](release).

Requirements: Android 13+ (API 33); build with JDK 21+ and Android SDK platform 37.

## License

[PolyForm Noncommercial 1.0.0](LICENSE.md): free for any noncommercial use, commercial use not
allowed. Fonts keep their own licenses — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
Written largely with an AI coding assistant (Claude Code), under human direction and review.
