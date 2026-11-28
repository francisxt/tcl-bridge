package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bridge.TvAction
import com.example.data.TvInstalledApp
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.AmberWarm
import kotlin.math.absoluteValue

/** Apps de streaming conocidas que se fijan por defecto si están instaladas en el TV. */
private val KNOWN_STREAMING_PACKAGES: List<String> = listOf(
    TvAction.OPEN_YOUTUBE, TvAction.OPEN_NETFLIX, TvAction.OPEN_PRIME_VIDEO,
    TvAction.OPEN_DISNEY, TvAction.OPEN_SPOTIFY, TvAction.OPEN_TWITCH
).flatMap { it.candidatePackages }

/** Fijadas por defecto: las de streaming conocidas que sí están instaladas en el TV. */
fun defaultPinnedPackages(installed: List<TvInstalledApp>): List<String> {
    val installedPkgs = installed.map { it.packageName }.toSet()
    return KNOWN_STREAMING_PACKAGES.filter { it in installedPkgs }
}

private data class AppVisual(val icon: ImageVector, val accent: Color)

private val APP_PALETTE = listOf(
    Color(0xFF22D3EE), Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFFA855F7),
    Color(0xFFF43F5E), Color(0xFF38BDF8), Color(0xFFFB923C), Color(0xFF84CC16)
)

private fun appVisual(packageName: String): AppVisual = when {
    packageName.startsWith("com.google.android.youtube") -> AppVisual(Icons.Rounded.SmartDisplay, Color(0xFFFF3B5C))
    packageName.startsWith("com.netflix") -> AppVisual(Icons.Rounded.Movie, Color(0xFFE50914))
    packageName.startsWith("com.amazon.") -> AppVisual(Icons.Rounded.LiveTv, Color(0xFF00A8E1))
    packageName.startsWith("com.disney") -> AppVisual(Icons.Rounded.Tv, Color(0xFF38BDF8))
    packageName.startsWith("com.spotify") -> AppVisual(Icons.Rounded.MusicNote, Color(0xFF1DB954))
    packageName.startsWith("tv.twitch") -> AppVisual(Icons.Rounded.VideogameAsset, Color(0xFFA855F7))
    else -> AppVisual(Icons.Rounded.Apps, APP_PALETTE[packageName.hashCode().absoluteValue % APP_PALETTE.size])
}

/**
 * Lanzador de apps del control remoto: muestra las apps fijadas (2 columnas) y un botón
 * para ver todas las apps instaladas en el TV y fijar/quitar con ⭐.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvAppsLaunchpad(
    installedApps: List<TvInstalledApp>,
    pinnedPackages: List<String>,
    onOpenApp: (TvInstalledApp) -> Unit,
    onTogglePin: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAllApps by rememberSaveable { mutableStateOf(false) }
    val appsByPackage = remember(installedApps) { installedApps.associateBy { it.packageName } }
    // Solo se muestran las fijadas que siguen instaladas en el TV.
    val pinned = pinnedPackages.mapNotNull { appsByPackage[it] }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Mis apps",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (pinned.isEmpty()) {
            Text(
                text = "No tienes apps fijadas. Toca \"Todas las apps del TV\" y marca ⭐ las que quieras ver aquí.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            pinned.chunked(2).forEach { rowApps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowApps.forEach { app ->
                        val visual = appVisual(app.packageName)
                        RemoteAppLaunchTile(
                            label = app.label,
                            icon = visual.icon,
                            accent = visual.accent,
                            tag = "remote_app_${app.packageName}",
                            onClick = { onOpenApp(app) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowApps.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        OutlinedButton(
            onClick = { showAllApps = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("remote_all_tv_apps_button")
        ) {
            Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Todas las apps del TV (${installedApps.size})")
        }
    }

    if (showAllApps) {
        ModalBottomSheet(
            onDismissRequest = { showAllApps = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
                Text(
                    text = "Apps instaladas en el TV",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Text(
                    text = "Toca una app para abrirla en el TV. Marca ⭐ para fijarla en el control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 520.dp)) {
                    items(installedApps, key = { it.packageName }) { app ->
                        TvAppRow(
                            app = app,
                            isPinned = app.packageName in pinnedPackages,
                            onOpen = {
                                onOpenApp(app)
                                showAllApps = false
                            },
                            onTogglePin = { onTogglePin(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAppRow(
    app: TvInstalledApp,
    isPinned: Boolean,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit
) {
    val visual = appVisual(app.packageName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(visual.accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            if (visual.icon == Icons.Rounded.Apps) {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = visual.accent,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(visual.icon, contentDescription = null, tint = visual.accent)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onTogglePin) {
            Icon(
                imageVector = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (isPinned) "Quitar de Mis apps" else "Fijar en Mis apps",
                tint = if (isPinned) AmberWarm else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Mensaje mientras el TV no haya publicado su lista de apps (TV sin actualizar o reglas pendientes). */
@Composable
fun TvAppsUnavailableNote(modifier: Modifier = Modifier) {
    Text(
        text = "Tu TV aún no envió su lista de apps (actualiza la app en el TV). Mientras tanto se muestran los accesos fijos.",
        style = MaterialTheme.typography.bodySmall,
        color = AlexaCyan.copy(alpha = 0.85f),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .padding(vertical = 2.dp)
    )
}
