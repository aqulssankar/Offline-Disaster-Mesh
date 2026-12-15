package com.disastermesh.app.scoring

import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import kotlin.math.exp

/**
 * Pure Kotlin priority scorer producing scores in [0.0, 1000.0].
 *
 * Used identically for:
 * 1. Map/list display ordering
 * 2. Gossip forwarding priority queue
 * 3. Storage cap eviction (dropping lowest scores first while protecting unexpired verified SOS)
 *
 * Parameters & tuning rationale:
 * - Base weights reflect triage urgency: SOS(100) > MEDICAL_NEED(90) > ROAD_BLOCKED(60)
 *   > SHELTER_CAPACITY(50) > SAFE(20) > VERIFY(10).
 * - Half-lives (minutes): SOS(180) decays slowly because stranded victims remain urgent;
 *   ROAD_BLOCKED(45) decays faster as flood waters shift; MEDICAL_NEED(120), SHELTER(90), SAFE(60).
 * - Corroboration boost uses diminishing returns: C_MAX * (1 - exp(-K * endorsements))
 *   where C_MAX = 180.0 and K = 0.65 so 1 endorsement adds ~86 pts, 3 adds ~154 pts, capping below 180.
 * - Responder verification adds +320.0 and enforces a hard floor of 650.0 for unexpired SOS,
 *   guaranteeing a responder-verified SOS always outranks unverified alerts.
 * - Hop penalty (1.5 pts/hop, capped at 15 pts) slightly favors closer/fresher origin reports on ties.
 * - Low sender reputation (< 0.5) applies up to -30 pt penalty; unverified status applies -10 pt penalty.
 */
class PriorityScorer(
    private val config: ScoringConfig = ScoringConfig(),
) {
    data class ScoringConfig(
        val sosWeight: Double = 100.0,
        val medicalWeight: Double = 90.0,
        val roadBlockedWeight: Double = 60.0,
        val shelterWeight: Double = 50.0,
        val safeWeight: Double = 20.0,
        val verifyWeight: Double = 10.0,
        val sosHalfLifeMinutes: Double = 180.0,
        val medicalHalfLifeMinutes: Double = 120.0,
        val roadBlockedHalfLifeMinutes: Double = 45.0,
        val shelterHalfLifeMinutes: Double = 90.0,
        val safeHalfLifeMinutes: Double = 60.0,
        val verifyHalfLifeMinutes: Double = 30.0,
        val corroborationMaxBoost: Double = 180.0,
        val corroborationDecayRate: Double = 0.65,
        val responderBoost: Double = 320.0,
        val verifiedSosHardFloor: Double = 650.0,
        val unverifiedPenalty: Double = 10.0,
        val hopPenaltyPerHop: Double = 1.5,
        val maxHopPenalty: Double = 15.0,
        val lowReputationPenaltyMax: Double = 30.0,
    )

    fun score(
        type: MessageType,
        ageMs: Long,
        hopCount: Int,
        endorsementCount: Int,
        responderVerified: Boolean,
        senderReputation: Double = 1.0,
        isExpired: Boolean = false,
    ): Double {
        val base = when (type) {
            MessageType.SOS -> config.sosWeight
            MessageType.MEDICAL_NEED -> config.medicalWeight
            MessageType.ROAD_BLOCKED -> config.roadBlockedWeight
            MessageType.SHELTER_CAPACITY -> config.shelterWeight
            MessageType.SAFE -> config.safeWeight
            MessageType.VERIFY -> config.verifyWeight
        }

        val halfLife = when (type) {
            MessageType.SOS -> config.sosHalfLifeMinutes
            MessageType.MEDICAL_NEED -> config.medicalHalfLifeMinutes
            MessageType.ROAD_BLOCKED -> config.roadBlockedHalfLifeMinutes
            MessageType.SHELTER_CAPACITY -> config.shelterHalfLifeMinutes
            MessageType.SAFE -> config.safeHalfLifeMinutes
            MessageType.VERIFY -> config.verifyHalfLifeMinutes
        }

        val ageMinutes = (ageMs.coerceAtLeast(0L)) / 60_000.0
        val decayedBase = base * exp(-ageMinutes / halfLife)

        val validEndorsements = endorsementCount.coerceAtLeast(0)
        val corroborationBoost = if (validEndorsements == 0) {
            0.0
        } else {
            config.corroborationMaxBoost * (1.0 - exp(-config.corroborationDecayRate * validEndorsements))
        }

        val responderPart = if (responderVerified) config.responderBoost else 0.0
        val unverifiedPart = if (!responderVerified && validEndorsements == 0) config.unverifiedPenalty else 0.0
        val hopPart = (hopCount.coerceAtLeast(0) * config.hopPenaltyPerHop).coerceAtMost(config.maxHopPenalty)

        val rep = senderReputation.coerceIn(0.0, 1.0)
        val reputationPenalty = if (rep < 0.5) {
            config.lowReputationPenaltyMax * ((0.5 - rep) / 0.5)
        } else {
            0.0
        }

        var raw = decayedBase + corroborationBoost + responderPart - unverifiedPart - hopPart - reputationPenalty

        if (type == MessageType.SOS && responderVerified && !isExpired) {
            raw = maxOf(raw, config.verifiedSosHardFloor)
        }

        return raw.coerceIn(0.0, 1000.0)
    }

    fun score(
        message: MeshMessage,
        senderReputation: Double = 1.0,
        nowMs: Long = System.currentTimeMillis(),
    ): Double = score(
        type = message.type,
        ageMs = nowMs - message.createdAt,
        hopCount = message.hopCount,
        endorsementCount = message.endorsementCount,
        responderVerified = message.responderVerified,
        senderReputation = senderReputation,
        isExpired = message.isExpired(nowMs),
    )

    /**
     * Selects IDs to evict when message store exceeds [maxMessages].
     * Never evicts unexpired responder-verified SOS messages.
     */
    fun selectEvictionIds(
        messages: List<MeshMessage>,
        maxMessages: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> {
        if (messages.size <= maxMessages) return emptyList()
        val excess = messages.size - maxMessages

        val evictable = messages
            .filterNot { it.type == MessageType.SOS && it.responderVerified && !it.isExpired(nowMs) }
            .sortedWith(
                compareBy<MeshMessage> { score(it, nowMs = nowMs) }
                    .thenBy { it.createdAt }
                    .thenBy { it.id },
            )

        return evictable.take(excess).map { it.id }
    }

    companion object {
        val DISPLAY_COMPARATOR: Comparator<MeshMessage> =
            compareByDescending<MeshMessage> { it.priorityScore }
                .thenByDescending { it.createdAt }
                .thenBy { it.id }
    }
}
