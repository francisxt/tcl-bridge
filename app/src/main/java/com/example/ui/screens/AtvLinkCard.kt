package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.atvremote.AtvDiscovery
import com.example.atvremote.AtvPairingSession
import com.example.atvremote.AtvRemote
import com.example.atvremote.AtvRemoteState
import com.example.atvremote.DiscoveredTv
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado del control directo (Android TV Remote) y botón para vincular. */
@Composable
fun AtvLinkCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    remember(context) { AtvRemote.init(context); true }
    val state by AtvRemote.state.collectAsState()
    var showPairing by remember { mutableStateOf(false) }

    val (dotColor, title) = when {
        !state.isPaired -> AmberWarm to "Control directo sin vincular"
        state.connection == AtvRemoteState.Connection.CONNECTED -> SignalEmerald to "Control directo conectado"
        state.connection == AtvRemoteState.Connection.CONNECTING -> AmberWarm to "Conectando con el TV…"
        else -> SignalEmerald.copy(alpha = 0.6f) to "Control directo vinculado"
    }
    val subtitle = when {
        !state.isPaired -> "Vincula para usar flechas, OK, Atrás, volumen y encendido sin depuración"
        state.lastError != null -> state.lastError!!
        else -> "TV ${state.pairedHost} • se conecta al usar los botones"
    }

    Surface(
        color = ObsidianBackground.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("atv_link_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.lastError != null) AmberWarm else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            TextButton(onClick = { showPairing = true }) {
                Text(if (state.isPaired) "Cambiar" else "Vincular")
            }
        }
    }

    if (showPairing) {
        AtvPairingDialog(onDismiss = { showPairing = false })
    }
}

private sealed interface PairingStep {
    data object ChooseTv : PairingStep
    data class Connecting(val host: String) : PairingStep
    data class EnterCode(val host: String, val session: AtvPairingSession) : PairingStep
    data class Verifying(val host: String, val session: AtvPairingSession) : PairingStep
    data class Done(val host: String) : PairingStep
}

@Composable
private fun AtvPairingDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<PairingStep>(PairingStep.ChooseTv) }
    var error by remember { mutableStateOf<String?>(null) }
    var manualHost by remember { mutableStateOf(AtvRemote.state.value.pairedHost.orEmpty()) }
    var code by remember { mutableStateOf("") }
    val found by remember { AtvDiscovery.discover(context) }.collectAsState(initial = emptyList())

    // Cerrar la conexión de vinculación si se cierra el diálogo a medias.
    DisposableEffect(Unit) {
        onDispose {
            when (val s = step) {
                is PairingStep.EnterCode -> s.session.close()
                is PairingStep.Verifying -> s.session.close()
                else -> Unit
            }
        }
    }

    fun connect(host: String) {
        error = null
        step = PairingStep.Connecting(host)
        scope.launch {
            try {
                val session = withContext(Dispatchers.IO) {
                    AtvPairingSession.start(context, host, clientName = "TCL Voice Bridge (${Build.MODEL})")
                }
                code = ""
                step = PairingStep.EnterCode(host, session)
            } catch (e: Exception) {
                error = e.message ?: "No se pudo conectar con el TV"
                step = PairingStep.ChooseTv
            }
        }
    }

    fun verify(host: String, session: AtvPairingSession) {
        error = null
        step = PairingStep.Verifying(host, session)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { session.finish(code) }
                session.close()
                AtvRemote.onPaired(host)
                step = PairingStep.Done(host)
            } catch (e: Exception) {
                error = e.message ?: "No se pudo vincular"
                // El TV cierra la sesión si el código es incorrecto: volver a empezar.
                session.close()
                step = PairingStep.ChooseTv
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vincular control directo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (val s = step) {
                    PairingStep.ChooseTv -> {
                        Text(
                            "Asegúrate de que el teléfono está en la misma Wi‑Fi que el TV.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (found.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Buscando televisores…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            found.forEach { tv -> FoundTvRow(tv) { connect(tv.host) } }
                        }
                        OutlinedTextField(
                            value = manualHost,
                            onValueChange = { manualHost = it.trim() },
                            label = { Text("O escribe la IP del TV") },
                            placeholder = { Text("192.168.1.50") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is PairingStep.Connecting -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Conectando con ${s.host}…")
                    }
                    is PairingStep.EnterCode -> {
                        Text("Escribe el código de 6 caracteres que aparece en la pantalla del TV.")
                        OutlinedTextField(
                            value = code,
                            onValueChange = { input ->
                                code = input.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                            },
                            label = { Text("Código") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Ascii
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is PairingStep.Verifying -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Verificando código…")
                    }
                    is PairingStep.Done -> Text("¡Listo! El control quedó vinculado con el TV ${s.host}.")
                }
                error?.let { Text(it, color = AmberWarm, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            when (val s = step) {
                PairingStep.ChooseTv -> TextButton(
                    onClick = { connect(manualHost) },
                    enabled = IP_REGEX.matches(manualHost)
                ) { Text("Conectar") }
                is PairingStep.EnterCode -> TextButton(
                    onClick = { verify(s.host, s.session) },
                    enabled = code.length == 6
                ) { Text("Vincular") }
                is PairingStep.Done -> TextButton(onClick = onDismiss) { Text("Cerrar") }
                else -> Unit
            }
        },
        dismissButton = {
            if (step !is PairingStep.Done) {
                Row {
                    if (AtvRemote.state.value.isPaired && step == PairingStep.ChooseTv) {
                        TextButton(onClick = {
                            AtvRemote.forget()
                            onDismiss()
                        }) { Text("Olvidar TV", color = AmberWarm) }
                    }
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    )

    LaunchedEffect(found) {
        // Si solo hay un TV y no hay IP escrita, sugerirlo en el campo.
        if (manualHost.isBlank() && found.size == 1) manualHost = found.first().host
    }
}

@Composable
private fun FoundTvRow(tv: DiscoveredTv, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(tv.name, style = MaterialTheme.typography.bodyMedium)
            Text(tv.host, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val IP_REGEX = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
