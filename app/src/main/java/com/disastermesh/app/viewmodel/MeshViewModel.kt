package com.disastermesh.app.viewmodel

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.disastermesh.app.DisasterMeshApp
import com.disastermesh.app.audio.P2pVoiceManager
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.gossip.MeshDiagnostics
import com.disastermesh.app.map.OfflineTileSetup
import com.disastermesh.app.scenario.DemoRole
import com.disastermesh.app.scenario.ScenarioStep
import com.disastermesh.app.security.QrCodeHelper
import com.disastermesh.app.security.ResponderCertificate
import com.disastermesh.app.transport.MeshForegroundService
import com.disastermesh.app.transport.PeerInfo
import com.disastermesh.app.transport.TransportState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RadioStatus(
    val airplaneModeOn: Boolean = false,
    val bluetoothOn: Boolean = false,
    val wifiOn: Boolean = false,
)

class MeshViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DisasterMeshApp

    val p2pVoiceManager = P2pVoiceManager(
        context = app,
        cryptoManager = app.cryptoManager,
        scope = viewModelScope,
    )

    val messages: StateFlow<List<MeshMessage>> = app.store.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val connectedPeers: StateFlow<List<PeerInfo>>
        get() = app.activeTransport.connectedPeers

    val transportState: StateFlow<TransportState>
        get() = app.activeTransport.transportState

    val diagnostics: StateFlow<MeshDiagnostics>
        get() = app.syncEngine.diagnostics

    val logs: StateFlow<List<String>> = app.logger.recentLogs
    val useBleFallback: StateFlow<Boolean> = app.useBleFallback

    private val _selectedTypeFilter = MutableStateFlow<MessageType?>(null)
    val selectedTypeFilter: StateFlow<MessageType?> = _selectedTypeFilter.asStateFlow()

    private val _responderMode = MutableStateFlow(false)
    val responderMode: StateFlow<Boolean> = _responderMode.asStateFlow()

    private val _selectedRole = MutableStateFlow(DemoRole.RESIDENT_A)
    val selectedRole: StateFlow<DemoRole> = _selectedRole.asStateFlow()

    private val _selectedMessage = MutableStateFlow<MeshMessage?>(null)
    val selectedMessage: StateFlow<MeshMessage?> = _selectedMessage.asStateFlow()

    private val _radioStatus = MutableStateFlow(RadioStatus())
    val radioStatus: StateFlow<RadioStatus> = _radioStatus.asStateFlow()

    private val _userLat = MutableStateFlow(OfflineTileSetup.KOTAMANGALAM_LAT)
    val userLat: StateFlow<Double> = _userLat.asStateFlow()

    private val _userLon = MutableStateFlow(OfflineTileSetup.KOTAMANGALAM_LON)
    val userLon: StateFlow<Double> = _userLon.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val filteredMessages: StateFlow<List<MeshMessage>> = combine(
        messages,
        _selectedTypeFilter,
    ) { all, filter ->
        if (filter == null) all else all.filter { it.type == filter }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scenarioSteps: List<ScenarioStep> = app.scenarioRunner.loadScenario().steps

    init {
        startMeshServiceAndEngine()
        pollRadioStatus()
        observeRemoteControlTriggers()
    }

    private fun startMeshServiceAndEngine() {
        MeshForegroundService.start(app)
        app.syncEngine.start()
        app.logger.log("APP", "Started mesh node ${app.cryptoManager.getOrCreateIdentity().shortId}")
    }

    private fun pollRadioStatus() {
        viewModelScope.launch {
            while (isActive) {
                _radioStatus.value = readRadioStatus()
                delay(3_000L)
            }
        }
    }

    private fun observeRemoteControlTriggers() {
        viewModelScope.launch {
            app.syncEngine.controlTriggers.collect { trigger ->
                if (trigger.action == "RUN_FULL_DEMO") {
                    _statusBanner.value = "Remote demo trigger received from ${trigger.signerPubKey.take(6)}"
                    app.scenarioRunner.runFullDemoSequence()
                }
            }
        }
    }

    private fun readRadioStatus(): RadioStatus {
        val airplane = Settings.Global.getInt(
            app.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0,
        ) != 0
        val btAdapter: BluetoothAdapter? =
            (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        val wifiMgr = app.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return RadioStatus(
            airplaneModeOn = airplane,
            bluetoothOn = btAdapter?.isEnabled == true,
            wifiOn = wifiMgr?.isWifiEnabled == true,
        )
    }

    fun setTypeFilter(type: MessageType?) {
        _selectedTypeFilter.value = type
    }

    fun toggleResponderMode(enabled: Boolean) {
        _responderMode.value = enabled
        if (enabled) {
            val id = app.cryptoManager.getOrCreateIdentity()
            if (!app.responderRegistry.isTrustedResponder(id.publicKeyBase64)) {
                val cert = app.responderRegistry.issueCertificate(
                    rootKeyPair = app.demoRootKeyPair,
                    responderPubKey = id.publicKeyBase64,
                    responderName = "Demo Responder (${id.shortId})",
                    agency = "Kotamangalam SDMA",
                )
                app.responderRegistry.registerCertificate(cert)
                app.logger.log("TRUST", "Activated Responder Mode for ${id.shortId}")
            }
        }
    }

    fun selectMessage(message: MeshMessage?) {
        _selectedMessage.value = message
    }

    fun setDemoRole(role: DemoRole) {
        _selectedRole.value = role
    }

    fun sendUserMessage(
        type: MessageType,
        text: String,
        lat: Double = _userLat.value,
        lon: Double = _userLon.value,
    ) {
        viewModelScope.launch {
            val safeText = text.replace("\"", "'")
            app.syncEngine.createAndPublishMessage(
                type = type,
                payloadJson = """{"text":"$safeText"}""",
                lat = lat,
                lon = lon,
            )
            _statusBanner.value = "Sent ${type.displayName} to mesh"
        }
    }

    fun broadcastVoiceMessage(msg: MeshMessage) {
        viewModelScope.launch {
            app.store.upsertMessage(msg)
            app.syncEngine.syncAllPeers()
            _statusBanner.value = "Broadcasted P2P Voice Walkie-Talkie message!"
        }
    }

    fun endorseOrVerifyMessage(message: MeshMessage) {
        viewModelScope.launch {
            app.syncEngine.endorseMessage(
                messageId = message.id,
                lat = _userLat.value,
                lon = _userLon.value,
                isResponderOverride = _responderMode.value,
            )
            _statusBanner.value = if (_responderMode.value) {
                "Responder-verified ${message.type.displayName}"
            } else {
                "Corroborated ${message.type.displayName}"
            }
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            app.syncEngine.syncAllPeers()
            _statusBanner.value = "Triggered manual gossip sync round"
        }
    }

    fun toggleBleFallback(useBle: Boolean) {
        app.switchTransport(useBle)
    }

    fun runScenarioStep(step: ScenarioStep) {
        viewModelScope.launch {
            app.scenarioRunner.executeStep(step)
            _statusBanner.value = "Executed ${step.tLabel}: ${step.messageType.displayName}"
        }
    }

    fun runFullDemoOnMesh() {
        viewModelScope.launch {
            app.syncEngine.broadcastControlTrigger("RUN_FULL_DEMO")
        }
    }

    fun injectBadSignature() = viewModelScope.launch { app.scenarioRunner.injectBadSignatureAlert() }
    fun injectReplay() = viewModelScope.launch { app.scenarioRunner.injectReplayAlert() }
    fun injectUncorroborated() = viewModelScope.launch { app.scenarioRunner.injectValidKeyUncorroboratedAlert() }
    fun injectFlood50() = viewModelScope.launch { app.scenarioRunner.injectFlood50() }

    fun clearAllMessages() {
        viewModelScope.launch {
            app.store.clearAll()
            _selectedMessage.value = null
            _statusBanner.value = "Cleared local mesh storage"
        }
    }

    fun localShortId(): String = app.cryptoManager.getOrCreateIdentity().shortId
    fun localPublicKey(): String = app.cryptoManager.getOrCreateIdentity().publicKeyBase64

    fun generateLocalResponderQrPayload(): Pair<String, Bitmap> {
        val id = app.cryptoManager.getOrCreateIdentity()
        val cert = app.responderRegistry.issueCertificate(
            rootKeyPair = app.demoRootKeyPair,
            responderPubKey = id.publicKeyBase64,
            responderName = "Responder-${id.shortId}",
            agency = "Kotamangalam SDMA",
        )
        val payload = app.responderRegistry.encodeQrPayload(cert)
        return payload to QrCodeHelper.generateQrBitmap(payload, 420)
    }

    fun importResponderQrPayload(raw: String): Result<ResponderCertificate> {
        val res = app.responderRegistry.importQrPayload(raw)
        res.onSuccess {
            app.logger.log("TRUST", "Imported responder cert for ${it.responderName}")
            _statusBanner.value = "Trusted responder added: ${it.responderName}"
        }.onFailure {
            _statusBanner.value = "QR import failed: ${it.message}"
        }
        return res
    }

    fun trustedResponders(): List<ResponderCertificate> = app.responderRegistry.listResponders()

    fun buildExportLogsIntent(): Intent? = app.logger.exportLogIntent()

    fun clearLogs() = app.logger.clearLogs()

    fun dismissBanner() {
        _statusBanner.value = null
    }
}
