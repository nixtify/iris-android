package org.stypox.dicio.iris.provider

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supplies the AES key. The production key lives in the Android Keystore and can not be exported. */
fun interface SecretKeyProvider { fun key(): SecretKey }

/** Encrypts small secrets (an API key) for SharedPreferences. Never logs, never stores the clear text. */
class SecretStore(private val keys: SecretKeyProvider) {
    fun encrypt(clear: String, context: String? = null): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, keys.key()) }
        context?.let { cipher.updateAAD(it.toByteArray(Charsets.UTF_8)) }
        val data = cipher.doFinal(clear.toByteArray(Charsets.UTF_8))
        return java.util.Base64.getEncoder().encodeToString(cipher.iv + data)
    }

    /** Returns null for missing, tampered or foreign data (for example after the key was lost). */
    fun decrypt(stored: String, context: String? = null): String? = try {
        val raw = java.util.Base64.getDecoder().decode(stored)
        require(raw.size > IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(128, raw, 0, IV_BYTES)) }
        context?.let { cipher.updateAAD(it.toByteArray(Charsets.UTF_8)) }
        String(cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
    } catch (_: Exception) { null }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val ALIAS = "iris-api-keys"

        fun keystore(): SecretStore = SecretStore {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            }.generateKey()
        }
    }
}
