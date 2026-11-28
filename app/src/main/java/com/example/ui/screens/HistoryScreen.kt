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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bridge.CommandLogEntry
import com.example.bridge.CommandLogStatus
import com.example.data.CloudCommandStatus
import com.example.data.CloudTvCommand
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
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.tv.tvFocusHighlight
import com.example.ui.tv.TvPillShape

private data class UnifiedHistoryItem(
    val key: String,
    val timestampMillis: Long,
    val isCloud: Boolean,
    val sourceLabel: String,
    val title: String,
    val detail: String,
    val badgeText: String,
    val accent: Color,
    val container: Color,
    val icon: ImageVector
)

@Composable
fun HistoryScreen(
    cloudCommandsState: CloudStreamState<List<CloudTvCommand>>,
    localLogs: List<CommandLogEntry>,
    onClearAllLogs: () -> Unit,
    onRunSampleTest: () -> Unit,
    modifier: Modifier = Modifier,
    /** false si ningún TV receptor envió heartbeat recientemente. */
    isTvAlive: Boolean = true
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val cloudItems = remember(cloudCommandsState, isTvAlive) {
        val commands = (cloudCommandsState as? CloudStreamState.Success)?.data.orEmpty()
        commands.map { cmd ->
            val ts = (cmd.updatedAt ?: cmd.createdAt ?: Timestamp.now()).toDate().time
            val (accent, container, badge, icon) = when (cmd.parsedStatus()) {
                CloudCommandStatus.PENDING -> if (isTvAlive) {
                    Quad(
                        AlexaCyan,
                        AlexaCyanContainer,
                        "En cola",
                        Icons.Rounded.HourglassTop
                    )
                } else {
                    Quad(
                        AmberWarm,
                        AmberContainer,
                        "TV sin conexión",
                        Icons.Rounded.WarningAmber
                    )
                }
                CloudCommandStatus.EXECUTED -> Quad(
                    SignalEmerald,
                    SignalEmeraldContainer,
                    "Ejecutado",
                    Icons.Rounded.CheckCircle
                )
                CloudCommandStatus.NOT_INSTALLED -> Quad(
                    AmberWarm,
                    AmberContainer,
                    "No instalada",
                    Icons.Rounded.WarningAmber
                )
                CloudCommandStatus.FAILED -> Quad(
                    TclCoral,
                    TclCoralContainer,
                    "Error",
                    Icons.Rounded.ErrorOutline
                )
            }
            UnifiedHistoryItem(
                key = "cloud_${cmd.id}",
                timestampMillis = ts,
                isCloud = true,
                sourceLabel = "Firebase • ${cmd.source}",
                title = "\"${cmd.phrase}\"",
                detail = cmd.resultMessage ?: if (cmd.parsedStatus() == CloudCommandStatus.PENDING) {
                    if (isTvAlive) {
                        "Esperando que el televisor TCL Google TV ejecute la acción..."
                    } else {
                        "El televisor no responde (app cerrada o TV apagado). Se ejecutará cuando el TV se reconecte."
                    }
                } else {
                    "Procesado desde el puente en la nube"
                },
                badgeText = badge,
                accent = accent,
                container = container,
                icon = icon
            )
        }
    }

    val localItems = remember(localLogs) {
        localLogs.map { entry ->
            val (accent, container, badge, icon) = when (entry.status) {
                CommandLogStatus.SUCCESS -> Quad(
                    SignalEmerald,
                    SignalEmeraldContainer,
                    "Ejecutado",
                    Icons.Rounded.CheckCircle
                )
                CommandLogStatus.NOT_INSTALLED -> Quad(
                    AmberWarm,
                    AmberContainer,
                    "No instalada",
                    Icons.Rounded.WarningAmber
                )
                CommandLogStatus.UNAUTHORIZED -> Quad(
                    TclCoral,
                    TclCoralContainer,
                    "Bloqueado 401",
                    Icons.Rounded.Lock
                )
                CommandLogStatus.ERROR -> Quad(
                    TclCoral,
                    TclCoralContainer,
                    "Error",
                    Icons.Rounded.ErrorOutline
                )
            }
            UnifiedHistoryItem(
                key = "local_${entry.id}",
                timestampMillis = entry.timestampMillis,
                isCloud = false,
                sourceLabel = "${entry.source} • ${entry.latencyMs} ms",
                title = "${entry.actionName} — \"${entry.phraseOrCode}\"",
                detail = entry.detail,
                badgeText = badge,
                accent = accent,
                container = container,
                icon = icon
            )
        }
    }

    val merged = remember(cloudItems, localItems) {
        (cloudItems + localItems).sortedByDescending { it.timestampMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${merged.size} comandos sincronizados (nube y local)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (merged.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAllLogs,
                        modifier = Modifier.tvFocusHighlight(TvPillShape).testTag("clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TclCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.history_clear),
                            color = TclCoral
                        )
                    }
                }
            }
        }

        if (cloudCommandsState is CloudStreamState.Error) {
            item {
                Surface(
                    color = TclCoralContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cloudCommandsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (cloudCommandsState is CloudStreamState.Loading && merged.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AlexaCyan)
                }
            }
        } else if (merged.isEmpty()) {
            item {
                EmptyHistoryCard(onRunSampleTest = onRunSampleTest)
            }
        } else {
            items(items = merged, key = { it.key }) { item ->
                HistoryItemCard(
                    item = item,
                    formattedTime = timeFormatter.format(Date(item.timestampMillis))
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EmptyHistoryCard(
    onRunSampleTest: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_history_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(AlexaCyanContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = AlexaCyan,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = stringResource(R.string.history_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Envía una orden de prueba por Firebase o desde Alexa para verla aquí en tiempo real.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onRunSampleTest,
                modifier = Modifier.tvFocusHighlight(TvPillShape)
                    .height(48.dp)
                    .testTag("history_run_sample_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlexaCyan,
                    contentColor = ObsidianBackground
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Probar \"Abre YouTube\" ahora")
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: UnifiedHistoryItem,
    formattedTime: String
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = item.container,
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.badgeText,
                            tint = item.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = item.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = item.accent
                        )
                    }
                }

                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.isCloud) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = AlexaCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = item.sourceLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = AlexaCyan
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
