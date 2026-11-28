package com.example.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BridgeSettings
import com.example.data.BridgeSettingsRepository
import com.example.data.CloudBridgeRepository
import com.example.data.CloudCommandStatus
import com.example.data.CloudTvCommand
import com.example.data.CloudTvDevice
import com.example.data.DeviceRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong

data class BridgeServiceRuntimeState(
    val isServiceRunning: Boolean = false,
    val localServerStatus: ServerStatus = ServerStatus.Stopped,
    val localIp: String = "127.0.0.1",
    val localLogs: List<CommandLogEntry> = emptyList(),
    val lastExecutedSummary: String? = null
)

object BridgeServiceController {
    private val _runtimeState = MutableStateFlow(BridgeServiceRuntimeState())
    val runtimeState: StateFlow<BridgeServiceRuntimeState> = _runtimeState.asStateFlow()

    private val logIdGenerator = AtomicLong(1L)

    fun start(context: Context, startLocalHttp: Boolean = true) {
        val intent = Intent(context.applicationContext, BridgeForegroundService::class.java).apply {
            action = BridgeForegroundService.ACTION_START
            putExtra(BridgeForegroundService.EXTRA_START_LOCAL_HTTP, startLocalHttp)
        }
        try {
            ContextCompat.startForegroundService(context.applicationContext, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start BridgeForegroundService", e)
        }
    }

    fun stop(context: Context) {
        // Apagado intencional: no volver a despertar el puente.
        BridgeWakeup.cancel(context)
        val intent = Intent(context.applicationContext, BridgeForegroundService::class.java).apply {
            action = BridgeForegroundService.ACTION_STOP
        }
        try {
            context.applicationContext.stopService(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping BridgeForegroundService", e)
        }
        _runtimeState.update {
            it.copy(
                isServiceRunning = false,
                localServerStatus = ServerStatus.Stopped
            )
        }
    }

    fun startLocalHttp(context: Context) {
        val intent = Intent(context.applicationContext, BridgeForegroundService::class.java).apply {
            action = BridgeForegroundService.ACTION_START_LOCAL_HTTP
        }
        try {
            ContextCompat.startForegroundService(context.applicationContext, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start local HTTP server via service", e)
        }
    }

    fun stopLocalHttp(context: Context) {
        val intent = Intent(context.applicationContext, BridgeForegroundService::class.java).apply {
            action = BridgeForegroundService.ACTION_STOP_LOCAL_HTTP
        }
        try {
            context.applicationContext.startService(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to stop local HTTP server", e)
        }
    }

    fun restartLocalHttp(context: Context) {
        val intent = Intent(context.applicationContext, BridgeForegroundService::class.java).apply {
            action = BridgeForegroundService.ACTION_RESTART_LOCAL_HTTP
        }
        try {
            ContextCompat.startForegroundService(context.applicationContext, intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to restart local HTTP server", e)
        }
    }

    fun clearLocalLogs() {
        _runtimeState.update { it.copy(localLogs = emptyList()) }
    }

    fun appendLocalLog(
        source: String,
        phraseOrCode: String,
        actionName: String,
        status: CommandLogStatus,
        detail: String,
        latencyMs: Long
    ) {
        val entry = CommandLogEntry(
            id = logIdGenerator.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            source = source,
            phraseOrCode = phraseOrCode,
            actionName = actionName,
            status = status,
            detail = detail,
            latencyMs = latencyMs
        )
        _runtimeState.update { current ->
            current.copy(localLogs = (listOf(entry) + current.localLogs).take(40))
        }
    }

    internal fun updateServiceRunning(running: Boolean) {
        _runtimeState.update { it.copy(isServiceRunning = running) }
    }

    internal fun updateLocalServer(status: ServerStatus, ip: String) {
        _runtimeState.update { it.copy(localServerStatus = status, localIp = ip) }
    }

    internal fun updateLastExecuted(summary: String) {
        _runtimeState.update { it.copy(lastExecutedSummary = summary) }
    }

    private const val TAG = "BridgeServiceCtrl"
}

class BridgeForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var settingsRepository: BridgeSettingsRepository
    private lateinit var actionExecutor: TvActionExecutor
    private lateinit var cloudRepository: CloudBridgeRepository
    private var localServer: LocalHttpConnectorServer? = null

    private var settingsJob: Job? = null
    private var cloudObserverJob: Job? = null
    private var heartbeatJob: Job? = null
    private var currentSettings: BridgeSettings = BridgeSettings()
    private var activeUid: String? = null
    private val processedCloudCommandIds = Collections.synchronizedSet(mutableSetOf<String>())

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val uid = firebaseAuth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            stopCloudObserver()
            stopLocalServerInternal()
            stopSelf()
        } else if (uid != activeUid) {
            startCloudObserverForUser(uid)
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = BridgeSettingsRepository(applicationContext)
        actionExecutor = TvActionExecutor(applicationContext)
        val databaseId = applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        cloudRepository = CloudBridgeRepository(db = db)

        localServer = LocalHttpConnectorServer(
            scope = serviceScope,
            tokenProvider = { currentSettings.authToken },
            allowQueryTokenProvider = { currentSettings.allowQueryToken },
            onCommandReceived = { source, actionCode, phrase, query ->
                handleLocalHttpCommand(source, actionCode, phrase, query)
            },
            onUnauthorizedAttempt = { source, detail ->
                BridgeServiceController.appendLocalLog(
                    source = source,
                    phraseOrCode = "Petición sin autorización",
                    actionName = "Seguridad",
                    status = CommandLogStatus.UNAUTHORIZED,
                    detail = detail,
                    latencyMs = 1L
                )
            }
        )

        ensureNotificationChannel()
        promoteToForeground("Escuchando comandos de Alexa en segundo plano")
        BridgeServiceController.updateServiceRunning(true)
        // Respaldo por si el sistema (TGuard de TCL) mata el proceso.
        BridgeWakeup.schedule(applicationContext)

        settingsJob = serviceScope.launch {
            currentSettings = settingsRepository.ensureInitialized(DeviceRole.TV_RECEIVER)
            settingsRepository.settingsFlow.collect { updated ->
                currentSettings = updated
            }
        }

        Firebase.auth.addAuthStateListener(authStateListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCloudObserver()
                stopLocalServerInternal()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_STOP_LOCAL_HTTP -> {
                stopLocalServerInternal()
                return START_STICKY
            }

            ACTION_START_LOCAL_HTTP -> {
                promoteToForeground("Escuchando comandos (Nube + Red local)")
                startLocalServerAsync()
                return START_STICKY
            }

            ACTION_RESTART_LOCAL_HTTP -> {
                promoteToForeground("Escuchando comandos (Nube + Red local)")
                startLocalServerAsync(forceRestart = true)
                return START_STICKY
            }

            else -> {
                promoteToForeground("Escuchando comandos de Alexa en segundo plano")
                val uid = Firebase.auth.currentUser?.uid
                if (uid.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startCloudObserverForUser(uid)
                val shouldStartLocal = intent?.getBooleanExtra(EXTRA_START_LOCAL_HTTP, true) ?: true
                if (shouldStartLocal) {
                    serviceScope.launch {
                        val settings = settingsRepository.ensureInitialized(DeviceRole.TV_RECEIVER)
                        currentSettings = settings
                        if (settings.autoStart) {
                            startLocalServerInternal(settings.port)
                        }
                    }
                }
                return START_STICKY
            }
        }
    }

    private fun startCloudObserverForUser(uid: String) {
        if (activeUid == uid && cloudObserverJob?.isActive == true) return
        stopCloudObserver()
        activeUid = uid
        startHeartbeat(uid)

        cloudObserverJob = serviceScope.launch {
            cloudRepository.observeCommands(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Background cloud observer error", firestoreError ?: error)
                }
                .collect { commands ->
                    val pending = commands
                        .filter { it.parsedStatus() == CloudCommandStatus.PENDING && it.id.isNotBlank() }
                        .sortedBy { it.createdAt?.seconds ?: 0L }

                    for (cmd in pending) {
                        if (processedCloudCommandIds.add(cmd.id)) {
                            launch {
                                executeCloudCommand(uid, cmd)
                            }
                        }
                    }
                }
        }
    }

    private suspend fun executeCloudCommand(uid: String, command: CloudTvCommand) {
        val parsed = SpanishVoiceParser.parse(
            actionCode = command.actionCode,
            phrase = command.phrase,
            query = command.query
        )
        if (parsed == null) {
            cloudRepository.markCommandCompleted(
                userId = uid,
                commandId = command.id,
                status = CloudCommandStatus.FAILED,
                resultMessage = "Comando no reconocido: \"${command.phrase}\""
            )
            return
        }

        val result = withContext(Dispatchers.Main) {
            actionExecutor.execute(parsed)
        }

        val targetStatus = when (result.status) {
            CommandLogStatus.SUCCESS -> CloudCommandStatus.EXECUTED
            CommandLogStatus.NOT_INSTALLED -> CloudCommandStatus.NOT_INSTALLED
            CommandLogStatus.UNAUTHORIZED, CommandLogStatus.ERROR -> CloudCommandStatus.FAILED
        }

        cloudRepository.markCommandCompleted(
            userId = uid,
            commandId = command.id,
            status = targetStatus,
            resultMessage = result.message
        )
        BridgeServiceController.updateLastExecuted("Nube -> TV: ${result.message}")
        updateNotificationText("Último comando: ${parsed.action.displayName}")
    }

    private fun startLocalServerAsync(forceRestart: Boolean = false) {
        serviceScope.launch {
            val settings = settingsRepository.ensureInitialized(DeviceRole.TV_RECEIVER)
            currentSettings = settings
            if (!forceRestart && localServer?.activePort == settings.port) return@launch
            startLocalServerInternal(settings.port)
        }
    }

    private suspend fun startLocalServerInternal(port: Int) {
        val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
        val result = withContext(Dispatchers.IO) { localServer?.start(port) }
        result?.fold(
            onSuccess = { boundPort ->
                BridgeServiceController.updateLocalServer(
                    status = ServerStatus.Running(ipAddress = ip, port = boundPort),
                    ip = ip
                )
            },
            onFailure = { error ->
                BridgeServiceController.updateLocalServer(
                    status = ServerStatus.Error(
                        error.localizedMessage ?: "No se pudo abrir el puerto $port"
                    ),
                    ip = ip
                )
            }
        )
    }

    private fun stopLocalServerInternal() {
        localServer?.stop()
        val ip = BridgeServiceController.runtimeState.value.localIp
        BridgeServiceController.updateLocalServer(ServerStatus.Stopped, ip)
    }

    private suspend fun handleLocalHttpCommand(
        source: String,
        actionCode: String?,
        phrase: String?,
        query: String?
    ): CommandExecutionResult {
        val start = System.currentTimeMillis()
        val parsed = SpanishVoiceParser.parse(actionCode, phrase, query)
        if (parsed == null) {
            val detail = "Comando no reconocido: \"${phrase ?: actionCode ?: ""}\""
            BridgeServiceController.appendLocalLog(
                source = source,
                phraseOrCode = phrase ?: actionCode ?: "vacío",
                actionName = "Desconocido",
                status = CommandLogStatus.ERROR,
                detail = detail,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            )
            return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = detail
            )
        }

        val result = withContext(Dispatchers.Main) {
            actionExecutor.execute(parsed)
        }
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)

        BridgeServiceController.appendLocalLog(
            source = source,
            phraseOrCode = parsed.rawInput,
            actionName = parsed.action.displayName,
            status = result.status,
            detail = result.message,
            latencyMs = elapsed
        )
        BridgeServiceController.updateLastExecuted("HTTP -> TV: ${result.message}")
        return result
    }

    private fun stopCloudObserver() {
        cloudObserverJob?.cancel()
        cloudObserverJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeUid = null
    }

    /**
     * Marca este TV como vivo en Firestore cada [CloudTvDevice.HEARTBEAT_INTERVAL_MS].
     * Si el sistema mata el proceso, el latido se detiene y el teléfono muestra
     * "TV desconectado" en vez de dejar los comandos "En cola" sin explicación.
     */
    private suspend fun publishInstalledAppsIfChanged(uid: String, deviceId: String) {
        val apps = withContext(Dispatchers.Main) { actionExecutor.listLaunchableApps() }
        val signature = apps.joinToString("|") { "${it.packageName}=${it.label}" }.hashCode().toString()
        val prefs = getSharedPreferences(FCM_PREFS, MODE_PRIVATE)
        val key = "apps_${uid}_$deviceId"
        if (prefs.getString(key, null) == signature) return
        cloudRepository.updateInstalledApps(uid, deviceId, apps)
            .onSuccess { prefs.edit().putString(key, signature).apply() }
            .onFailure { Log.w(TAG, "No se pudo publicar la lista de apps", it) }
    }

    private fun startHeartbeat(uid: String) {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            val deviceId = settingsRepository.ensureInitialized(DeviceRole.TV_RECEIVER).deviceId
            val deviceName = listOfNotNull(
                Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                Build.MODEL?.takeIf { it.isNotBlank() }
            ).joinToString(" ").ifBlank { "TCL Google TV" }
            var fcmTokenRegistered = false
            var beat = 0
            while (isActive) {
                val touched = cloudRepository.touchDevice(uid, deviceId)
                if (touched.isFailure) {
                    // El documento aún no existe (o falló la red): crear/actualizar completo.
                    cloudRepository.upsertDeviceStatus(
                        userId = uid,
                        deviceId = deviceId,
                        deviceName = deviceName,
                        role = DeviceRole.TV_RECEIVER,
                        online = true
                    ).onFailure { Log.w(TAG, "Heartbeat failed", it) }
                }
                // Si las reglas aún no permiten fcmToken, reintentar solo cada ~30 min.
                if (!fcmTokenRegistered && beat % 30 == 0) {
                    // Token para que la Cloud Function despierte este TV con un push.
                    fcmTokenRegistered = try {
                        val token = FirebaseMessaging.getInstance().token.await()
                        val prefs = getSharedPreferences(FCM_PREFS, MODE_PRIVATE)
                        val savedKey = "token_${uid}_$deviceId"
                        if (prefs.getString(savedKey, null) == token) {
                            true // ya está guardado en Firestore
                        } else {
                            cloudRepository.updateFcmToken(uid, deviceId, token).isSuccess.also { ok ->
                                if (ok) prefs.edit().putString(savedKey, token).apply()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "No se pudo obtener el token FCM", e)
                        false
                    }
                }
                // Lista de apps del TV para el control remoto: al arrancar y cada ~30 min,
                // y solo se escribe si cambió.
                if (beat % 30 == 0) publishInstalledAppsIfChanged(uid, deviceId)
                beat++
                delay(CloudTvDevice.HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun promoteToForeground(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationText(contentText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BridgeForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("TCL Voice Bridge activo")
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Detener", stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Puente Alexa en segundo plano",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene activa la conexión con Firebase y Alexa aunque cambies a YouTube u otras apps."
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        Firebase.auth.removeAuthStateListener(authStateListener)
        stopCloudObserver()
        stopLocalServerInternal()
        settingsJob?.cancel()
        serviceScope.cancel()
        BridgeServiceController.updateServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.bridge.ACTION_START"
        const val ACTION_STOP = "com.example.bridge.ACTION_STOP"
        const val ACTION_START_LOCAL_HTTP = "com.example.bridge.ACTION_START_LOCAL_HTTP"
        const val ACTION_STOP_LOCAL_HTTP = "com.example.bridge.ACTION_STOP_LOCAL_HTTP"
        const val ACTION_RESTART_LOCAL_HTTP = "com.example.bridge.ACTION_RESTART_LOCAL_HTTP"
        const val EXTRA_START_LOCAL_HTTP = "extra_start_local_http"

        private const val CHANNEL_ID = "tcl_voice_bridge_service"
        private const val NOTIFICATION_ID = 4108
        private const val FCM_PREFS = "bridge_fcm"
        private const val TAG = "BridgeFgService"
    }
}
