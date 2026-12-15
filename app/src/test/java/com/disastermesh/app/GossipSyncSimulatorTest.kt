package com.disastermesh.app

import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.gossip.GossipSyncEngine
import com.disastermesh.app.gossip.InMemoryMeshStore
import com.disastermesh.app.gossip.WireMessage
import com.disastermesh.app.scoring.PriorityScorer
import com.disastermesh.app.security.CorroborationEngine
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.security.ResponderRegistry
import com.disastermesh.app.transport.SimulatedMeshNetwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GossipSyncSimulatorTest {

    private data class SimNode(
        val name: String,
        val store: InMemoryMeshStore,
        val engine: GossipSyncEngine,
    )

    private fun buildNodes(network: SimulatedMeshNetwork, count: Int, fixedTimeMs: Long): List<SimNode> {
        val sharedRootCrypto = CryptoManager()
        val rootKp = sharedRootCrypto.generateKeyPair()

        return (0 until count).map { idx ->
            val name = "N$idx"
            val transport = network.createNode(name)
            val crypto = CryptoManager()
            crypto.getOrCreateIdentity()
            val registry = ResponderRegistry(crypto, setOf(rootKp.publicKeyBase64))
            val corrob = CorroborationEngine(registry)
            val store = InMemoryMeshStore()
            val engine = GossipSyncEngine(
                transport = transport,
                store = store,
                cryptoManager = crypto,
                responderRegistry = registry,
                corroborationEngine = corrob,
                priorityScorer = PriorityScorer(),
                localDisplayName = name,
                resyncIntervalMs = 50L,
                nowProvider = { fixedTimeMs },
            )
            SimNode(name, store, engine)
        }
    }

    @Test
    fun `line topology 5 nodes converges across 4 hops`() = runBlocking {
        val now = 1_700_000_000_000L
        val network = SimulatedMeshNetwork()
        val nodes = buildNodes(network, 5, now)
        nodes.forEach { it.engine.start() }

        network.connectLine(nodes.map { it.name })
        delay(80)

        val originMsg = nodes[0].engine.createAndPublishMessage(
            type = MessageType.SOS,
            payloadJson = """{"text":"Flooded house","people":4}""",
            lat = 10.0615,
            lon = 76.6260,
            ttl = 8,
            customTimestampMs = now,
        )

        // Allow multi-hop gossip rounds to converge across 4 hops
        repeat(10) {
            nodes.forEach { it.engine.syncAllPeers() }
            delay(40)
        }

        val deliveredAtN4 = nodes[4].store.getMessageById(originMsg.id)
        assertNotNull("Message did not reach N4 in line topology", deliveredAtN4)
        assertEquals(4, deliveredAtN4!!.hopCount)
        assertTrue(network.totalBytesTransmitted > 0)

        nodes.forEach { it.engine.stop() }
    }

    @Test
    fun `ring topology 5 nodes converges and suppresses duplicates`() = runBlocking {
        val now = 1_700_000_000_000L
        val network = SimulatedMeshNetwork()
        val nodes = buildNodes(network, 5, now)
        nodes.forEach { it.engine.start() }

        network.connectRing(nodes.map { it.name })
        delay(80)

        val msg = nodes[0].engine.createAndPublishMessage(
            type = MessageType.ROAD_BLOCKED,
            payloadJson = """{"text":"Kotamangalam bridge submerged"}""",
            lat = 10.0598,
            lon = 76.6295,
            ttl = 6,
            customTimestampMs = now,
        )

        repeat(8) {
            nodes.forEach { it.engine.syncAllPeers() }
            delay(40)
        }

        nodes.forEach { node ->
            assertNotNull("${node.name} missing message", node.store.getMessageById(msg.id))
            assertEquals(1, node.store.countMessages())
        }

        nodes.forEach { it.engine.stop() }
    }

    @Test
    fun `forged SOS and stale replay are rejected by gossip engine`() = runBlocking {
        val now = 1_700_000_000_000L
        val network = SimulatedMeshNetwork()
        val nodes = buildNodes(network, 2, now)
        nodes.forEach { it.engine.start() }
        network.connectLink("N0", "N1")
        delay(60)

        val attackerCrypto = CryptoManager()
        val attackerKp = attackerCrypto.generateKeyPair()

        // 1. Forged SOS (invalid signature)
        val forged = WireMessage(
            id = "forged-sos-1",
            type = MessageType.SOS,
            payloadJson = """{"text":"Fake SOS"}""",
            lat = 10.06,
            lon = 76.62,
            createdAt = now,
            ttl = 8,
            hopCount = 0,
            senderPubKey = attackerKp.publicKeyBase64,
            signature = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==",
            hopPath = "ATK",
            expiresAt = now + 3_600_000L,
        )

        // 2. Stale replay (48 hours old, already expired)
        val staleTime = now - 48L * 3_600_000L
        val stale = WireMessage(
            id = "stale-sos-1",
            type = MessageType.SOS,
            payloadJson = """{"text":"Old SOS"}""",
            lat = 10.06,
            lon = 76.62,
            createdAt = staleTime,
            ttl = 8,
            hopCount = 0,
            senderPubKey = attackerKp.publicKeyBase64,
            signature = attackerCrypto.sign(
                com.disastermesh.app.data.model.CanonicalSerializer.serializeMessageForSigning(
                    "stale-sos-1",
                    MessageType.SOS,
                    """{"text":"Old SOS"}""",
                    10.06,
                    76.62,
                    staleTime,
                    8,
                    attackerKp.publicKeyBase64,
                ),
                attackerKp,
            ),
            hopPath = "ATK",
            expiresAt = staleTime + 3_600_000L,
        )

        nodes[0].engine.injectRawMessagesToPeers(listOf(forged, stale))
        delay(80)

        assertNull(nodes[1].store.getMessageById("forged-sos-1"))
        assertNull(nodes[1].store.getMessageById("stale-sos-1"))
        assertEquals(1, nodes[1].engine.diagnostics.value.droppedInvalidSignature)
        assertEquals(1, nodes[1].engine.diagnostics.value.droppedReplay)

        nodes.forEach { it.engine.stop() }
    }
}
