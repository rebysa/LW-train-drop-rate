# legX — scanner Android e sorteggio

L'app Android 0.4.0 legge i nomi dalla schermata **Classifica della forza →
Potenza** di Last War. La revisione della rosa mostra aggiunte, rimozioni e
ritagli delle letture dubbie prima del salvataggio.

- [Scarica APK e sorgenti 0.4.0](https://github.com/rebysa/LW-train-drop-rate/releases/tag/v0.4.0)
- [Progetto Android e istruzioni](recovered-legx/android/README.md)
- [Pagina inclusa nell'app](recovered-legx/ocr.html)
- [Riepilogo delle verifiche](recovered-legx/android/verification.json)

La scansione dei nomi non usa la rosa per indovinare o sostituire i nickname.
Il sorteggio dell'app assegna una possibilità per nome nel range scelto,
senza escludere chi ha già vinto o chi non compare nella rosa.

## Compilazione Android

Con JDK 17 o successivo e Android SDK 35 configurati:

```sh
cd recovered-legx/android
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Il task di build include direttamente `recovered-legx/ocr.html` nell'APK.
Build, cache, chiavi di firma e materiale di decompilazione non sono inclusi
nel repository. I pacchetti installabili sono allegati alle release.

## Test della pagina dell'app

Richiedono Node.js e Google Chrome installati:

```sh
npm ci
npm test
```

Le schermate personali di prova e i risultati nominativi restano esclusi dal
repository pubblico. Per ripetere il test strumentale, aggiungi localmente
`strength-top.jpeg` e `strength-middle.jpeg` alla cartella ignorata
`recovered-legx/android/app/src/androidTest/assets`.
`ScreenshotOcrInstrumentation` usa il modello OCR dell’app e verifica 8 nomi
per schermata, 14 nomi distinti e la conservazione dei ritagli per la revisione.

## Pagine web esistenti

`index.html`, `ocr.html` e `locales/` mantengono le versioni già presenti sul
sito GitHub. I test qui inclusi riguardano la pagina e le regole dell'app Android.
