# Analisi storica dello scanner legX 0.1.0

Analisi statica dell'APK originale 0.1.0, eseguita prima della ricostruzione.
L'APK superato è stato rimosso durante la pulizia; i sorgenti attuali sono in
`android/` e i risultati aggiornati in `android/verification.json`. L'asset
`assets/ocr.html` è identico byte per byte a `recovered-legx/ocr.html`.
Il bytecode `classes3.dex` è stato disassemblato con il dexdump dell'SDK Android.
L'analisi descrive l'APK originale. Successivamente sono stati corretti entrambi
i file HTML locali: la corrispondenza con la rosa è solo esatta e informativa,
le identità conservano simboli e caratteri Unicode e i punteggi uguali non
accorpano persone diverse. Il nome letto non viene sostituito.
L'APK non è stato modificato: il suo asset non è più identico all'HTML corretto.
Verifica locale: `node tests/player-identity.cjs` (entrambe le versioni).

## Problemi verificabili nel codice

1. **Nomi accorpati automaticamente alla rosa.** In `rosterMatch`, anche senza
   corrispondenza esatta viene accettato il nome più vicino, entro una distanza
   pari ad almeno due modifiche (o circa il 34% della lunghezza del nome).
   Prova eseguita con le funzioni reali dell'HTML in Node: con rosa `[Mario]`,
   la lettura `Maria` viene restituita come `Mario`. Con un abbinamento riuscito
   il codice raggruppa le letture sotto il nome della rosa. È un esempio
   sintetico che dimostra il comportamento, non la prova che sia avvenuto
   per uno specifico giocatore nelle scansioni dell'utente.

2. **Eliminazione per solo punteggio.** In `buildPlayers`, dopo aver costruito
   i giocatori abbinati alla rosa, viene eliminato ogni giocatore non abbinato
   che abbia un punteggio già presente fra gli abbinati:
   `mergeDetections(unmatched).filter(e=>!matchedPts.has(e.points))`.
   Due persone diverse con gli stessi punti possono quindi diventare una sola
   presenza. Si applica quando è attiva l'unione delle letture.

3. **Chiavi dei nomi troppo restrittive nello scanner Android.** `ScanStore.add`
   converte in minuscolo e rimuove tutto tranne `[a-z0-9]`. Scarta una chiave
   con meno di due caratteri. Ad esempio `AB-CD` e `ABCD` condividono la chiave;
   `李明` e `ÉÉ` producono una chiave vuota. La selezione del nome visualizzato
   privilegia la variante più lunga, non quella letta più spesso.

4. **Riconoscimento con coordinate fisse.** `LeaderboardParser.extract` cerca
   le parole del nome con centro orizzontale fra il 28% e il 64% della larghezza
   dello schermo, e i frammenti di punteggio oltre il 66%. Le parole devono
   essere vicine verticalmente al punteggio. Layout diversi o nomi lunghi
   possono produrre letture parziali o nessuna lettura.

5. **Vincoli sui punteggi prima del filtro utente.** Il parser accetta solo
   punteggi di 6–9 cifre. `ScanStore.add` e il ponte HTML accettano invece
   100.000–999.999.999.999: il limite superiore del parser è più restrittivo.
   Nei frammenti di punteggio il parser accetta cifre, punti, virgole e spazi:
   un carattere OCR come `O` al posto di `0` può far perdere il frammento.

6. **Acquisizione subordinata a un controllo visivo del filtro alleanza.**
   `ScanService` passa i risultati al parser solo se trova abbastanza pixel
   con caratteristiche di colore prefissate in una piccola regione fissa,
   vicino all'angolo inferiore destro. Un falso negativo impedisce di
   raccogliere i giocatori del fotogramma, anche se il testo OCR è disponibile.

7. **Fine dello scorrimento stimata.** Il bot si ferma dopo tre confronti
   consecutivi con firma OCR invariata, oppure a 120 scorrimenti. La prima
   condizione indica una fine probabile, non prova che tutti siano stati letti.

## Limiti della verifica

Non sono disponibili letture reali o log della scansione in esame. Questi
riscontri dimostrano percorsi del codice che possono perdere o accorpare
giocatori; non identificano quali nomi siano stati coinvolti sul telefono.
Il controllo della copertura della rosa riutilizza `rosterMatch`, perciò non
costituisce una verifica indipendente della correttezza degli abbinamenti.

## Miglioramenti prioritari

- Conservare il nome letto e distinguere gli abbinamenti esatti da quelli
  suggeriti; non unire automaticamente corrispondenze dubbie.
- Evitare l'eliminazione di persone sulla sola uguaglianza dei punti.
- Conservare caratteri Unicode e segnalare collisioni fra nomi.
- Registrare per ogni scansione letture accettate, scarti e motivazioni,
  abbinamenti alla rosa e conteggio finale dei partecipanti unici.
- Verificare che ogni schermata sia stata elaborata prima di scorrere;
  distinguere scansione completa, interrotta e completezza incerta.

Per modificare e ricompilare la parte Android serve recuperare il progetto
sorgente o predisporre un percorso di ricostruzione dell'APK; l'HTML da solo
non contiene lo scanner nativo.
