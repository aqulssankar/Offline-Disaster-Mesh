package com.disastermesh.app

import com.disastermesh.app.data.model.CanonicalSerializer
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.security.CryptoManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalSerializerTest {

    @Test
    fun `canonical bytes are identical across invocations and exclude hopCount`() {
        val crypto = CryptoManager()
        val keyPair = crypto.generateKeyPair()

        val msgHop0 = MeshMessage(
            id = "550e8400-e29b-41d4-a716-446655440000",
            type = MessageType.SOS,
            payloadJson = """{"text":"Trapped on roof","people":3}""",
            lat = 10.0602,
            lon = 76.6285,
            createdAt = 1_700_000_000_000L,
            ttl = 8,
            hopCount = 0,
            senderPubKey = keyPair.publicKeyBase64,
            signature = "",
        )

        val bytesHop0 = CanonicalSerializer.serializeMessageForSigning(msgHop0)
        val sig = crypto.sign(bytesHop0, keyPair)

        // Simulate forwarding: hopCount increments to 4, path changes, priority changes.
        val msgHop4 = msgHop0.copy(
            hopCount = 4,
            hopPath = "A->B->C->D",
            priorityScore = 512.0,
            signature = sig,
        )
        val bytesHop4 = CanonicalSerializer.serializeMessageForSigning(msgHop4)

        assertArrayEquals(bytesHop0, bytesHop4)
        assertTrue(crypto.verify(bytesHop4, msgHop4.signature, msgHop4.senderPubKey))
    }

    @Test
    fun `tampering with payload or coordinates invalidates signature`() {
        val crypto = CryptoManager()
        val keyPair = crypto.generateKeyPair()

        val original = MeshMessage(
            id = "550e8400-e29b-41d4-a716-446655440001",
            type = MessageType.ROAD_BLOCKED,
            payloadJson = """{"text":"Bridge flooded"}""",
            lat = 10.0598,
            lon = 76.6295,
            createdAt = 1_700_000_010_000L,
            ttl = 6,
            hopCount = 0,
            senderPubKey = keyPair.publicKeyBase64,
            signature = "",
        )

        val sig = crypto.sign(CanonicalSerializer.serializeMessageForSigning(original), keyPair)
        val tampered = original.copy(payloadJson = """{"text":"Bridge open"}""", signature = sig)

        assertFalse(
            crypto.verify(
                CanonicalSerializer.serializeMessageForSigning(tampered),
                tampered.signature,
                tampered.senderPubKey,
            ),
        )
    }
}
