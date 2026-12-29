# DoHike – istruzioni per Claude Code

App Android personale per camminare sui sentieri, in Kotlin. Ha un solo utente, che la sviluppa dal telefono con Claude e la installa dalle release di GitHub. Legge dal telefono: rispondi in italiano e in modo breve.

La specifica è in `docs/specifica.md`. Leggi la parte che riguarda il lavoro prima di cominciare e seguila. Se qualcosa manca o non torna, chiedi invece di inventare.

## Struttura

- `brouter/`: il motore dei percorsi, copiato da BRouter senza modifiche. Non cambiarlo a mano: vedi `brouter/LEGGIMI.md`.
- `core/`: libreria Kotlin senza Android, con i calcoli su percorsi e tempi e i loro test.
- `app/`: app Android con le schermate, la mappa (Mapsforge) e il GPS.

La chiave di firma sta solo nei segreti di GitHub (`ANDROID_KEYSTORE_BASE64` e `ANDROID_KEYSTORE_PASSWORD`). Non metterla mai nel repository e non rigenerarla: gli aggiornamenti non si installerebbero più.

Dati dell'app: `applicationId` = `com.jovaleo.dohike`, Android minimo 13 (API 33). L'`applicationId` non si cambia: per Android diventerebbe un'altra app e i dati andrebbero persi.

## Comandi

- Test della logica: `./gradlew -p core test`. Con `-p core` non serve la parte Android, che la rete dell'ambiente cloud di solito non lascia scaricare: non provare a installare l'SDK Android.
- L'app la costruisce GitHub Actions (`.github/workflows/android.yml`) a ogni pull request: controlla l'esito e, se fallisce, correggi.
- Al merge su `main` lo stesso flusso firma l'APK e lo pubblica in una release. Il numero di versione lo assegna il flusso: non cambiarlo a mano.

## Come lavorare

- L'app è solo per chi va a piedi: niente modalità bici o auto.
- Una fase della specifica, o una correzione, per pull request.
- Nomi di classi e funzioni in italiano (`StimaTempi`, `FontiMappa`); testi dell'interfaccia in italiano.
- La logica sta in `core`, con i suoi test; `app` contiene schermate, mappa e sensori.
- Le mappe online sono servizi di volontari: niente scaricamenti in massa. Le fonti vanno sempre citate: la scritta sulla mappa si vede almeno 5 secondi, poi si leggono nel menu, in «Informazioni». Sull'immagine da condividere restano.
- Il repository è pubblico: nessun segreto e nessun dato personale, nemmeno nei messaggi dei commit, nelle pull request e nei registri di GitHub Actions. Niente nomi, indirizzi, posizioni vicino a casa, foto o tracce GPX vere. Per le prove usa la zona della Pania della Croce.
