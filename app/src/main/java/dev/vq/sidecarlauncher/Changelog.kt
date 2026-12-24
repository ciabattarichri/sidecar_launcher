package dev.vq.sidecarlauncher

// Every release, newest last: the source for Settings → About → What's new & history, and for the
// "What's new" page of the tour ([tour] = the LauncherConfig.SETUP_VERSION that release brought).

data class Release(val version: String, val date: String, val tour: Int?, val items: List<Pair<String, String>>)

val CHANGELOG = listOf(
    Release("0.1.0", "2026-11-24", null, listOf(
        "Prima beta: widget, orologio e tutte le app in una sola schermata, sfondo nero AMOLED" to "First beta: widgets, clock and every app on one screen, black AMOLED background",
        "Widget: notifiche, agenda, Google Home, meteo a 3 ore, foto" to "Widgets: notifications, agenda, Google Home, 3-hour weather, photos",
        "Player musicale con onda e copertina; slideshow a schermo intero con testi sincronizzati" to "Music player with wave and cover; full-screen slideshow with synced lyrics",
        "Lista app A–Z: fissa in cima, nascondi, ricerca; Google e fotocamera in basso" to "A–Z app list: pin on top, hide, search; Google and camera at the bottom",
        "Ore lavorate (Billable Hours) sotto l'orologio; foto e colori dal PC con phonedash" to "Hours worked (Billable Hours) under the clock; photos and colours from the PC with phonedash",
    )),
    Release("0.2.0", "2026-11-26", 2, listOf(
        "Sfondo con immagine e trasparenza dei riquadri come in DMS" to "Image background with DMS-style card transparency",
        "Barra di stato personalizzata: notifiche a pallini o a carosello" to "Custom status bar: notifications as dots or a carousel",
        "Palette predefinite o colore personalizzato" to "Preset palettes or a custom colour",
        "Senza widget l'orologio va in alto; colonna di sole icone; larghezza della lista" to "No widgets → clock on top; icons-only column; list width",
        "Doppio tocco ovunque sui widget per il player" to "Double tap anywhere on the widgets for the player",
    )),
    Release("0.3.0", "2026-11-26", null, listOf(
        "Calendario del mese nell'agenda" to "Month calendar in the agenda",
        "Home Assistant nel widget Casa" to "Home Assistant in the Home widget",
        "Rinomina le app; menu con pressione lunga (rinomina, fissa, nascondi, info, disinstalla)" to "Rename apps; long-press menu (rename, pin, hide, info, uninstall)",
        "Lista con soli nomi e dimensione dei nomi" to "Names-only list and name size",
        "Ricerca: apre da sola l'unica app rimasta" to "Search: opens the only app left by itself",
        "Ricerca in basso con Google o un browser; fotocamera e orologio si possono togliere" to "Bottom search with Google or a browser; camera and clock can be removed",
    )),
    Release("0.3.1", "2026-11-26", null, listOf(
        "Attesa regolabile (0–1 s) per l'apertura automatica" to "Adjustable delay (0–1 s) for auto-open",
    )),
    Release("0.4.0", "2026-11-28", 3, listOf(
        "Modalità orizzontale: widget al centro, app fissate a destra, tutte le app a scomparsa con indice delle lettere" to "Landscape mode: widgets in the middle, pinned apps on the right, all apps slide in with a letter index",
        "Widget diversi in verticale e in orizzontale" to "Different widgets in portrait and landscape",
        "Widget Timer e Navigazione (indicazioni di Maps)" to "Timer and Navigation widgets (Maps directions)",
        "Standby in carica: orologio grande o foto" to "Standby while charging: big clock or photos",
        "Guida iniziale; impostazioni riorganizzate" to "First-run tour; settings regrouped",
        "Previsioni con umidità e vento" to "Forecast with humidity and wind",
    )),
    Release("0.4.1", "2026-11-28", null, listOf(
        "Standby anche a batteria (facoltativo); mai durante la navigazione o con un timer" to "Standby on battery too (optional); never during navigation or with a timer",
    )),
    Release("0.5.0", "2026-11-29", 4, listOf(
        "Player con più app: swipe da Spotify a un podcast, pressione lunga per aprire l'app" to "Player across apps: swipe from Spotify to a podcast, long press to open the app",
        "In verticale «Fissate + tutte le app»" to "Portrait «Pinned + all apps»",
        "Guida: accesso alle notifiche spiegato, mai obbligatorio" to "Tour: notification access explained, never forced",
        "Casa segnata come sperimentale; istruzioni d'installazione (Play Protect)" to "Home marked experimental; install instructions (Play Protect)",
    )),
    Release("0.6.0", "2026-11-30", 5, listOf(
        "Disposizione: trascina orologio, lista app, widget grande e ricerca dove vuoi" to "Layout: drag the clock, app list, big widget and search where you want",
        "Widget Android: i widget delle tue app (Google Tasks, Keep…) in una tab" to "App widgets: your apps' widgets (Google Tasks, Keep…) in a tab",
        "Casa con Alexa (sperimentale), oltre a Google Home e Home Assistant; «Prova» dice sempre com'è andata" to "Home with Alexa (experimental), besides Google Home and Home Assistant; «Test» always says how it went",
        "Il drawer in verticale si apre dalla lista, comodo a una mano; ricerca ordinata per pertinenza" to "The portrait drawer opens out of the list, one-hand friendly; search sorted by relevance",
        "Tocco su una notifica = apre l'app; il doppio tocco sul player ora nasconde sempre" to "Tap a notification = open the app; double tap now always hides the player",
        "Informazioni, cronologia delle novità e ringraziamenti ai beta tester" to "About, release history and thanks to the beta testers",
    )),
    Release("0.6.1", "2026-12-02", null, listOf(
        "Doppio tocco sull'area dell'orologio per spegnere lo schermo (facoltativo)" to "Double tap the clock area to turn the screen off (optional)",
        "Ore lavorate: il «mese» segue il giorno di inizio del periodo di Billable Hours" to "Hours worked: the «month» follows Billable Hours' billing period start day",
        "L'orologio segue il minuto di sistema, mai più un minuto indietro" to "The clock follows the system minute, never a minute behind",
        "Widget Android: tieni premuta la pillola Widget per modificarli (niente più pulsante Modifica), e altezza regolabile (− / +) per ogni widget" to "App widgets: long press the Widgets pill to edit them (no more Edit button), and adjustable height (− / +) per widget",
        "Toccare frecce e pulsanti dei widget non apre più il player per sbaglio (doppio tocco)" to "Tapping widget arrows and buttons no longer opens the player by mistake (double tap)",
        "Meteo: frecce per vedere i prossimi giorni, fino a 5" to "Weather: arrows to see the next days, up to 5",
        "Drawer più pulito, senza la barra delle lettere; login Alexa corretto" to "Cleaner drawer without the letter bar; Alexa sign-in fixed",
    )),
    Release("0.6.2", "2026-12-02", null, listOf(
        "Drawer: alto quanto tutta la lista, con «Chiudi» al posto di «Tutte le app»; tasto tondo per aprirlo a tutto schermo senza tastiera, con anche le app nascoste" to "Drawer: as tall as the whole list, with «Close» where «All apps» is; a round button opens it full screen without the keyboard, hidden apps included",
        "Tieni premuta la data sotto l'orologio per aprire il calendario" to "Long press the date under the clock to open the calendar",
        "Casa: toccando un dispositivo lo stato non salta più avanti e indietro (si ricontrolla dopo 5 secondi)" to "Home: tapping a device no longer flips its state back and forth (checked again after 5 seconds)",
        "Alexa: luci, prese e interruttori si accendono e spengono; se Amazon rifiuta il comando lo dice" to "Alexa: lights, plugs and switches turn on and off; if Amazon refuses the command it says so",
    )),
    Release("0.6.3", "2026-12-18", null, listOf(
        "Ricerca in verticale: opzione per i risultati in ordine alfabetico dall'alto, come la lista completa (Impostazioni → App → Comportamento)" to "Portrait search: option for A–Z results from the top, like the full list (Settings → Apps → Behaviour)",
        "Dopo il riavvio del telefono la lista non resta più con le sole app di sistema" to "After a phone restart the list no longer stays stuck with the system apps only",
        "Toccare «Cerca app» non può più chiudere il launcher" to "Tapping «Search apps» can no longer close the launcher",
        "Log degli errori: se il launcher si chiude due volte in un giorno ti propone di condividere il log (puoi silenziarlo fino al prossimo aggiornamento); sempre disponibile in Informazioni" to "Error log: if the launcher closes twice in a day it offers to share the log (can be muted until the next update); always available in About",
    )),
    Release("0.6.4", "2026-12-23", null, listOf(
        "Tornare alla home è di nuovo immediato: la lista delle app si ricarica in background e solo quando serve (app installate, rimosse o aggiornate, primo sblocco dopo il riavvio)" to "Going back home is instant again: the app list reloads in the background and only when needed (apps installed, removed or updated, first unlock after a restart)",
        "Avviso di aggiornamento: quando esce una nuova versione compare un riquadro sulla home con «Scarica» (controllo al massimo una volta al giorno, si può spegnere in Informazioni)" to "Update notice: when a new version is out a card on the home offers «Download» (checked at most once a day, can be turned off in About)",
    )),
    Release("0.6.5", "2026-12-24", null, listOf(
        "Widget Android: corretto un crash con più widget nella scheda quando la home cambia disposizione (tastiera, rotazione, drawer)" to "App widgets: fixed a crash with several widgets in the tab when the home changes layout (keyboard, rotation, drawer)",
        "Informazioni: «Controlla ora» per cercare subito un aggiornamento" to "About: «Check now» to look for an update right away",
    )),
)
