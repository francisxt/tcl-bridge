package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bridge.TvAction
import com.example.data.DeviceRole
import com.example.data.TvInstalledApp
import com.example.ui.BridgeUiState
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TclCoral
import com.example.ui.theme.TclCoralContainer
import com.example.ui.tv.tvFocusHighlight

@Composable
fun RemoteControllerView(
    uiState: BridgeUiState,
    onlineTvCount: Int,
    alexaConnection: AlexaConnectionInfo,
    cloudError: String?,
    onSelectDeviceRole: (DeviceRole) -> Unit,
    onVoiceInputChanged: (String) -> Unit,
    onSendCloudPhrase: (String?) -> Unit,
    onTriggerAction: (TvAction) -> Unit,
    onNavigateToAlexaSetup: () -> Unit,
    modifier: Modifier = Modifier,
    installedApps: List<TvInstalledApp> = emptyList(),
    pinnedApps: List<String>? = null,
    onOpenTvApp: (TvInstalledApp) -> Unit = {},
    onTogglePinnedApp: (String, List<String>) -> Unit = { _, _ -> }
) {
    val haptic = LocalHapticFeedback.current
    val triggerWithHaptic: (TvAction) -> Unit = { action ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onTriggerAction(action)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact segmented role switch at the top so user can switch back to TV mode in 1 tap
            CompactRoleSwitcherBar(
                selectedRole = uiState.deviceRole,
                onSelectRole = onSelectDeviceRole
            )

            // Live status strip: TV Receiver status + Alexa connection status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tvOnline = onlineTvCount > 0 && cloudError == null
                val tvDotColor = if (tvOnline) SignalEmerald else AmberWarm
                Surface(
                    color = if (tvOnline) {
                        SignalEmeraldContainer.copy(alpha = 0.45f)
                    } else {
                        AmberContainer.copy(alpha = 0.45f)
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, tvDotColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("remote_tv_status_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(tvDotColor)
                        )
                        Text(
                            text = if (tvOnline) "TCL TV en línea" else "TV en espera",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                CompactAlexaStatusChip(
                    info = alexaConnection,
                    onClick = onNavigateToAlexaSetup,
                    modifier = Modifier.weight(1f)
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

            // Control directo (Android TV Remote): vincular / estado
            AtvLinkCard()

            // Single-view ergonomic remote control chassis
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ergonomic_remote_chassis"),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AlexaCyan.copy(alpha = 0.42f),
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    )
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Row 1: Large Utility Keys (Inicio, Silenciar, Ajustes)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RemoteUtilityButton(
                            icon = Icons.Rounded.Home,
                            label = "Inicio",
                            accent = AlexaCyan,
                            tag = "remote_action_home",
                            onClick = { triggerWithHaptic(TvAction.GO_HOME) },
                            modifier = Modifier.weight(1f)
                        )
                        RemoteUtilityButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeOff,
                            label = "Silencio",
                            accent = AmberWarm,
                            tag = "remote_action_mute",
                            onClick = { triggerWithHaptic(TvAction.VOLUME_MUTE) },
                            modifier = Modifier.weight(1f)
                        )
                        RemoteUtilityButton(
                            icon = Icons.Rounded.Settings,
                            label = "Ajustes",
                            accent = MaterialTheme.colorScheme.onSurface,
                            tag = "remote_action_settings",
                            onClick = { triggerWithHaptic(TvAction.OPEN_SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                        RemoteUtilityButton(
                            icon = Icons.Rounded.Tv,
                            label = "App TV",
                            accent = SignalEmerald,
                            tag = "remote_action_open_bridge_app",
                            onClick = { triggerWithHaptic(TvAction.OPEN_BRIDGE_APP) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Cruceta de navegación + Atrás + Apagar
                    RemoteDpad(onAction = triggerWithHaptic)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Row 2: Sculpted Vertical Volume Rocker + Large Playback Pad
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Dedicated tall vertical Volume Rocker (zero chance of mis-tapping!)
                        Surface(
                            color = ObsidianBackground.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                            modifier = Modifier.weight(0.42f)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(68.dp)
                                        .tvFocusHighlight(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                        .clickable { triggerWithHaptic(TvAction.VOLUME_UP) }
                                        .testTag("remote_action_vol_up"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Subir volumen",
                                            tint = AlexaCyan,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Vol +",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AlexaCyan,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    Text(
                                        text = "VOL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(68.dp)
                                        .tvFocusHighlight(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                                        .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                                        .clickable { triggerWithHaptic(TvAction.VOLUME_DOWN) }
                                        .testTag("remote_action_vol_down"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                                            contentDescription = "Bajar volumen",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Vol -",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Right: Big Play/Pause Hero + Large Previous/Next buttons
                        Column(
                            modifier = Modifier.weight(0.58f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = TclCoralContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.2.dp, TclCoral.copy(alpha = 0.75f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(70.dp)
                                    .tvFocusHighlight(RoundedCornerShape(22.dp))
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable { triggerWithHaptic(TvAction.MEDIA_PLAY_PAUSE) }
                                    .testTag("remote_action_play_pause")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play o Pausa",
                                        tint = TclCoral,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Play / Pausa",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RemoteTransportButton(
                                    icon = Icons.Rounded.SkipPrevious,
                                    label = "Anterior",
                                    tag = "remote_action_prev",
                                    onClick = { triggerWithHaptic(TvAction.MEDIA_PREVIOUS) },
                                    modifier = Modifier.weight(1f)
                                )
                                RemoteTransportButton(
                                    icon = Icons.Rounded.SkipNext,
                                    label = "Siguiente",
                                    tag = "remote_action_next",
                                    onClick = { triggerWithHaptic(TvAction.MEDIA_NEXT) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Row 3: apps del TV. Si el TV ya publicó su lista, se muestran las apps
                    // fijadas por el usuario; si no, los accesos fijos de siempre.
                    if (installedApps.isNotEmpty()) {
                        val effectivePins = pinnedApps ?: defaultPinnedPackages(installedApps)
                        TvAppsLaunchpad(
                            installedApps = installedApps,
                            pinnedPackages = effectivePins,
                            onOpenApp = { app ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenTvApp(app)
                            },
                            onTogglePin = { pkg -> onTogglePinnedApp(pkg, effectivePins) }
                        )
                    } else {
                        TvAppsUnavailableNote()
                        // Row 3: Quick Streaming Apps Launchpad (Large 2x3 touch tiles)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RemoteAppLaunchTile(
                                    label = "YouTube",
                                    icon = Icons.Rounded.SmartDisplay,
                                    accent = Color(0xFFFF3B5C),
                                    tag = "remote_app_youtube",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_YOUTUBE) },
                                    modifier = Modifier.weight(1f)
                                )
                                RemoteAppLaunchTile(
                                    label = "Netflix",
                                    icon = Icons.Rounded.Movie,
                                    accent = Color(0xFFE50914),
                                    tag = "remote_app_netflix",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_NETFLIX) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RemoteAppLaunchTile(
                                    label = "Prime Video",
                                    icon = Icons.Rounded.LiveTv,
                                    accent = Color(0xFF00A8E1),
                                    tag = "remote_app_prime",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_PRIME_VIDEO) },
                                    modifier = Modifier.weight(1f)
                                )
                                RemoteAppLaunchTile(
                                    label = "Disney+",
                                    icon = Icons.Rounded.Tv,
                                    accent = Color(0xFF38BDF8),
                                    tag = "remote_app_disney",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_DISNEY) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RemoteAppLaunchTile(
                                    label = "Spotify",
                                    icon = Icons.Rounded.MusicNote,
                                    accent = Color(0xFF1DB954),
                                    tag = "remote_app_spotify",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_SPOTIFY) },
                                    modifier = Modifier.weight(1f)
                                )
                                RemoteAppLaunchTile(
                                    label = "Twitch",
                                    icon = Icons.Rounded.VideogameAsset,
                                    accent = Color(0xFFA855F7),
                                    tag = "remote_app_twitch",
                                    onClick = { triggerWithHaptic(TvAction.OPEN_TWITCH) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                    }

                    // Row 4: Compact voice/search bar right at the bottom of the remote
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.voiceInput,
                            onValueChange = onVoiceInputChanged,
                            placeholder = {
                                Text(
                                    text = "Ej: Busca música en YouTube",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { onSendCloudPhrase(null) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AlexaCyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = ObsidianBackground.copy(alpha = 0.72f),
                                unfocusedContainerColor = ObsidianBackground.copy(alpha = 0.55f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_voice_phrase_input")
                        )

                        // Dictar por voz: muestra lo reconocido y lo envía al TV de inmediato.
                        VoiceDictationButton(
                            enabled = !uiState.isSendingCommand,
                            onRecognized = { spoken ->
                                onVoiceInputChanged(spoken)
                                onSendCloudPhrase(spoken)
                            }
                        )

                        FilledTonalIconButton(
                            onClick = { onSendCloudPhrase(null) },
                            enabled = !uiState.isSendingCommand,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("remote_send_phrase_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = AlexaCyan,
                                contentColor = ObsidianBackground
                            )
                        ) {
                            if (uiState.isSendingCommand) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBackground
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_command)
                                )
                            }
                        }
                    }
                }
            }

            // Buscar e instalar actualizaciones de la app desde GitHub Releases
            AppUpdateCard()
        }
    }
}

@Composable
private fun CompactRoleSwitcherBar(
    selectedRole: DeviceRole,
    onSelectRole: (DeviceRole) -> Unit
) {
    Surface(
        color = MidnightSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompactRoleSegment(
                label = "Televisor TCL",
                icon = Icons.Rounded.Tv,
                selected = selectedRole == DeviceRole.TV_RECEIVER,
                tag = "role_tv_receiver_button",
                onClick = { onSelectRole(DeviceRole.TV_RECEIVER) },
                modifier = Modifier.weight(1f)
            )
            CompactRoleSegment(
                label = "Control Remoto",
                icon = Icons.Rounded.PhoneAndroid,
                selected = selectedRole == DeviceRole.REMOTE_CONTROLLER,
                tag = "role_remote_controller_button",
                onClick = { onSelectRole(DeviceRole.REMOTE_CONTROLLER) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CompactRoleSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) AlexaCyanContainer else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(1.dp, AlexaCyan) else null,
        modifier = modifier
            .height(48.dp)
            .tvFocusHighlight(RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) AlexaCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RemoteUtilityButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.72f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
        modifier = modifier
            .height(58.dp)
            .tvFocusHighlight(RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RemoteTransportButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.72f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
        modifier = modifier
            .height(68.dp)
            .tvFocusHighlight(RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun RemoteAppLaunchTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.78f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
            .height(54.dp)
            .tvFocusHighlight(RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
