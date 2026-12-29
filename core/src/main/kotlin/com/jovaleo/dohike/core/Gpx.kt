package com.jovaleo.dohike.core

import org.w3c.dom.Element
import org.xml.sax.SAXException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Scrive e legge i file GPX, quelli che si scambiano le app per camminare. */
object Gpx {

    fun scrivi(nome: String, traccia: Traccia): String =
        scrivi(nome, traccia.punti.map { Triple(it.punto, it.quotaM, it.ora) }, traccia.foto)

    fun scrivi(nome: String, percorso: Percorso): String =
        scrivi(nome, percorso.punti.map { Triple(it.punto, it.quotaM, null) })

    /**
     * Un percorso da tenere sul telefono: in più ci sono i punti scelti, scritti come rotta, e i numeri che si vedono nel
     * pannello. A rifare i conti dal tracciato verrebbero un po' diversi, perché BRouter misura la strada in un altro modo.
     * I punti del ritorno, se si torna, stanno in una seconda rotta.
     */
    internal fun scriviSalvato(nome: String, itinerario: Itinerario, percorso: Percorso): String = scrivi(
        nome,
        percorso.punti.map { Triple(it.punto, it.quotaM, null) },
        rotte = listOfNotNull(itinerario.andata.ifEmpty { null }, itinerario.ritorno),
        numeri = percorso,
    )

    private fun scrivi(
        nome: String,
        punti: List<Triple<Punto, Double?, Long?>>,
        foto: List<Foto> = emptyList(),
        rotte: List<List<Punto>> = emptyList(),
        numeri: Percorso? = null,
    ): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"DoHike\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (una in foto) {
            append(String.format(Locale.ROOT, "<wpt lat=\"%.6f\" lon=\"%.6f\">", una.punto.latitudine, una.punto.longitudine))
            append("<time>").append(Instant.ofEpochMilli(una.ora)).append("</time><name>Foto</name>")
            append("<link href=\"").append(protetto(una.indirizzo)).append("\"/></wpt>\n")
        }
        for (rotta in rotte) {
            append("<rte>")
            for (tappa in rotta) append("<rtept lat=\"${tappa.latitudine}\" lon=\"${tappa.longitudine}\"/>")
            append("</rte>\n")
        }
        append("<trk><name>").append(protetto(nome)).append("</name>")
        if (numeri != null) {
            append("<extensions><numeri xmlns=\"com.jovaleo.dohike\" distanza=\"${numeri.distanzaM}\"")
            append(" salita=\"${numeri.salitaM}\" discesa=\"${numeri.discesaM}\"/></extensions>")
        }
        append("<trkseg>\n")
        for ((punto, quota, ora) in punti) {
            append(String.format(Locale.ROOT, "<trkpt lat=\"%.6f\" lon=\"%.6f\">", punto.latitudine, punto.longitudine))
            quota?.let { append(String.format(Locale.ROOT, "<ele>%.1f</ele>", it)) }
            ora?.let { append("<time>").append(Instant.ofEpochMilli(it)).append("</time>") }
            append("</trkpt>\n")
        }
        append("</trkseg></trk>\n</gpx>\n")
    }

    /** La traccia registrata in un file; i punti senza ora si saltano. */
    fun leggiTraccia(file: InputStream): Traccia {
        val documento = apri(file)
        return Traccia(
            punti = punti(documento, "trkpt").mapNotNull { (nodo, punto) ->
                val ora = testo(nodo, "time")?.let(::millisecondi) ?: return@mapNotNull null
                PuntoTraccia(punto, quota(nodo), ora)
            },
            foto = punti(documento, "wpt").mapNotNull { (nodo, punto) ->
                val ora = testo(nodo, "time")?.let(::millisecondi) ?: return@mapNotNull null
                val collegamento = nodo.getElementsByTagNameNS("*", "link").item(0) as Element?
                collegamento?.let { Foto(punto, it.getAttribute("href"), ora) }
            },
        )
    }

    /**
     * Un percorso da seguire: la traccia del file o, se non c'è, la rotta.
     * Un GPX non dice né la difficoltà né se i sentieri sono segnati: potrebbero esserlo tutti.
     */
    fun leggiPercorso(file: InputStream): Percorso = percorso(apri(file))

    /** Un percorso scritto con [scriviSalvato]. */
    internal fun leggiSalvato(file: File): PercorsoSalvato {
        val documento = file.inputStream().use(::apri)
        val numeri = documento.getElementsByTagNameNS("*", "numeri").item(0) as Element?
            ?: throw IOException("Non è un percorso salvato dall'app")
        val rotte = documento.getElementsByTagNameNS("*", "rte")
        fun rotta(quale: Int) = (rotte.item(quale) as Element?)?.let { nodo -> punti(nodo, "rtept").map { it.second } }
        return PercorsoSalvato(
            file,
            nome = testo(documento, "name").orEmpty(),
            itinerario = Itinerario(rotta(0).orEmpty(), rotta(1)),
            percorso = percorso(documento).copy(
                distanzaM = numeri.getAttribute("distanza").toDouble(),
                salitaM = numeri.getAttribute("salita").toDouble(),
                discesaM = numeri.getAttribute("discesa").toDouble(),
            ),
        )
    }

    private fun percorso(documento: Element): Percorso {
        val nodi = punti(documento, "trkpt").ifEmpty { punti(documento, "rtept") }
        if (nodi.size < 2) throw IOException("Nel file non c'è un percorso")

        var distanza = 0.0
        val punti = nodi.mapIndexed { i, (nodo, punto) ->
            if (i > 0) distanza += punto.distanzaDa(nodi[i - 1].second)
            PuntoPercorso(punto, distanza, quota(nodo))
        }
        val (salita, discesa) = dislivelli(punti.mapNotNull { it.quotaM })
        val tutto = PezzoPercorso(0.0, distanza, Grado.IGNOTO, segnato = true)
        return Percorso(punti, distanza, salita, discesa, listOf(tutto))
    }

    private fun apri(file: InputStream): Element = try {
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(file).documentElement
    } catch (e: SAXException) {
        throw IOException("Non è un file GPX", e)
    }

    private fun punti(dentro: Element, nome: String): List<Pair<Element, Punto>> {
        val nodi = dentro.getElementsByTagNameNS("*", nome)
        return (0 until nodi.length).mapNotNull { i ->
            val nodo = nodi.item(i) as Element
            val latitudine = nodo.getAttribute("lat").toDoubleOrNull()?.takeIf { it in -85.0..85.0 }
            val longitudine = nodo.getAttribute("lon").toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
            if (latitudine == null || longitudine == null) null else nodo to Punto(latitudine, longitudine)
        }
    }

    private fun quota(nodo: Element): Double? = testo(nodo, "ele")?.toDoubleOrNull()

    private fun testo(nodo: Element, nome: String): String? =
        nodo.getElementsByTagNameNS("*", nome).item(0)?.textContent?.trim()

    private fun millisecondi(ora: String): Long? =
        runCatching { OffsetDateTime.parse(ora).toInstant().toEpochMilli() }.getOrNull()

    /** Un testo qualunque dentro il file: quello che per XML vuol dire altro si scrive in un altro modo o si toglie. */
    private fun protetto(testo: String) = testo.filterNot(Char::isISOControl)
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
