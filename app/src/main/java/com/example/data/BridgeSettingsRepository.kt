package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.bridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tcl_voice_bridge_prefs"
)

data class BridgeSettings(
    val port: Int = DEFAULT_PORT,
    val authToken: String = "",
    val autoStart: Boolean = true,
    val allowQueryToken: Boolean = true,
    val deviceId: String = "",
    val preferredRole: String = "",
    /** Paquetes fijados en el control remoto, en orden. null = nunca configurado. */
    val pinnedApps: List<String>? = null
) {
    companion object {
        const val DEFAULT_PORT = 8765
    }
}

/** Separador de la lista de apps fijadas (los nombres de paquete no llevan comas). */
private const val PINNED_SEPARATOR = ","

class BridgeSettingsRepository(private val context: Context) {

    private val portKey = intPreferencesKey("connector_port")
    private val tokenKey = stringPreferencesKey("connector_auth_token")
    private val autoStartKey = booleanPreferencesKey("connector_auto_start")
    private val allowQueryTokenKey = booleanPreferencesKey("connector_allow_query_token")
    private val deviceIdKey = stringPreferencesKey("bridge_device_id")
    private val preferredRoleKey = stringPreferencesKey("bridge_preferred_role")
    private val pinnedAppsKey = stringPreferencesKey("remote_pinned_apps")

    val settingsFlow: Flow<BridgeSettings> = context.bridgeDataStore.data.map { prefs ->
        BridgeSettings(
            port = prefs[portKey] ?: BridgeSettings.DEFAULT_PORT,
            authToken = prefs[tokenKey].orEmpty(),
            autoStart = prefs[autoStartKey] ?: true,
            allowQueryToken = prefs[allowQueryTokenKey] ?: true,
            deviceId = prefs[deviceIdKey].orEmpty(),
            preferredRole = prefs[preferredRoleKey].orEmpty(),
            pinnedApps = prefs[pinnedAppsKey]?.split(PINNED_SEPARATOR)?.filter { it.isNotBlank() }
        )
    }

    suspend fun ensureInitialized(defaultRole: DeviceRole): BridgeSettings {
        val current = settingsFlow.first()
        if (current.authToken.isNotBlank() && current.deviceId.isNotBlank() && current.preferredRole.isNotBlank()) {
            return current
        }

        val generatedToken = generateSecureToken(24)
        val generatedDeviceId = "dev_${generateSecureToken(12)}"
        context.bridgeDataStore.edit { prefs ->
            if (prefs[tokenKey].isNullOrBlank()) {
                prefs[tokenKey] = generatedToken
            }
            if (prefs[deviceIdKey].isNullOrBlank()) {
                prefs[deviceIdKey] = generatedDeviceId
            }
            if (prefs[preferredRoleKey].isNullOrBlank()) {
                prefs[preferredRoleKey] = defaultRole.value
            }
            if (prefs[portKey] == null) {
                prefs[portKey] = BridgeSettings.DEFAULT_PORT
            }
            if (prefs[autoStartKey] == null) {
                prefs[autoStartKey] = true
            }
            if (prefs[allowQueryTokenKey] == null) {
                prefs[allowQueryTokenKey] = true
            }
        }
        return settingsFlow.first()
    }

    suspend fun regenerateToken(): String {
        val newToken = generateSecureToken(24)
        context.bridgeDataStore.edit { prefs ->
            prefs[tokenKey] = newToken
        }
        return newToken
    }

    suspend fun updatePort(newPort: Int): Boolean {
        if (newPort !in 1024..65535) return false
        context.bridgeDataStore.edit { prefs ->
            prefs[portKey] = newPort
        }
        return true
    }

    suspend fun updateAutoStart(enabled: Boolean) {
        context.bridgeDataStore.edit { prefs ->
            prefs[autoStartKey] = enabled
        }
    }

    suspend fun updateAllowQueryToken(allowed: Boolean) {
        context.bridgeDataStore.edit { prefs ->
            prefs[allowQueryTokenKey] = allowed
        }
    }

    suspend fun updatePreferredRole(role: DeviceRole) {
        context.bridgeDataStore.edit { prefs ->
            prefs[preferredRoleKey] = role.value
        }
    }

    suspend fun updatePinnedApps(packages: List<String>) {
        context.bridgeDataStore.edit { prefs ->
            prefs[pinnedAppsKey] = packages.distinct().joinToString(PINNED_SEPARATOR)
        }
    }

    private fun generateSecureToken(length: Int): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }
}
