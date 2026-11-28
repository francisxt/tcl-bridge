package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.BridgeUiState
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TclCoral
import com.example.ui.tv.tvFocusHighlight
import com.example.ui.tv.TvPillShape

@Composable
fun AlexaSetupScreen(
    uiState: BridgeUiState,
    alexaConnection: AlexaConnectionInfo,
    onToggleLocalServer: () -> Unit,
    onRegenerateToken: () -> Unit,
    onSavePort: (String) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onAllowQueryTokenChanged: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showToken by rememberSaveable { mutableStateOf(false) }
    var portInput by rememberSaveable { mutableStateOf(uiState.port.toString()) }

    LaunchedEffect(uiState.port) {
        portInput = uiState.port.toString()
    }

    val maskedToken = remember(uiState.authToken) {
        if (uiState.authToken.length > 8) {
            "${uiState.authToken.take(4)}••••••••••••${uiState.authToken.takeLast(4)}"
        } else {
            "••••••••"
        }
    }

    val firestoreAlexaSnippet = remember(uiState.currentUserId, uiState.firestoreDatabaseId) {
        """
// Ejemplo Alexa Skill (Node.js / AWS Lambda con firebase-admin)
const db = getFirestore("${uiState.firestoreDatabaseId}");
await db.collection("users")
  .doc("${uiState.currentUserId}")
  .collection("tv_commands")
  .add({
    userId: "${uiState.currentUserId}",
    phrase: "abre youtube",
    actionCode: "open_youtube",
    source: "alexa_cloud",
    status: "PENDING",
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  });
        """.trimIndent()
    }

    val localCurlSnippet = buildString {
        append("curl -X POST \"${uiState.endpointUrl}\" \\\n")
        append("  -H \"Authorization: Bearer ${if (showToken) uiState.authToken else "<TU_TOKEN>"}\" \\\n")
        append("  -H \"Content-Type: application/json\" \\\n")
        append("  -d '{\"phrase\": \"abre youtube\"}'")
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.alexa_setup_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tu puente en la nube Firebase ya está activo. Aquí tienes tus identificadores para enlazar tu Skill de Alexa o usar la red local.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AlexaConnectionStatusCard(
                info = alexaConnection,
                showSetupAction = false
            )
        }

        item {
            CloudArchitectureFlowCard()
        }

        // Cloud Bridge (Firebase Firestore) Configuration Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AlexaCyan.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SignalEmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = SignalEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Puente en la nube (Firebase)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sin abrir puertos del router ni IP fija",
                                style = MaterialTheme.typography.bodySmall,
                                color = SignalEmerald
                            )
                        }
                    }

                    CopyableCodeBox(
                        label = "PROYECTO FIREBASE",
                        value = uiState.firebaseProjectId.ifBlank { "Configurado en google-services.json" },
                        copyTag = "copy_project_id_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(uiState.firebaseProjectId))
                            onCopied("ID de proyecto Firebase copiado")
                        }
                    )

                    CopyableCodeBox(
                        label = "BASE DE DATOS FIRESTORE (DATABASE ID)",
                        value = uiState.firestoreDatabaseId,
                        copyTag = "copy_database_id_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(uiState.firestoreDatabaseId))
                            onCopied("Database ID copiado")
                        }
                    )

                    CopyableCodeBox(
                        label = "TU RUTA PRIVADA DE COMANDOS (COLECCIÓN)",
                        value = uiState.cloudCommandsPath,
                        copyTag = "copy_cloud_path_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(uiState.cloudCommandsPath))
                            onCopied("Ruta de colección copiada")
                        }
                    )

                    CopyableCodeBox(
                        label = "CÓDIGO PARA ALEXA SKILL (AWS LAMBDA / FIREBASE ADMIN)",
                        value = firestoreAlexaSnippet,
                        copyTag = "copy_alexa_lambda_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(firestoreAlexaSnippet))
                            onCopied("Código de ejemplo para Alexa Skill copiado")
                        }
                    )
                }
            }
        }

        // Google Account & Sign-Out Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AlexaCyanContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = AlexaCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Cuenta vinculada",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = uiState.userEmail.ifBlank { uiState.currentUserId },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(48.dp)
                            .testTag("sign_out_button"),
                        border = BorderStroke(1.dp, TclCoral.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TclCoral)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salir")
                    }
                }
            }
        }

        // Local HTTP Connector (Optional LAN mode for Home Assistant / Node-RED)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Conector HTTP local (opcional)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Para Home Assistant o Node-RED en tu Wi-Fi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onToggleLocalServer,
                            modifier = Modifier.tvFocusHighlight(TvPillShape)
                                .height(44.dp)
                                .testTag("toggle_server_button"),
                            border = BorderStroke(
                                1.dp,
                                if (uiState.isRunning) TclCoral.copy(alpha = 0.6f) else SignalEmerald.copy(alpha = 0.6f)
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (uiState.isRunning) TclCoral else SignalEmerald
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (uiState.isRunning) "Detener" else "Iniciar")
                        }
                    }

                    CopyableCodeBox(
                        label = "ENDPOINT LOCAL HTTP",
                        value = uiState.endpointUrl,
                        copyTag = "copy_endpoint_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(uiState.endpointUrl))
                            onCopied("URL local copiada")
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = AlexaCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "TOKEN LOCAL (BEARER)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlexaCyan
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { showToken = !showToken },
                                    modifier = Modifier.tvFocusHighlight(TvPillShape)
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_token_visibility_button")
                                ) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_token),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(uiState.authToken))
                                        onCopied("Token local copiado")
                                    },
                                    modifier = Modifier.tvFocusHighlight(TvPillShape)
                                        .minimumInteractiveComponentSize()
                                        .testTag("copy_token_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy),
                                        tint = AlexaCyan
                                    )
                                }
                                IconButton(
                                    onClick = onRegenerateToken,
                                    modifier = Modifier.tvFocusHighlight(TvPillShape)
                                        .minimumInteractiveComponentSize()
                                        .testTag("regenerate_token_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_regenerate_token),
                                        tint = TclCoral
                                    )
                                }
                            }
                        }

                        Surface(
                            color = ObsidianBackground,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (showToken) uiState.authToken else maskedToken,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { input ->
                                if (input.length <= 5 && input.all { it.isDigit() }) {
                                    portInput = input
                                }
                            },
                            label = { Text("Puerto local") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AlexaCyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("port_input_field")
                        )

                        Button(
                            onClick = { onSavePort(portInput) },
                            modifier = Modifier.tvFocusHighlight(TvPillShape)
                                .height(52.dp)
                                .testTag("save_port_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlexaCyan,
                                contentColor = ObsidianBackground
                            )
                        ) {
                            Text("Guardar")
                        }
                    }

                    SettingSwitchRow(
                        title = "Iniciar servidor local al abrir",
                        subtitle = "Mantiene activo el puerto Wi-Fi además de la nube",
                        checked = uiState.autoStart,
                        tag = "auto_start_switch",
                        onCheckedChange = onAutoStartChanged
                    )

                    SettingSwitchRow(
                        title = "Permitir token en parámetro URL",
                        subtitle = "Desactívalo para exigir solo cabecera Authorization",
                        checked = uiState.allowQueryToken,
                        tag = "allow_query_token_switch",
                        onCheckedChange = onAllowQueryTokenChanged
                    )

                    CopyableCodeBox(
                        label = "PRUEBA CURL LOCAL",
                        value = localCurlSnippet,
                        copyTag = "copy_curl_button",
                        onCopy = {
                            val fullCurl = localCurlSnippet.replace("<TU_TOKEN>", uiState.authToken)
                            clipboard.setText(AnnotatedString(fullCurl))
                            onCopied("Comando cURL copiado con tu token")
                        }
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CloudArchitectureFlowCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, AlexaCyan.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowNode(
                icon = Icons.Rounded.GraphicEq,
                title = "Alexa",
                subtitle = "\"Abre YouTube\"",
                tint = AlexaCyan
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            FlowNode(
                icon = Icons.Rounded.CloudDone,
                title = "Firebase",
                subtitle = "Cola tiempo real",
                tint = SignalEmerald
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            FlowNode(
                icon = Icons.Rounded.Tv,
                title = "TCL TV",
                subtitle = "Ejecuta acción",
                tint = TclCoral
            )
        }
    }
}

@Composable
private fun FlowNode(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CopyableCodeBox(
    label: String,
    value: String,
    copyTag: String,
    onCopy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.tvFocusHighlight(TvPillShape)
                    .minimumInteractiveComponentSize()
                    .testTag(copyTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy),
                    tint = AlexaCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Surface(
            color = ObsidianBackground,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.tvFocusHighlight(TvPillShape).testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBackground,
                checkedTrackColor = AlexaCyan
            )
        )
    }
}
