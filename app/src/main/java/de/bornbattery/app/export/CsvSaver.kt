package de.bornbattery.app.export

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/**
 * CSV-Dateien in den geteilten Speicher schreiben.
 *
 * Ab Android 10 geht das ueber den MediaStore, ohne Speicher-Berechtigung.
 * Unter Android 10 schreibt die App in ihren eigenen App-Ordner, weil dort
 * keine Rechte noetig sind.
 */
object CsvSaver {

    /**
     * Speichert [text] als CSV und nennt den Ort zurueck, den die App im
     * UI zeigen kann.
     */
    fun save(context: Context, baseName: String, text: String): SavedFile {
        val name = makeUnique(baseName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, name, text)
        } else {
            saveInAppFolder(context, name, text)
        }
    }

    private fun makeUnique(baseName: String): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.GERMANY)
            .format(java.util.Date())
        return "born_${baseName}_$stamp.csv"
    }

    private fun saveWithMediaStore(context: Context, name: String, text: String): SavedFile {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Files.getContentUri("external")
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("MediaStore nimmt die Datei nicht an.")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Ausgabestrom nicht bekommen.")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        return SavedFile(name, "Downloads/$name")
    }

    private fun saveInAppFolder(context: Context, name: String, text: String): SavedFile {
        val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: context.filesDir
        val file = File(folder, name)
        FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return SavedFile(name, file.absolutePath)
    }

    data class SavedFile(val name: String, val location: String)
}
