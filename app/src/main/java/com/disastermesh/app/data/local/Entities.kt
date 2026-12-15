package com.disastermesh.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType

class MeshTypeConverters {
    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType = MessageType.valueOf(value)

    @TypeConverter
    fun fromConfidenceLevel(value: ConfidenceLevel): String = value.name

    @TypeConverter
    fun toConfidenceLevel(value: String): ConfidenceLevel = ConfidenceLevel.valueOf(value)
}

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["type"]),
        Index(value = ["createdAt"]),
        Index(value = ["priorityScore"]),
        Index(value = ["expiresAt"]),
    ],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val type: MessageType,
    val payloadJson: String,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val ttl: Int,
    val hopCount: Int,
    val senderPubKey: String,
    val signature: String,
    val confidenceLevel: ConfidenceLevel,
    val endorsementCount: Int,
    val responderVerified: Boolean,
    val priorityScore: Double,
    val hopPath: String,
    val receivedAt: Long,
    val lastReceivedFromPeerId: String?,
    val expiresAt: Long,
) {
    fun toDomain(): MeshMessage = MeshMessage(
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
        confidenceLevel = confidenceLevel,
        endorsementCount = endorsementCount,
        responderVerified = responderVerified,
        priorityScore = priorityScore,
        hopPath = hopPath,
        receivedAt = receivedAt,
        lastReceivedFromPeerId = lastReceivedFromPeerId,
        expiresAt = expiresAt,
    )

    companion object {
        fun fromDomain(msg: MeshMessage): MessageEntity = MessageEntity(
            id = msg.id,
            type = msg.type,
            payloadJson = msg.payloadJson,
            lat = msg.lat,
            lon = msg.lon,
            createdAt = msg.createdAt,
            ttl = msg.ttl,
            hopCount = msg.hopCount,
            senderPubKey = msg.senderPubKey,
            signature = msg.signature,
            confidenceLevel = msg.confidenceLevel,
            endorsementCount = msg.endorsementCount,
            responderVerified = msg.responderVerified,
            priorityScore = msg.priorityScore,
            hopPath = msg.hopPath,
            receivedAt = msg.receivedAt,
            lastReceivedFromPeerId = msg.lastReceivedFromPeerId,
            expiresAt = msg.expiresAt,
        )
    }
}

@Entity(
    tableName = "endorsements",
    indices = [
        Index(value = ["messageId"]),
        Index(value = ["messageId", "endorserPubKey"], unique = true),
    ],
)
data class EndorsementEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val endorserPubKey: String,
    val isResponder: Boolean,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val signature: String,
) {
    fun toDomain(): EndorsementRecord = EndorsementRecord(
        id = id,
        messageId = messageId,
        endorserPubKey = endorserPubKey,
        isResponder = isResponder,
        lat = lat,
        lon = lon,
        createdAt = createdAt,
        signature = signature,
    )

    companion object {
        fun fromDomain(record: EndorsementRecord): EndorsementEntity = EndorsementEntity(
            id = record.id,
            messageId = record.messageId,
            endorserPubKey = record.endorserPubKey,
            isResponder = record.isResponder,
            lat = record.lat,
            lon = record.lon,
            createdAt = record.createdAt,
            signature = record.signature,
        )
    }
}

@Entity(
    tableName = "peers",
    indices = [Index(value = ["pubKey"])],
)
data class PeerEntity(
    @PrimaryKey val endpointId: String,
    val pubKey: String,
    val displayName: String,
    val lastSeenAt: Long,
    val linkQuality: Int,
    val isConnected: Boolean,
)

@Entity(tableName = "peer_stats")
data class PeerStatsEntity(
    @PrimaryKey val pubKey: String,
    val totalMessages: Int = 0,
    val invalidSignatureCount: Int = 0,
    val mutedUntilMs: Long = 0L,
    val reputationScore: Double = 1.0,
    val lastSeenAt: Long = 0L,
)
