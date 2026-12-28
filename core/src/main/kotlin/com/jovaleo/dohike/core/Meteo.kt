package com.jovaleo.dohike.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** Le previsioni per un'ora, nell'ora locale del posto. */
data class OraMeteo(
    val ora: LocalDateTime,
    val gradi: Double,
    /** Da 0 a 100; nulla se il modello non la dà. */
    val probabilitaPioggia: Double?,
    val raffiche: Double?,
    /** Il tempo che fa, secondo la scala WMO. */
    val codice: Int,
)

/** @param fuso quello del posto, che da lontano può essere diverso da quello del telefono */
data class Previsioni(
    val ore: List<OraMeteo>,
    val tramonti: List<LocalDateTime>,
    val fuso: ZoneId = ZoneId.systemDefault(),
) {
    /** Che ore sono lì. */
    fun adesso(): LocalDateTime = LocalDateTime.now(fuso)

    /** Le ore che toccano un'uscita che comincia adesso e finisce a [fine]. */
    fun tra(adesso: LocalDateTime, fine: LocalDateTime): List<OraMeteo> =
        ore.filter { it.ora.plusHours(1) > adesso && it.ora < fine }

    fun prossimoTramonto(adesso: LocalDateTime): LocalDateTime? = tramonti.firstOrNull { it > adesso }
}

/** Le previsioni di Open-Meteo, gratuite e senza chiave per l'uso personale. */
class Meteo(
    private val indirizzo: String = "https://api.open-meteo.com/v1/forecast",
    private val orologio: () -> Long = System::nanoTime,
) {

    private class Salvate(val quando: Long, val previsioni: Previsioni)

    private val salvate = HashMap<String, Salvate>()

    /**
     * Le previsioni di oggi e domani. Per lo stesso posto si richiedono al massimo una volta l'ora, e se
     * in cammino manca la rete valgono quelle di prima.
     */
    @Synchronized
    fun previsioni(punto: Punto, quotaM: Double?): Previsioni {
        val richiesta = richiesta(punto, quotaM)
        val adesso = orologio()
        val prima = salvate[richiesta]
        if (prima != null && adesso - prima.quando < UN_ORA) return prima.previsioni
        return try {
            scarica(richiesta).also { salvate[richiesta] = Salvate(adesso, it) }
        } catch (e: IOException) {
            prima?.previsioni ?: throw e
        }
    }

    private fun scarica(richiesta: String): Previsioni {
        val collegamento = URL(richiesta).openConnection() as HttpURLConnection
        // In montagna la rete è lenta, e intanto non si aspetta: la riga compare quando arriva.
        collegamento.connectTimeout = 15_000
        collegamento.readTimeout = 30_000
        collegamento.setRequestProperty("User-Agent", "DoHike (app personale per Android)")
        try {
            val risposta = collegamento.responseCode
            if (risposta != HttpURLConnection.HTTP_OK) throw IOException("Il server risponde $risposta")
            return leggi(collegamento.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8))
        } finally {
            collegamento.disconnect()
        }
    }

    private fun richiesta(punto: Punto, quotaM: Double?): String {
        // Il modello ha una maglia di chilometri: due decimali bastano, e la posizione esatta non serve.
        val dove = String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", punto.latitudine, punto.longitudine)
        val quota = quotaM?.let { "&elevation=${it.roundToInt()}" }.orEmpty()
        return "$indirizzo?$dove$quota&hourly=temperature_2m,precipitation_probability,weather_code,wind_gusts_10m" +
            "&daily=sunset&forecast_days=2&timezone=auto&format=csv"
    }

    companion object {
        private const val UN_ORA = 3_600_000_000_000L

        private val ORE_DI_CAMMINO = 5..21

        /** In chilometri all'ora: da qui in su in cresta si perde l'equilibrio. */
        private const val RAFFICHE_FORTI = 60.0

        /** La risposta è fatta di tabelle separate da righe vuote: il posto, le ore e i giorni. */
        internal fun leggi(testo: String): Previsioni {
            val tabelle = testo.replace("\r", "").split(Regex("\n\\s*\n")).map { it.trim().lines() }
            val ore = tabelle.firstOrNull { it[0].startsWith("time,") && "temperature_2m" in it[0] }
                ?: throw IOException("Previsioni non leggibili")
            val giorni = tabelle.firstOrNull { it[0].startsWith("time,") && "sunset" in it[0] }
            val posto = tabelle.firstOrNull { it[0].startsWith("latitude,") }.orEmpty().map { it.split(',') }

            val nomi = ore[0].split(',')
            fun colonna(nome: String) = nomi.indexOfFirst { it.startsWith(nome) }
            val gradi = colonna("temperature_2m")
            val pioggia = colonna("precipitation_probability")
            val raffiche = colonna("wind_gusts_10m")
            val codice = colonna("weather_code")

            return Previsioni(
                ore = ore.drop(1).mapNotNull { riga ->
                    val campi = riga.split(',')
                    fun numero(i: Int) = campi.getOrNull(i)?.toDoubleOrNull()?.takeIf { it.isFinite() }
                    OraMeteo(
                        ora = ora(campi[0]) ?: return@mapNotNull null,
                        gradi = numero(gradi) ?: return@mapNotNull null,
                        probabilitaPioggia = numero(pioggia),
                        raffiche = numero(raffiche),
                        codice = numero(codice)?.toInt() ?: return@mapNotNull null,
                    )
                },
                tramonti = giorni.orEmpty().drop(1).mapNotNull { riga -> riga.split(',').getOrNull(1)?.let(::ora) },
                fuso = runCatching { ZoneId.of(posto[1][posto[0].indexOf("timezone")]) }.getOrDefault(ZoneId.systemDefault()),
            )
        }

        private fun ora(testo: String) = runCatching { LocalDateTime.parse(testo) }.getOrNull()

        /** Il tempo a parole, dai codici WMO. */
        fun cielo(codice: Int): String = when (codice) {
            0 -> "sereno"
            1, 2 -> "poco nuvoloso"
            3 -> "coperto"
            45, 48 -> "nebbia"
            in 51..57 -> "pioviggine"
            in 61..67 -> "pioggia"
            in 71..77 -> "neve"
            in 80..82 -> "rovesci"
            85, 86 -> "rovesci di neve"
            in 95..99 -> "temporali"
            else -> "variabile"
        }

        /** Per esempio "coperto, 4–9°, pioggia 60%, raffiche 45 km/h". Conta il peggio tra le ore. */
        fun riassunto(ore: List<OraMeteo>): String {
            val minima = ore.minOf { it.gradi }.roundToInt()
            val massima = ore.maxOf { it.gradi }.roundToInt()
            return listOfNotNull(
                cielo(ore.maxOf { it.codice }),
                if (minima == massima) "$minima°" else "da $minima° a $massima°",
                ore.mapNotNull { it.probabilitaPioggia }.maxOrNull()?.let { "pioggia ${it.roundToInt()}%" },
                ore.mapNotNull { it.raffiche }.maxOrNull()?.let { "raffiche ${it.roundToInt()} km/h" },
            ).joinToString(", ")
        }

        /** Il motivo per ripensarci, per esempio "temporali" o "neve, raffiche 77 km/h", o nulla se non ce n'è. */
        fun pericolo(ore: List<OraMeteo>): String? = listOfNotNull(
            ore.map { it.codice }.filter { it in 71..77 || it == 85 || it == 86 || it >= 95 }.maxOrNull()?.let(::cielo),
            ore.mapNotNull { it.raffiche }.maxOrNull()?.takeIf { it >= RAFFICHE_FORTI }?.let { "raffiche ${it.roundToInt()} km/h" },
        ).joinToString(", ").ifEmpty { null }

        /** Le ore che restano di oggi e quelle di domani, una per riga. Di notte non si cammina: si salta. */
        fun oreDaMostrare(previsioni: Previsioni, adesso: LocalDateTime): String =
            previsioni.ore.filter { it.ora.plusHours(1) > adesso && it.ora.hour in ORE_DI_CAMMINO }
                .groupBy { it.ora.toLocalDate() }
                .map { (giorno, ore) ->
                    val titolo = if (giorno == adesso.toLocalDate()) "Oggi" else "Domani"
                    (listOf(titolo) + ore.map { "${it.ora.hour}:00  ${riga(it)}" }).joinToString("\n")
                }
                .joinToString("\n\n")

        /** Una sola ora in una riga corta, per esempio "coperto, 9°, 60%, 45 km/h". */
        fun riga(ora: OraMeteo): String = listOfNotNull(
            cielo(ora.codice),
            "${ora.gradi.roundToInt()}°",
            ora.probabilitaPioggia?.let { "${it.roundToInt()}%" },
            ora.raffiche?.let { "${it.roundToInt()} km/h" },
        ).joinToString(", ")
    }
}
