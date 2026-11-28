package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import com.example.data.CloudTvDevice
import com.example.data.DeviceRole
import com.example.data.TvInstalledApp
import kotlinx.coroutines.delay

/**
 * Hora actual que se refresca sola cada [periodMs]. Necesaria porque un TV que deja de
 * enviar heartbeat no genera cambios en Firestore: la UI debe re-evaluar por tiempo.
 */
@Composable
fun rememberNowMillis(periodMs: Long = 15_000L): State<Long> =
    produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(periodMs)
            value = System.currentTimeMillis()
        }
    }

/** Televisores receptores con heartbeat reciente. */
fun List<CloudTvDevice>.aliveTvCount(nowMillis: Long): Int =
    count { it.parsedRole() == DeviceRole.TV_RECEIVER && it.isAlive(nowMillis) }

/**
 * Apps del TV para el control remoto: del TV receptor vivo que tenga lista;
 * si ninguno está vivo, del último que la haya publicado.
 */
fun tvInstalledApps(devices: List<CloudTvDevice>, nowMillis: Long): List<TvInstalledApp> {
    val tvs = devices.filter { it.parsedRole() == DeviceRole.TV_RECEIVER && it.installedApps.isNotEmpty() }
    val best = tvs.firstOrNull { it.isAlive(nowMillis) }
        ?: tvs.maxByOrNull { it.updatedAt?.seconds ?: 0L }
    return best?.installedApps.orEmpty()
}
