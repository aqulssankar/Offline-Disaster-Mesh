package com.disastermesh.app.gossip

import com.disastermesh.app.data.model.CanonicalSerializer
import com.disastermesh.app.data.model.EndorsementRecord
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.scoring.PriorityScorer
import com.disastermesh.app.security.CorroborationEngine
import com.disastermesh.app.security.CryptoManager
import com.disastermesh.app.security.MeshKeyPair
import com.disastermesh.app.security.RateLimitDecision
import com.disastermesh.app.security.RateLimiter
import com.disastermesh.app.security.ReplayGuard
import com.disastermesh.app.security.ResponderRegistry
import com.disastermesh.app.transport.MeshTransport
import com.disastermesh.app.transport.PeerEvent
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class MeshDiagnostics(
    val storedMessages: Int = 0,
    val lastSyncTimestampMs: Long = 0L,
    val droppedInvalidSignature: Int = 0,
    val droppedDuplicate: Int = 0,
    val droppedTtlZero: Int = 0,
    val droppedRateLimited: Int = 0,
    val droppedReplay: Int = 0,
    val totalMessagesReceived: Int = 0,
    val totalSyncRounds: Int = 0,
    val mutedKeysCount: Int = 0,
)

/**
 * Epidemic store-carry-forward gossip sync engine.
 *
 * Protocol flow per connection:
 *   1. HELLO(pubKey, protocolVersion, displayName, nodeShortId)
 *   2. SUMMARY(entries) sorted descending by priority
 *   3. REQUEST(missingOrUpdatedIds)
 *   4. DELIVER(messages, endorsements) bounded by MAX_BYTES_PER_ROUND and priority order
 */
class GossipSyncEngine(
    private val transport: MeshTransport,
    private val store: MeshStore,
    private val cryptoManager: CryptoManager,
    private val responderRegistry: ResponderRegistry,
    private val corroborationEngine: CorroborationEngine,
    private val priorityScorer: PriorityScorer = PriorityScorer(),
    private val rateLimiter: RateLimiter = RateLimiter(),
    private val replayGuard: ReplayGuard = ReplayGuard(),
    private val localDisplayName: String = "Node",
    private val resyncIntervalMs: Long = DEFAULT_RESYNC_INTERVAL_MS,
    private val maxStoredMessages: Int = DEFAULT_MAX_STORED_MESSAGES,
    private val maxBytesPerRound: Int = DEFAULT_MAX_BYTES_PER_ROUND,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onLog: (String) -> Unit = {},
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val peerPubKeys = ConcurrentHashMap<String, String>()
    private val handledControlCommands = ConcurrentHashMap.newKeySet<String>()

    private val _diagnostics = MutableStateFlow(MeshDiagnostics())
    val diagnostics: StateFlow<MeshDiagnostics> = _diagnostics.asStateFlow()

    private val _controlTriggers = MutableSharedFlow<GossipFrame.ControlTrigger>(extraBufferCapacity = 16)
    val controlTriggers: SharedFlow<GossipFrame.ControlTrigger> = _controlTriggers.asSharedFlow()

    private var eventsJob: Job? = null
    private var resyncJob: Job? = null

    val localIdentity: MeshKeyPair
        get() = cryptoManager.getOrCreateIdentity()

    fun start() {
        transport.start()
        if (eventsJob == null) {
            eventsJob = scope.launch {
                transport.events.collect { event -> handlePeerEvent(event) }
            }
        }
        if (resyncJob == null) {
            resyncJob = scope.launch {
                while (isActive) {
                    delay(resyncIntervalMs)
                    syncAllPeers()
                }
            }
        }
    }

    fun stop() {
        resyncJob?.cancel()
        resyncJob = null
        eventsJob?.cancel()
        eventsJob = null
        transport.stop()
    }

    suspend fun createAndPublishMessage(
        type: MessageType,
        payloadJson: String,
        lat: Double,
        lon: Double,
        ttl: Int = type.defaultTtl,
        customKeyPair: MeshKeyPair = localIdentity,
        customTimestampMs: Long = nowProvider(),
    ): MeshMessage {
        val id = UUID.randomUUID().toString()
        val canonical = CanonicalSerializer.serializeMessageForSigning(
            id = id,
            type = type,
            payloadJson = payloadJson,
            lat = lat,
            lon = lon,
            createdAt = customTimestampMs,
            ttl = ttl,
            senderPubKey = customKeyPair.publicKeyBase64,
        )
        val signature = cryptoManager.sign(canonical, customKeyPair)
        val msg = MeshMessage(
            id = id,
            type = type,
            payloadJson = payloadJson,
            lat = lat,
            lon = lon,
            createdAt = customTimestampMs,
            ttl = ttl,
            hopCount = 0,
            senderPubKey = customKeyPair.publicKeyBase64,
            signature = signature,
            hopPath = customKeyPair.shortId,
            receivedAt = customTimestampMs,
            expiresAt = customTimestampMs + type.defaultExpiryMs,
        )
        val corrob = corroborationEngine.evaluate(msg, emptyList(), customTimestampMs)
        val scored = msg.copy(
            confidenceLevel = corrob.confidenceLevel,
            endorsementCount = corrob.distinctEndorsementCount,
            responderVerified = corrob.responderVerified,
            priorityScore = priorityScorer.score(
                msg.copy(
                    confidenceLevel = corrob.confidenceLevel,
                    endorsementCount = corrob.distinctEndorsementCount,
                    responderVerified = corrob.responderVerified,
                ),
                nowMs = customTimestampMs,
            ),
        )
        store.upsertMessage(scored)
        enforceRetentionAndExpiry(customTimestampMs)
        updateStoredDiagnostics()
        onLog("Published ${type.name} id=${id.take(8)} by ${customKeyPair.shortId}")
        syncAllPeers()
        return scored
    }

    suspend fun endorseMessage(
        messageId: String,
        lat: Double,
        lon: Double,
        endorserKeyPair: MeshKeyPair = localIdentity,
        isResponderOverride: Boolean? = null,
    ): EndorsementRecord? {
        val target = store.getMessageById(messageId) ?: return null
        val now = nowProvider()
        val isResponder = isResponderOverride ?: responderRegistry.isTrustedResponder(endorserKeyPair.publicKeyBase64, now)
        val endorsementId = UUID.randomUUID().toString()
        val bytes = CanonicalSerializer.serializeEndorsementForSigning(
            id = endorsementId,
            messageId = messageId,
            endorserPubKey = endorserKeyPair.publicKeyBase64,
            isResponder = isResponder,
            lat = lat,
            lon = lon,
            createdAt = now,
        )
        val sig = cryptoManager.sign(bytes, endorserKeyPair)
        val record = EndorsementRecord(
            id = endorsementId,
            messageId = messageId,
            endorserPubKey = endorserKeyPair.publicKeyBase64,
            isResponder = isResponder,
            lat = lat,
            lon = lon,
            createdAt = now,
            signature = sig,
        )
        if (store.insertEndorsement(record)) {
            recomputeMessageCorroborationAndScore(target, now)
            onLog("Endorsed ${messageId.take(8)} responder=$isResponder")
            syncAllPeers()
        }
        return record
    }

    /**
     * Broadcasts a raw/injected message (used by Step 8 Fake-Alert Injector to test
     * bad-signature rejection, replay, unverified key, or flood).
     */
    suspend fun injectRawMessagesToPeers(messages: List<WireMessage>) {
        val frame = GossipFrame.Deliver(messages = messages)
        val bytes = encodeFrame(frame)
        transport.connectedPeers.value.forEach { peer ->
            transport.sendPayload(peer.peerId, bytes)
        }
    }

    suspend fun broadcastControlTrigger(action: String, controllerKeyPair: MeshKeyPair = localIdentity) {
        val now = nowProvider()
        val cmdId = UUID.randomUUID().toString()
        val signPayload = "$cmdId|$action|$now|${controllerKeyPair.publicKeyBase64}".toByteArray(StandardCharsets.UTF_8)
        val sig = cryptoManager.sign(signPayload, controllerKeyPair)
        val frame = GossipFrame.ControlTrigger(
            commandId = cmdId,
            action = action,
            issuedAt = now,
            signerPubKey = controllerKeyPair.publicKeyBase64,
            signature = sig,
        )
        handledControlCommands.add(cmdId)
        val bytes = encodeFrame(frame)
        transport.connectedPeers.value.forEach { peer ->
            transport.sendPayload(peer.peerId, bytes)
        }
        _controlTriggers.tryEmit(frame)
    }

    suspend fun syncAllPeers() {
        val peers = transport.connectedPeers.value
        if (peers.isEmpty()) return
        val summary = store.getSummaryVector()
        val frameBytes = encodeFrame(GossipFrame.Summary(summary))
        peers.forEach { peer ->
            transport.sendPayload(peer.peerId, frameBytes)
        }
        _diagnostics.value = _diagnostics.value.copy(
            lastSyncTimestampMs = nowProvider(),
            totalSyncRounds = _diagnostics.value.totalSyncRounds + 1,
        )
    }

    private suspend fun handlePeerEvent(event: PeerEvent) {
        when (event) {
            is PeerEvent.Connected -> {
                val hello = GossipFrame.Hello(
                    pubKey = localIdentity.publicKeyBase64,
                    displayName = localDisplayName,
                    nodeShortId = localIdentity.shortId,
                )
                transport.sendPayload(event.peerId, encodeFrame(hello))
                val summary = store.getSummaryVector()
                transport.sendPayload(event.peerId, encodeFrame(GossipFrame.Summary(summary)))
            }

            is PeerEvent.Disconnected -> {
                peerPubKeys.remove(event.peerId)
            }

            is PeerEvent.PayloadReceived -> {
                val frame = decodeFrame(event.bytes) ?: return
                handleFrame(event.fromPeerId, frame)
            }

            is PeerEvent.EndpointDiscovered,
            is PeerEvent.Error,
            -> Unit
        }
    }

    private suspend fun handleFrame(fromPeerId: String, frame: GossipFrame) {
        val now = nowProvider()
        when (frame) {
            is GossipFrame.Hello -> {
                peerPubKeys[fromPeerId] = frame.pubKey
                store.upsertPeer(fromPeerId, frame.pubKey, frame.displayName, true, now)
                onLog("HELLO from ${frame.displayName} (${frame.nodeShortId})")
            }

            is GossipFrame.Summary -> {
                val localById = store.getSummaryVector().associateBy { it.id }
                val wantedIds = frame.entries
                    .filter { remote ->
                        val local = localById[remote.id]
                        local == null ||
                            remote.endorsementCount > local.endorsementCount ||
                            (remote.responderVerified && !local.responderVerified)
                    }
                    .sortedByDescending { it.priorityScore }
                    .map { it.id }

                if (wantedIds.isNotEmpty()) {
                    transport.sendPayload(fromPeerId, encodeFrame(GossipFrame.Request(wantedIds)))
                }
            }

            is GossipFrame.Request -> {
                val requested = store.getMessagesByIds(frame.ids)
                    // Rule: NEVER send a message back to the peer it came from, and drop if TTL exhausted.
                    .filter { msg ->
                        msg.lastReceivedFromPeerId != fromPeerId && msg.hopCount < msg.ttl
                    }
                    .sortedWith(PriorityScorer.DISPLAY_COMPARATOR)

                if (requested.isEmpty()) return

                val wireMessages = mutableListOf<WireMessage>()
                val wireEndorsements = mutableListOf<EndorsementRecord>()
                var estimatedBytes = 128

                for (msg in requested) {
                    val forwarded = WireMessage.fromDomainForForward(msg, localIdentity.shortId)
                    val endList = store.getEndorsementsForMessage(msg.id)
                    val chunkBytes = json.encodeToString(forwarded).length +
                        endList.sumOf { json.encodeToString(it).length }

                    if (wireMessages.isNotEmpty() && estimatedBytes + chunkBytes > maxBytesPerRound) {
                        break
                    }
                    wireMessages += forwarded
                    wireEndorsements += endList
                    estimatedBytes += chunkBytes
                }

                if (wireMessages.isNotEmpty()) {
                    transport.sendPayload(
                        fromPeerId,
                        encodeFrame(GossipFrame.Deliver(wireMessages, wireEndorsements)),
                    )
                    _diagnostics.value = _diagnostics.value.copy(lastSyncTimestampMs = now)
                }
            }

            is GossipFrame.Deliver -> {
                var acceptedAny = false
                for (wire in frame.messages) {
                    if (processIncomingMessage(fromPeerId, wire, now)) {
                        acceptedAny = true
                    }
                }
                for (end in frame.endorsements) {
                    processIncomingEndorsement(end, now)
                }
                if (acceptedAny) {
                    enforceRetentionAndExpiry(now)
                    updateStoredDiagnostics()
                    syncAllPeers()
                }
            }

            is GossipFrame.ControlTrigger -> {
                if (handledControlCommands.contains(frame.commandId)) return
                val signPayload = "${frame.commandId}|${frame.action}|${frame.issuedAt}|${frame.signerPubKey}"
                    .toByteArray(StandardCharsets.UTF_8)
                if (!cryptoManager.verify(signPayload, frame.signature, frame.signerPubKey)) {
                    onLog("Rejected unsigned control trigger ${frame.action}")
                    return
                }
                handledControlCommands.add(frame.commandId)
                _controlTriggers.tryEmit(frame)
                // Re-broadcast control trigger to other connected peers
                val bytes = encodeFrame(frame)
                transport.connectedPeers.value
                    .filter { it.peerId != fromPeerId }
                    .forEach { transport.sendPayload(it.peerId, bytes) }
            }
        }
    }

    private suspend fun processIncomingMessage(
        fromPeerId: String,
        wire: WireMessage,
        nowMs: Long,
    ): Boolean {
        // 1. Verify Ed25519 signature over canonical fields (excluding hopCount).
        val canonical = CanonicalSerializer.serializeMessageForSigning(
            id = wire.id,
            type = wire.type,
            payloadJson = wire.payloadJson,
            lat = wire.lat,
            lon = wire.lon,
            createdAt = wire.createdAt,
            ttl = wire.ttl,
            senderPubKey = wire.senderPubKey,
        )
        if (!cryptoManager.verify(canonical, wire.signature, wire.senderPubKey)) {
            store.recordInvalidSignatureFrom(wire.senderPubKey, nowMs)
            _diagnostics.value = _diagnostics.value.copy(
                droppedInvalidSignature = _diagnostics.value.droppedInvalidSignature + 1,
            )
            onLog("DROP invalid sig id=${wire.id.take(8)} from=${fromPeerId.take(8)}")
            return false
        }

        // 2. Dedupe check by message id.
        val existing = store.getMessageById(wire.id)
        if (existing != null) {
            _diagnostics.value = _diagnostics.value.copy(
                droppedDuplicate = _diagnostics.value.droppedDuplicate + 1,
            )
            return false
        }

        // 3. Replay / clock skew check.
        if (!replayGuard.isTimestampAcceptable(wire.createdAt, nowMs) || wire.expiresAt < nowMs) {
            _diagnostics.value = _diagnostics.value.copy(
                droppedReplay = _diagnostics.value.droppedReplay + 1,
            )
            onLog("DROP stale/replay id=${wire.id.take(8)}")
            return false
        }

        // 4. Rate limit per origin key.
        when (rateLimiter.allow(wire.senderPubKey, nowMs)) {
            is RateLimitDecision.Allowed -> Unit
            is RateLimitDecision.RateLimited,
            is RateLimitDecision.Muted,
            -> {
                _diagnostics.value = _diagnostics.value.copy(
                    droppedRateLimited = _diagnostics.value.droppedRateLimited + 1,
                    mutedKeysCount = rateLimiter.mutedKeysCount(nowMs),
                )
                onLog("DROP rate-limited sender=${CryptoManager.shortIdForPublicKey(wire.senderPubKey)}")
                return false
            }
        }

        // 5. TTL check: drop if hopCount > ttl (remaining hops exhausted before arrival;
        //    note hopCount == ttl is valid to store at final destination, won't forward further).
        if (wire.ttl <= 0 || wire.hopCount > wire.ttl) {
            _diagnostics.value = _diagnostics.value.copy(
                droppedTtlZero = _diagnostics.value.droppedTtlZero + 1,
            )
            onLog("DROP TTL=0 id=${wire.id.take(8)}")
            return false
        }

        store.recordValidMessageFrom(wire.senderPubKey, nowMs)
        val domain = wire.toDomain(fromPeerId, nowMs)
        val endorsements = store.getEndorsementsForMessage(domain.id)
        val corrob = corroborationEngine.evaluate(domain, endorsements, nowMs)
        val reputation = store.getPeerReputation(domain.senderPubKey)
        val enriched = domain.copy(
            confidenceLevel = corrob.confidenceLevel,
            endorsementCount = corrob.distinctEndorsementCount,
            responderVerified = corrob.responderVerified,
            priorityScore = priorityScorer.score(
                domain.copy(
                    confidenceLevel = corrob.confidenceLevel,
                    endorsementCount = corrob.distinctEndorsementCount,
                    responderVerified = corrob.responderVerified,
                ),
                senderReputation = reputation,
                nowMs = nowMs,
            ),
        )
        store.upsertMessage(enriched)
        _diagnostics.value = _diagnostics.value.copy(
            totalMessagesReceived = _diagnostics.value.totalMessagesReceived + 1,
        )
        onLog("STORED ${enriched.type.name} id=${enriched.id.take(8)} hops=${enriched.hopCount} path=${enriched.hopPath}")
        return true
    }

    private suspend fun processIncomingEndorsement(record: EndorsementRecord, nowMs: Long) {
        val canonical = CanonicalSerializer.serializeEndorsementForSigning(
            id = record.id,
            messageId = record.messageId,
            endorserPubKey = record.endorserPubKey,
            isResponder = record.isResponder,
            lat = record.lat,
            lon = record.lon,
            createdAt = record.createdAt,
        )
        if (!cryptoManager.verify(canonical, record.signature, record.endorserPubKey)) {
            return
        }
        val trustedResponder = responderRegistry.isTrustedResponder(record.endorserPubKey, nowMs)
        val sanitized = record.copy(isResponder = trustedResponder)
        if (store.insertEndorsement(sanitized)) {
            val msg = store.getMessageById(sanitized.messageId) ?: return
            recomputeMessageCorroborationAndScore(msg, nowMs)
        }
    }

    private suspend fun recomputeMessageCorroborationAndScore(msg: MeshMessage, nowMs: Long) {
        val endorsements = store.getEndorsementsForMessage(msg.id)
        val corrob = corroborationEngine.evaluate(msg, endorsements, nowMs)
        val reputation = store.getPeerReputation(msg.senderPubKey)
        val newScore = priorityScorer.score(
            msg.copy(
                confidenceLevel = corrob.confidenceLevel,
                endorsementCount = corrob.distinctEndorsementCount,
                responderVerified = corrob.responderVerified,
            ),
            senderReputation = reputation,
            nowMs = nowMs,
        )
        store.updateMessageStatus(
            id = msg.id,
            confidenceLevel = corrob.confidenceLevel,
            endorsementCount = corrob.distinctEndorsementCount,
            responderVerified = corrob.responderVerified,
            priorityScore = newScore,
        )
    }

    private suspend fun enforceRetentionAndExpiry(nowMs: Long) {
        store.expireOldMessages(nowMs)
        val all = store.getAllMessages()
        if (all.size > maxStoredMessages) {
            val toEvict = priorityScorer.selectEvictionIds(all, maxStoredMessages, nowMs)
            store.deleteMessagesByIds(toEvict)
        }
    }

    private suspend fun updateStoredDiagnostics() {
        _diagnostics.value = _diagnostics.value.copy(
            storedMessages = store.countMessages(),
            mutedKeysCount = rateLimiter.mutedKeysCount(nowProvider()),
        )
    }

    private fun encodeFrame(frame: GossipFrame): ByteArray =
        json.encodeToString(frame).toByteArray(StandardCharsets.UTF_8)

    private fun decodeFrame(bytes: ByteArray): GossipFrame? = try {
        json.decodeFromString<GossipFrame>(String(bytes, StandardCharsets.UTF_8))
    } catch (_: Exception) {
        null
    }

    companion object {
        const val DEFAULT_RESYNC_INTERVAL_MS = 12_000L
        const val DEFAULT_MAX_STORED_MESSAGES = 500
        const val DEFAULT_MAX_BYTES_PER_ROUND = 32_768
    }
}
