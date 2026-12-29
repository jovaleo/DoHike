package com.jovaleo.dohike.core

import java.io.IOException
import java.io.InputStream

/**
 * Lo stile della mappa salvata, dentro l'app: come il telefono disegna sentieri, terreno e simboli.
 *
 * `sentieri.xml` è un tema di Mapsforge, gli altri file sono i suoi simboli.
 */
object StileMappa {

    /** La cartella dei file, tra le risorse dell'app. */
    const val CARTELLA = "/tema/"

    fun apri(file: String): InputStream =
        StileMappa::class.java.getResourceAsStream(CARTELLA + file) ?: throw IOException("Nello stile della mappa manca $file")
}
