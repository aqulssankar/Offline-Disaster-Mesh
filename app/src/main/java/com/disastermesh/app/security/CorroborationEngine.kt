package com.disastermesh.app.security

import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Evaluates message confidence level from independent signed endorsements:
 * - RESPONDER_VERIFIED if any valid endorsement (or original sender) is in ResponderRegistry.
 * - CORROBORATED if >= quorumThreshold distinct signers endorse within maxDistanceMeters
 *   and maxWindowMinutes of the message timestamp.
 * - UNVERIFIED otherwise.
 */
class CorroborationEngine(
    private val responderRegistry: ResponderRegistry,
    private val quorumThreshold: Int = 2,
    private val maxDistanceMeters: Double = 1500.0,
    private val maxWindowMs: Long = 30L * 60 * 1000L,
) {
    data class CorroborationResult(
        val confidenceLevel: ConfidenceLevel,
        val distinctEndorsementCount: Int,
        val responderVerified: Boolean,
    )

    fun evaluate(
        message: MeshMessage,
        endorsements: List<EndorsementRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): CorroborationResult {
        val senderIsResponder = responderRegistry.isTrustedResponder(message.senderPubKey, nowMs)
        val validEndorsements = endorsements.filter { it.messageId == message.id }
        val distinctEndorsers = validEndorsements.distinctBy { it.endorserPubKey }

        val responderEndorsed = senderIsResponder || distinctEndorsers.any {
            it.isResponder || responderRegistry.isTrustedResponder(it.endorserPubKey, nowMs)
        }

        // Count distinct signers within spatial & temporal quorum window
        // (including original sender as signer #1 if endorsers are nearby and timely).
        val nearbyTimelyEndorsers = distinctEndorsers.filter { endorsement ->
            val withinTime = kotlin.math.abs(endorsement.createdAt - message.createdAt) <= maxWindowMs
            val distance = haversineMeters(message.lat, message.lon, endorsement.lat, endorsement.lon)
            withinTime && distance <= maxDistanceMeters
        }

        val distinctSignersInQuorum = (nearbyTimelyEndorsers.map { it.endorserPubKey } + message.senderPubKey)
            .toSet()
            .size

        val confidence = when {
            responderEndorsed -> ConfidenceLevel.RESPONDER_VERIFIED
            distinctSignersInQuorum >= quorumThreshold -> ConfidenceLevel.CORROBORATED
            else -> ConfidenceLevel.UNVERIFIED
        }

        return CorroborationResult(
            confidenceLevel = confidence,
            distinctEndorsementCount = distinctEndorsers.size,
            responderVerified = responderVerifiedFlag(confidence),
        )
    }

    private fun responderVerifiedFlag(confidence: ConfidenceLevel): Boolean =
        confidence == ConfidenceLevel.RESPONDER_VERIFIED

    companion object {
        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusM = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return earthRadiusM * c
        }
    }
}
