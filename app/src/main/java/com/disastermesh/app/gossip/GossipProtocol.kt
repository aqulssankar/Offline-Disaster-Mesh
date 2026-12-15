package com.disastermesh.app.gossip

import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.data.model.SummaryVectorEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WireMessage(
    val id: String,
    val type: MessageType,
    val payloadJson: String,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val ttl: Int,
    val hopCount: Int,
    val senderPubKey: String,
    val signature: String,
    val hopPath: String,
    val expiresAt: Long,
) {
    fun toDomain(receivedFromPeerId: String, nowMs: Long): MeshMessage = MeshMessage(
        id = id,
        type = type,
        payloadJson = payloadJson,
        lat = lat,
        lon = lon,
        createdAt = createdAt,
        ttl = ttl,
        hopCount = hopCount,
        senderPubKey = senderPubKey,
        signature = signature,
        hopPath = hopPath,
        receivedAt = nowMs,
        lastReceivedFromPeerId = receivedFromPeerId,
        expiresAt = expiresAt,
    )

    companion object {
        fun fromDomainForForward(msg: MeshMessage, localShortId: String): WireMessage {
            val nextHop = msg.hopCount + 1
            val nextPath = if (msg.hopPath.isBlank()) localShortId else "${msg.hopPath}->$localShortId"
            return WireMessage(
                id = msg.id,
                type = msg.type,
                payloadJson = msg.payloadJson,
                lat = msg.lat,
                lon = msg.lon,
                createdAt = msg.createdAt,
                ttl = msg.ttl,
                hopCount = nextHop,
                senderPubKey = msg.senderPubKey,
                signature = msg.signature,
                hopPath = nextPath,
                expiresAt = msg.expiresAt,
            )
        }
    }
}

@Serializable
sealed class GossipFrame {
    @Serializable
    @SerialName("HELLO")
    data class Hello(
        val pubKey: String,
        val protocolVersion: Int = PROTOCOL_VERSION,
        val displayName: String,
        val nodeShortId: String,
    ) : GossipFrame()

    @Serializable
    @SerialName("SUMMARY")
    data class Summary(
        val entries: List<SummaryVectorEntry>,
    ) : GossipFrame()

    @Serializable
    @SerialName("REQUEST")
    data class Request(
        val ids: List<String>,
    ) : GossipFrame()

    @Serializable
    @SerialName("DELIVER")
    data class Deliver(
        val messages: List<WireMessage>,
        val endorsements: List<EndorsementRecord> = emptyList(),
    ) : GossipFrame()

    @Serializable
    @SerialName("CONTROL")
    data class ControlTrigger(
        val commandId: String,
        val action: String,
        val issuedAt: Long,
        val signerPubKey: String,
        val signature: String,
    ) : GossipFrame()

    companion object {
        const val PROTOCOL_VERSION = 1
    }
}
