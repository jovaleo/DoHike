# DoHike

App Android personale per camminare sui sentieri: percorsi calcolati lungo i sentieri, mappe da usare anche senza rete, registrazione delle uscite, file GPX e meteo.

- Specifica: [docs/specifica.md](docs/specifica.md)
- Istruzioni per Claude Code: [CLAUDE.md](CLAUDE.md)

## Avvertenza

DoHike è un'app personale e gratuita, data così com'è, senza garanzie.

Percorsi, difficoltà, tempi, meteo e posizione possono essere sbagliati o non aggiornati. Un sentiero può essere chiuso o franato, e il telefono può scaricarsi o perdere il segnale.

L'app è un aiuto in più: non sostituisce carta, segnavia, preparazione e prudenza.

Sei tu a valutare se un percorso è adatto a te e alle condizioni del momento, e usi l'app a tuo rischio e pericolo. Nei limiti consentiti dalla legge, gli autori non sono responsabili se ti perdi, ti fai male o ci sono altri danni, a te o ad altri.

## Installare l'app

Dal telefono apri la pagina [Releases](../../releases), scarica l'ultimo file `.apk` e aprilo. Poi è l'app a dire quando esce una versione nuova e, se vuoi, a scaricarla: si installa sopra quella di prima e i dati restano.

## Come si sviluppa

Le modifiche si chiedono a Claude dal telefono; a ogni merge su `main` GitHub Actions costruisce e firma l'APK e lo pubblica in una release.

La chiave di firma non sta nel repository. Servono due segreti (Settings > Secrets and variables > Actions): `ANDROID_KEYSTORE_BASE64`, la chiave scritta come testo, e `ANDROID_KEYSTORE_PASSWORD`, la sua password.

## Licenza

Il codice di DoHike è open source, con licenza [MIT](LICENSE). Le parti di altri tengono la loro: BRouter (MIT), Mapsforge (LGPL 3), AndroidSVG e Kotlin (Apache 2.0), i dati ricavati da OpenStreetMap (ODbL 1.0). Si leggono tutte nell'app, nel menu, in «Informazioni».

## Da dove vengono le mappe

Dati © [OpenStreetMap](https://www.openstreetmap.org/copyright) e contributori. Mappa [OpenTopoMap](https://opentopomap.org) (CC-BY-SA), qui schiarita, percorsi segnati e gradi del CAI [Waymarked Trails](https://hiking.waymarkedtrails.org) (CC-BY-SA), qui tutti in rosso, libreria [Mapsforge](https://github.com/mapsforge/mapsforge) (LGPL 3). Mappe senza rete [OpenAndroMaps](https://www.openandromaps.org) ([CC BY-NC-ND 4.0](https://creativecommons.org/licenses/by-nc-nd/4.0/deed.it)). Percorsi calcolati con [BRouter](https://github.com/abrensch/brouter) (MIT) e i suoi dati, ricavati da OpenStreetMap. Ricerca dei posti [Nominatim](https://nominatim.org), previsioni [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
