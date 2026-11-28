package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bridge.CommandLogEntry
import com.example.data.CloudTvCommand
import com.example.ui.CloudStreamState
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TclCoral
import com.example.ui.theme.TclCoralContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.tv.tvFocusHighlight
import com.example.ui.tv.TvPillShape

enum class AlexaConnectionState {
    CONNECTED,
    WAITING_FOR_SIGNAL,
    DISCONNECTED
}

data class AlexaConnectionInfo(
    val state: AlexaConnectionState,
    val totalAlexaCommands: Int = 0,
    val lastPhrase: String? = null,
    val lastTimestampMillis: Long? = null,
    val lastSourceLabel: String? = null
)

fun computeAlexaConnectionInfo(
    cloudCommandsState: CloudStreamState<List<CloudTvCommand>>,
    localLogs: List<CommandLogEntry>,
    cloudListenerEnabled: Boolean,
    cloudError: String?
): AlexaConnectionInfo {
    val cloudCommands = (cloudCommandsState as? CloudStreamState.Success)?.data.orEmpty()

    val alexaCloudCommands = cloudCommands.filter { cmd ->
        isAlexaSource(cmd.source)
    }

    val alexaLocalLogs = localLogs.filter { entry ->
        val src = entry.source.lowercase(Locale.ROOT)
        src.contains("alexa") || src.contains("http")
    }

    val latestCloud = alexaCloudCommands.maxByOrNull { cmd ->
        cmd.updatedAt?.toDate()?.time ?: cmd.createdAt?.toDate()?.time ?: 0L
    }
    val latestCloudTime = latestCloud?.let {
        it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
    } ?: 0L

    val latestLocal = alexaLocalLogs.maxByOrNull { it.timestampMillis }
    val latestLocalTime = latestLocal?.timestampMillis ?: 0L

    val totalVerified = alexaCloudCommands.size + alexaLocalLogs.size
    val hasBridgeError = cloudError != null || !cloudListenerEnabled

    val state = when {
        hasBridgeError && totalVerified == 0 -> AlexaConnectionState.DISCONNECTED
        totalVerified > 0 && !hasBridgeError -> AlexaConnectionState.CONNECTED
        totalVerified > 0 && hasBridgeError -> AlexaConnectionState.DISCONNECTED
        else -> AlexaConnectionState.WAITING_FOR_SIGNAL
    }

    val useCloud = latestCloud != null && latestCloudTime >= latestLocalTime
    val lastPhrase = if (useCloud) latestCloud?.phrase else latestLocal?.phraseOrCode
    val lastTime = if (useCloud) latestCloudTime.takeIf { it > 0L } else latestLocalTime.takeIf { it > 0L }
    val lastSource = when {
        useCloud -> "Alexa (Firebase)"
        latestLocal != null -> "Alexa (Red local)"
        else -> null
    }

    return AlexaConnectionInfo(
        state = state,
        totalAlexaCommands = totalVerified,
        lastPhrase = lastPhrase,
        lastTimestampMillis = lastTime,
        lastSourceLabel = lastSource
    )
}

private fun isAlexaSource(source: String): Boolean {
    val normalized = source.trim().lowercase(Locale.ROOT)
    return normalized.contains("alexa") ||
        normalized.contains("lambda") ||
        normalized.contains("echo") ||
        normalized == "local_http"
}

fun formatRelativeSpanishTime(timestampMillis: Long?): String {
    if (timestampMillis == null || timestampMillis <= 0L) return "Reciente"
    val diffMs = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    return when {
        diffMs < 60_000L -> "Hace unos segundos"
        minutes < 60L -> "Hace $minutes min"
        hours < 24L -> "Hace $hours h"
        else -> SimpleDateFormat("dd MMM, HH:mm", Locale("es", "ES")).format(Date(timestampMillis))
    }
}

@Composable
fun AlexaConnectionStatusCard(
    info: AlexaConnectionInfo,
    showSetupAction: Boolean,
    onOpenAlexaSetup: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = when (info.state) {
            AlexaConnectionState.CONNECTED -> SignalEmerald
            AlexaConnectionState.WAITING_FOR_SIGNAL -> AlexaCyan
            AlexaConnectionState.DISCONNECTED -> TclCoral
        },
        label = "alexaStatusColor"
    )
    val containerColor = when (info.state) {
        AlexaConnectionState.CONNECTED -> SignalEmeraldContainer.copy(alpha = 0.34f)
        AlexaConnectionState.WAITING_FOR_SIGNAL -> AlexaCyanContainer.copy(alpha = 0.32f)
        AlexaConnectionState.DISCONNECTED -> TclCoralContainer.copy(alpha = 0.35f)
    }

    val pulseTransition = rememberInfiniteTransition(label = "alexaPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alexaPulseScale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("alexa_connection_status_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (info.state) {
                                AlexaConnectionState.CONNECTED -> Icons.Rounded.CheckCircle
                                AlexaConnectionState.WAITING_FOR_SIGNAL -> Icons.Rounded.GraphicEq
                                AlexaConnectionState.DISCONNECTED -> Icons.Rounded.CloudOff
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when (info.state) {
                                AlexaConnectionState.CONNECTED -> "Alexa conectada"
                                AlexaConnectionState.WAITING_FOR_SIGNAL -> "Esperando primera señal de Alexa"
                                AlexaConnectionState.DISCONNECTED -> "Alexa sin conexión al puente"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (info.state) {
                                AlexaConnectionState.CONNECTED -> {
                                    val countText = if (info.totalAlexaCommands == 1) {
                                        "1 orden verificada"
                                    } else {
                                        "${info.totalAlexaCommands} órdenes verificadas"
                                    }
                                    "$countText • ${formatRelativeSpanishTime(info.lastTimestampMillis)}"
                                }
                                AlexaConnectionState.WAITING_FOR_SIGNAL ->
                                    "Firebase listo, aún sin órdenes recibidas desde Alexa"
                                AlexaConnectionState.DISCONNECTED ->
                                    "Activa el puente en la nube para recibir órdenes de Alexa"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = ObsidianBackground.copy(alpha = 0.72f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .scale(if (info.state != AlexaConnectionState.DISCONNECTED) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = when (info.state) {
                                AlexaConnectionState.CONNECTED -> "En línea"
                                AlexaConnectionState.WAITING_FOR_SIGNAL -> "En espera"
                                AlexaConnectionState.DISCONNECTED -> "Pausada"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (info.state == AlexaConnectionState.CONNECTED && !info.lastPhrase.isNullOrBlank()) {
                Surface(
                    color = ObsidianBackground.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = SignalEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Última orden de Alexa: \"${info.lastPhrase}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else if (info.state == AlexaConnectionState.WAITING_FOR_SIGNAL) {
                Text(
                    text = "Para confirmar que Alexa ya está enlazada, dile un comando de voz (por ejemplo: «Alexa, abre mi tele y abre YouTube»). En cuanto llegue, este indicador cambiará automáticamente a Alexa conectada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showSetupAction && onOpenAlexaSetup != null && info.state != AlexaConnectionState.CONNECTED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onOpenAlexaSetup,
                        modifier = Modifier.tvFocusHighlight(TvPillShape)
                            .height(44.dp)
                            .testTag("alexa_status_open_setup_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AlexaCyan,
                            contentColor = ObsidianBackground
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ver datos de Alexa",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactAlexaStatusChip(
    info: AlexaConnectionInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = when (info.state) {
        AlexaConnectionState.CONNECTED -> SignalEmerald
        AlexaConnectionState.WAITING_FOR_SIGNAL -> AmberWarm
        AlexaConnectionState.DISCONNECTED -> TclCoral
    }
    val bgColor = when (info.state) {
        AlexaConnectionState.CONNECTED -> SignalEmeraldContainer.copy(alpha = 0.45f)
        AlexaConnectionState.WAITING_FOR_SIGNAL -> AmberContainer.copy(alpha = 0.45f)
        AlexaConnectionState.DISCONNECTED -> TclCoralContainer.copy(alpha = 0.45f)
    }
    val label = when (info.state) {
        AlexaConnectionState.CONNECTED -> "Alexa conectada"
        AlexaConnectionState.WAITING_FOR_SIGNAL -> "Alexa sin verificar"
        AlexaConnectionState.DISCONNECTED -> "Alexa sin red"
    }

    Surface(
        color = bgColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.5f)),
        modifier = modifier
            .tvFocusHighlight(CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("compact_alexa_status_chip")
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
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
