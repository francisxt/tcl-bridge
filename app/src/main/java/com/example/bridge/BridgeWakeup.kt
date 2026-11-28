package com.example.bridge

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * Despertador del puente.
 *
 * En TVs TCL con poca RAM, el optimizador TGuard cierra la app mientras YouTube/Netflix
 * están en primer plano y Android espacia cada vez más los reinicios. Esta alarma
 * vuelve a levantar el puente cada [INTERVAL_MS] para procesar los comandos que
 * quedaron en cola. Es el respaldo; el camino rápido es el push FCM
 * ([BridgeMessagingService]).
 */
object BridgeWakeup {
    private const val TAG = "BridgeWakeup"
    const val ACTION_WAKEUP = "com.example.bridge.ACTION_WAKEUP"
    private const val INTERVAL_MS = 60_000L
    private const val REQUEST_CODE = 4109

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = SystemClock.elapsedRealtime() + INTERVAL_MS
        val pending = pendingIntent(context)
        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending
                )
            } else {
                // Android 12+ sin permiso de alarmas exactas: el sistema puede retrasarla un poco.
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "No se pudo programar el despertador", e)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, BridgeWakeupReceiver::class.java)
            .setAction(ACTION_WAKEUP)
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Recibe la alarma: reprograma la siguiente y levanta el puente si no está corriendo. */
class BridgeWakeupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BridgeWakeup.ACTION_WAKEUP) return
        val pending = goAsync()
        BridgeAutoStart.startIfConfigured(context) { pending.finish() }
    }
}
