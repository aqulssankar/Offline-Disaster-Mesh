package com.disastermesh.app.transport

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Deterministic in-memory transport network for unit tests and multi-node topology simulation
 * (line, ring, star, partition/rejoin).
 */
class SimulatedMeshNetwork {
    private val nodes = ConcurrentHashMap<String, InMemoryMeshTransport>()
    private val adjacency = ConcurrentHashMap<String, MutableSet<String>>()

    var totalBytesTransmitted: Long = 0L
        private set
    var totalPacketsTransmitted: Long = 0L
        private set

    fun createNode(nodeName: String): InMemoryMeshTransport {
        val transport = InMemoryMeshTransport(nodeName, this)
        nodes[nodeName] = transport
        adjacency.putIfAbsent(nodeName, ConcurrentHashMap.newKeySet())
        return transport
    }

    fun connectLink(a: String, b: String) {
        adjacency.getOrPut(a) { ConcurrentHashMap.newKeySet() }.add(b)
        adjacency.getOrPut(b) { ConcurrentHashMap.newKeySet() }.add(a)
        nodes[a]?.notifyPeerConnected(b)
        nodes[b]?.notifyPeerConnected(a)
    }

    fun disconnectLink(a: String, b: String) {
        adjacency[a]?.remove(b)
        adjacency[b]?.remove(a)
        nodes[a]?.notifyPeerDisconnected(b, "Simulated link drop")
        nodes[b]?.notifyPeerDisconnected(a, "Simulated link drop")
    }

    fun killNode(nodeName: String) {
        val neighbors = adjacency[nodeName]?.toList().orEmpty()
        neighbors.forEach { disconnectLink(nodeName, it) }
        nodes[nodeName]?.stop()
    }

    fun connectLine(nodeNames: List<String>) {
        for (i in 0 until nodeNames.size - 1) {
            connectLink(nodeNames[i], nodeNames[i + 1])
        }
    }

    fun connectRing(nodeNames: List<String>) {
        connectLine(nodeNames)
        if (nodeNames.size > 2) {
            connectLink(nodeNames.last(), nodeNames.first())
        }
    }

    internal fun deliver(fromNode: String, toNode: String, rawFramedBytes: ByteArray): Boolean {
        val target = nodes[toNode] ?: return false
        val neighbors = adjacency[fromNode] ?: return false
        if (!neighbors.contains(toNode)) return false
        if (target.transportState.value != TransportState.ACTIVE) return false

        val decoded = LengthPrefixedFraming.decode(rawFramedBytes) ?: return false
        totalBytesTransmitted += rawFramedBytes.size
        totalPacketsTransmitted += 1
        target.receiveFrom(fromNode, decoded)
        return true
    }
}

class InMemoryMeshTransport(
    override val localNodeName: String,
    private val network: SimulatedMeshNetwork,
) : MeshTransport {

    private val _transportState = MutableStateFlow(TransportState.STOPPED)
    override val transportState: StateFlow<TransportState> = _transportState.asStateFlow()

    private val _connectedPeers = MutableStateFlow<List<PeerInfo>>(emptyList())
    override val connectedPeers: StateFlow<List<PeerInfo>> = _connectedPeers.asStateFlow()

    private val _events = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 256)
    override val events: Flow<PeerEvent> = _events.asSharedFlow()

    private val peers = ConcurrentHashMap<String, PeerInfo>()

    override fun start() {
        _transportState.value = TransportState.ACTIVE
    }

    override fun stop() {
        _transportState.value = TransportState.STOPPED
        peers.clear()
        _connectedPeers.value = emptyList()
    }

    override suspend fun sendPayload(peerId: String, payload: ByteArray): Boolean {
        if (_transportState.value != TransportState.ACTIVE) return false
        val framed = LengthPrefixedFraming.encode(payload)
        return network.deliver(localNodeName, peerId, framed)
    }

    override fun disconnectPeer(peerId: String) {
        network.disconnectLink(localNodeName, peerId)
    }

    internal fun notifyPeerConnected(peerId: String) {
        if (_transportState.value != TransportState.ACTIVE) return
        val info = PeerInfo(peerId = peerId, displayName = peerId, isConnected = true)
        peers[peerId] = info
        _connectedPeers.value = peers.values.sortedBy { it.peerId }
        _events.tryEmit(PeerEvent.Connected(peerId, peerId))
    }

    internal fun notifyPeerDisconnected(peerId: String, reason: String) {
        peers.remove(peerId)
        _connectedPeers.value = peers.values.sortedBy { it.peerId }
        _events.tryEmit(PeerEvent.Disconnected(peerId, reason))
    }

    internal fun receiveFrom(fromPeerId: String, payload: ByteArray) {
        _events.tryEmit(PeerEvent.PayloadReceived(fromPeerId, payload))
    }
}
