package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bridge.AppAvailability
import com.example.bridge.CommandExecutionResult
import com.example.bridge.CommandLogEntry
import com.example.bridge.CommandLogStatus
import com.example.bridge.LocalHttpConnectorServer
import com.example.bridge.ParsedCommand
import com.example.bridge.ServerStatus
import com.example.bridge.SpanishVoiceParser
import com.example.bridge.TvAction
import com.example.bridge.TvActionExecutor
import com.example.data.BridgeSettings
import com.example.data.BridgeSettingsRepository
import com.example.data.CloudBridgeRepository
import com.example.data.CloudCommandStatus
import com.example.data.CloudTvCommand
import com.example.data.CloudTvDevice
import com.example.data.DeviceRole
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
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong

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
    private val cloudRepository: CloudBridgeRepository,
    private val settingsRepository: BridgeSettingsRepository,
    private val actionExecutor: TvActionExecutor,
    private val currentUserId: String,
    userEmail: String,
    private val deviceName: String,
    firebaseProjectId: String,
    firestoreDatabaseId: String
) : ViewModel() {

    private val logIdGenerator = AtomicLong(1L)
    private val processedCloudCommandIds = Collections.synchronizedSet(mutableSetOf<String>())

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            currentUserId = currentUserId,
            userEmail = userEmail,
            firebaseProjectId = firebaseProjectId,
            firestoreDatabaseId = firestoreDatabaseId,
            deviceName = deviceName,
            isAndroidTv = actionExecutor.isAndroidTvDevice()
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

    private val connectorServer = LocalHttpConnectorServer(
        scope = viewModelScope,
        tokenProvider = { _uiState.value.authToken },
        allowQueryTokenProvider = { _uiState.value.allowQueryToken },
        onCommandReceived = { source, actionCode, phrase, query ->
            handleLocalHttpCommand(source, actionCode, phrase, query)
        },
        onUnauthorizedAttempt = { source, detail ->
            appendLocalLog(
                CommandLogEntry(
                    id = logIdGenerator.getAndIncrement(),
                    timestampMillis = System.currentTimeMillis(),
                    source = source,
                    phraseOrCode = "Petición sin autorización",
                    actionName = "Seguridad",
                    status = CommandLogStatus.UNAUTHORIZED,
                    detail = detail,
                    latencyMs = 1L
                )
            )
        }
    )

    init {
        initialize()
        observeAndExecutePendingCloudCommands()
    }

    private fun initialize() {
        viewModelScope.launch {
            val isTv = actionExecutor.isAndroidTvDevice()
            val defaultRole = DeviceRole.TV_RECEIVER
            val initialSettings = settingsRepository.ensureInitialized(defaultRole)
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
                    appAvailability = apps
                )
            }

            registerDeviceInCloud(
                deviceId = initialSettings.deviceId,
                role = resolvedRole,
                online = true
            )

            if (initialSettings.autoStart) {
                startServerInternal(initialSettings.port, ip)
            }

            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        port = settings.port,
                        authToken = settings.authToken,
                        autoStart = settings.autoStart,
                        allowQueryToken = settings.allowQueryToken,
                        deviceId = settings.deviceId.ifBlank { it.deviceId },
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

    private fun observeAndExecutePendingCloudCommands() {
        viewModelScope.launch {
            cloudCommandsState.collect { stream ->
                if (stream !is CloudStreamState.Success) return@collect
                val state = _uiState.value
                if (state.deviceRole != DeviceRole.TV_RECEIVER || !state.cloudListenerEnabled) {
                    return@collect
                }

                val pending = stream.data
                    .filter { it.parsedStatus() == CloudCommandStatus.PENDING && it.id.isNotBlank() }
                    .sortedBy { it.createdAt?.seconds ?: 0L }

                for (cmd in pending) {
                    if (processedCloudCommandIds.add(cmd.id)) {
                        launch {
                            executeCloudCommandOnTv(cmd)
                        }
                    }
                }
            }
        }
    }

    private suspend fun executeCloudCommandOnTv(command: CloudTvCommand) {
        val parsed = SpanishVoiceParser.parse(
            actionCode = command.actionCode,
            phrase = command.phrase,
            query = command.query
        )
        if (parsed == null) {
            cloudRepository.markCommandCompleted(
                userId = currentUserId,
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
            userId = currentUserId,
            commandId = command.id,
            status = targetStatus,
            resultMessage = result.message
        )
        _uiState.update { it.copy(snackbarMessage = "Nube -> TV: ${result.message}") }
    }

    fun setDeviceRole(role: DeviceRole) {
        viewModelScope.launch {
            settingsRepository.updatePreferredRole(role)
            _uiState.update {
                it.copy(
                    deviceRole = role,
                    snackbarMessage = if (role == DeviceRole.TV_RECEIVER) {
                        "Modo Televisor activo: ejecutará comandos de la nube al instante"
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
            _uiState.update {
                it.copy(
                    cloudListenerEnabled = enabled,
                    snackbarMessage = if (enabled) {
                        "Escucha del puente en la nube activada"
                    } else {
                        "Escucha del puente en la nube pausada"
                    }
                )
            }
            val id = _uiState.value.deviceId
            if (id.isNotBlank()) {
                registerDeviceInCloud(id, _uiState.value.deviceRole, online = enabled)
            }
        }
    }

    fun sendCloudCommand(customPhrase: String? = null, explicitAction: TvAction? = null) {
        val phrase = (customPhrase ?: explicitAction?.samplePhrase ?: _uiState.value.voiceInput).trim()
        if (phrase.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Escribe una frase como \"abre youtube\"") }
            return
        }

        val parsed = SpanishVoiceParser.parse(
            actionCode = explicitAction?.code,
            phrase = phrase
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }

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
            sendCloudCommand(customPhrase = action.samplePhrase, explicitAction = action)
        } else {
            triggerDirectLocalAction(action)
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

            appendLocalLog(
                CommandLogEntry(
                    id = logIdGenerator.getAndIncrement(),
                    timestampMillis = System.currentTimeMillis(),
                    source = "Control local",
                    phraseOrCode = action.samplePhrase,
                    actionName = action.displayName,
                    status = result.status,
                    detail = result.message,
                    latencyMs = elapsed
                )
            )
            _uiState.update { it.copy(snackbarMessage = result.message) }
        }
    }

    fun toggleLocalServer() {
        if (_uiState.value.isRunning) {
            stopLocalServer()
        } else {
            startLocalServer()
        }
    }

    fun startLocalServer() {
        viewModelScope.launch {
            val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
            _uiState.update { it.copy(localIp = ip) }
            startServerInternal(_uiState.value.port, ip)
        }
    }

    private suspend fun startServerInternal(port: Int, ip: String) {
        val result = withContext(Dispatchers.IO) { connectorServer.start(port) }
        result.fold(
            onSuccess = { boundPort ->
                _uiState.update {
                    it.copy(serverStatus = ServerStatus.Running(ipAddress = ip, port = boundPort))
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        serverStatus = ServerStatus.Error(
                            error.localizedMessage ?: "No se pudo abrir el puerto $port"
                        ),
                        snackbarMessage = "Error al iniciar conector local en puerto $port"
                    )
                }
            }
        )
    }

    fun stopLocalServer() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { connectorServer.stop() }
            _uiState.update {
                it.copy(
                    serverStatus = ServerStatus.Stopped,
                    snackbarMessage = "Conector local detenido"
                )
            }
        }
    }

    fun refreshNetworkAndApps() {
        viewModelScope.launch {
            val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
            val apps = withContext(Dispatchers.Default) { actionExecutor.checkInstalledApps() }
            _uiState.update { current ->
                val updatedStatus = when (val status = current.serverStatus) {
                    is ServerStatus.Running -> status.copy(ipAddress = ip)
                    else -> status
                }
                current.copy(
                    localIp = ip,
                    appAvailability = apps,
                    serverStatus = updatedStatus,
                    snackbarMessage = "Red Wi-Fi y apps actualizadas"
                )
            }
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
                val ip = withContext(Dispatchers.IO) { LocalHttpConnectorServer.getLocalIpv4Address() }
                startServerInternal(parsedPort, ip)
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
            processedCloudCommandIds.clear()
            _uiState.update {
                it.copy(
                    localLogs = emptyList(),
                    snackbarMessage = "Historial de nube y local limpiado"
                )
            }
        }
    }

    suspend fun prepareForSignOut() {
        connectorServer.stop()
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
            appendLocalLog(
                CommandLogEntry(
                    id = logIdGenerator.getAndIncrement(),
                    timestampMillis = System.currentTimeMillis(),
                    source = source,
                    phraseOrCode = phrase ?: actionCode ?: "vacío",
                    actionName = "Desconocido",
                    status = CommandLogStatus.ERROR,
                    detail = detail,
                    latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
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

        appendLocalLog(
            CommandLogEntry(
                id = logIdGenerator.getAndIncrement(),
                timestampMillis = System.currentTimeMillis(),
                source = source,
                phraseOrCode = parsed.rawInput,
                actionName = parsed.action.displayName,
                status = result.status,
                detail = result.message,
                latencyMs = elapsed
            )
        )
        return result
    }

    private fun appendLocalLog(entry: CommandLogEntry) {
        _uiState.update { current ->
            current.copy(localLogs = (listOf(entry) + current.localLogs).take(30))
        }
    }

    override fun onCleared() {
        connectorServer.stop()
        super.onCleared()
    }

    private companion object {
        const val TAG = "BridgeViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
