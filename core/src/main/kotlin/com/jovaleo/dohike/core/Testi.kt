package com.jovaleo.dohike.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.DurationUnit

/** Come si scrivono distanze, dislivelli e tempi nelle schermate. Il numero non va mai a capo senza la sua unità. */
object Testi {

    private val GIORNO = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)

    /** Per esempio "850 m" o "7,8 km". */
    fun distanza(metri: Double): String = unito(
        if (metri < 995) "${(metri / 10).roundToInt() * 10} m"
        else String.format(Locale.ITALY, "%.1f km", metri / 1000),
    )

    fun quota(metri: Double): String = unito("${metri.roundToInt()} m")

    /** Arrotondato a 5 minuti, perché è una stima: per esempio "35 min" o "3 h 30 min". */
    fun tempo(durata: Duration): String {
        val minuti = maxOf(5, (durata.toDouble(DurationUnit.MINUTES) / 5).roundToInt() * 5)
        val ore = minuti / 60
        val resto = minuti % 60
        return unito(
            when {
                ore == 0 -> "$resto min"
                resto == 0 -> "$ore h"
                else -> "$ore h $resto min"
            },
        )
    }

    /** Il tempo passato davvero, al minuto: per esempio "12 min" o "1 h 05 min". */
    fun durata(durata: Duration): String {
        val minuti = durata.inWholeMinutes
        return unito(
            if (minuti < 60) "$minuti min"
            else String.format(Locale.ITALY, "%d h %02d min", minuti / 60, minuti % 60),
        )
    }

    /** I sentieri del CAI che danno il grado a questi pezzi, ognuno una volta: per esempio "119 (E), SAV (EE)". */
    fun sentieri(pezzi: List<PezzoPercorso>): String =
        pezzi.map { unito("${it.cai} (${it.grado})") }.distinct().joinToString(", ")

    /** I byte in megabyte interi, almeno 1, o in gigabyte: per esempio "81 MB" o "1,5 GB". */
    fun peso(byte: Long): String = unito(
        if (byte < 1_000_000_000) "${maxOf(1, (byte / 1_000_000.0).roundToInt())} MB"
        else String.format(Locale.ITALY, "%.1f GB", byte / 1_000_000_000.0),
    )

    /** Per esempio "4 dicembre 2026". */
    fun giorno(quando: Instant, fuso: ZoneId = ZoneId.systemDefault()): String = unito(GIORNO.format(quando.atZone(fuso)))

    /** Con lo spazio che non lascia andare a capo. */
    private fun unito(testo: String) = testo.replace(' ', '\u00A0')
}
