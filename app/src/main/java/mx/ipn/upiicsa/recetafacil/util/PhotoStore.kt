package mx.ipn.upiicsa.recetafacil.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Fotos originales de recetas en el almacenamiento interno (privado) de la app. */
class PhotoStore(private val context: Context) {

    private val dir: File get() = File(context.filesDir, "prescriptions").apply { mkdirs() }

    fun newPhotoFile(): File = File(dir, "${UUID.randomUUID()}.jpg")

    /** Copia una imagen elegida de la galería a almacenamiento interno. */
    suspend fun importFromUri(uri: Uri): File = withContext(Dispatchers.IO) {
        val target = newPhotoFile()
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: error("No se pudo abrir la imagen")
        target
    }

    fun delete(path: String?) {
        if (path != null) File(path).takeIf { it.parentFile == dir }?.delete()
    }
}
