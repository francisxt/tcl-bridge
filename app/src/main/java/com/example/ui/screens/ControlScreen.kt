package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bridge.AppAvailability
import com.example.bridge.TvAction
import com.example.data.CloudTvDevice
import com.example.data.DeviceRole
import com.example.data.TvInstalledApp
import com.example.ui.BridgeUiState
import com.example.ui.CloudStreamState
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TclCoral
import com.example.ui.theme.TclCoralContainer
import com.example.ui.tv.tvFocusHighlight
import com.example.ui.tv.TvPillShape

@Composable
fun ControlScreen(
    uiState: BridgeUiState,
    cloudDevicesState: CloudStreamState<List<CloudTvDevice>>,
    alexaConnection: AlexaConnectionInfo,
    cloudError: String?,
    hasNotificationPermission: Boolean,
    isWideLayout: Boolean,
    onToggleCloudListener: (Boolean) -> Unit,
    onSelectDeviceRole: (DeviceRole) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityService: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onVoiceInputChanged: (String) -> Unit,
    onSendCloudPhrase: (String?) -> Unit,
    onTriggerAction: (TvAction) -> Unit,
    onNavigateToAlexaSetup: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTvApp: (TvInstalledApp) -> Unit = {},
    onTogglePinnedApp: (String, List<String>) -> Unit = { _, _ -> }
) {
    val connectedDevices = (cloudDevicesState as? CloudStreamState.Success)?.data.orEmpty()
    val nowMillis by rememberNowMillis()
    val onlineTvCount = connectedDevices.aliveTvCount(nowMillis)

    if (uiState.deviceRole == DeviceRole.REMOTE_CONTROLLER) {
        RemoteControllerView(
            uiState = uiState,
            onlineTvCount = onlineTvCount,
            alexaConnection = alexaConnection,
            cloudError = cloudError,
            onSelectDeviceRole = onSelectDeviceRole,
            onVoiceInputChanged = onVoiceInputChanged,
            onSendCloudPhrase = onSendCloudPhrase,
            onTriggerAction = onTriggerAction,
            onNavigateToAlexaSetup = onNavigateToAlexaSetup,
            modifier = modifier,
            installedApps = tvInstalledApps(connectedDevices, nowMillis),
            pinnedApps = uiState.pinnedApps,
            onOpenTvApp = onOpenTvApp,
            onTogglePinnedApp = onTogglePinnedApp
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            HeroCloudBridgeCard(
                uiState = uiState,
                onlineTvCount = onlineTvCount,
                cloudError = cloudError,
                onToggleCloudListener = onToggleCloudListener,
                onRefreshNetwork = onRefreshNetwork,
                onQuickTestYoutube = { onSendCloudPhrase("Abre YouTube") },
                onNavigateToAlexaSetup = onNavigateToAlexaSetup
            )
        }

        item {
            AlexaConnectionStatusCard(
                info = alexaConnection,
                showSetupAction = true,
                onOpenAlexaSetup = onNavigateToAlexaSetup
            )
        }

        item {
            BackgroundReadinessCard(
                isServiceRunning = uiState.isBackgroundServiceRunning,
                hasOverlayPermission = uiState.hasOverlayPermission,
                hasAccessibilityService = uiState.hasAccessibilityService,
                hasNotificationPermission = hasNotificationPermission,
                onRequestOverlayPermission = onRequestOverlayPermission,
                onRequestAccessibilityService = onRequestAccessibilityService,
                onRequestNotificationPermission = onRequestNotificationPermission
            )
        }

        item {
            AppUpdateCard()
        }

        item {
            DeviceRoleSelectorCard(
                selectedRole = uiState.deviceRole,
                onSelectRole = onSelectDeviceRole
            )
        }

        item {
            AlexaVoiceSimulatorCard(
                voiceInput = uiState.voiceInput,
                isSending = uiState.isSendingCommand,
                deviceRole = uiState.deviceRole,
                onVoiceInputChanged = onVoiceInputChanged,
                onSendPhrase = onSendCloudPhrase
            )
        }

        item {
            MediaControlsDeck(
                deviceRole = uiState.deviceRole,
                onTriggerAction = onTriggerAction
            )
        }

        item {
            SectionHeader(
                title = stringResource(R.string.quick_actions_title),
                badgeText = if (uiState.deviceRole == DeviceRole.REMOTE_CONTROLLER) {
                    "Envía por la nube"
                } else {
                    "Ejecuta en este TV"
                }
            )
        }

        item {
            TvAppsGrid(
                apps = uiState.appAvailability,
                columns = if (isWideLayout) 3 else 2,
                onLaunchApp = onTriggerAction
            )
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BackgroundReadinessCard(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityService: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityService: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    // Cualquiera de los dos (accesibilidad u overlay) exime a la app del bloqueo
    // de Android para abrir actividades desde segundo plano.
    val canLaunchFromBackground = hasAccessibilityService || hasOverlayPermission
    val allReady = isServiceRunning && canLaunchFromBackground && hasNotificationPermission
    val borderColor = if (allReady) SignalEmerald.copy(alpha = 0.45f) else AmberWarm.copy(alpha = 0.55f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("background_readiness_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (allReady) {
                SignalEmeraldContainer.copy(alpha = 0.35f)
            } else {
                AmberContainer.copy(alpha = 0.42f)
            }
        ),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (allReady) Icons.Rounded.CheckCircle else Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = if (allReady) SignalEmerald else AmberWarm,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (allReady) {
                            "Segundo plano listo en tu Google TV"
                        } else {
                            "Activa permisos para seguir escuchando al cambiar de app"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (allReady) {
                            "El servicio seguirá ejecutando comandos de Alexa aunque YouTube o Netflix estén abiertos."
                        } else {
                            "Android bloquea abrir otras apps desde segundo plano. Activa el servicio de accesibilidad \"TCL Voice Bridge\" (recomendado en Google TV) o \"Mostrar sobre otras apps\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Accessibility service row (recommended on Google TV: system-bound service is BAL-exempt)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasAccessibilityService) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (hasAccessibilityService) SignalEmerald else AmberWarm,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasAccessibilityService) {
                            "Servicio de accesibilidad: Activado"
                        } else {
                            "Servicio de accesibilidad: Pendiente"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!hasAccessibilityService) {
                    FilledTonalButton(
                        onClick = onRequestAccessibilityService,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(40.dp)
                            .testTag("grant_accessibility_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AmberWarm,
                            contentColor = ObsidianBackground
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Activar",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Overlay permission row (alternative BAL exemption; often unavailable on Google TV)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasOverlayPermission) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = when {
                            hasOverlayPermission -> SignalEmerald
                            hasAccessibilityService -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> AmberWarm
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasOverlayPermission) {
                            "Mostrar sobre otras apps: Activado"
                        } else {
                            if (hasAccessibilityService) {
                                "Mostrar sobre otras apps: No necesario"
                            } else {
                                "Mostrar sobre otras apps: Pendiente (alternativa)"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!hasOverlayPermission && !hasAccessibilityService) {
                    FilledTonalButton(
                        onClick = onRequestOverlayPermission,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(40.dp)
                            .testTag("grant_overlay_permission_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AmberWarm,
                            contentColor = ObsidianBackground
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Activar",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Notification permission row (Android 13+)
            if (!hasNotificationPermission) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = AlexaCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Notificación de servicio activo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(40.dp)
                            .testTag("grant_notification_permission_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AlexaCyan,
                            contentColor = ObsidianBackground
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Permitir",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCloudBridgeCard(
    uiState: BridgeUiState,
    onlineTvCount: Int,
    cloudError: String?,
    onToggleCloudListener: (Boolean) -> Unit,
    onRefreshNetwork: () -> Unit,
    onQuickTestYoutube: () -> Unit,
    onNavigateToAlexaSetup: () -> Unit
) {
    val isActive = uiState.cloudListenerEnabled && cloudError == null
    val statusColor by animateColorAsState(
        targetValue = when {
            cloudError != null -> TclCoral
            uiState.cloudListenerEnabled -> SignalEmerald
            else -> AmberWarm
        },
        label = "cloudStatusColor"
    )
    val statusContainer = when {
        cloudError != null -> TclCoralContainer
        uiState.cloudListenerEnabled -> SignalEmeraldContainer
        else -> AmberContainer
    }
    val statusLabel = when {
        cloudError != null -> "Error de conexión"
        uiState.isBackgroundServiceRunning -> "Activo en segundo plano"
        uiState.cloudListenerEnabled -> "Puente en la nube activo"
        else -> "Puente en pausa"
    }

    val pulseTransition = rememberInfiniteTransition(label = "cloudPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cloudPulseScale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_bridge_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_tv_bridge_1795757472678),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBackground.copy(alpha = 0.72f),
                                ObsidianBackground.copy(alpha = 0.89f),
                                ObsidianBackground.copy(alpha = 0.97f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = statusContainer.copy(alpha = 0.92f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .scale(if (isActive) pulseScale else 1f)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshNetwork,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_network_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar red y apps",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TCL Voice Bridge",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (onlineTvCount > 0) {
                            "Servicio persistente en tiempo real • $onlineTvCount TV receptora en línea"
                        } else {
                            "Servicio persistente conectado a Firebase Firestore sin abrir puertos."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (cloudError != null) {
                    Surface(
                        color = TclCoralContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cloudError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Surface(
                    color = ObsidianBackground.copy(alpha = 0.78f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, AlexaCyan.copy(alpha = 0.32f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusHighlight(MaterialTheme.shapes.small)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onNavigateToAlexaSetup)
                        .testTag("cloud_path_banner_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "COLA EN LA NUBE (FIREBASE FIRESTORE)",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlexaCyan
                            )
                            Text(
                                text = uiState.cloudCommandsPath,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enlazar Alexa",
                            style = MaterialTheme.typography.labelMedium,
                            color = AlexaCyan
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onQuickTestYoutube,
                        enabled = !uiState.isSendingCommand,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .weight(1f)
                            .height(48.dp)
                            .testTag("test_open_youtube_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlexaCyan,
                            contentColor = ObsidianBackground
                        )
                    ) {
                        if (uiState.isSendingCommand) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBackground
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SmartDisplay,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_test_youtube),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { onToggleCloudListener(!uiState.cloudListenerEnabled) },
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(48.dp)
                            .testTag("toggle_cloud_listener_button"),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.cloudListenerEnabled) {
                                SignalEmerald.copy(alpha = 0.65f)
                            } else {
                                AmberWarm.copy(alpha = 0.65f)
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (uiState.cloudListenerEnabled) SignalEmerald else AmberWarm
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.cloudListenerEnabled) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = if (uiState.cloudListenerEnabled) "Activo" else "Pausado")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRoleSelectorCard(
    selectedRole: DeviceRole,
    onSelectRole: (DeviceRole) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Modo de este dispositivo",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RoleOptionTile(
                    title = "Televisor TCL",
                    subtitle = "Recibe y ejecuta",
                    icon = Icons.Rounded.Tv,
                    selected = selectedRole == DeviceRole.TV_RECEIVER,
                    tag = "role_tv_receiver_button",
                    onClick = { onSelectRole(DeviceRole.TV_RECEIVER) },
                    modifier = Modifier.weight(1f)
                )
                RoleOptionTile(
                    title = "Control Remoto",
                    subtitle = "Envía al televisor",
                    icon = Icons.Rounded.PhoneAndroid,
                    selected = selectedRole == DeviceRole.REMOTE_CONTROLLER,
                    tag = "role_remote_controller_button",
                    onClick = { onSelectRole(DeviceRole.REMOTE_CONTROLLER) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RoleOptionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) AlexaCyanContainer else ObsidianBackground.copy(alpha = 0.55f)
    val borderColor = if (selected) AlexaCyan else MaterialTheme.colorScheme.outlineVariant
    val tint = if (selected) AlexaCyan else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = bgColor,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .tvFocusHighlight(MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AlexaVoiceSimulatorCard(
    voiceInput: String,
    isSending: Boolean,
    deviceRole: DeviceRole,
    onVoiceInputChanged: (String) -> Unit,
    onSendPhrase: (String?) -> Unit
) {
    val samplePhrases = listOf(
        "Abre YouTube",
        "Busca música lofi en YouTube",
        "Abre Netflix",
        "Sube el volumen",
        "Silencia el televisor",
        "Pausa"
    )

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AlexaCyanContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = AlexaCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.voice_simulator_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (deviceRole == DeviceRole.REMOTE_CONTROLLER) {
                            "Envía la orden por Firebase para que tu TCL Google TV la ejecute"
                        } else {
                            "Encola la orden en Firebase y ejecútala en tiempo real en este televisor"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = voiceInput,
                    onValueChange = onVoiceInputChanged,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.voice_simulator_hint),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendPhrase(null) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AlexaCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = ObsidianBackground.copy(alpha = 0.6f),
                        unfocusedContainerColor = ObsidianBackground.copy(alpha = 0.4f)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_phrase_input")
                )

                FilledTonalIconButton(
                    onClick = { onSendPhrase(null) },
                    enabled = !isSending,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("send_voice_phrase_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = AlexaCyan,
                        contentColor = ObsidianBackground
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_command)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                samplePhrases.forEachIndexed { index, phrase ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .tvFocusHighlight(CircleShape)
                            .clip(CircleShape)
                            .clickable(enabled = !isSending) { onSendPhrase(phrase) }
                            .testTag("sample_phrase_chip_$index")
                    ) {
                        Text(
                            text = "\"$phrase\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaControlsDeck(
    deviceRole: DeviceRole,
    onTriggerAction: (TvAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = stringResource(R.string.media_controls_title),
            badgeText = if (deviceRole == DeviceRole.REMOTE_CONTROLLER) "Remoto nube" else "Audio TV"
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MediaControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeDown,
                        label = "Vol -",
                        tag = "action_volume_down",
                        onClick = { onTriggerAction(TvAction.VOLUME_DOWN) },
                        modifier = Modifier.weight(1f)
                    )
                    MediaControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeOff,
                        label = "Silenciar",
                        tag = "action_volume_mute",
                        accent = AmberWarm,
                        onClick = { onTriggerAction(TvAction.VOLUME_MUTE) },
                        modifier = Modifier.weight(1f)
                    )
                    MediaControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = "Vol +",
                        tag = "action_volume_up",
                        accent = AlexaCyan,
                        onClick = { onTriggerAction(TvAction.VOLUME_UP) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MediaControlTile(
                        icon = Icons.Rounded.SkipPrevious,
                        label = "Anterior",
                        tag = "action_media_prev",
                        onClick = { onTriggerAction(TvAction.MEDIA_PREVIOUS) },
                        modifier = Modifier.weight(1f)
                    )
                    MediaControlTile(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play / Pausa",
                        tag = "action_media_play_pause",
                        accent = TclCoral,
                        onClick = { onTriggerAction(TvAction.MEDIA_PLAY_PAUSE) },
                        modifier = Modifier.weight(1f)
                    )
                    MediaControlTile(
                        icon = Icons.Rounded.SkipNext,
                        label = "Siguiente",
                        tag = "action_media_next",
                        onClick = { onTriggerAction(TvAction.MEDIA_NEXT) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaControlTile(
    icon: ImageVector,
    label: String,
    tag: String,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(60.dp)
            .tvFocusHighlight(RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvAppsGrid(
    apps: List<AppAvailability>,
    columns: Int,
    onLaunchApp: (TvAction) -> Unit
) {
    val rows = apps.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { item ->
                    TvAppActionCard(
                        availability = item,
                        onClick = { onLaunchApp(item.action) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TvAppActionCard(
    availability: AppAvailability,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (availability.action) {
        TvAction.OPEN_YOUTUBE -> Color(0xFFFF3B5C)
        TvAction.OPEN_NETFLIX -> Color(0xFFE50914)
        TvAction.OPEN_PRIME_VIDEO -> Color(0xFF00A8E1)
        TvAction.OPEN_DISNEY -> Color(0xFF38BDF8)
        TvAction.OPEN_SPOTIFY -> Color(0xFF1DB954)
        TvAction.OPEN_TWITCH -> Color(0xFFA855F7)
        else -> AlexaCyan
    }
    val icon = when (availability.action) {
        TvAction.OPEN_YOUTUBE -> Icons.Rounded.SmartDisplay
        TvAction.OPEN_NETFLIX -> Icons.Rounded.Movie
        TvAction.OPEN_PRIME_VIDEO -> Icons.Rounded.LiveTv
        TvAction.OPEN_DISNEY -> Icons.Rounded.Tv
        TvAction.OPEN_SPOTIFY -> Icons.Rounded.MusicNote
        TvAction.OPEN_TWITCH -> Icons.Rounded.VideogameAsset
        else -> Icons.Rounded.Settings
    }

    val statusText = when {
        availability.isInstalled -> "Instalada"
        availability.hasWebFallback -> "Abrir web"
        else -> "No instalada"
    }
    val statusColor = when {
        availability.isInstalled -> SignalEmerald
        availability.hasWebFallback -> AlexaCyan
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = modifier
            .tvFocusHighlight(MaterialTheme.shapes.large)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("tv_action_card_${availability.action.code}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (availability.isInstalled) {
                accentColor.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = availability.action.displayName,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = availability.action.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "\"${availability.action.samplePhrase}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    badgeText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
