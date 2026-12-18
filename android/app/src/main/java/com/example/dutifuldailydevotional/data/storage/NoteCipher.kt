package com.example.dutifuldailydevotional.data.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EncryptedPayload(val ciphertext: ByteArray, val iv: ByteArray) {
    override fun equals(other: Any?): Boolean = other is EncryptedPayload &&
        ciphertext.contentEquals(other.ciphertext) && iv.contentEquals(other.iv)

    override fun hashCode(): Int = 31 * ciphertext.contentHashCode() + iv.contentHashCode()

    override fun toString(): String = "EncryptedPayload(redacted)"
}

interface NoteCipher {
    fun encrypt(plaintext: String, associatedData: String = ""): EncryptedPayload
    fun decrypt(payload: EncryptedPayload, associatedData: String = ""): String
    fun resetKey() {}
}

class AndroidKeyStoreCipher(private val keyAlias: String = DEFAULT_ALIAS) : NoteCipher {
    private companion object {
        const val DEFAULT_ALIAS = "dutiful.journal.v1"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    private val lock = Any()

    @Volatile
    private var cachedKey: SecretKey? = null

    private fun getOrCreateKey(): SecretKey {
        cachedKey?.let { return it }
        return synchronized(lock) {
            cachedKey?.let { return@synchronized it }
            val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
            val existing = store.getKey(keyAlias, null) as? SecretKey
            val resolved = existing ?: KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, PROVIDER,
            ).apply {
                init(
                    KeyGenParameterSpec.Builder(
                        keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setKeySize(256)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
            }.generateKey()
            cachedKey = resolved
            resolved
        }
    }

    override fun encrypt(plaintext: String, associatedData: String): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        if (associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        }
        return EncryptedPayload(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), cipher.iv)
    }

    override fun decrypt(payload: EncryptedPayload, associatedData: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, payload.iv))
        if (associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        }
        return cipher.doFinal(payload.ciphertext).toString(Charsets.UTF_8)
    }

    override fun resetKey() {
        synchronized(lock) {
            val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
            if (store.containsAlias(keyAlias)) {
                store.deleteEntry(keyAlias)
            }
            cachedKey = null
        }
    }
}
