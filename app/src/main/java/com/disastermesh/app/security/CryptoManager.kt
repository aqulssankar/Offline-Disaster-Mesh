package com.disastermesh.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/**
 * Pure JVM Ed25519 cryptographic identity and signature engine using BouncyCastle.
 * Works identically on Android API 26+ (no native .so packaging issues) and JVM unit tests.
 */
data class MeshKeyPair(
    val privateKeySeed: ByteArray,
    val publicKeyBytes: ByteArray,
) {
    val publicKeyBase64: String
        get() = Base64.getEncoder().encodeToString(publicKeyBytes)

    val shortId: String
        get() {
            val digest = MessageDigest.getInstance("SHA-256").digest(publicKeyBytes)
            return digest.take(4).joinToString("") { "%02X".format(it) }
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshKeyPair) return false
        return privateKeySeed.contentEquals(other.privateKeySeed) &&
            publicKeyBytes.contentEquals(other.publicKeyBytes)
    }

    override fun hashCode(): Int {
        var result = privateKeySeed.contentHashCode()
        result = 31 * result + publicKeyBytes.contentHashCode()
        return result
    }
}

interface KeyStorage {
    fun loadPrivateSeed(): ByteArray?
    fun savePrivateSeed(seed: ByteArray)
}

class InMemoryKeyStorage : KeyStorage {
    private var seed: ByteArray? = null
    override fun loadPrivateSeed(): ByteArray? = seed?.copyOf()
    override fun savePrivateSeed(seed: ByteArray) {
        this.seed = seed.copyOf()
    }
}

class CryptoManager(
    private val keyStorage: KeyStorage = InMemoryKeyStorage(),
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    private var cachedKeyPair: MeshKeyPair? = null

    @Synchronized
    fun getOrCreateIdentity(): MeshKeyPair {
        cachedKeyPair?.let { return it }
        val existingSeed = keyStorage.loadPrivateSeed()
        val kp = if (existingSeed != null && existingSeed.size == 32) {
            fromPrivateSeed(existingSeed)
        } else {
            val fresh = generateKeyPair()
            keyStorage.savePrivateSeed(fresh.privateKeySeed)
            fresh
        }
        cachedKeyPair = kp
        return kp
    }

    fun generateKeyPair(): MeshKeyPair {
        val priv = Ed25519PrivateKeyParameters(secureRandom)
        val pub = priv.generatePublicKey()
        return MeshKeyPair(
            privateKeySeed = priv.encoded,
            publicKeyBytes = pub.encoded,
        )
    }

    fun fromPrivateSeed(seed: ByteArray): MeshKeyPair {
        require(seed.size == 32) { "Ed25519 seed must be 32 bytes" }
        val priv = Ed25519PrivateKeyParameters(seed, 0)
        val pub = priv.generatePublicKey()
        return MeshKeyPair(
            privateKeySeed = priv.encoded,
            publicKeyBytes = pub.encoded,
        )
    }

    fun sign(payload: ByteArray, keyPair: MeshKeyPair = getOrCreateIdentity()): String {
        val priv = Ed25519PrivateKeyParameters(keyPair.privateKeySeed, 0)
        val signer = Ed25519Signer()
        signer.init(true, priv)
        signer.update(payload, 0, payload.size)
        return Base64.getEncoder().encodeToString(signer.generateSignature())
    }

    fun verify(payload: ByteArray, signatureBase64: String, publicKeyBase64: String): Boolean {
        return try {
            val pubBytes = Base64.getDecoder().decode(publicKeyBase64)
            val sigBytes = Base64.getDecoder().decode(signatureBase64)
            if (pubBytes.size != 32 || sigBytes.size != 64) return false

            val pub = Ed25519PublicKeyParameters(pubBytes, 0)
            val verifier = Ed25519Signer()
            verifier.init(false, pub)
            verifier.update(payload, 0, payload.size)
            verifier.verifySignature(sigBytes)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        fun shortIdForPublicKey(publicKeyBase64: String): String {
            return try {
                val bytes = Base64.getDecoder().decode(publicKeyBase64)
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                digest.take(4).joinToString("") { "%02X".format(it) }
            } catch (_: Exception) {
                publicKeyBase64.take(8)
            }
        }
    }
}
