package com.jovaleo.dohike.core

import btools.mapaccess.OsmNode
import btools.router.OsmNodeNamed
import btools.router.OsmTrack
import btools.router.RoutingContext
import btools.router.RoutingEngine
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Perché un percorso non si è potuto calcolare. */
enum class MotivoFallimento { LONTANO_DAI_SENTIERI, NESSUN_COLLEGAMENTO, TROPPO_LUNGO, DATI_MANCANTI, ALTRO }

class PercorsoNonTrovato(val motivo: MotivoFallimento, dettaglio: String) : Exception(dettaglio)

/**
 * Calcola i percorsi sui sentieri con BRouter, sul telefono e senza rete.
 *
 * @param cartellaZone dove stanno i dati dei sentieri, scaricati da [ArchivioZone]
 * @param cartellaRegole dove copiare il profilo escursionistico, che BRouter legge da file
 */
class MotorePercorsi(
    private val cartellaZone: File,
    private val cartellaRegole: File,
    private val tempoMassimo: Duration = 60.seconds,
) {
    @Volatile
    private var inCorso: RoutingEngine? = null

    /**
     * Il calcolo dura anche diversi secondi: va chiamato fuori dalla schermata principale.
     *
     * @param annullato si controlla prima di partire, nel caso [interrompi] sia arrivato troppo presto
     */
    fun calcola(
        tappe: List<Punto>,
        difficoltaMassima: DifficoltaSac = DifficoltaSac.MASSIMA_DI_PARTENZA,
        annullato: () -> Boolean = { false },
    ): Percorso {
        require(tappe.size >= 2) { "Servono almeno la partenza e l'arrivo" }

        val contesto = RoutingContext()
        contesto.localFunction = preparaRegole().path
        contesto.keyValues = mapOf(
            "SAC_scale_limit" to difficoltaMassima.grado.toString(),
            // Di suo il profilo rende solo sconvenienti i sentieri troppo difficili: così li vieta.
            "SAC_access_penalty" to "100000",
            // Nessuna ferrata, nemmeno facile. È già così nel profilo, ma qui non deve cambiare da solo.
            "via_ferrata_scale_limit" to "-1",
        )
        val motore = RoutingEngine(null, null, cartellaZone, tappe.mapIndexed(::nodo), contesto)
        motore.quite = true
        inCorso = motore
        try {
            if (annullato()) motore.terminate()
            motore.doRun(tempoMassimo.inWholeMilliseconds)
        } finally {
            inCorso = null
        }
        motore.errorMessage?.let { throw PercorsoNonTrovato(motivo(it), it) }
        return percorso(motore.foundTrack)
    }

    /** Il percorso con il ritorno, se c'è. Per tornare sulla stessa strada non serve cercarla di nuovo. */
    fun calcola(
        itinerario: Itinerario,
        difficoltaMassima: DifficoltaSac = DifficoltaSac.MASSIMA_DI_PARTENZA,
        annullato: () -> Boolean = { false },
    ): Percorso =
        if (itinerario.stessaStrada) calcola(itinerario.andata, difficoltaMassima, annullato).conRitorno()
        else calcola(itinerario.passaggi, difficoltaMassima, annullato)

    /** Ferma il calcolo in corso, se c'è, che finisce con [PercorsoNonTrovato]. */
    fun interrompi() {
        inCorso?.terminate()
    }

    private fun preparaRegole(): File {
        cartellaRegole.mkdirs()
        for (nome in listOf(TABELLA, PROFILO)) {
            val contenuto = MotorePercorsi::class.java.getResourceAsStream("/percorsi/$nome")
                ?.use { it.readBytes() } ?: throw IOException("Manca $nome")
            val file = File(cartellaRegole, nome)
            // Si riscrive solo se è cambiato: BRouter guarda la data per sapere se rileggerlo.
            if (!file.exists() || !file.readBytes().contentEquals(contenuto)) file.writeBytes(contenuto)
        }
        return File(cartellaRegole, PROFILO)
    }

    /** BRouter usa milionesimi di grado, contati dal polo sud e dall'antimeridiano. */
    private fun nodo(indice: Int, punto: Punto) = OsmNodeNamed(
        OsmNode(
            ((punto.longitudine + 180) * MILIONE).roundToInt(),
            ((punto.latitudine + 90) * MILIONE).roundToInt(),
        ),
    ).apply { name = "tappa$indice" }

    private fun percorso(traccia: OsmTrack): Percorso {
        var distanza = 0.0
        val punti = traccia.nodes.mapIndexed { i, nodo ->
            if (i > 0) distanza += nodo.calcDistance(traccia.nodes[i - 1])
            PuntoPercorso(
                punto = Punto(nodo.iLat / MILIONE - 90, nodo.iLon / MILIONE - 180),
                distanzaM = distanza,
                quotaM = if (nodo.sElev == Short.MIN_VALUE) null else nodo.elev,
            )
        }
        // BRouter conta in un altro modo: così il conto è lo stesso anche per la strada che manca e per quella fatta.
        val (salita, discesa) = dislivelli(punti.mapNotNull { it.quotaM })
        return Percorso(
            punti = punti,
            distanzaM = traccia.distance.toDouble(),
            salitaM = salita,
            discesaM = discesa,
            pezzi = pezzi(traccia),
        )
    }

    /**
     * BRouter descrive ogni tratto con una riga di campi separati da tabulazioni. Le lunghezze sono la somma delle
     * distanze tra i punti, quindi ogni tratto comincia e finisce proprio su un punto del percorso.
     */
    private fun pezzi(traccia: OsmTrack): List<PezzoPercorso> {
        var fine = 0.0
        return traccia.aggregateMessages().map { riga ->
            val campi = riga.split('\t')
            val inizio = fine
            fine += campi[CAMPO_LUNGHEZZA].toInt()
            val etichette = Etichette(campi[CAMPO_ETICHETTE])
            PezzoPercorso(inizio, fine, etichette.grado, etichette.segnato)
        }.uniti()
    }

    private fun motivo(errore: String) = when {
        "not mapped" in errore -> MotivoFallimento.LONTANO_DAI_SENTIERI
        "island detected" in errore || "no track found" in errore -> MotivoFallimento.NESSUN_COLLEGAMENTO
        "timeout" in errore || "memory limit" in errore -> MotivoFallimento.TROPPO_LUNGO
        "datafile" in errore && "not found" in errore -> MotivoFallimento.DATI_MANCANTI
        else -> MotivoFallimento.ALTRO
    }

    private companion object {
        const val PROFILO = "hiking-mountain.brf"
        const val TABELLA = "lookups.dat"
        const val CAMPO_LUNGHEZZA = 3
        const val CAMPO_ETICHETTE = 9
        const val MILIONE = 1_000_000.0
    }
}
