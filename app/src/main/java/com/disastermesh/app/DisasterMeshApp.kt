package com.disastermesh.app

import android.app.Application
import android.os.Build
import com.disastermesh.app.data.local.DisasterMeshDatabase
import com.disastermesh.app.diagnostics.MeshEventLogger
import com.disastermesh.app.gossip.GossipSyncEngine
import com.disastermesh.app.gossip.RoomMeshStore
import com.disastermesh.app.scenario.ScenarioRunner
import com.disastermesh.app.scoring.PriorityScorer
import com.disastermesh.app.security.CorroborationEngine
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.security.KeyStoreKeyStorage
import com.disastermesh.app.security.MeshKeyPair
import com.disastermesh.app.security.ResponderRegistry
import com.disastermesh.app.transport.BleFallbackTransport
import com.disastermesh.app.transport.MeshRuntimeInfo
import com.disastermesh.app.transport.MeshServiceHost
import com.disastermesh.app.transport.MeshTransport
import com.disastermesh.app.transport.NearbyTransportManager
import com.disastermesh.app.transport.PeerInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DisasterMeshApp : Application(), MeshServiceHost {

    lateinit var database: DisasterMeshDatabase
        private set
    lateinit var logger: MeshEventLogger
        private set
    lateinit var cryptoManager: CryptoManager
        private set
    lateinit var responderRegistry: ResponderRegistry
        private set
    lateinit var store: RoomMeshStore
        private set
    lateinit var activeTransport: MeshTransport
        private set
    lateinit var syncEngine: GossipSyncEngine
        private set
    lateinit var scenarioRunner: ScenarioRunner
        private set

    // Demo authority root keypair so any phone can issue/verify responder QR certs during demo
    lateinit var demoRootKeyPair: MeshKeyPair
        private set

    private val _useBleFallback = MutableStateFlow(false)
    val useBleFallback: StateFlow<Boolean> = _useBleFallback.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        database = DisasterMeshDatabase.getInstance(this)
        logger = MeshEventLogger(this)
        cryptoManager = CryptoManager(KeyStoreKeyStorage(this))
        val identity = cryptoManager.getOrCreateIdentity()

        // Deterministic demo authority root seed so all 5 demo phones recognize the same
        // authority root key offline without an internet PKI lookup.
        val demoRootSeed = ByteArray(32) { idx -> (0x4B + idx).toByte() }
        demoRootKeyPair = cryptoManager.fromPrivateSeed(demoRootSeed)
        responderRegistry = ResponderRegistry(
            cryptoManager = cryptoManager,
            trustedRootPubKeys = setOf(demoRootKeyPair.publicKeyBase64),
        )
        val corroborationEngine = CorroborationEngine(responderRegistry)
        store = RoomMeshStore(database.meshDao())

        val nodeName = "${Build.MODEL.take(10)}-${identity.shortId}"
        activeTransport = NearbyTransportManager(
            context = this,
            localNodeName = nodeName,
            onDiagnosticLog = { msg -> logger.log("TRANSPORT", msg) },
        )

        syncEngine = buildEngine(activeTransport, nodeName, corroborationEngine)
        scenarioRunner = ScenarioRunner(
            context = this,
            engine = syncEngine,
            cryptoManager = cryptoManager,
            responderRegistry = responderRegistry,
            onLog = { msg -> logger.log("SCENARIO", msg) },
        )
        scenarioRunner.registerDemoResponderKey(demoRootKeyPair)
    }

    private fun buildEngine(
        transport: MeshTransport,
        nodeName: String,
        corroborationEngine: CorroborationEngine,
    ): GossipSyncEngine {
        return GossipSyncEngine(
            transport = transport,
            store = store,
            cryptoManager = cryptoManager,
            responderRegistry = responderRegistry,
            corroborationEngine = corroborationEngine,
            priorityScorer = PriorityScorer(),
            localDisplayName = nodeName,
            onLog = { msg -> logger.log("GOSSIP", msg) },
        )
    }

    fun switchTransport(useBle: Boolean) {
        if (_useBleFallback.value == useBle) return
        syncEngine.stop()
        _useBleFallback.value = useBle
        val identity = cryptoManager.getOrCreateIdentity()
        val nodeName = "${Build.MODEL.take(10)}-${identity.shortId}"
        activeTransport = if (useBle) {
            BleFallbackTransport(this, nodeName) { msg -> logger.log("BLE", msg) }
        } else {
            NearbyTransportManager(this, nodeName) { msg -> logger.log("NEARBY", msg) }
        }
        syncEngine = buildEngine(activeTransport, nodeName, CorroborationEngine(responderRegistry))
        syncEngine.start()
        logger.log("TRANSPORT", "Switched transport to ${if (useBle) "BLE Fallback" else "Nearby P2P_CLUSTER"}")
    }

    override fun meshController(): MeshRuntimeInfo = object : MeshRuntimeInfo {
        override val connectedPeers: StateFlow<List<PeerInfo>>
            get() = activeTransport.connectedPeers
    }
}
