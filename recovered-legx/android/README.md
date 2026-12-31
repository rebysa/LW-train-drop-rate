# legX Scanner 0.4.0 — progetto ricostruito

Progetto Android riscritto a partire dall'analisi dell'APK 0.1.0. Il recupero
originale è conservato solo localmente, escluso dal repository e non richiesto
per compilare l'app. Il nuovo codice Java è in
`app/src/main/java/com/legx/scanner/`.

Nome e icona originali legX sono ripristinati dalle risorse dell’APK 0.1.0.
Il logo originale compare anche nell’intestazione della schermata.

## Utilizzo

1. Apri **Rosa** e tocca **Scansiona nomi**. Lo scorrimento automatico è
   attivo inizialmente; il primo avvio spiega come abilitare legX Scorrimento
   nelle impostazioni Accessibilità, se necessario.
2. Autorizza la cattura dello schermo e apri Last War → **Classifica della
   forza → Potenza**, partendo dall'inizio. Lascia leggere e scorrere
   la classifica; se disattivi lo scorrimento automatico, scorri tu lentamente.
3. Torna in legX e tocca **Ferma e verifica**. La scansione viene fermata
   prima di mostrare i nomi acquisiti e le aggiunte e rimozioni della rosa.
4. Correggi l'elenco, sblocca il lucchetto con la password già prevista dalla
   pagina e premi **Salva la rosa verificata**.

I nomi mancanti dall'elenco verificato vengono rimossi dalla rosa al
salvataggio. Nessun aggiornamento della rosa viene eseguito automaticamente
alla fine della scansione. Le letture precedenti vengono sostituite quando
inizi una nuova scansione; l'ultima acquisizione viene conservata localmente.

Per il sorteggio apri **Estrazione**, tocca **Scansiona nomi e punti**,
scansiona la classifica e torna a **Ferma e verifica**. Se la scansione è già
ferma, il pulsante si chiama **Mostra partecipanti**. In questa sezione trovi
il range punti e i comandi del sorteggio. Il range non filtra i nomi letti
per aggiornare la rosa.

## Identità

- La rosa non viene consultata dallo scanner.
- Nomi simili restano distinti; punti uguali non uniscono persone diverse.
- Le chiavi conservano simboli e caratteri Unicode. Vengono normalizzate
  composizione Unicode, maiuscole/minuscole e sequenze di spazi.
- Le letture ripetute dello stesso nome vengono raccolte in una voce.
- La modalità nomi non richiede un punteggio. Per il sorteggio, i punteggi
  accettati sono interi non negativi rappresentabili esattamente in JavaScript.
- Il sorteggio assegna una sola possibilità a ogni nome normalizzato presente
  nel range, anche quando rimangono più righe dello stesso nome. Lo storico
  non esclude vincitori e la rosa non influenza ammissibilità o probabilità.

## Limiti da verificare sul telefono

La scansione Rosa è ora adattata alle due schermate fornite dall'utente
(Classifica della forza, Potenza): prima dell'OCR viene isolata la colonna
Comandante, fra il 37,5% e il 75% della larghezza e fra il 19,5% e l'87%
dell'altezza. Avatar, posizione, badge R1–R5, potenza e intestazioni restano
fuori dall'area. Immagini piccole vengono ingrandite prima del riconoscimento.
La lista prodotta contiene solo nomi e non valori di potenza; il nome della
riga verde viene unito alle eventuali letture ripetute dello stesso nome.

La modalità Estrazione conserva la lettura di nomi e punti della classifica
precedente; i badge R1–R5 non vengono considerati nomi anche in questa modalità.

Il test strumentale esegue lo stesso ritaglio, il modello ML Kit integrato e
il parser di produzione sulle due immagini originali, fornite localmente in
`app/src/androidTest/assets` ed escluse dal repository pubblico:
8 righe per immagine, 14 nomi distinti complessivi, nessun badge o valore
numerico estraneo. La lettura riga per riga a contrasto elevato, confermata a due scale quando
i caratteri differiscono, ora legge `yuki09afll` correttamente. Per differenze
di soli spazi viene mantenuta la forma della prima lettura: `Eltoto6` non
diventa `Eltoto 6`. Le alternative non diventano partecipanti aggiuntivi e
non viene mai consultata la rosa per scegliere il nome. Quando i passaggi
non concordano, nella revisione sono disponibili il ritaglio originale e le
altre letture, separati dalla lista dei nomi. I ritagli sono conservati solo
localmente con l’ultima scansione e rimossi all’avvio di una nuova scansione.
Questo controllo su due schermate non dimostra che una scansione completa del
gioco acquisisca tutte le pagine. Layout diversi, righe parziali e caratteri
non riconosciuti possono ancora produrre omissioni o letture da correggere.

Lo scorrimento attende due letture con testo stabile, salta i fotogrammi
durante il gesto e attende 1,2 secondi prima di leggere nuovamente. Si ferma
dopo tre confronti di pagina invariata o 120 gesti. Questi limiti **non
dimostrano la completezza** della scansione: confronta sempre i nomi prima
di salvare una rosa che rimuoverà gli assenti. La precisione sulla classifica
reale deve ancora essere verificata sul telefono.

## Compilazione

Richiede JDK 17 o successivo, Android SDK 35 e accesso ai repository
Google/Maven per le dipendenze iniziali. Gradle è incluso tramite wrapper.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Il task `syncReviewedHtml` include direttamente `../ocr.html` nell'APK;
non esiste una terza copia dell'HTML da sincronizzare manualmente.
Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Firma e aggiornamento

Il pacchetto conserva `com.legx.scanner`, incrementa versionCode a 7 e usa
versionName 0.4.0. In questa sessione l'APK è firmato con la chiave debug
già presente sul Mac, il cui certificato pubblico coincide con quello
dell'APK originale. Non disinstallare l'app per aggiornarla: usa un
aggiornamento in-place, così lo storage della pagina può essere conservato.
La chiave privata non è inclusa nel progetto o nell'archivio dei sorgenti.

## Verifiche

- Test unitari del parser e dello store in `app/src/test/`.
- Android Lint: zero errori; restano avvisi su versioni SDK, traduzioni e
  JavaScript richiesto dalla pagina locale.
- Test HTML di identità e sincronizzazione in `../../tests/` nel workspace.
- Test OCR sulle due immagini reali con `ScreenshotOcrInstrumentation`.
- Avvio provato su emulatore Android API 37; la classifica reale e lo
  scorrimento nel gioco richiedono ancora una prova sul telefono.

Le schermate personali di test e `ocr-fixture-results.json` rimangono solo
locali e non sono inclusi negli archivi pubblicati.
