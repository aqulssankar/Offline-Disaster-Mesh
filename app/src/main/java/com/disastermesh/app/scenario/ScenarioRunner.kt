package com.disastermesh.app.scenario

import android.content.Context
import com.disastermesh.app.data.model.CanonicalSerializer
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.gossip.GossipSyncEngine
import com.disastermesh.app.gossip.WireMessage
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.security.MeshKeyPair
import com.disastermesh.app.security.ResponderRegistry
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class DemoRole(val label: String) {
    RESIDENT_A("Phone A • Resident (Flooded House)"),
    RESIDENT_B("Phone B • Resident (Bridge)"),
    RESIDENT_C("Phone C • Resident (Corroborator)"),
    SHELTER_D("Phone D • Shelter Manager"),
    RESPONDER_E("Phone E • Verified Responder"),
    ATTACKER("Attacker • Fake Alert Injector"),
}

@Serializable
data class ScenarioStep(
    val stepId: String,
    val tLabel: String,
    val role: DemoRole,
    val action: String,
    val messageType: MessageType,
    val text: String,
    val lat: Double,
    val lon: Double,
    val extraJson: String = "",
)

@Serializable
data class ScenarioScript(
    val title: String,
    val steps: List<ScenarioStep>,
)

/**
 * Debug/demo Scenario Runner + Fake-Alert Injector.
 * Supports executing individual timeline steps (T+0..T+5), running the full scripted
 * Kotamangalam flood demo locally or via signed mesh ControlTrigger messages, and
 * injecting adversarial packets (bad sig, replay, unverified key, 50-message flood).
 */
class ScenarioRunner(
    private val context: Context,
    private val engine: GossipSyncEngine,
    private val cryptoManager: CryptoManager,
    private val responderRegistry: ResponderRegistry,
    private val onLog: (String) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // Pre-generated deterministic role keypairs for single-device or multi-role demo simulation
    private val roleKeys: Map<DemoRole, MeshKeyPair> = DemoRole.entries.associateWith {
        cryptoManager.generateKeyPair()
    }

    private var lastRoadBlockedId: String? = null
    private var lastSosId: String? = null

    fun loadScenario(): ScenarioScript {
        return try {
            val raw = context.assets.open("demo_scenario.json").bufferedReader().use { it.readText() }
            json.decodeFromString<ScenarioScript>(raw)
        } catch (_: Exception) {
            defaultScenario()
        }
    }

    fun registerDemoResponderKey(rootKeyPair: MeshKeyPair) {
        val responderKp = roleKeys[DemoRole.RESPONDER_E] ?: return
        val cert = responderRegistry.issueCertificate(
            rootKeyPair = rootKeyPair,
            responderPubKey = responderKp.publicKeyBase64,
            responderName = "Responder E (Kotamangalam SDMA)",
            agency = "Kerala SDMA",
        )
        responderRegistry.registerCertificate(cert)
    }

    suspend fun executeStep(step: ScenarioStep) {
        val kp = roleKeys[step.role] ?: engine.localIdentity
        when (step.action) {
            "SEND_MESSAGE" -> {
                val payload = """{"text":"${step.text}","role":"${step.role.name}"${if (step.extraJson.isNotBlank()) ",${step.extraJson}" else ""}}"""
                val msg = engine.createAndPublishMessage(
                    type = step.messageType,
                    payloadJson = payload,
                    lat = step.lat,
                    lon = step.lon,
                    customKeyPair = kp,
                )
                if (step.messageType == MessageType.SOS) lastSosId = msg.id
                if (step.messageType == MessageType.ROAD_BLOCKED) lastRoadBlockedId = msg.id
                onLog("Scenario ${step.tLabel}: ${step.role.name} sent ${step.messageType.name}")
            }

            "CORROBORATE_ROAD" -> {
                val targetId = lastRoadBlockedId
                if (targetId != null) {
                    engine.endorseMessage(targetId, step.lat, step.lon, endorserKeyPair = kp, isResponderOverride = false)
                    onLog("Scenario ${step.tLabel}: Phone C corroborated bridge block")
                }
            }

            "RESPONDER_VERIFY_SOS" -> {
                val targetId = lastSosId
                if (targetId != null) {
                    engine.endorseMessage(targetId, step.lat, step.lon, endorserKeyPair = kp, isResponderOverride = true)
                    onLog("Scenario ${step.tLabel}: Responder E verified SOS")
                }
            }

            "INJECT_FAKE_DUAL" -> {
                injectBadSignatureAlert()
                injectValidKeyUncorroboratedAlert()
            }
        }
    }

    suspend fun runFullDemoSequence() {
        val script = loadScenario()
        for (step in script.steps) {
            executeStep(step)
            delay(1200L)
        }
    }

    suspend fun injectBadSignatureAlert() {
        val attackerKp = roleKeys[DemoRole.ATTACKER] ?: engine.localIdentity
        val now = System.currentTimeMillis()
        val forged = WireMessage(
            id = UUID.randomUUID().toString(),
            type = MessageType.ROAD_BLOCKED,
            payloadJson = """{"text":"FAKE: Kotamangalam bridge open (Bad Sig)"}""",
            lat = 10.0598,
            lon = 76.6295,
            createdAt = now,
            ttl = 6,
            hopCount = 0,
            senderPubKey = attackerKp.publicKeyBase64,
            signature = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==",
            hopPath = attackerKp.shortId,
            expiresAt = now + 3_600_000L,
        )
        engine.injectRawMessagesToPeers(listOf(forged))
        onLog("Injected BAD-SIGNATURE fake alert (peers should drop)")
    }

    suspend fun injectReplayAlert() {
        val attackerKp = roleKeys[DemoRole.ATTACKER] ?: engine.localIdentity
        val oldTs = System.currentTimeMillis() - 48L * 3_600_000L
        val id = UUID.randomUUID().toString()
        val payload = """{"text":"REPLAYED: Old flood warning"}"""
        val sig = cryptoManager.sign(
            CanonicalSerializer.serializeMessageForSigning(
                id, MessageType.SOS, payload, 10.0602, 76.6285, oldTs, 8, attackerKp.publicKeyBase64,
            ),
            attackerKp,
        )
        val replayed = WireMessage(
            id = id,
            type = MessageType.SOS,
            payloadJson = payload,
            lat = 10.0602,
            lon = 76.6285,
            createdAt = oldTs,
            ttl = 8,
            hopCount = 0,
            senderPubKey = attackerKp.publicKeyBase64,
            signature = sig,
            hopPath = attackerKp.shortId,
            expiresAt = oldTs + 3_600_000L,
        )
        engine.injectRawMessagesToPeers(listOf(replayed))
        onLog("Injected STALE REPLAY alert (peers should drop)")
    }

    suspend fun injectValidKeyUncorroboratedAlert() {
        val attackerKp = roleKeys[DemoRole.ATTACKER] ?: engine.localIdentity
        engine.createAndPublishMessage(
            type = MessageType.ROAD_BLOCKED,
            payloadJson = """{"text":"UNCORROBORATED: Bridge clear (Valid unknown key)"}""",
            lat = 10.0598,
            lon = 76.6295,
            customKeyPair = attackerKp,
        )
        onLog("Injected VALID-KEY UNCORROBORATED alert (stays Unverified)")
    }

    suspend fun injectFlood50() {
        val attackerKp = roleKeys[DemoRole.ATTACKER] ?: engine.localIdentity
        val now = System.currentTimeMillis()
        val batch = (1..50).map { i ->
            val id = UUID.randomUUID().toString()
            val payload = """{"text":"FLOOD SPAM #$i"}"""
            val sig = cryptoManager.sign(
                CanonicalSerializer.serializeMessageForSigning(
                    id, MessageType.SAFE, payload, 10.0602, 76.6285, now, 4, attackerKp.publicKeyBase64,
                ),
                attackerKp,
            )
            WireMessage(
                id = id,
                type = MessageType.SAFE,
                payloadJson = payload,
                lat = 10.0602,
                lon = 76.6285,
                createdAt = now,
                ttl = 4,
                hopCount = 0,
                senderPubKey = attackerKp.publicKeyBase64,
                signature = sig,
                hopPath = attackerKp.shortId,
                expiresAt = now + 3_600_000L,
            )
        }
        engine.injectRawMessagesToPeers(batch)
        onLog("Injected 50-message flood (rate limiter caps at 5/min & mutes)")
    }

    private fun defaultScenario(): ScenarioScript = ScenarioScript(
        title = "Kotamangalam Flood Demo",
        steps = listOf(
            ScenarioStep("t0", "T+0", DemoRole.RESIDENT_A, "SEND_MESSAGE", MessageType.SOS, "SOS: 4 trapped on flooded roof near Periyar bank", 10.0615, 76.6260),
            ScenarioStep("t1a", "T+1", DemoRole.RESIDENT_B, "SEND_MESSAGE", MessageType.ROAD_BLOCKED, "Kotamangalam bridge submerged (4ft water)", 10.0598, 76.6295),
            ScenarioStep("t1b", "T+1b", DemoRole.RESIDENT_C, "CORROBORATE_ROAD", MessageType.VERIFY, "Confirmed bridge blocked", 10.0600, 76.6297),
            ScenarioStep("t2a", "T+2", DemoRole.SHELTER_D, "SEND_MESSAGE", MessageType.SHELTER_CAPACITY, "Municipal School Shelter: 80 / 100 occupied", 10.0630, 76.6310, "\"occupied\":80,\"capacity\":100"),
            ScenarioStep("t2b", "T+2b", DemoRole.SHELTER_D, "SEND_MESSAGE", MessageType.SHELTER_CAPACITY, "Shelter Update: 98 / 100 occupied (nearly full)", 10.0630, 76.6310, "\"occupied\":98,\"capacity\":100"),
            ScenarioStep("t3", "T+3", DemoRole.RESPONDER_E, "RESPONDER_VERIFY_SOS", MessageType.VERIFY, "SDMA Boat Team dispatched to SOS", 10.0612, 76.6265),
            ScenarioStep("t4", "T+4", DemoRole.ATTACKER, "INJECT_FAKE_DUAL", MessageType.ROAD_BLOCKED, "Fake bridge open attack", 10.0598, 76.6295),
            ScenarioStep("t5", "T+5", DemoRole.RESIDENT_A, "SEND_MESSAGE", MessageType.SAFE, "Rescued & safe at shelter", 10.0630, 76.6310),
        ),
    )
}
