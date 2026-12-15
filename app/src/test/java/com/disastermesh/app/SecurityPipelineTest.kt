package com.disastermesh.app

import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.security.CorroborationEngine
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.security.RateLimitDecision
import com.disastermesh.app.security.RateLimiter
import com.disastermesh.app.security.ReplayGuard
import com.disastermesh.app.security.ResponderRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityPipelineTest {

    @Test
    fun `responder certificate chain verifies and rejects tampered cert`() {
        val crypto = CryptoManager()
        val rootKp = crypto.generateKeyPair()
        val responderKp = crypto.generateKeyPair()
        val registry = ResponderRegistry(crypto, trustedRootPubKeys = setOf(rootKp.publicKeyBase64))

        val cert = registry.issueCertificate(
            rootKeyPair = rootKp,
            responderPubKey = responderKp.publicKeyBase64,
            responderName = "NDRF Team Kotamangalam",
            agency = "SDMA",
            issuedAt = 1_700_000_000_000L,
        )
        val qr = registry.encodeQrPayload(cert)
        val imported = registry.importQrPayload(qr, nowMs = 1_700_000_100_000L)
        assertTrue(imported.isSuccess)
        assertTrue(registry.isTrustedResponder(responderKp.publicKeyBase64, nowMs = 1_700_000_100_000L))

        val tampered = cert.copy(responderName = "Fake Responder")
        assertFalse(registry.registerCertificate(tampered, nowMs = 1_700_000_100_000L))
    }

    @Test
    fun `corroboration quorum promotes road report and responder promotes immediately`() {
        val crypto = CryptoManager()
        val rootKp = crypto.generateKeyPair()
        val responderKp = crypto.generateKeyPair()
        val peerA = crypto.generateKeyPair()
        val peerB = crypto.generateKeyPair()

        val registry = ResponderRegistry(crypto, setOf(rootKp.publicKeyBase64))
        registry.registerCertificate(
            registry.issueCertificate(rootKp, responderKp.publicKeyBase64, "Responder E", "KSDMA", 1_000L),
            nowMs = 2_000L,
        )

        val engine = CorroborationEngine(registry, quorumThreshold = 2, maxDistanceMeters = 1500.0, maxWindowMs = 1_800_000L)
        val baseTime = 1_700_000_000_000L
        val msg = MeshMessage(
            id = "road-1",
            type = MessageType.ROAD_BLOCKED,
            payloadJson = """{"text":"Bridge flooded"}""",
            lat = 10.0598,
            lon = 76.6295,
            createdAt = baseTime,
            ttl = 6,
            senderPubKey = peerA.publicKeyBase64,
            signature = "sig",
        )

        assertEquals(ConfidenceLevel.UNVERIFIED, engine.evaluate(msg, emptyList(), baseTime).confidenceLevel)

        val peerBEndorsement = EndorsementRecord(
            id = "end-1",
            messageId = "road-1",
            endorserPubKey = peerB.publicKeyBase64,
            isResponder = false,
            lat = 10.0600,
            lon = 76.6298,
            createdAt = baseTime + 60_000L,
            signature = "sig2",
        )
        assertEquals(ConfidenceLevel.CORROBORATED, engine.evaluate(msg, listOf(peerBEndorsement), baseTime + 60_000L).confidenceLevel)

        val responderEndorsement = EndorsementRecord(
            id = "end-2",
            messageId = "road-1",
            endorserPubKey = responderKp.publicKeyBase64,
            isResponder = true,
            lat = 10.0610,
            lon = 76.6300,
            createdAt = baseTime + 120_000L,
            signature = "sig3",
        )
        assertEquals(
            ConfidenceLevel.RESPONDER_VERIFIED,
            engine.evaluate(msg, listOf(peerBEndorsement, responderEndorsement), baseTime + 120_000L).confidenceLevel,
        )
    }

    @Test
    fun `rate limiter mutes flooding key and replay guard rejects stale messages`() {
        val limiter = RateLimiter(capacity = 5.0, refillPerSecond = 5.0 / 60.0, muteDurationMs = 60_000L)
        val attackerKey = "attacker-pub"
        val t0 = 1_700_000_000_000L

        repeat(5) {
            assertTrue(limiter.allow(attackerKey, t0) is RateLimitDecision.Allowed)
        }
        assertTrue(limiter.allow(attackerKey, t0) is RateLimitDecision.RateLimited)
        assertTrue(limiter.allow(attackerKey, t0) is RateLimitDecision.Muted)
        assertTrue(limiter.isMuted(attackerKey, t0 + 10_000L))

        val replayGuard = ReplayGuard(maxPastAgeMs = 3_600_000L, maxFutureSkewMs = 60_000L)
        assertFalse(replayGuard.isTimestampAcceptable(t0 - 7_200_000L, t0))
        assertFalse(replayGuard.isTimestampAcceptable(t0 + 120_000L, t0))
        assertTrue(replayGuard.isTimestampAcceptable(t0 - 5_000L, t0))
    }
}
