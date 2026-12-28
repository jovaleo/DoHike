package com.jovaleo.dohike.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.random.Random

class ImmagineInteraTest {

    private val disegno = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB).apply {
        val caso = Random(1)
        for (x in 0 until width) for (y in 0 until height) setRGB(x, y, caso.nextInt())
    }

    private fun file(formato: String) =
        ByteArrayOutputStream().also { assertTrue(ImageIO.write(disegno, formato, it)) }.toByteArray()

    @Test
    fun `un'immagine completa va bene`() {
        assertTrue(immagineIntera(file("png")))
        assertTrue(immagineIntera(file("jpg")))
    }

    @Test
    fun `un'immagine tagliata si riconosce dovunque si sia fermata`() {
        for (formato in listOf("png", "jpg")) {
            val intera = file(formato)
            for (parte in listOf(5, 25, 50, 75, 99)) {
                assertFalse("$formato al $parte%", immagineIntera(intera.copyOf(intera.size * parte / 100)))
            }
            assertFalse(immagineIntera(intera.copyOf(intera.size - 40)))
        }
    }

    @Test
    fun `un file vuoto non è un'immagine, di un formato sconosciuto ci si fida`() {
        assertFalse(immagineIntera(ByteArray(0)))
        assertTrue(immagineIntera("RIFF....WEBP".toByteArray()))
    }
}
