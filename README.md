# DoHike

App Android personale per camminare sui sentieri: percorsi calcolati lungo i sentieri, mappe da usare anche senza rete, registrazione delle uscite, file GPX e meteo.

- Specifica: [docs/specifica.md](docs/specifica.md)
- Istruzioni per Claude Code: [CLAUDE.md](CLAUDE.md)

## Installare l'app

Dal telefono apri la pagina [Releases](../../releases), scarica l'ultimo file `.apk` e aprilo. Gli aggiornamenti si installano sopra la versione precedente e i dati restano.

## Come si sviluppa

Le modifiche si chiedono a Claude dal telefono; a ogni merge su `main` GitHub Actions costruisce e firma l'APK e lo pubblica in una release.

La chiave di firma non sta nel repository. Servono due segreti (Settings > Secrets and variables > Actions): `ANDROID_KEYSTORE_BASE64`, la chiave scritta come testo, e `ANDROID_KEYSTORE_PASSWORD`, la sua password.

## Da dove vengono le mappe

Dati © [OpenStreetMap](https://www.openstreetmap.org/copyright) e contributori. Mappa [OpenTopoMap](https://opentopomap.org) (CC-BY-SA), percorsi segnati [Waymarked Trails](https://hiking.waymarkedtrails.org), libreria [Mapsforge](https://github.com/mapsforge/mapsforge) (LGPL 3). Mappe senza rete [OpenAndroMaps](https://www.openandromaps.org) con il tema Elevate (CC BY-NC-ND 4.0). Percorsi calcolati con [BRouter](https://github.com/abrensch/brouter) (MIT) e i suoi dati, ricavati da OpenStreetMap. Ricerca dei posti [Nominatim](https://nominatim.org), previsioni [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
