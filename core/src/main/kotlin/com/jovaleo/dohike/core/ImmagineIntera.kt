package com.jovaleo.dohike.core

private val INIZIO_PNG = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
private val FINE_PNG = "IEND".toByteArray()
private val INIZIO_JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
private val FINE_JPEG = byteArrayOf(0xFF.toByte(), 0xD9.toByte())

/** Dopo la fine può restare qualche byte, per esempio quelli di controllo. */
private const val ULTIMI = 32

/**
 * Vero se il file di un'immagine è arrivato fino in fondo.
 *
 * Android disegna anche un'immagine a metà, lasciando nera la parte che manca: bisogna accorgersene
 * prima. Dei formati che qui non si conoscono ci si fida.
 */
fun immagineIntera(file: ByteArray): Boolean = when {
    file.isEmpty() -> false
    file.haInPosizione(0, INIZIO_PNG) -> file.finisceCon(FINE_PNG)
    file.haInPosizione(0, INIZIO_JPEG) -> file.finisceCon(FINE_JPEG)
    else -> true
}

private fun ByteArray.finisceCon(segno: ByteArray) =
    (maxOf(0, size - ULTIMI)..size - segno.size).any { haInPosizione(it, segno) }

private fun ByteArray.haInPosizione(da: Int, segno: ByteArray) =
    da + segno.size <= size && segno.indices.all { this[da + it] == segno[it] }
