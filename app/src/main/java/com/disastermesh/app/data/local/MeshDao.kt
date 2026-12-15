package com.disastermesh.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.data.model.SummaryVectorEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface MeshDao {

    @Query("SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC")
    fun observeAllMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC")
    suspend fun getAllMessages(): List<MessageEntity>

    @Query("SELECT id FROM messages")
    suspend fun getAllIds(): List<String>

    @Query(
        "SELECT id, priorityScore, endorsementCount, responderVerified " +
            "FROM messages ORDER BY priorityScore DESC, createdAt DESC"
    )
    suspend fun getSummaryVector(): List<SummaryVectorEntry>

    @Query("SELECT * FROM messages WHERE id IN (:ids)")
    suspend fun getMessagesByIds(ids: List<String>): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: String): MessageEntity?

    @Query("SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC LIMIT :limit")
    suspend fun getTopNByPriority(limit: Int): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(entities: List<MessageEntity>)

    @Query(
        "UPDATE messages SET confidenceLevel = :confidence, endorsementCount = :endorsements, " +
            "responderVerified = :responderVerified, priorityScore = :priorityScore WHERE id = :id"
    )
    suspend fun updateMessageStatus(
        id: String,
        confidence: ConfidenceLevel,
        endorsements: Int,
        responderVerified: Boolean,
        priorityScore: Double,
    )

    @Query("DELETE FROM messages WHERE expiresAt < :nowMs AND NOT (type = :sosType AND responderVerified = 1)")
    suspend fun expireOldMessages(nowMs: Long, sosType: MessageType = MessageType.SOS): Int

    @Query("DELETE FROM messages WHERE id IN (:ids)")
    suspend fun deleteMessagesByIds(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun countMessages(): Int

    @Query("DELETE FROM messages")
    suspend fun clearAllMessages()

    // --- Endorsements ---

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEndorsement(entity: EndorsementEntity): Long

    @Query("SELECT * FROM endorsements WHERE messageId = :messageId")
    suspend fun getEndorsementsForMessage(messageId: String): List<EndorsementEntity>

    @Query("SELECT * FROM endorsements WHERE messageId IN (:messageIds)")
    suspend fun getEndorsementsForMessages(messageIds: List<String>): List<EndorsementEntity>

    @Query("DELETE FROM endorsements")
    suspend fun clearAllEndorsements()

    // --- Peers & Reputation ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeer(peer: PeerEntity)

    @Query("SELECT * FROM peers ORDER BY isConnected DESC, lastSeenAt DESC")
    fun observePeers(): Flow<List<PeerEntity>>

    @Query("UPDATE peers SET isConnected = 0")
    suspend fun markAllPeersDisconnected()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeerStats(stats: PeerStatsEntity)

    @Query("SELECT * FROM peer_stats WHERE pubKey = :pubKey LIMIT 1")
    suspend fun getPeerStats(pubKey: String): PeerStatsEntity?
}
