package com.jovaleo.dohike.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponenteTest {

    /** L'inizio e la fine di ogni testo. */
    private val attesi = mapOf(
        "MIT" to listOf(
            "Permission is hereby granted, free of charge",
            "OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.",
        ),
        "LGPL 3" to listOf(
            "GNU LESSER GENERAL PUBLIC LICENSE Version 3, 29 June 2007",
            "permanent authorization for you to choose that version for the Library.",
            "GNU GENERAL PUBLIC LICENSE Version 3, 29 June 2007",
            "why-not-lgpl.html",
        ),
        "Apache 2.0" to listOf(
            "Apache License Version 2.0, January 2004",
            "limitations under the License.",
        ),
        "ODbL 1.0" to listOf("opendatacommons.org/licenses/odbl/1-0/"),
    )

    @Test
    fun `di ogni parte si legge la licenza intera`() {
        for (parte in Componente.entries) {
            val testo = parte.testo()
            for (frase in attesi.getValue(parte.licenza)) assertTrue("${parte.nome}: $frase", frase in testo)
        }
    }

    @Test
    fun `ogni parte dice di chi e`() {
        assertTrue("Copyright (c) 2026 autori di DoHike" in Componente.DOHIKE.testo())
        assertTrue("Copyright (c) 2019 BRouter contributors" in Componente.BROUTER.testo())
        assertTrue("mapsforge.org" in Componente.MAPSFORGE.testo())
        assertTrue("Paul LeBeau" in Componente.ANDROIDSVG.testo())
        assertTrue("JetBrains s.r.o." in Componente.KOTLIN.testo())
        assertTrue("Stephen Colebourne & Michael Nascimento Santos" in Componente.KOTLIN.testo())
        assertTrue("© OpenStreetMap" in Componente.IMPIANTI.testo())
    }

    @Test
    fun `le righe di un paragrafo sono unite e i paragrafi restano divisi`() {
        val testo = Componente.MAPSFORGE.testo()
        assertTrue(
            "\n\nCopyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/> Everyone is permitted to copy " +
                "and distribute verbatim copies of this license document, but changing it is not allowed.\n\n" in testo,
        )
        assertFalse(Regex("[^\n]\n[^\n]") in testo)
        assertFalse("\n\n\n" in testo)
    }
}
