package com.disastermesh.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the Ed25519 32-byte private seed using an AES-256-GCM wrapping key
 * hardware-backed by AndroidKeyStore (API 26+), then stores ciphertext + IV
 * in private SharedPreferences.
 */
class KeyStoreKeyStorage(context: Context) : KeyStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadPrivateSeed(): ByteArray? {
        val encoded = prefs.getString(KEY_WRAPPED_SEED, null) ?: return null
        val ivEncoded = prefs.getString(KEY_WRAPPED_IV, null) ?: return null
        return try {
            val secretKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP))
        } catch (_: Exception) {
            null
        }
    }

    override fun savePrivateSeed(seed: ByteArray) {
        val secretKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val ciphertext = cipher.doFinal(seed)
        val iv = cipher.iv

        prefs.edit()
            .putString(KEY_WRAPPED_SEED, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "disaster_mesh_ed25519_wrap_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "disaster_mesh_keystore_prefs"
        private const val KEY_WRAPPED_SEED = "wrapped_ed25519_seed"
        private const val KEY_WRAPPED_IV = "wrapped_ed25519_iv"
    }
}
