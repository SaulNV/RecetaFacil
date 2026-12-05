package mx.ipn.upiicsa.recetafacil.ui.scan

import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.repository.PrescriptionRepository
import mx.ipn.upiicsa.recetafacil.domain.DoseScheduleCalculator
import mx.ipn.upiicsa.recetafacil.domain.FormField
import mx.ipn.upiicsa.recetafacil.domain.MedicationForm
import mx.ipn.upiicsa.recetafacil.domain.MedicationValidator
import mx.ipn.upiicsa.recetafacil.domain.PrescriptionParser
import mx.ipn.upiicsa.recetafacil.ocr.OcrService
import mx.ipn.upiicsa.recetafacil.util.PhotoStore
import java.io.File
import java.time.LocalDateTime

enum class ScanStep { CAPTURE, PROCESSING, REVIEW }

data class ScanUiState(
    val step: ScanStep = ScanStep.CAPTURE,
    val photoPath: String? = null,
    val ocrText: String = "",
    val forms: List<MedicationForm> = emptyList(),
    /** Errores de validación por índice de medicamento. */
    val errors: Map<Int, Map<FormField, String>> = emptyMap(),
    val firstHour: Int = 8,
    val firstMinute: Int = 0,
    val message: String? = null,
    val saving: Boolean = false,
    val savedId: String? = null,
)

/**
 * El estado del flujo vive aquí y no en la Activity: al rotar la pantalla o
 * cambiar de app los datos capturados no se pierden (caso CP-04).
 * La ruta de la foto y el texto OCR además se guardan en SavedStateHandle
 * para sobrevivir a que el sistema mate el proceso.
 */
class ScanViewModel(
    private val handle: SavedStateHandle,
    private val ocr: OcrService,
    private val photos: PhotoStore,
    private val repo: PrescriptionRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    init {
        val now = LocalDateTime.now().plusMinutes(5)
        _state.update { it.copy(firstHour = now.hour, firstMinute = now.minute) }
        // Restauración tras muerte del proceso: se vuelve a analizar el texto guardado.
        val savedPath: String? = handle[KEY_PHOTO]
        val savedText: String? = handle[KEY_OCR]
        if (savedPath != null && savedText != null) {
            showReview(savedPath, savedText)
        }
    }

    fun newPhotoFile(): File = photos.newPhotoFile()

    fun onPhotoCaptured(file: File) = processPhoto(file)

    fun onImagePicked(uri: Uri) {
        viewModelScope.launch {
            runCatching { photos.importFromUri(uri) }
                .onSuccess { processPhoto(it) }
                .onFailure { e -> _state.update { it.copy(message = "No se pudo abrir la imagen: ${e.message}") } }
        }
    }

    fun onCameraError(message: String) {
        _state.update { it.copy(message = message) }
    }

    private fun processPhoto(file: File) {
        _state.update { it.copy(step = ScanStep.PROCESSING, photoPath = file.absolutePath, message = null) }
        viewModelScope.launch {
            val text = runCatching { ocr.readText(file) }.getOrElse { e ->
                Log.w(TAG, "OCR falló", e)
                ""
            }
            handle[KEY_PHOTO] = file.absolutePath
            handle[KEY_OCR] = text
            showReview(file.absolutePath, text)
        }
    }

    private fun showReview(path: String, text: String) {
        val parsed = PrescriptionParser.parse(text)
        Log.d(TAG, "OCR: ${text.length} caracteres, ${parsed.size} medicamentos detectados")
        val forms = parsed.map { MedicationForm.from(it) }.ifEmpty { listOf(MedicationForm()) }
        _state.update {
            it.copy(
                step = ScanStep.REVIEW,
                photoPath = path,
                ocrText = text,
                forms = forms,
                errors = emptyMap(),
                message = when {
                    text.isBlank() -> "No se pudo leer texto en la foto. Captura los datos a mano o toma otra foto con más luz."
                    parsed.isEmpty() -> "No identificamos medicamentos. Revisa el texto y captúralos a mano."
                    parsed.any { p -> !p.isComplete } -> "Revisa los campos marcados: no se pudieron leer con claridad."
                    else -> null
                },
            )
        }
    }

    fun updateForm(index: Int, form: MedicationForm) {
        _state.update { s ->
            s.copy(
                forms = s.forms.toMutableList().also { it[index] = form },
                errors = s.errors - index,
            )
        }
    }

    fun addForm() = _state.update { it.copy(forms = it.forms + MedicationForm()) }

    fun removeForm(index: Int) = _state.update { s ->
        s.copy(forms = s.forms.filterIndexed { i, _ -> i != index }, errors = emptyMap())
    }

    fun setFirstDose(hour: Int, minute: Int) = _state.update { it.copy(firstHour = hour, firstMinute = minute) }

    fun retake() {
        photos.delete(_state.value.photoPath)
        handle.remove<String>(KEY_PHOTO)
        handle.remove<String>(KEY_OCR)
        _state.value = ScanUiState(firstHour = _state.value.firstHour, firstMinute = _state.value.firstMinute)
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        if (s.forms.isEmpty()) {
            _state.update { it.copy(message = "Agrega al menos un medicamento") }
            return
        }
        // Validación de entradas: no se inserta nada en Room si hay errores (CP-01).
        val errors = s.forms.mapIndexedNotNull { i, f ->
            MedicationValidator.validate(f).takeIf { it.isNotEmpty() }?.let { i to it }
        }.toMap()
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = "Corrige los campos marcados en rojo") }
            return
        }
        val uid = auth.currentUid ?: run {
            _state.update { it.copy(message = "Tu sesión expiró, vuelve a iniciar sesión") }
            return
        }
        _state.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            val firstDose = DoseScheduleCalculator.firstDoseAt(LocalDateTime.now(), s.firstHour, s.firstMinute)
            runCatching { repo.save(uid, s.photoPath, s.ocrText, s.forms, firstDose) }
                .onSuccess { id ->
                    handle.remove<String>(KEY_PHOTO); handle.remove<String>(KEY_OCR)
                    _state.update { it.copy(saving = false, savedId = id) }
                }
                .onFailure { e ->
                    Log.e(TAG, "Error al guardar", e)
                    _state.update { it.copy(saving = false, message = "No se pudo guardar: ${e.message}") }
                }
        }
    }

    private companion object {
        const val TAG = "ScanViewModel"
        const val KEY_PHOTO = "photo_path"
        const val KEY_OCR = "ocr_text"
    }
}
