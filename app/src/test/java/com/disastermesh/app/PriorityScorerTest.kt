package com.disastermesh.app

import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.scoring.PriorityScorer
import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityScorerTest {

    private val scorer = PriorityScorer()

    @Test
    fun `corroboration boost is monotonically increasing with diminishing returns`() {
        val s0 = scorer.score(MessageType.ROAD_BLOCKED, ageMs = 0, hopCount = 0, endorsementCount = 0, responderVerified = false)
        val s1 = scorer.score(MessageType.ROAD_BLOCKED, ageMs = 0, hopCount = 0, endorsementCount = 1, responderVerified = false)
        val s2 = scorer.score(MessageType.ROAD_BLOCKED, ageMs = 0, hopCount = 0, endorsementCount = 2, responderVerified = false)
        val s3 = scorer.score(MessageType.ROAD_BLOCKED, ageMs = 0, hopCount = 0, endorsementCount = 3, responderVerified = false)

        assertTrue(s1 > s0)
        assertTrue(s2 > s1)
        assertTrue(s3 > s2)
        // Diminishing returns: gain from 0->1 > gain from 1->2 > gain from 2->3
        assertTrue((s1 - s0) > (s2 - s1))
        assertTrue((s2 - s1) > (s3 - s2))
    }

    @Test
    fun `type specific half life decays road blocked faster than SOS`() {
        val ageMs = 90L * 60_000L
        val sosScore = scorer.score(MessageType.SOS, ageMs, hopCount = 0, endorsementCount = 1, responderVerified = false)
        val roadScore = scorer.score(MessageType.ROAD_BLOCKED, ageMs, hopCount = 0, endorsementCount = 1, responderVerified = false)
        assertTrue(sosScore > roadScore)
    }

    @Test
    fun `property test older verified SOS never evicted before fresh unverified SAFE`() {
        val rng = Random(42)
        val now = 1_700_100_000_000L

        repeat(100) { trial ->
            val oldVerifiedSos = MeshMessage(
                id = "sos-$trial",
                type = MessageType.SOS,
                payloadJson = "{}",
                lat = 10.06,
                lon = 76.62,
                createdAt = now - rng.nextLong(60_000L, 10L * 3_600_000L),
                ttl = 8,
                hopCount = rng.nextInt(0, 6),
                senderPubKey = "pub",
                signature = "sig",
                responderVerified = true,
                endorsementCount = 1,
                expiresAt = now + 3_600_000L,
            )

            val freshSafeMessages = (0 until 5).map { idx ->
                MeshMessage(
                    id = "safe-$trial-$idx",
                    type = MessageType.SAFE,
                    payloadJson = "{}",
                    lat = 10.06,
                    lon = 76.62,
                    createdAt = now - rng.nextLong(0L, 10_000L),
                    ttl = 5,
                    hopCount = 0,
                    senderPubKey = "pub-$idx",
                    signature = "sig",
                    responderVerified = false,
                    endorsementCount = 0,
                    expiresAt = now + 3_600_000L,
                )
            }

            val all = listOf(oldVerifiedSos) + freshSafeMessages
            val evicted = scorer.selectEvictionIds(all, maxMessages = 3, nowMs = now)

            assertFalse(
                "Trial $trial evicted verified SOS instead of fresh SAFE",
                evicted.contains(oldVerifiedSos.id),
            )
            assertTrue(evicted.size == 3)
        }
    }
}
