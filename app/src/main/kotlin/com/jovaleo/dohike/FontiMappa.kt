package com.jovaleo.dohike

import org.mapsforge.map.layer.download.tilesource.OnlineTileSource

/**
 * Da dove arrivano le immagini della mappa online.
 *
 * Sono servizi gratuiti tenuti da volontari: vanno bene per l'uso personale,
 * non per scaricare intere regioni. Per quello ci saranno le mappe offline.
 */
object FontiMappa {

    const val ZOOM_MINIMO: Byte = 5
    const val ZOOM_MASSIMO: Byte = 17

    /** Quante immagini si chiedono insieme a ciascun servizio. */
    const val RICHIESTE_INSIEME = 4

    /** Quanto si vede la mappa di base: più chiara dell'originale, lascia risaltare i sentieri e il percorso. */
    const val OPACITA_BASE = 0.6f

    /** Mappa topografica con sentieri e curve di livello. */
    val base: OnlineTileSource = fonte("OpenTopoMap", "tile.opentopomap.org", "/")

    /** Percorsi segnati, CAI compresi, da sovrapporre alla mappa di base. */
    val sentieriSegnati: OnlineTileSource =
        fonte("Waymarked Trails", "tile.waymarkedtrails.org", "/hiking/").setAlpha(true)

    private fun fonte(nome: String, sito: String, cartella: String): OnlineTileSource =
        OnlineTileSource(arrayOf(sito), 443)
            .setName(nome)
            .setProtocol("https")
            .setBaseUrl(cartella)
            .setParallelRequestsLimit(RICHIESTE_INSIEME)
            .setZoomLevelMin(ZOOM_MINIMO)
            .setZoomLevelMax(ZOOM_MASSIMO)
            .also { it.userAgent = "DoHike (app personale per Android)" }
}
