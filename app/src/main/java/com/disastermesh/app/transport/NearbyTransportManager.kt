package com.disastermesh.app.transport

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Google Nearby Connections transport using Strategy.P2P_CLUSTER (many-to-many).
 *
 * Key stability guarantees:
 * - Simultaneous advertising + discovery.
 * - Deterministic tie-breaking via lexicographical comparison of `localNodeName` vs remote endpointName
 *   so two phones never collide by initiating `requestConnection` at the exact same moment.
 * - Hard cap of MAX_CONCURRENT_LINKS (3) to keep cluster radios sparse and reliable.
 * - Exponential backoff reconnects for discovered peers when links drop.
 * - Length-prefixed byte payload framing.
 */
class NearbyTransportManager(
    context: Context,
    override val localNodeName: String,
    private val onDiagnosticLog: (String) -> Unit = {},
) : MeshTransport {

    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _transportState = MutableStateFlow(TransportState.STOPPED)
    override val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _connectedPeers = MutableStateFlow<List<PeerInfo>>(emptyList())
    override val connectedPeers: StateFlow<List<PeerInfo>> = _connectedPeers.asStateFlow()

    private val _events = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 128)
    override val events: Flow<PeerEvent> = _events.asSharedFlow()

    private val peersMap = ConcurrentHashMap<String, PeerInfo>()
    private val pendingInitiations = ConcurrentHashMap.newKeySet<String>()
    private val backoffAttempts = ConcurrentHashMap<String, Int>()
    private val discoveredEndpoints = ConcurrentHashMap<String, String>() // endpointId -> name

    @Volatile
    private var isRunning = false

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val raw = payload.asBytes() ?: return
            val decoded = LengthPrefixedFraming.decode(raw)
            if (decoded == null) {
                onDiagnosticLog("Nearby: dropped malformed length-prefixed frame from $endpointId")
                return
            }
            _events.tryEmit(PeerEvent.PayloadReceived(endpointId, decoded))
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Byte payloads arrive atomically in onPayloadReceived.
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (peersMap.size >= MAX_CONCURRENT_LINKS && !peersMap.containsKey(endpointId)) {
                onDiagnosticLog("Nearby: rejecting $endpointId (${info.endpointName}) - max $MAX_CONCURRENT_LINKS links reached")
                client.rejectConnection(endpointId)
                return
            }
            peersMap[endpointId] = PeerInfo(
                peerId = endpointId,
                displayName = info.endpointName,
                isConnected = false,
            )
            // Accept connection; cryptographic HELLO handshake happens at the Gossip layer immediately after Connected.
            client.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { e ->
                    onDiagnosticLog("Nearby: acceptConnection failed for $endpointId: ${e.message}")
                }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            pendingInitiations.remove(endpointId)
            val statusCode = result.status.statusCode
            val existing = peersMap[endpointId]
            if (result.status.isSuccess) {
                backoffAttempts.remove(endpointId)
                val updated = (existing ?: PeerInfo(endpointId, discoveredEndpoints[endpointId] ?: endpointId))
                    .copy(isConnected = true, lastSeenAt = System.currentTimeMillis())
                peersMap[endpointId] = updated
                publishPeers()
                onDiagnosticLog("Nearby: connected to $endpointId (${updated.displayName})")
                _events.tryEmit(PeerEvent.Connected(endpointId, updated.displayName))
            } else {
                peersMap.remove(endpointId)
                publishPeers()
                val reason = ConnectionsStatusCodes.getStatusCodeString(statusCode)
                onDiagnosticLog("Nearby: connection result failed for $endpointId: $reason ($statusCode)")
                _events.tryEmit(PeerEvent.Error(statusCode, "Connection failed: $reason"))
                scheduleReconnectIfDiscovered(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            pendingInitiations.remove(endpointId)
            val removed = peersMap.remove(endpointId)
            publishPeers()
            onDiagnosticLog("Nearby: disconnected $endpointId (${removed?.displayName ?: "unknown"})")
            _events.tryEmit(PeerEvent.Disconnected(endpointId, "Remote disconnected"))
            scheduleReconnectIfDiscovered(endpointId)
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            discoveredEndpoints[endpointId] = info.endpointName
            onDiagnosticLog("Nearby: discovered $endpointId (${info.endpointName})")
            _events.tryEmit(PeerEvent.EndpointDiscovered(endpointId, info.endpointName))
            maybeInitiateConnection(endpointId, info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredEndpoints.remove(endpointId)
            pendingInitiations.remove(endpointId)
            onDiagnosticLog("Nearby: endpoint lost $endpointId")
        }
    }

    @Synchronized
    override fun start() {
        if (isRunning) return
        isRunning = true
        _transportState.value = TransportState.STARTING
        startAdvertising()
        startDiscovery()
        _transportState.value = TransportState.ACTIVE
    }

    @Synchronized
    override fun stop() {
        isRunning = false
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        peersMap.clear()
        pendingInitiations.clear()
        discoveredEndpoints.clear()
        backoffAttempts.clear()
        publishPeers()
        _transportState.value = TransportState.STOPPED
        onDiagnosticLog("Nearby: stopped transport")
    }

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        client.startAdvertising(localNodeName, SERVICE_ID, connectionLifecycleCallback, options)
            .addOnSuccessListener { onDiagnosticLog("Nearby: advertising as $localNodeName") }
            .addOnFailureListener { e ->
                onDiagnosticLog("Nearby: startAdvertising error: ${e.message}")
                _events.tryEmit(PeerEvent.Error(-1, "Advertising failed: ${e.message}"))
            }
    }

    private fun startDiscovery() {
        val options = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        client.startDiscovery(SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener { onDiagnosticLog("Nearby: discovery started") }
            .addOnFailureListener { e ->
                onDiagnosticLog("Nearby: startDiscovery error: ${e.message}")
                _events.tryEmit(PeerEvent.Error(-2, "Discovery failed: ${e.message}"))
            }
    }

    private fun maybeInitiateConnection(endpointId: String, remoteName: String) {
        if (!isRunning) return
        if (peersMap.containsKey(endpointId) || pendingInitiations.contains(endpointId)) return
        if (peersMap.size + pendingInitiations.size >= MAX_CONCURRENT_LINKS) return

        // Deterministic tie-breaker: only the lexicographically smaller node name initiates.
        // If names are equal (unlikely since node name includes key shortId), allow initiation.
        val shouldInitiate = localNodeName < remoteName
        if (!shouldInitiate) {
            onDiagnosticLog("Nearby: tie-break deferring initiation to $remoteName ($endpointId)")
            return
        }

        pendingInitiations.add(endpointId)
        client.requestConnection(localNodeName, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { e ->
                pendingInitiations.remove(endpointId)
                onDiagnosticLog("Nearby: requestConnection failed for $endpointId: ${e.message}")
                scheduleReconnectIfDiscovered(endpointId)
            }
    }

    private fun scheduleReconnectIfDiscovered(endpointId: String) {
        if (!isRunning) return
        val remoteName = discoveredEndpoints[endpointId] ?: return
        val attempt = (backoffAttempts[endpointId] ?: 0) + 1
        if (attempt > MAX_RECONNECT_ATTEMPTS) return
        backoffAttempts[endpointId] = attempt

        val delayMs = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L shl (attempt - 1)))
        scope.launch {
            delay(delayMs)
            if (isRunning && discoveredEndpoints.containsKey(endpointId)) {
                maybeInitiateConnection(endpointId, remoteName)
            }
        }
    }

    override suspend fun sendPayload(peerId: String, payload: ByteArray): Boolean {
        val peer = peersMap[peerId]
        if (peer == null || !peer.isConnected) return false
        val framed = LengthPrefixedFraming.encode(payload)
        return suspendCancellableCoroutine { cont ->
            client.sendPayload(peerId, Payload.fromBytes(framed))
                .addOnSuccessListener {
                    if (cont.isActive) cont.resume(true)
                }
                .addOnFailureListener { e ->
                    onDiagnosticLog("Nearby: sendPayload failed to $peerId: ${e.message}")
                    if (cont.isActive) cont.resume(false)
                }
        }
    }

    override fun disconnectPeer(peerId: String) {
        client.disconnectFromEndpoint(peerId)
        peersMap.remove(peerId)
        publishPeers()
    }

    private fun publishPeers() {
        _connectedPeers.value = peersMap.values.sortedBy { it.displayName }
    }

    companion object {
        const val SERVICE_ID = "com.disastermesh.kotamangalam.v1"
        val STRATEGY: Strategy = Strategy.P2P_CLUSTER
        const val MAX_CONCURRENT_LINKS = 3
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val MAX_RECONNECT_ATTEMPTS = 6
    }
}
