package com.disastermesh.app.gossip

import com.disastermesh.app.data.local.EndorsementEntity
import com.disastermesh.app.data.local.MeshDao
import com.disastermesh.app.data.local.MessageEntity
import com.disastermesh.app.data.local.PeerEntity
import com.disastermesh.app.data.local.PeerStatsEntity
import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.SummaryVectorEntry
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

interface MeshStore {
    fun observeMessages(): Flow<List<MeshMessage>>
    suspend fun getAllMessages(): List<MeshMessage>
    suspend fun getSummaryVector(): List<SummaryVectorEntry>
    suspend fun getMessagesByIds(ids: List<String>): List<MeshMessage>
    suspend fun getMessageById(id: String): MeshMessage?
    suspend fun upsertMessage(message: MeshMessage)
    suspend fun updateMessageStatus(
        id: String,
        confidenceLevel: ConfidenceLevel,
        endorsementCount: Int,
        responderVerified: Boolean,
        priorityScore: Double,
    )

    suspend fun deleteMessagesByIds(ids: List<String>): Int
    suspend fun expireOldMessages(nowMs: Long): Int
    suspend fun countMessages(): Int

    suspend fun insertEndorsement(record: EndorsementRecord): Boolean
    suspend fun getEndorsementsForMessage(messageId: String): List<EndorsementRecord>
    suspend fun getEndorsementsForMessages(messageIds: List<String>): List<EndorsementRecord>

    suspend fun getPeerReputation(pubKey: String): Double
    suspend fun recordValidMessageFrom(pubKey: String, nowMs: Long)
    suspend fun recordInvalidSignatureFrom(pubKey: String, nowMs: Long)
    suspend fun upsertPeer(endpointId: String, pubKey: String, displayName: String, isConnected: Boolean, nowMs: Long)
    suspend fun clearAll()
}

class RoomMeshStore(private val dao: MeshDao) : MeshStore {

    override fun observeMessages(): Flow<List<MeshMessage>> =
        dao.observeAllMessages().map { list -> list.map { it.toDomain() } }

    override suspend fun getAllMessages(): List<MeshMessage> =
        dao.getAllMessages().map { it.toDomain() }

    override suspend fun getSummaryVector(): List<SummaryVectorEntry> =
        dao.getSummaryVector()

    override suspend fun getMessagesByIds(ids: List<String>): List<MeshMessage> {
        if (ids.isEmpty()) return emptyList()
        return dao.getMessagesByIds(ids).map { it.toDomain() }
    }

    override suspend fun getMessageById(id: String): MeshMessage? =
        dao.getMessageById(id)?.toDomain()

    override suspend fun upsertMessage(message: MeshMessage) {
        dao.upsertMessage(MessageEntity.fromDomain(message))
    }

    override suspend fun updateMessageStatus(
        id: String,
        confidenceLevel: ConfidenceLevel,
        endorsementCount: Int,
        responderVerified: Boolean,
        priorityScore: Double,
    ) {
        dao.updateMessageStatus(id, confidenceLevel, endorsementCount, responderVerified, priorityScore)
    }

    override suspend fun deleteMessagesByIds(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        return dao.deleteMessagesByIds(ids)
    }

    override suspend fun expireOldMessages(nowMs: Long): Int =
        dao.expireOldMessages(nowMs)

    override suspend fun countMessages(): Int = dao.countMessages()

    override suspend fun insertEndorsement(record: EndorsementRecord): Boolean =
        dao.insertEndorsement(EndorsementEntity.fromDomain(record)) != -1L

    override suspend fun getEndorsementsForMessage(messageId: String): List<EndorsementRecord> =
        dao.getEndorsementsForMessage(messageId).map { it.toDomain() }

    override suspend fun getEndorsementsForMessages(messageIds: List<String>): List<EndorsementRecord> {
        if (messageIds.isEmpty()) return emptyList()
        return dao.getEndorsementsForMessages(messageIds).map { it.toDomain() }
    }

    override suspend fun getPeerReputation(pubKey: String): Double =
        dao.getPeerStats(pubKey)?.reputationScore ?: 1.0

    override suspend fun recordValidMessageFrom(pubKey: String, nowMs: Long) {
        val current = dao.getPeerStats(pubKey) ?: PeerStatsEntity(pubKey = pubKey)
        dao.upsertPeerStats(
            current.copy(
                totalMessages = current.totalMessages + 1,
                reputationScore = (current.reputationScore + 0.02).coerceAtMost(1.0),
                lastSeenAt = nowMs,
            ),
        )
    }

    override suspend fun recordInvalidSignatureFrom(pubKey: String, nowMs: Long) {
        val current = dao.getPeerStats(pubKey) ?: PeerStatsEntity(pubKey = pubKey)
        dao.upsertPeerStats(
            current.copy(
                invalidSignatureCount = current.invalidSignatureCount + 1,
                reputationScore = (current.reputationScore - 0.25).coerceAtLeast(0.0),
                lastSeenAt = nowMs,
            ),
        )
    }

    override suspend fun upsertPeer(
        endpointId: String,
        pubKey: String,
        displayName: String,
        isConnected: Boolean,
        nowMs: Long,
    ) {
        dao.upsertPeer(
            PeerEntity(
                endpointId = endpointId,
                pubKey = pubKey,
                displayName = displayName,
                lastSeenAt = nowMs,
                linkQuality = 100,
                isConnected = isConnected,
            ),
        )
    }

    override suspend fun clearAll() {
        dao.clearAllEndorsements()
        dao.clearAllMessages()
    }
}

class InMemoryMeshStore : MeshStore {
    private val messages = ConcurrentHashMap<String, MeshMessage>()
    private val endorsements = ConcurrentHashMap<String, MutableList<EndorsementRecord>>()
    private val peerStats = ConcurrentHashMap<String, PeerStatsEntity>()
    private val flow = MutableStateFlow<List<MeshMessage>>(emptyList())

    private fun emit() {
        flow.value = messages.values.sortedWith(
            compareByDescending<MeshMessage> { it.priorityScore }
                .thenByDescending { it.createdAt }
                .thenBy { it.id },
        )
    }

    override fun observeMessages(): Flow<List<MeshMessage>> = flow.asStateFlow()

    override suspend fun getAllMessages(): List<MeshMessage> = flow.value

    override suspend fun getSummaryVector(): List<SummaryVectorEntry> =
        flow.value.map {
            SummaryVectorEntry(
                id = it.id,
                priorityScore = it.priorityScore,
                endorsementCount = it.endorsementCount,
                responderVerified = it.responderVerified,
            )
        }

    override suspend fun getMessagesByIds(ids: List<String>): List<MeshMessage> =
        ids.mapNotNull { messages[it] }

    override suspend fun getMessageById(id: String): MeshMessage? = messages[id]

    override suspend fun upsertMessage(message: MeshMessage) {
        messages[message.id] = message
        emit()
    }

    override suspend fun updateMessageStatus(
        id: String,
        confidenceLevel: ConfidenceLevel,
        endorsementCount: Int,
        responderVerified: Boolean,
        priorityScore: Double,
    ) {
        val current = messages[id] ?: return
        messages[id] = current.copy(
            confidenceLevel = confidenceLevel,
            endorsementCount = endorsementCount,
            responderVerified = responderVerified,
            priorityScore = priorityScore,
        )
        emit()
    }

    override suspend fun deleteMessagesByIds(ids: List<String>): Int {
        var removed = 0
        ids.forEach {
            if (messages.remove(it) != null) removed++
        }
        if (removed > 0) emit()
        return removed
    }

    override suspend fun expireOldMessages(nowMs: Long): Int {
        val toDrop = messages.values.filter {
            it.expiresAt < nowMs && !(it.type == com.disastermesh.app.data.model.MessageType.SOS && it.responderVerified)
        }.map { it.id }
        return deleteMessagesByIds(toDrop)
    }

    override suspend fun countMessages(): Int = messages.size

    override suspend fun insertEndorsement(record: EndorsementRecord): Boolean {
        val list = endorsements.getOrPut(record.messageId) { mutableListOf() }
        synchronized(list) {
            if (list.any { it.endorserPubKey == record.endorserPubKey }) return false
            list.add(record)
            return true
        }
    }

    override suspend fun getEndorsementsForMessage(messageId: String): List<EndorsementRecord> =
        endorsements[messageId]?.toList().orEmpty()

    override suspend fun getEndorsementsForMessages(messageIds: List<String>): List<EndorsementRecord> =
        messageIds.flatMap { endorsements[it]?.toList().orEmpty() }

    override suspend fun getPeerReputation(pubKey: String): Double =
        peerStats[pubKey]?.reputationScore ?: 1.0

    override suspend fun recordValidMessageFrom(pubKey: String, nowMs: Long) {
        val cur = peerStats[pubKey] ?: PeerStatsEntity(pubKey)
        peerStats[pubKey] = cur.copy(
            totalMessages = cur.totalMessages + 1,
            reputationScore = (cur.reputationScore + 0.02).coerceAtMost(1.0),
            lastSeenAt = nowMs,
        )
    }

    override suspend fun recordInvalidSignatureFrom(pubKey: String, nowMs: Long) {
        val cur = peerStats[pubKey] ?: PeerStatsEntity(pubKey)
        peerStats[pubKey] = cur.copy(
            invalidSignatureCount = cur.invalidSignatureCount + 1,
            reputationScore = (cur.reputationScore - 0.25).coerceAtLeast(0.0),
            lastSeenAt = nowMs,
        )
    }

    override suspend fun upsertPeer(
        endpointId: String,
        pubKey: String,
        displayName: String,
        isConnected: Boolean,
        nowMs: Long,
    ) = Unit

    override suspend fun clearAll() {
        messages.clear()
        endorsements.clear()
        emit()
    }
}
