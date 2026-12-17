package com.example.syncpass.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.syncpass.data.session.Sesion
import com.example.syncpass.viewmodel.LoginViewModel

@Composable
private fun campoColores() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.Gray,
    cursorColor = Color.White,
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.Gray
)

@Composable
private fun CampoTexto(
    valor: String,
    onChange: (String) -> Unit,
    etiqueta: String,
    tipo: KeyboardType = KeyboardType.Text,
    esPassword: Boolean = false
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onChange,
        label = { Text(etiqueta) },
        colors = campoColores(),
        singleLine = true,
        visualTransformation = if (esPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = tipo, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: (Sesion) -> Unit,
    onIrARegistro: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.sesion) { state.sesion?.let(onLoginSuccess) }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("SyncPass", style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
            Text("Asistencia offline para talleres", color = Color.Gray)
            Spacer(Modifier.height(40.dp))

            CampoTexto(state.correo, viewModel::onCorreo, "Correo", KeyboardType.Email)
            Spacer(Modifier.height(16.dp))
            CampoTexto(state.password, viewModel::onPassword, "Contraseña", KeyboardType.Password, esPassword = true)

            state.error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color(0xFFFF8A80), textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = viewModel::login,
                enabled = !state.cargando,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                if (state.cargando) CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.Black)
                else Text("Ingresar")
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onIrARegistro) {
                Text("¿Vas a asistir a un taller? Crea tu cuenta", color = Color.White)
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Docentes y alumnos usan la cuenta entregada por la institución.",
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun RegistroScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: (Sesion) -> Unit,
    onVolver: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.sesion) { state.sesion?.let(onLoginSuccess) }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Crear cuenta", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text("Perfil Asistente (participante)", color = Color.Gray)
            Spacer(Modifier.height(24.dp))

            CampoTexto(state.nombre, viewModel::onNombre, "Nombre")
            Spacer(Modifier.height(12.dp))
            CampoTexto(state.apellido, viewModel::onApellido, "Apellido")
            Spacer(Modifier.height(12.dp))
            CampoTexto(state.correo, viewModel::onCorreo, "Correo", KeyboardType.Email)
            Spacer(Modifier.height(12.dp))
            CampoTexto(state.password, viewModel::onPassword, "Contraseña (mín. 8)", KeyboardType.Password, esPassword = true)
            Spacer(Modifier.height(12.dp))
            CampoTexto(state.password2, viewModel::onPassword2, "Repite la contraseña", KeyboardType.Password, esPassword = true)

            state.error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color(0xFFFF8A80), textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = viewModel::registrar,
                enabled = !state.cargando,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                if (state.cargando) CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.Black)
                else Text("Registrarme")
            }
            TextButton(onClick = onVolver) { Text("Ya tengo cuenta", color = Color.White) }
        }
    }
}
