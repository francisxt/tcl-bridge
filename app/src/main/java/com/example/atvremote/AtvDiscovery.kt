package com.example.atvremote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.ArrayDeque

/** Televisor encontrado en la red local. */
data class DiscoveredTv(val name: String, val host: String)

/**
 * Busca televisores con el servicio Android TV Remote (`_androidtvremote2._tcp`) en la Wi‑Fi.
 * Emite la lista acumulada cada vez que encuentra uno nuevo.
 */
object AtvDiscovery {
    private const val TAG = "AtvDiscovery"
    private const val SERVICE_TYPE = "_androidtvremote2._tcp."

    @Suppress("DEPRECATION") // resolveService: única opción compatible con Android 7–13
    fun discover(context: Context): Flow<List<DiscoveredTv>> = callbackFlow {
        val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        val found = linkedMapOf<String, DiscoveredTv>()
        val pending = ArrayDeque<NsdServiceInfo>()
        var resolving = false

        fun resolveNext() {
            if (resolving) return
            val next = pending.pollFirst() ?: return
            resolving = true
            nsd.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    synchronized(pending) {
                        resolving = false
                        resolveNext()
                    }
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    synchronized(pending) {
                        resolving = false
                        val host = info.host?.hostAddress
                        if (host != null && !host.contains(':')) { // solo IPv4
                            found[host] = DiscoveredTv(name = info.serviceName, host = host)
                            trySend(found.values.toList())
                        }
                        resolveNext()
                    }
                }
            })
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "No se pudo iniciar la búsqueda ($errorCode)")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                synchronized(pending) {
                    pending.addLast(serviceInfo)
                    resolveNext()
                }
            }
        }

        trySend(emptyList())
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            try {
                nsd.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }
    }
}
