package com.example.ui

import android.content.Context
import android.view.KeyEvent
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bridge.AppAvailability
import com.example.bridge.BridgeServiceController
import com.example.bridge.CommandLogEntry
import com.example.bridge.LocalHttpConnectorServer
import com.example.bridge.ParsedCommand
import com.example.bridge.ServerStatus
import com.example.bridge.SpanishVoiceParser
import com.example.bridge.TvAction
import com.example.atvremote.AtvRemote
import com.example.bridge.TvActionExecutor
import com.example.bridge.TvBridgeAccessibilityService
import com.example.data.BridgeSettings
import com.example.data.BridgeSettingsRepository
import com.example.data.CloudBridgeRepository
import com.example.data.CloudTvCommand
import com.example.data.CloudTvDevice
import com.example.data.DeviceRole
import com.example.data.TvInstalledApp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

data class BridgeUiState(
    val currentUserId: String = "",
    val userEmail: String = "",
    val firebaseProjectId: String = "",
    val firestoreDatabaseId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceRole: DeviceRole = DeviceRole.TV_RECEIVER,
    val cloudListenerEnabled: Boolean = true,
    val isBackgroundServiceRunning: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityService: Boolean = false,
    /** Apps fijadas en el control remoto (paquetes, en orden). null = usar las predeterminadas. */
    val pinnedApps: List<String>? = null,
    val serverStatus: ServerStatus = ServerStatus.Stopped,
    val localIp: String = "127.0.0.1",
    val port: Int = BridgeSettings.DEFAULT_PORT,
    val authToken: String = "",
    val autoStart: Boolean = true,
    val allowQueryToken: Boolean = true,
    val isAndroidTv: Boolean = false,
    val appAvailability: List<AppAvailability> = emptyList(),
    val localLogs: List<CommandLogEntry> = emptyList(),
    val voiceInput: String = "",
    val isSendingCommand: Boolean = false,
    val snackbarMessage: String? = null
) {
    val endpointUrl: String
        get() = "http://$localIp:$port/api/command"

    val cloudCommandsPath: String
        get() = "users/$currentUserId/tv_commands"

    val isRunning: Boolean
        get() = serverStatus is ServerStatus.Running
}

class BridgeViewModel(
    private val appContext: Context,
    private val cloudRepository: CloudBridgeRepository,
    private val settingsRepository: BridgeSettingsRepository,
    private val actionExecutor: TvActionExecutor,
    private val currentUserId: String,
    userEmail: String,
    private val deviceName: String,
    firebaseProjectId: String,
    firestoreDatabaseId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            currentUserId = currentUserId,
            userEmail = userEmail,
            firebaseProjectId = firebaseProjectId,
            firestoreDatabaseId = firestoreDatabaseId,
            deviceName = deviceName,
            isAndroidTv = actionExecutor.isAndroidTvDevice(),
            hasOverlayPermission = Settings.canDrawOverlays(appContext),
            hasAccessibilityService = TvBridgeAccessibilityService.isEnabledInSettings(appContext)
        )
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    val cloudCommandsState: StateFlow<CloudStreamState<List<CloudTvCommand>>> =
        cloudRepository.observeCommands(currentUserId)
            .map<List<CloudTvCommand>, CloudStreamState<List<CloudTvCommand>>> {
                CloudStreamState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud commands", rootError)
                emit(
                    CloudStreamState.Error(
                        rootError.message ?: "No se pudo conectar con la cola en la nube."
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudStreamState.Loading
            )

    val cloudDevicesState: StateFlow<CloudStreamState<List<CloudTvDevice>>> =
        cloudRepository.observeDevices(currentUserId)
            .map<List<CloudTvDevice>, CloudStreamState<List<CloudTvDevice>>> {
                CloudStreamState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud devices", rootError)
                emit(
                    CloudStreamState.Error(
                        rootError.message ?: "No se pudieron cargar los dispositivos conectados."
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudStreamState.Loading
            )

    init {
        AtvRemote.init(appContext)
        initialize()
        observeServiceRuntime()
    }

    private fun initialize() {
        viewModelScope.launch {
            val isTv = actionExecutor.isAndroidTvDevice()
            val initialSettings = settingsRepository.ensureInitialized(DeviceRole.TV_RECEIVER)
            val resolvedRole = DeviceRole.fromRaw(initialSettings.preferredRole)
            val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
            val apps = withContext(Dispatchers.Default) { actionExecutor.checkInstalledApps() }

            _uiState.update {
                it.copy(
                    localIp = ip,
                    port = initialSettings.port,
                    authToken = initialSettings.authToken,
                    autoStart = initialSettings.autoStart,
                    allowQueryToken = initialSettings.allowQueryToken,
                    deviceId = initialSettings.deviceId,
                    deviceRole = resolvedRole,
                    isAndroidTv = isTv,
                    appAvailability = apps,
                    hasOverlayPermission = Settings.canDrawOverlays(appContext),
                    hasAccessibilityService = TvBridgeAccessibilityService.isEnabledInSettings(appContext)
                )
            }

            if (resolvedRole == DeviceRole.TV_RECEIVER && _uiState.value.cloudListenerEnabled) {
                BridgeServiceController.start(appContext, startLocalHttp = initialSettings.autoStart)
            }

            registerDeviceInCloud(
                deviceId = initialSettings.deviceId,
                role = resolvedRole,
                online = _uiState.value.cloudListenerEnabled
            )

            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        port = settings.port,
                        authToken = settings.authToken,
                        autoStart = settings.autoStart,
                        allowQueryToken = settings.allowQueryToken,
                        deviceId = settings.deviceId.ifBlank { it.deviceId },
                        pinnedApps = settings.pinnedApps,
                        deviceRole = if (settings.preferredRole.isNotBlank()) {
                            DeviceRole.fromRaw(settings.preferredRole)
                        } else {
                            it.deviceRole
                        }
                    )
                }
            }
        }
    }

    private fun observeServiceRuntime() {
        viewModelScope.launch {
            BridgeServiceController.runtimeState.collect { runtime ->
                _uiState.update { current ->
                    current.copy(
                        isBackgroundServiceRunning = runtime.isServiceRunning,
                        serverStatus = runtime.localServerStatus,
                        localIp = if (runtime.localIp != "127.0.0.1") runtime.localIp else current.localIp,
                        localLogs = runtime.localLogs
                    )
                }
            }
        }
    }

    fun refreshPermissionsAndNetwork() {
        viewModelScope.launch {
            val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
            val apps = withContext(Dispatchers.Default) { actionExecutor.checkInstalledApps() }
            val canDrawOverlays = Settings.canDrawOverlays(appContext)
            _uiState.update { current ->
                current.copy(
                    localIp = ip,
                    appAvailability = apps,
                    hasOverlayPermission = canDrawOverlays,
                    hasAccessibilityService = TvBridgeAccessibilityService.isEnabledInSettings(appContext)
                )
            }
        }
    }

    fun refreshNetworkAndApps() {
        viewModelScope.launch {
            val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
            val apps = withContext(Dispatchers.Default) { actionExecutor.checkInstalledApps() }
            _uiState.update { current ->
                current.copy(
                    localIp = ip,
                    appAvailability = apps,
                    hasOverlayPermission = Settings.canDrawOverlays(appContext),
                    hasAccessibilityService = TvBridgeAccessibilityService.isEnabledInSettings(appContext),
                    snackbarMessage = "Red Wi-Fi, permisos y apps actualizadas"
                )
            }
        }
    }

    fun setDeviceRole(role: DeviceRole) {
        viewModelScope.launch {
            settingsRepository.updatePreferredRole(role)
            if (role == DeviceRole.TV_RECEIVER && _uiState.value.cloudListenerEnabled) {
                BridgeServiceController.start(appContext, startLocalHttp = _uiState.value.autoStart)
            } else {
                BridgeServiceController.stop(appContext)
            }

            _uiState.update {
                it.copy(
                    deviceRole = role,
                    snackbarMessage = if (role == DeviceRole.TV_RECEIVER) {
                        "Modo Televisor activo en segundo plano: seguirá escuchando aunque abras YouTube"
                    } else {
                        "Modo Control Remoto activo: los comandos se enviarán a tu TCL Google TV"
                    }
                )
            }
            val id = _uiState.value.deviceId
            if (id.isNotBlank()) {
                registerDeviceInCloud(id, role, online = _uiState.value.cloudListenerEnabled)
            }
        }
    }

    fun toggleCloudListener(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && _uiState.value.deviceRole == DeviceRole.TV_RECEIVER) {
                BridgeServiceController.start(appContext, startLocalHttp = _uiState.value.autoStart)
            } else {
                BridgeServiceController.stop(appContext)
            }

            _uiState.update {
                it.copy(
                    cloudListenerEnabled = enabled,
                    snackbarMessage = if (enabled) {
                        "Servicio en segundo plano activado"
                    } else {
                        "Servicio en segundo plano detenido"
                    }
                )
            }
            val id = _uiState.value.deviceId
            if (id.isNotBlank()) {
                registerDeviceInCloud(id, _uiState.value.deviceRole, online = enabled)
            }
        }
    }

    /** Abre en el TV cualquier app instalada (desde la lista de apps del control remoto). */
    fun openTvApp(app: TvInstalledApp) {
        sendCloudCommand(
            customPhrase = "Abre ${app.label.take(60)}",
            explicitAction = TvAction.OPEN_APP,
            explicitQuery = app.packageName
        )
    }

    /**
     * Fija o quita una app del control remoto. [currentPins] es la lista que se ve en pantalla
     * (las predeterminadas si el usuario nunca personalizó).
     */
    fun togglePinnedApp(packageName: String, currentPins: List<String>) {
        val updated = if (packageName in currentPins) {
            currentPins - packageName
        } else {
            currentPins + packageName
        }
        _uiState.update { it.copy(pinnedApps = updated) }
        viewModelScope.launch { settingsRepository.updatePinnedApps(updated) }
    }

    fun sendCloudCommand(
        customPhrase: String? = null,
        explicitAction: TvAction? = null,
        explicitQuery: String? = null
    ) {
        val phrase = (customPhrase ?: explicitAction?.samplePhrase ?: _uiState.value.voiceInput).trim()
        if (phrase.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Escribe una frase como \"abre youtube\"") }
            return
        }

        val parsed = SpanishVoiceParser.parse(
            actionCode = explicitAction?.code,
            phrase = phrase,
            query = explicitQuery
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }

            // Ensure background receiver is running if we are in TV_RECEIVER mode
            if (_uiState.value.deviceRole == DeviceRole.TV_RECEIVER && !_uiState.value.isBackgroundServiceRunning) {
                BridgeServiceController.start(appContext, startLocalHttp = _uiState.value.autoStart)
            }

            val source = if (_uiState.value.deviceRole == DeviceRole.REMOTE_CONTROLLER) {
                "remote_app"
            } else {
                "voice_simulator"
            }

            val result = cloudRepository.enqueueCommand(
                userId = currentUserId,
                phrase = phrase,
                actionCode = parsed?.action?.code ?: explicitAction?.code,
                query = parsed?.query,
                source = source
            )

            _uiState.update { current ->
                val message = result.fold(
                    onSuccess = {
                        if (current.deviceRole == DeviceRole.REMOTE_CONTROLLER) {
                            "Comando enviado a la nube para tu TCL Google TV"
                        } else {
                            "Comando enviado por Firebase Firestore"
                        }
                    },
                    onFailure = { err ->
                        err.localizedMessage ?: "No se pudo enviar el comando a la nube"
                    }
                )
                current.copy(
                    isSendingCommand = false,
                    voiceInput = if (customPhrase == null && explicitAction == null) "" else current.voiceInput,
                    snackbarMessage = message
                )
            }
        }
    }

    fun triggerAction(action: TvAction) {
        if (_uiState.value.deviceRole == DeviceRole.REMOTE_CONTROLLER) {
            // Control directo (Android TV Remote): instantáneo y sin pasar por Firebase.
            val directKey = DIRECT_REMOTE_KEYS[action]
            if (directKey != null && AtvRemote.state.value.isPaired) {
                sendDirectRemoteKey(directKey)
                return
            }
            if (action in DIRECT_ONLY_ACTIONS) {
                _uiState.update {
                    it.copy(snackbarMessage = "Vincula el control directo con tu TV (botón \"Vincular\" arriba)")
                }
                return
            }
            sendCloudCommand(customPhrase = action.samplePhrase, explicitAction = action)
        } else {
            triggerDirectLocalAction(action)
        }
    }

    private fun sendDirectRemoteKey(keyCode: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AtvRemote.sendKey(keyCode)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(snackbarMessage = e.message ?: "No se pudo enviar la tecla al TV")
                }
            }
        }
    }

    private fun triggerDirectLocalAction(action: TvAction) {
        viewModelScope.launch {
            val start = System.currentTimeMillis()
            val parsed = ParsedCommand(
                action = action,
                query = null,
                rawInput = action.code
            )
            val result = withContext(Dispatchers.Main) {
                actionExecutor.execute(parsed)
            }
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)

            BridgeServiceController.appendLocalLog(
                source = "Control local",
                phraseOrCode = action.samplePhrase,
                actionName = action.displayName,
                status = result.status,
                detail = result.message,
                latencyMs = elapsed
            )
            _uiState.update { it.copy(snackbarMessage = result.message) }
        }
    }

    fun toggleLocalServer() {
        if (_uiState.value.isRunning) {
            BridgeServiceController.stopLocalHttp(appContext)
            _uiState.update { it.copy(snackbarMessage = "Conector local detenido") }
        } else {
            BridgeServiceController.startLocalHttp(appContext)
            _uiState.update { it.copy(snackbarMessage = "Conector local iniciado") }
        }
    }

    fun updateVoiceInput(value: String) {
        _uiState.update { it.copy(voiceInput = value) }
    }

    fun regenerateToken() {
        viewModelScope.launch {
            settingsRepository.regenerateToken()
            _uiState.update { it.copy(snackbarMessage = "Token local regenerado") }
        }
    }

    fun savePort(portText: String) {
        val parsedPort = portText.trim().toIntOrNull()
        if (parsedPort == null || parsedPort !in 1024..65535) {
            _uiState.update { it.copy(snackbarMessage = "Usa un puerto válido entre 1024 y 65535") }
            return
        }

        viewModelScope.launch {
            val wasRunning = _uiState.value.isRunning
            settingsRepository.updatePort(parsedPort)
            if (wasRunning) {
                BridgeServiceController.restartLocalHttp(appContext)
            }
            _uiState.update { it.copy(snackbarMessage = "Puerto local actualizado a $parsedPort") }
        }
    }

    fun setAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoStart(enabled)
        }
    }

    fun setAllowQueryToken(allowed: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAllowQueryToken(allowed)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            val cloudIds = (cloudCommandsState.value as? CloudStreamState.Success)?.data
                ?.map { it.id }
                .orEmpty()

            if (cloudIds.isNotEmpty()) {
                cloudRepository.deleteCommands(currentUserId, cloudIds)
            }
            BridgeServiceController.clearLocalLogs()
            _uiState.update { it.copy(snackbarMessage = "Historial de nube y local limpiado") }
        }
    }

    suspend fun prepareForSignOut() {
        BridgeServiceController.stop(appContext)
        val id = _uiState.value.deviceId
        if (id.isNotBlank()) {
            cloudRepository.upsertDeviceStatus(
                userId = currentUserId,
                deviceId = id,
                deviceName = deviceName,
                role = _uiState.value.deviceRole,
                online = false
            )
        }
    }

    fun notifyMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private suspend fun registerDeviceInCloud(deviceId: String, role: DeviceRole, online: Boolean) {
        cloudRepository.upsertDeviceStatus(
            userId = currentUserId,
            deviceId = deviceId,
            deviceName = deviceName,
            role = role,
            online = online
        )
    }

    private companion object {
        const val TAG = "BridgeViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

/** Teclas que el teléfono envía directo al servicio Android TV Remote (KeyEvent.KEYCODE_*). */
private val DIRECT_REMOTE_KEYS: Map<TvAction, Int> = mapOf(
    TvAction.NAV_UP to KeyEvent.KEYCODE_DPAD_UP,
    TvAction.NAV_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
    TvAction.NAV_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
    TvAction.NAV_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
    TvAction.NAV_SELECT to KeyEvent.KEYCODE_DPAD_CENTER,
    TvAction.NAV_BACK to KeyEvent.KEYCODE_BACK,
    TvAction.GO_HOME to KeyEvent.KEYCODE_HOME,
    TvAction.VOLUME_UP to KeyEvent.KEYCODE_VOLUME_UP,
    TvAction.VOLUME_DOWN to KeyEvent.KEYCODE_VOLUME_DOWN,
    TvAction.VOLUME_MUTE to KeyEvent.KEYCODE_VOLUME_MUTE,
    // POWER alterna: apaga si está encendido y enciende si está en reposo.
    TvAction.POWER_OFF to KeyEvent.KEYCODE_POWER
)

/** Sin vinculación no hay forma fiable de enviarlas en Android 11 (sin depuración). */
private val DIRECT_ONLY_ACTIONS = setOf(
    TvAction.NAV_UP, TvAction.NAV_DOWN, TvAction.NAV_LEFT, TvAction.NAV_RIGHT,
    TvAction.NAV_SELECT, TvAction.POWER_OFF
)
