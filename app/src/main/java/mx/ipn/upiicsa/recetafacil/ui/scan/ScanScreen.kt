package mx.ipn.upiicsa.recetafacil.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import mx.ipn.upiicsa.recetafacil.domain.FormField
import mx.ipn.upiicsa.recetafacil.domain.MedicationForm
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider
import java.io.File

@Composable
fun ScanScreen(
    contentPadding: PaddingValues,
    onSaved: (String) -> Unit,
    vm: ScanViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }

    Box(Modifier.fillMaxSize().padding(contentPadding)) {
        when (state.step) {
            ScanStep.CAPTURE -> CaptureStep(vm, state.message)
            ScanStep.PROCESSING -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Leyendo la receta…", style = MaterialTheme.typography.titleMedium)
            }
            ScanStep.REVIEW -> ReviewStep(state, vm)
        }
    }
}

// ------------------------------------------------------------------
// Paso 1: cámara con manejo de permisos en tiempo de ejecución
// ------------------------------------------------------------------
@Composable
private fun CaptureStep(vm: ScanViewModel, message: String?) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(context.hasCameraPermission()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        askedOnce = true
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onImagePicked(uri)
    }
    // Si el usuario regresa de Ajustes tras conceder el permiso, se vuelve a comprobar.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasPermission = context.hasCameraPermission() }

    LaunchedEffect(Unit) {
        if (!hasPermission && !askedOnce) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val pickFromGallery = {
        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    if (hasPermission) {
        CameraPreview(
            newFile = vm::newPhotoFile,
            onCaptured = vm::onPhotoCaptured,
            onError = vm::onCameraError,
            onGallery = pickFromGallery,
            message = message,
        )
    } else {
        // CP-02: el permiso negado no cierra la app; se explica y se ofrecen alternativas.
        val permanentlyDenied = askedOnce && context.findActivity()
            ?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(64.dp))
            Text("Necesitamos la cámara", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Usamos la cámara solo para fotografiar tu receta y leer los medicamentos. " +
                    "La foto se guarda en tu cuenta para que puedas consultarla después.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (permanentlyDenied) {
                Button(onClick = { context.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Abrir ajustes para habilitarla")
                }
            } else {
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Permitir cámara") }
            }
            OutlinedButton(onClick = pickFromGallery, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.size(8.dp)); Text("Elegir foto de la galería")
            }
        }
    }
}

@Composable
private fun CameraPreview(
    newFile: () -> File,
    onCaptured: (File) -> Unit,
    onError: (String) -> Unit,
    onGallery: () -> Unit,
    message: String?,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    var capturing by remember { mutableStateOf(false) }

    // La cámara se enlaza al ciclo de vida: se libera sola al salir o pasar a segundo plano.
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                provider?.unbindAll()
                provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            } catch (e: Exception) {
                onError("No se pudo abrir la cámara: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.TopCenter).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card {
                Text(
                    message ?: "Coloca la receta completa dentro de la pantalla, con buena luz.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(onClick = onGallery, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Elegir de la galería")
            }
            FilledIconButton(
                enabled = !capturing,
                onClick = {
                    capturing = true
                    val file = newFile()
                    imageCapture.takePicture(
                        ImageCapture.OutputFileOptions.Builder(file).build(),
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                capturing = false
                                onCaptured(file)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                capturing = false
                                onError("No se pudo tomar la foto, intenta de nuevo")
                            }
                        },
                    )
                },
                modifier = Modifier.size(80.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Tomar foto", modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.size(56.dp))
        }
    }
}

// ------------------------------------------------------------------
// Paso 2: revisión y corrección antes de guardar
// ------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewStep(state: ScanUiState, vm: ScanViewModel) {
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Revisa lo que entendimos", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Compara con la foto y corrige lo necesario antes de guardar.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        state.photoPath?.let { path ->
            item {
                AsyncImage(
                    model = File(path),
                    contentDescription = "Foto de la receta",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                )
            }
        }
        state.message?.let { msg ->
            item {
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
            }
        }
        itemsIndexed(state.forms) { index, form ->
            MedicationFormCard(
                index = index,
                form = form,
                errors = state.errors[index].orEmpty(),
                canRemove = state.forms.size > 1,
                onChange = { vm.updateForm(index, it) },
                onRemove = { vm.removeForm(index) },
            )
        }
        item {
            OutlinedButton(onClick = vm::addForm, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp)); Text("Agregar otro medicamento")
            }
        }
        item {
            OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Primera toma: %02d:%02d".format(state.firstHour, state.firstMinute))
            }
        }
        item {
            Button(
                onClick = vm::save,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (state.saving) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Text("Guardar y programar recordatorios")
            }
            TextButton(onClick = vm::retake, modifier = Modifier.fillMaxWidth()) { Text("Tomar otra foto") }
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(state.firstHour, state.firstMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Hora de la primera toma") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setFirstDose(pickerState.hour, pickerState.minute)
                    showTimePicker = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun MedicationFormCard(
    index: Int,
    form: MedicationForm,
    errors: Map<FormField, String>,
    canRemove: Boolean,
    onChange: (MedicationForm) -> Unit,
    onRemove: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Medicamento ${index + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (canRemove) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Default.Delete, contentDescription = "Quitar medicamento ${index + 1}")
                    }
                }
            }
            Field("Nombre", form.name, errors[FormField.NAME]) { onChange(form.copy(name = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Concentración", form.strength, null, Modifier.weight(1f)) { onChange(form.copy(strength = it)) }
                Field("Dosis", form.doseText, null, Modifier.weight(1f)) { onChange(form.copy(doseText = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Cada (horas)", form.everyHours, errors[FormField.EVERY_HOURS], Modifier.weight(1f), numeric = true) {
                    onChange(form.copy(everyHours = it))
                }
                Field("Por (días)", form.durationDays, errors[FormField.DURATION_DAYS], Modifier.weight(1f), numeric = true) {
                    onChange(form.copy(durationDays = it))
                }
            }
            Field("Indicaciones", form.instructions, null, singleLine = false) { onChange(form.copy(instructions = it)) }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    error: String?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    numeric: Boolean = false,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    // Si el OCR no pudo leer un dato obligatorio, se avisa antes de intentar guardar.
    val hint = error ?: if (value.isBlank() && numeric) "No se pudo leer, complétalo" else null
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = if (hint != null) { { Text(hint) } } else null,
        singleLine = singleLine,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}

// ------------------------------------------------------------------
private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
