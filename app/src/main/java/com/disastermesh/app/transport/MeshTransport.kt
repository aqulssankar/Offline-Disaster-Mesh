package com.disastermesh.app.transport

import java.nio.ByteBuffer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class TransportState {
    STOPPED,
    STARTING,
    ACTIVE,
    ERROR,
}

data class PeerInfo(
    val peerId: String,
    val displayName: String,
    val pubKey: String? = null,
    val isConnected: Boolean = false,
    val linkQuality: Int = 100,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

sealed class PeerEvent {
    data class EndpointDiscovered(val peerId: String, val displayName: String) : PeerEvent()
    data class Connected(val peerId: String, val displayName: String) : PeerEvent()
    data class Disconnected(val peerId: String, val reason: String) : PeerEvent()
    data class PayloadReceived(val fromPeerId: String, val bytes: ByteArray) : PeerEvent() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PayloadReceived) return false
            return fromPeerId == other.fromPeerId && bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = 31 * fromPeerId.hashCode() + bytes.contentHashCode()
    }

    data class Error(val code: Int, val message: String) : PeerEvent()
}

interface MeshTransport {
    val localNodeName: String
    val transportState: StateFlow<TransportState>
    val connectedPeers: StateFlow<List<PeerInfo>>
    val events: Flow<PeerEvent>

    fun start()
    fun stop()
    suspend fun sendPayload(peerId: String, payload: ByteArray): Boolean
    fun disconnectPeer(peerId: String)
}

/**
 * 4-byte big-endian length-prefixed framing protocol to guard against partial/concatenated frames.
 */
object LengthPrefixedFraming {
    const val MAX_FRAME_BYTES = 256 * 1024 // 256 KB safety cap

    fun encode(payload: ByteArray): ByteArray {
        require(payload.size <= MAX_FRAME_BYTES) {
            "Payload size ${payload.size} exceeds max frame $MAX_FRAME_BYTES"
        }
        return ByteBuffer.allocate(4 + payload.size)
            .putInt(payload.size)
            .put(payload)
            .array()
    }

    fun decode(framedBytes: ByteArray): ByteArray? {
        if (framedBytes.size < 4) return null
        val buf = ByteBuffer.wrap(framedBytes)
        val length = buf.int
        if (length < 0 || length > MAX_FRAME_BYTES || framedBytes.size < 4 + length) {
            return null
        }
        return ByteArray(length).also { buf.get(it) }
    }
}
