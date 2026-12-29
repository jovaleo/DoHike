# Elenco degli impianti

`core/src/main/resources/impianti/impianti.txt` contiene funivie, ovovie e seggiovie d'Italia e dei dintorni: tipo, nome e punti, separati da tabulazioni. I punti vanno dalla stazione bassa a quella alta; dove non è certo quale sia, in fondo alla riga c'è «?». I dati sono di OpenStreetMap (licenza ODbL), ricavati dalle mappe di OpenAndroMaps di dicembre 2026.

Per aggiornarlo:

1. Scaricare `Italy-North.zip` e `Italy-South.zip` da OpenAndroMaps, una volta sola, e aprirli.
2. Compilare `Estrai.java` con le librerie `mapsforge-core`, `mapsforge-map` e `mapsforge-map-reader`, ed eseguirlo su ogni mappa: `java Estrai 14 latMin lonMin latMax lonMax mappa.map > pezzi.txt`. Fino a 43° di latitudine si usa la mappa del Nord, più a sud l'altra.
3. `python3 unisci.py pezzi*.txt` ricuce i pezzi, che le mappe tagliano a riquadri, e scrive `impianti.txt`.
4. `python3 versi.py impianti.txt quote` mette i punti dal basso in alto. Legge le quote delle stazioni dai riquadri [Terrain Tiles](https://registry.opendata.aws/terrain-tiles/) e, dove il dislivello è poco, dal modello del terreno [Copernicus a 30 m](https://registry.opendata.aws/copernicus-dem/), più preciso. Servono le librerie `rasterio` e `pillow`.

Skilift, tappeti e teleferiche per le merci sono esclusi: a chi cammina non servono.
