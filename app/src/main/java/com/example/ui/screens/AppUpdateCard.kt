package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.update.AppRelease
import com.example.update.AppUpdateManager
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.launch
import java.io.File
import com.example.ui.tv.tvFocusHighlight
import com.example.ui.tv.TvPillShape

private sealed interface UpdateUiState {
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: AppRelease) : UpdateUiState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateUiState
    data class NeedsInstallPermission(val release: AppRelease, val apk: File) : UpdateUiState
    data class ReadyToInstall(val release: AppRelease, val apk: File) : UpdateUiState
    data class Failed(val message: String, val release: AppRelease? = null) : UpdateUiState
}

@Composable
fun AppUpdateCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { AppUpdateManager(context.applicationContext) }
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Checking) }

    fun check() {
        state = UpdateUiState.Checking
        scope.launch {
            state = when (val result = manager.checkForUpdate()) {
                is UpdateCheckResult.Available -> UpdateUiState.Available(result.release)
                UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
                is UpdateCheckResult.Failed -> UpdateUiState.Failed(result.message)
            }
        }
    }

    fun install(release: AppRelease, apk: File) {
        if (!manager.canInstallPackages()) {
            state = UpdateUiState.NeedsInstallPermission(release, apk)
            manager.openInstallPermissionSettings()
            return
        }
        state = UpdateUiState.ReadyToInstall(release, apk)
        try {
            manager.launchInstaller(apk)
        } catch (e: Exception) {
            state = UpdateUiState.Failed("No se pudo abrir el instalador: ${e.message}", release)
        }
    }

    fun downloadAndInstall(release: AppRelease) {
        state = UpdateUiState.Downloading(release, 0f)
        scope.launch {
            try {
                val apk = manager.download(release) { progress ->
                    state = UpdateUiState.Downloading(release, progress)
                }
                install(release, apk)
            } catch (e: Exception) {
                state = UpdateUiState.Failed("Error al descargar: ${e.message}", release)
            }
        }
    }

    LaunchedEffect(Unit) { check() }

    // Al volver de Ajustes tras permitir "Instalar apps desconocidas", continuar solo.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val current = state
        if (current is UpdateUiState.NeedsInstallPermission && manager.canInstallPackages()) {
            install(current.release, current.apk)
        }
    }

    val highlight = state is UpdateUiState.Available ||
        state is UpdateUiState.Downloading ||
        state is UpdateUiState.NeedsInstallPermission ||
        state is UpdateUiState.ReadyToInstall

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_update_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) {
                AlexaCyanContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = if (highlight) BorderStroke(1.dp, AlexaCyan.copy(alpha = 0.5f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val (icon, tint) = when (state) {
                    UpdateUiState.UpToDate -> Icons.Rounded.CheckCircle to SignalEmerald
                    is UpdateUiState.Failed -> Icons.Rounded.WarningAmber to AmberWarm
                    else -> Icons.Rounded.SystemUpdate to AlexaCyan
                }
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (val s = state) {
                            UpdateUiState.Checking -> "Buscando actualizaciones…"
                            UpdateUiState.UpToDate -> "La app está actualizada"
                            is UpdateUiState.Available -> "Nueva versión ${s.release.versionName} disponible"
                            is UpdateUiState.Downloading -> "Descargando ${s.release.versionName}… ${(s.progress * 100).toInt()}%"
                            is UpdateUiState.NeedsInstallPermission -> "Permite instalar apps desconocidas"
                            is UpdateUiState.ReadyToInstall -> "Confirma la instalación de ${s.release.versionName}"
                            is UpdateUiState.Failed -> "No se pudo actualizar"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (val s = state) {
                            is UpdateUiState.Failed -> s.message
                            is UpdateUiState.NeedsInstallPermission ->
                                "Activa \"Permitir de esta fuente\" para TCL Voice Bridge y vuelve a la app."
                            is UpdateUiState.Available -> s.release.notes.ifBlank {
                                "Versión instalada: ${manager.currentVersionName}"
                            }
                            else -> "Versión instalada: ${manager.currentVersionName}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3
                    )
                }
            }

            val s = state
            if (s is UpdateUiState.Downloading) {
                LinearProgressIndicator(
                    progress = { s.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = AlexaCyan
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (s) {
                    is UpdateUiState.Available -> PrimaryUpdateButton("Descargar e instalar") {
                        downloadAndInstall(s.release)
                    }
                    is UpdateUiState.NeedsInstallPermission -> PrimaryUpdateButton("Abrir ajustes") {
                        manager.openInstallPermissionSettings()
                    }
                    is UpdateUiState.ReadyToInstall -> PrimaryUpdateButton("Instalar") {
                        install(s.release, s.apk)
                    }
                    is UpdateUiState.Failed -> if (s.release != null) {
                        PrimaryUpdateButton("Reintentar") { downloadAndInstall(s.release) }
                    }
                    else -> Unit
                }
                if (s !is UpdateUiState.Checking && s !is UpdateUiState.Downloading) {
                    TextButton(modifier = Modifier.tvFocusHighlight(TvPillShape), onClick = { check() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Buscar de nuevo", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryUpdateButton(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.tvFocusHighlight(TvPillShape).height(40.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = AlexaCyan,
            contentColor = ObsidianBackground
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}
