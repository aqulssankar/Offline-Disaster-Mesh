package com.disastermesh.app.data.model

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import kotlinx.serialization.Serializable

@Serializable
enum class MessageType(val displayName: String, val defaultTtl: Int, val defaultExpiryMs: Long) {
    SOS("SOS", defaultTtl = 8, defaultExpiryMs = 12L * 60 * 60 * 1000L),
    MEDICAL_NEED("Medical Need", defaultTtl = 7, defaultExpiryMs = 8L * 60 * 60 * 1000L),
    ROAD_BLOCKED("Road Blocked", defaultTtl = 6, defaultExpiryMs = 4L * 60 * 60 * 1000L),
    SHELTER_CAPACITY("Shelter Capacity", defaultTtl = 6, defaultExpiryMs = 6L * 60 * 60 * 1000L),
    SAFE("I'm Safe", defaultTtl = 5, defaultExpiryMs = 6L * 60 * 60 * 1000L),
    VERIFY("Verify", defaultTtl = 6, defaultExpiryMs = 12L * 60 * 60 * 1000L),
}

@Serializable
enum class ConfidenceLevel(val label: String) {
    UNVERIFIED("Unverified"),
    CORROBORATED("Corroborated"),
    RESPONDER_VERIFIED("Responder Verified"),
}

@Serializable
data class MeshMessage(
    val id: String,
    val type: MessageType,
    val payloadJson: String,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val ttl: Int,
    val hopCount: Int = 0,
    val senderPubKey: String,
    val signature: String,
    val confidenceLevel: ConfidenceLevel = ConfidenceLevel.UNVERIFIED,
    val endorsementCount: Int = 0,
    val responderVerified: Boolean = false,
    val priorityScore: Double = 0.0,
    val hopPath: String = "",
    val receivedAt: Long = createdAt,
    val lastReceivedFromPeerId: String? = null,
    val expiresAt: Long = createdAt + type.defaultExpiryMs,
) {
    val remainingHops: Int
        get() = (ttl - hopCount).coerceAtLeast(0)

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAt
}

@Serializable
data class EndorsementRecord(
    val id: String,
    val messageId: String,
    val endorserPubKey: String,
    val isResponder: Boolean,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val signature: String,
)

@Serializable
data class SummaryVectorEntry(
    val id: String,
    val priorityScore: Double,
    val endorsementCount: Int,
    val responderVerified: Boolean,
)

/**
 * Deterministic canonical binary serializer for Ed25519 signing and verification.
 *
 * Design choice:
 * - `hopCount` is explicitly EXCLUDED because it increments on every relay hop.
 * - `ttl` is the immutable initial hop budget (`maxHops`) signed by the origin node;
 *   forwarding nodes enforce TTL via `hopCount < ttl` so signatures remain valid
 *   across multi-hop gossip without re-signing.
 * - Floating-point `lat` and `lon` are serialized as IEEE-754 raw long bits in big-endian
 *   order to eliminate locale or decimal formatting variance across devices.
 */
object CanonicalSerializer {

    private const val PROTOCOL_TAG_MSG = "DMESH_MSG_V1"
    private const val PROTOCOL_TAG_END = "DMESH_END_V1"

    fun serializeMessageForSigning(
        id: String,
        type: MessageType,
        payloadJson: String,
        lat: Double,
        lon: Double,
        createdAt: Long,
        ttl: Int,
        senderPubKey: String,
    ): ByteArray {
        val tagBytes = PROTOCOL_TAG_MSG.toByteArray(StandardCharsets.UTF_8)
        val idBytes = id.toByteArray(StandardCharsets.UTF_8)
        val typeBytes = type.name.toByteArray(StandardCharsets.UTF_8)
        val payloadBytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
        val senderBytes = senderPubKey.toByteArray(StandardCharsets.UTF_8)

        val size =
            (4 + tagBytes.size) +
                (4 + idBytes.size) +
                (4 + typeBytes.size) +
                (4 + payloadBytes.size) +
                8 + 8 + // lat, lon as raw long bits
                8 +     // createdAt
                4 +     // ttl (initial max hops)
                (4 + senderBytes.size)

        return ByteBuffer.allocate(size).apply {
            putLengthPrefixed(tagBytes)
            putLengthPrefixed(idBytes)
            putLengthPrefixed(typeBytes)
            putLengthPrefixed(payloadBytes)
            putLong(java.lang.Double.doubleToRawLongBits(lat))
            putLong(java.lang.Double.doubleToRawLongBits(lon))
            putLong(createdAt)
            putInt(ttl)
            putLengthPrefixed(senderBytes)
        }.array()
    }

    fun serializeMessageForSigning(msg: MeshMessage): ByteArray =
        serializeMessageForSigning(
            id = msg.id,
            type = msg.type,
            payloadJson = msg.payloadJson,
            lat = msg.lat,
            lon = msg.lon,
            createdAt = msg.createdAt,
            ttl = msg.ttl,
            senderPubKey = msg.senderPubKey,
        )

    fun serializeEndorsementForSigning(
        id: String,
        messageId: String,
        endorserPubKey: String,
        isResponder: Boolean,
        lat: Double,
        lon: Double,
        createdAt: Long,
    ): ByteArray {
        val tagBytes = PROTOCOL_TAG_END.toByteArray(StandardCharsets.UTF_8)
        val idBytes = id.toByteArray(StandardCharsets.UTF_8)
        val msgIdBytes = messageId.toByteArray(StandardCharsets.UTF_8)
        val pubBytes = endorserPubKey.toByteArray(StandardCharsets.UTF_8)

        val size =
            (4 + tagBytes.size) +
                (4 + idBytes.size) +
                (4 + msgIdBytes.size) +
                (4 + pubBytes.size) +
                1 +     // isResponder
                8 + 8 + // lat, lon
                8       // createdAt

        return ByteBuffer.allocate(size).apply {
            putLengthPrefixed(tagBytes)
            putLengthPrefixed(idBytes)
            putLengthPrefixed(msgIdBytes)
            putLengthPrefixed(pubBytes)
            put(if (isResponder) 1.toByte() else 0.toByte())
            putLong(java.lang.Double.doubleToRawLongBits(lat))
            putLong(java.lang.Double.doubleToRawLongBits(lon))
            putLong(createdAt)
        }.array()
    }

    private fun ByteBuffer.putLengthPrefixed(bytes: ByteArray) {
        putInt(bytes.size)
        put(bytes)
    }
}
