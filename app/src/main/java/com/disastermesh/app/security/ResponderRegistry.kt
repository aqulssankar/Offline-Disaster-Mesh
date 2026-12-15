package com.disastermesh.app.security

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ResponderCertificate(
    val responderPubKey: String,
    val responderName: String,
    val agency: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val rootPubKey: String,
    val rootSignature: String,
) {
    fun canonicalBytes(): ByteArray {
        val nameBytes = responderName.toByteArray(StandardCharsets.UTF_8)
        val agencyBytes = agency.toByteArray(StandardCharsets.UTF_8)
        val pubBytes = responderPubKey.toByteArray(StandardCharsets.UTF_8)
        val rootBytes = rootPubKey.toByteArray(StandardCharsets.UTF_8)
        val buffer = ByteBuffer.allocate(4 + pubBytes.size + 4 + nameBytes.size + 4 + agencyBytes.size + 8 + 8 + 4 + rootBytes.size)
        buffer.putInt(pubBytes.size).put(pubBytes)
        buffer.putInt(nameBytes.size).put(nameBytes)
        buffer.putInt(agencyBytes.size).put(agencyBytes)
        buffer.putLong(issuedAt)
        buffer.putLong(expiresAt)
        buffer.putInt(rootBytes.size).put(rootBytes)
        return buffer.array()
    }
}

/**
 * Offline trust anchor for verified emergency responders.
 * Holds pinned authority root public keys and validates responder certificates
 * loaded via QR code or pre-bundled demo registry.
 */
class ResponderRegistry(
    private val cryptoManager: CryptoManager,
    trustedRootPubKeys: Set<String> = emptySet(),
) {
    private val roots = ConcurrentHashMap.newKeySet<String>().apply {
        addAll(trustedRootPubKeys)
    }
    private val verifiedResponders = ConcurrentHashMap<String, ResponderCertificate>()

    private val json = Json { ignoreUnknownKeys = true }

    fun addTrustedRoot(rootPubKey: String) {
        roots += rootPubKey
    }

    fun trustedRoots(): Set<String> = roots.toSet()

    fun issueCertificate(
        rootKeyPair: MeshKeyPair,
        responderPubKey: String,
        responderName: String,
        agency: String,
        issuedAt: Long = System.currentTimeMillis(),
        ttlMs: Long = 7L * 24 * 60 * 60 * 1000L,
    ): ResponderCertificate {
        val unsigned = ResponderCertificate(
            responderPubKey = responderPubKey,
            responderName = responderName,
            agency = agency,
            issuedAt = issuedAt,
            expiresAt = issuedAt + ttlMs,
            rootPubKey = rootKeyPair.publicKeyBase64,
            rootSignature = "",
        )
        val sig = cryptoManager.sign(unsigned.canonicalBytes(), rootKeyPair)
        return unsigned.copy(rootSignature = sig)
    }

    fun registerCertificate(
        cert: ResponderCertificate,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!roots.contains(cert.rootPubKey)) return false
        if (nowMs > cert.expiresAt) return false
        val valid = cryptoManager.verify(
            payload = cert.canonicalBytes(),
            signatureBase64 = cert.rootSignature,
            publicKeyBase64 = cert.rootPubKey,
        )
        if (!valid) return false
        verifiedResponders[cert.responderPubKey] = cert
        return true
    }

    fun encodeQrPayload(cert: ResponderCertificate): String {
        return QR_PREFIX + json.encodeToString(cert)
    }

    fun importQrPayload(rawQr: String, nowMs: Long = System.currentTimeMillis()): Result<ResponderCertificate> {
        return try {
            val trimmed = rawQr.trim()
            val payload = if (trimmed.startsWith(QR_PREFIX)) trimmed.removePrefix(QR_PREFIX) else trimmed
            val cert = json.decodeFromString<ResponderCertificate>(payload)
            if (registerCertificate(cert, nowMs)) {
                Result.success(cert)
            } else {
                Result.failure(IllegalArgumentException("Responder certificate signature, root key, or expiry invalid"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isTrustedResponder(pubKey: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cert = verifiedResponders[pubKey] ?: return false
        return nowMs <= cert.expiresAt
    }

    fun listResponders(): List<ResponderCertificate> = verifiedResponders.values.sortedBy { it.responderName }

    companion object {
        const val QR_PREFIX = "meshcert://"
    }
}
