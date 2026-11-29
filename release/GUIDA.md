# Sidecar Launcher — guida rapida

## Installazione

1. Serve **Android 13 o superiore**. Installa `sidecar_launcher-0.6.0.apk` (consenti "installa app sconosciute"). Se **Play Protect** la blocca o dice che è sconosciuta: *Altri dettagli → Installa comunque* (non è sul Play Store, per questo Google non la conosce).
2. Aprilo e concedi calendario, posizione e foto. Al primo avvio (e dopo gli aggiornamenti importanti) una breve guida mostra i gesti e ti fa scegliere widget, colori, barre e cosa fare in orizzontale; si può saltare e rivedere da *Impostazioni → Sistema*.
3. **Accesso alle notifiche** (serve per player musicale, notifiche e indicazioni di Maps; la guida iniziale ha i pulsanti che aprono le pagine giuste, e si può anche saltare): *Impostazioni → App → Sidecar Launcher → menu ⋮ → Consenti impostazioni con restrizioni*, poi *Accesso alle notifiche → Sidecar Launcher*.
4. Rendilo la home: *Impostazioni → App predefinite → App Home → Sidecar Launcher*.
5. Le foto arrivano dalla galleria del telefono (la cartella del PC compare solo se il telefono è collegato a un PC con `phonedash`).

## Comandi

### Ovunque sulla home
- **Pizzico con due dita** → impostazioni del launcher
- **Swipe verso il basso** o **tocco sulla barra in alto** → tendina delle notifiche

### Lista app (metà bassa)
- **Tocco** → apre l'app
- **Pressione lunga** → info app, oppure (se scelto in *Impostazioni → App*) un menu: rinomina, fissa, nascondi, info app, disinstalla
- **Swipe a destra** → fissa / sblocca in cima (i preferiti stanno in un unico riquadro evidenziato; durante la ricerca le app fissate hanno la puntina)
- **Swipe a sinistra** → nasconde l'app
- Opzione *Impostazioni → App → In verticale → Fissate + tutte le app*: le app fissate restano sempre visibili (2 per riga con solo icone) e **«Tutte le app»** apre il drawer
- **"Cerca app"** in cima → ricerca per nome (anche quello originale delle app rinominate), anche tra le app nascoste; Invio apre la prima trovata. Opzionale: se resta una sola app si apre da sola

### Orologio (in basso a sinistra)
- **Pressione lunga** → app Orologio
- **Swipe a destra/sinistra** → pagine a scorrimento continuo (orologio, ore lavorate Billable se configurate)
- **Cerca** → ricerca Google o il browser scelto · **icona fotocamera** → Fotocamera (entrambi si possono togliere)
- L'orologio con la data si può togliere del tutto (*Widget e orologio → Pagine sotto l'orologio*)

### Widget (metà alta)
- **Tocco sulle tab** o **swipe orizzontale** → Notifiche, Agenda, Casa, Meteo, Foto
- **Doppio tap** ovunque sui widget (anche sopra liste e pulsanti) → mostra / nasconde il player musicale; se non c'è niente in riproduzione compare un player vuoto con "Apri" l'ultima app musicale usata. Senza widget, il doppio tap va fatto nella metà alta (orologio o spazio vuoto)
- **Pressione lunga**:

  | Widget | Apre |
  |---|---|
  | Agenda | Google Calendar |
  | Casa | Google Home o Home Assistant |
  | Meteo | meteo Google |
  | Foto | slideshow a schermo intero (tocco per chiudere) |
  | Timer | app Orologio (timer) |
  | Navigazione | Google Maps |
  | Notifiche | cronologia notifiche |

- **Agenda**: lista dei prossimi 7 giorni, oppure calendario del mese (*Impostazioni → Calendari → Vista*): frecce o swipe verticale per cambiare mese, tocco su un giorno per vederne gli impegni, tocco sul titolo per tornare a oggi
- **Timer** (da attivare in *Widget e orologio*): gira la rotella e tocca il centro, oppure scegli 1/3/5/10/15/30 min. I timer li fa suonare l'app Orologio (funzionano anche a telefono bloccato); mentre un timer corre lo schermo resta acceso. Tocco su un timer → app Orologio per mettere in pausa o fermare
- **Navigazione** (da attivare): durante la navigazione di Google Maps (o Waze) mostra freccia, distanza, via e orario di arrivo; si apre da sola quando parte la navigazione, tocco → torna a Maps
- **Widget Android** (da attivare): ospita i widget veri delle altre app (Google Tasks, Keep, Todoist, meteo…). «Aggiungi un widget», poi Android chiede una volta il permesso; «Modifica» per riordinarli o toglierli
- **Notifiche**: tocco apre l'app, **X** in alto a destra elimina
- **Casa**: tocco accende/spegne un dispositivo, pressione lunga lo nasconde

### Player
Compare da solo quando c'è musica: precedente / play-pausa / successivo.
- Se più app hanno un player (es. Spotify e un podcast) compaiono dei **pallini**: **swipe di lato** per passare dall'una all'altra
- **Pressione lunga** sul player → apre l'app che sta suonando

### In orizzontale
Gira il telefono (con la rotazione automatica attiva): a sinistra orologio, data, meteo e i prossimi due giorni (o il player quando c'è musica), al centro i widget, a destra la **barra delle app fissate**.
- **⋮** in fondo alla barra (o **swipe verso sinistra** sulla barra) → **tutte le app**: app recenti, griglia A–Z e **indice delle lettere** sul bordo (tocca o scorri per saltare, senza tastiera). **Swipe a destra**, **X** o **Indietro** per chiudere
- **🔍** in cima alla barra → ricerca: i risultati compaiono in una riga sopra la tastiera
- **Pressione lunga** su un'app → menu (rinomina, fissa, nascondi, info, disinstalla)
- La barra di stato mostra anche il testo dell'ultima notifica
- I widget possono essere gli stessi del verticale o scelti a parte (*Widget e orologio → Widget in orizzontale*)
- **Standby** (se attivo): in orizzontale e senza tocchi per un po' (solo in carica, o anche a batteria se scelto) → orologio grande (di notte si scurisce) o foto; un tocco torna al launcher. Non parte mai durante una navigazione (auto) o con un timer attivo (cucina)

**Indietro** chiude impostazioni, ricerca e slideshow.

## Impostazioni (pizzico)

Ogni categoria ha sotto il nome una riga che dice cosa contiene.

| Categoria | Cosa contiene |
|---|---|
| **Aspetto** | colori: dallo sfondo, dal PC (se collegato) o palette (8 predefinite o colore personalizzato) · sfondo nero, scuro tenue o immagine (con trasparenza regolabile di riquadri e pillole) · barra di stato personalizzata (batteria + notifiche a pallini o a carosello) o di sistema · barra gesture · animazioni (player, zoom delle foto) · lingua |
| **Disposizione** | uno schema del telefono: tieni premuto e trascina l'orologio (accanto alla lista, sopra il widget grande, nella barra di stato, nascosto), la lista app (destra/sinistra), il widget grande (visibile/nascosto) e la barra di ricerca (sotto la colonna, sotto la lista, nascosta); in orizzontale l'orologio e il lato della barra delle app fissate |
| **Schermata home** | widget in verticale e, se vuoi diversi, in orizzontale (compresi Timer e Navigazione) · pagine sotto l'orologio (anche nessuna) e orologio in alto senza widget · barra di ricerca (Google o un browser) e pulsante fotocamera · città del meteo · standby in orizzontale (orologio grande o foto, dopo 30 s – 15 min, solo in carica o anche a batteria) |
| **App** | lato della lista · icone e/o nomi, dimensioni, icone a tema, larghezza · pressione lunga: info o menu · apertura automatica se resta una sola app (attesa 0–1 s) · preferite, rinominate e nascoste |
| **Agenda e calendari** | vista lista o mese · quali calendari mostrare |
| **Casa (sperimentale)** | Google Home (collega/scollega), Home Assistant (indirizzo + token di accesso a lunga durata, con «Prova») o Alexa (sito Amazon del tuo account + accesso Amazon; luci, prese, interruttori, termostati) |
| **Foto** | origine (PC o galleria) · album · durata di ogni foto · testi delle canzoni nello slideshow |
| **Ore lavorate** | solo con l'app Pebble installata: URL e parola segreta del backup della watchapp «Billable Hours» |
| **Sistema** | accesso notifiche · launcher predefinito · sfondo di sistema nero · **guida al launcher** (la rivedi da qui) · impostazioni Android |

Le opzioni che dipendono da un'altra scelta restano visibili ma in grigio; la lista si scorre anche sopra di esse.

## Note

- **Google Home** usa un'API non ufficiale: si collega con il proprio account dalle impostazioni e potrebbe smettere di funzionare in futuro.
- **Home Assistant**: il token si crea in Home Assistant → Profilo → Sicurezza → Token di accesso a lunga durata. Il widget mostra luci, interruttori, ventilatori e input_boolean (tocco = accendi/spegni) e i termostati (temperatura e modalità).
- **Billable Hours** serve solo a chi usa quella watchapp Pebble: le sue opzioni compaiono solo se c'è l'app Pebble.
- Con **"Sfondo di sistema nero"** i colori Material You del telefono diventano grigi: meglio scegliere un colore di base in *Sfondo e stile*.
- Per prestazioni migliori dopo l'installazione via adb:
  `adb shell cmd package compile -m speed-profile -f dev.vq.sidecarlauncher`
