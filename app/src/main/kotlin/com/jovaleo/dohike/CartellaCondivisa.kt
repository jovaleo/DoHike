package com.jovaleo.dohike

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Fa leggere alle altre app le immagini che si condividono e ad Android l'APK da installare, e solo quelli.
 *
 * Il permesso vale per un file alla volta e lo dà chi lo manda: nessuno può leggere il resto.
 */
class CartellaCondivisa : ContentProvider() {

    override fun onCreate() = true

    override fun getType(uri: Uri) = if (uri.path.orEmpty().endsWith(".apk")) APK else "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Si può solo leggere")
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val file = file(uri)
        val dati = mapOf<String, Any>(OpenableColumns.DISPLAY_NAME to file.name, OpenableColumns.SIZE to file.length())
        val colonne = (projection?.toList() ?: dati.keys.toList()).filter { it in dati }
        return MatrixCursor(colonne.toTypedArray()).apply { addRow(colonne.map { dati[it] }) }
    }

    /** Cerca il nome tra i file della cartella: così non si può uscirne. */
    private fun file(uri: Uri): File =
        cartella(requireNotNull(context)).listFiles()?.find { it.name == uri.lastPathSegment }
            ?: throw FileNotFoundException("File non trovato")

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        /** Come nel manifesto. */
        private const val NOME = "com.jovaleo.dohike.condivisi"

        const val APK = "application/vnd.android.package-archive"

        fun cartella(context: Context) = File(context.cacheDir, "condivisi")

        fun indirizzo(file: File): Uri = Uri.Builder().scheme("content").authority(NOME).appendPath(file.name).build()
    }
}
