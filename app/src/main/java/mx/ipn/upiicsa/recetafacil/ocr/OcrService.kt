package mx.ipn.upiicsa.recetafacil.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File

/**
 * OCR en el dispositivo con ML Kit (modelo incluido en el APK): funciona sin internet,
 * por lo que escanear una receta también es posible en Modo Avión.
 * Nota: el modelo está optimizado para texto impreso; la letra manuscrita se lee
 * con menor precisión, por eso existe la pantalla de revisión.
 */
class OcrService(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun readText(file: File): String {
        // fromFilePath respeta la orientación EXIF de la foto.
        val image = InputImage.fromFilePath(context, Uri.fromFile(file))
        return recognizer.process(image).await().text
    }
}
