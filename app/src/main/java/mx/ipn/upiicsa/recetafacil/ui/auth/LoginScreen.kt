package mx.ipn.upiicsa.recetafacil.ui.auth

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider

data class LoginUiState(
    val isRegister: Boolean = false,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val loading: Boolean = false,
    val message: String? = null,
)

class LoginViewModel(private val auth: AuthRepository) : ViewModel() {
    // El estado vive en el ViewModel: sobrevive a la rotación de pantalla.
    var state by mutableStateOf(LoginUiState())
        private set

    fun toggleMode() { state = state.copy(isRegister = !state.isRegister, message = null) }
    fun onName(v: String) { state = state.copy(name = v, nameError = null) }
    fun onEmail(v: String) { state = state.copy(email = v, emailError = null) }
    fun onPassword(v: String) { state = state.copy(password = v, passwordError = null) }

    fun submit() {
        val s = state
        val nameError = if (s.isRegister && s.name.isBlank()) "Campo obligatorio" else null
        val emailError = when {
            s.email.isBlank() -> "Campo obligatorio"
            !Patterns.EMAIL_ADDRESS.matcher(s.email.trim()).matches() -> "Correo no válido"
            else -> null
        }
        val passwordError = when {
            s.password.isBlank() -> "Campo obligatorio"
            s.isRegister && s.password.length < 6 -> "Mínimo 6 caracteres"
            else -> null
        }
        if (nameError != null || emailError != null || passwordError != null) {
            state = s.copy(nameError = nameError, emailError = emailError, passwordError = passwordError)
            return
        }
        state = s.copy(loading = true, message = null)
        viewModelScope.launch {
            val result = if (s.isRegister) auth.register(s.name, s.email, s.password)
            else auth.signIn(s.email, s.password)
            // Si tuvo éxito, el authState cambia y la navegación se encarga.
            state = state.copy(loading = false, message = result.exceptionOrNull()?.message)
        }
    }
}

@Composable
fun LoginScreen(vm: LoginViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val s = vm.state
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Icon(
                Icons.Default.MedicalServices, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp)
            )
            Text("RecetaFácil", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Toma una foto de tu receta y nosotros te recordamos cada medicamento.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            if (s.isRegister) {
                OutlinedTextField(
                    value = s.name, onValueChange = vm::onName,
                    label = { Text("Nombre") },
                    isError = s.nameError != null,
                    supportingText = if (s.nameError != null) { { Text(s.nameError) } } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = s.email, onValueChange = vm::onEmail,
                label = { Text("Correo electrónico") },
                isError = s.emailError != null,
                supportingText = if (s.emailError != null) { { Text(s.emailError) } } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = s.password, onValueChange = vm::onPassword,
                label = { Text("Contraseña") },
                isError = s.passwordError != null,
                supportingText = if (s.passwordError != null) { { Text(s.passwordError) } } else null,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            s.message?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = vm::submit,
                enabled = !s.loading,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (s.loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Text(if (s.isRegister) "Crear cuenta" else "Iniciar sesión")
            }
            TextButton(onClick = vm::toggleMode) {
                Text(if (s.isRegister) "Ya tengo cuenta" else "Crear una cuenta nueva")
            }
        }
    }
}
