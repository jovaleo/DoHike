package com.jovaleo.dohike.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class JsonTest {

    @Test
    fun `legge oggetti, elenchi e valori`() {
        val letto = Json.leggi(""" { "a" : [1, -2.5, 1.2e3], "b": {"c": true, "d": false, "e": null}, "f": [], "g": {} } """)
        val atteso = mapOf(
            "a" to listOf(1.0, -2.5, 1200.0),
            "b" to mapOf("c" to true, "d" to false, "e" to null),
            "f" to emptyList<Any>(),
            "g" to emptyMap<String, Any>(),
        )
        assertEquals(atteso, letto)
        assertNull(Json.leggi("null"))
    }

    @Test
    fun `nelle scritte ci sono accenti e lettere speciali`() {
        assertEquals("Più \"su\" \\ / è\nqui", Json.leggi(""""Più \"su\" \\ \/ \u00e8\nqui""""))
    }

    @Test
    fun `rifiuta quello che non si capisce`() {
        for (testo in listOf("", "ciao", "[1,", "[1 2]", """{"a" 1}""", """{"a":1""", "\"a", "\"\\u00zz\"", "[1] 2", "<html>")) {
            assertThrows(testo, IOException::class.java) { Json.leggi(testo) }
        }
    }
}
