package com.jovaleo.dohike.core

import java.io.IOException

/**
 * Le parti di cui è fatto l'APK, con le loro licenze: chi riceve l'app deve poterle leggere.
 * Quando si aggiunge una libreria, o dei dati altrui, si aggiunge anche qui.
 *
 * @property licenza il nome breve
 * @param nota che cos'è e di chi è
 * @param testi i file di `licenze/` con i testi interi
 */
enum class Componente(
    val nome: String,
    val licenza: String,
    private val nota: String,
    private vararg val testi: String,
) {
    DOHIKE(
        "DoHike",
        "MIT",
        "Il codice dell'app, da cui la si può ricostruire: github.com/jovaleo/DoHike",
        "dohike",
    ),
    BROUTER(
        "BRouter",
        "MIT",
        "Calcola i percorsi sui sentieri: github.com/abrensch/brouter",
        "brouter",
    ),
    MAPSFORGE(
        "Mapsforge",
        "LGPL 3",
        "Disegna le mappe: github.com/mapsforge/mapsforge\n\n" +
            "Copyright 2010-2025 mapsforge.org, devemux86, Ludwig M Brinckmann, Sublimis e altri.\n\n" +
            "Mapsforge e il suo uso in DoHike sono coperti dalla licenza LGPL 3, che completa la GPL 3: " +
            "qui sotto ci sono tutte e due.",
        "lgpl-3",
        "gpl-3",
    ),
    ANDROIDSVG(
        "AndroidSVG",
        "Apache 2.0",
        "Disegna i simboli sulle mappe: github.com/BigBadaboom/androidsvg\n\n" +
            "Copyright 2013-2018 Paul LeBeau, Cave Rock Software Ltd.",
        "apache-2",
    ),
    KOTLIN(
        "Kotlin",
        "Apache 2.0",
        "Il linguaggio dell'app, con le annotazioni di JetBrains: kotlinlang.org\n\n" +
            "Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.\n\n" +
            "Una piccola parte viene da ThreeTenBp: la sua licenza BSD è in fondo.",
        "apache-2",
        "threeten",
    ),
    IMPIANTI(
        "Elenco degli impianti",
        "ODbL 1.0",
        "Funivie, ovovie e seggiovie: dati © OpenStreetMap e contributori, con la Open Database License 1.0.\n\n" +
            "Il testo della licenza è su opendatacommons.org/licenses/odbl/1-0/",
    );

    /** La nota e poi i testi interi. */
    fun testo(): String = (listOf(nota) + testi.map(::leggi)).joinToString("\n\n")

    /** I testi vanno a capo ogni 75 lettere, troppe per un telefono: le righe di un paragrafo si uniscono. */
    private fun leggi(nome: String): String {
        val file = Componente::class.java.getResourceAsStream("/licenze/$nome.txt")
            ?: throw IOException("Manca la licenza $nome")
        val paragrafi = file.bufferedReader().use { it.readText() }.trim().split(Regex("\n\\s*\n"))
        return paragrafi.joinToString("\n\n") { paragrafo ->
            paragrafo.lines().joinToString(" ") { it.trim() }
        }
    }
}
