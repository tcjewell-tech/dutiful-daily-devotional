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
    fun encrypt(plaintext: String): EncryptedPayload
    fun decrypt(payload: EncryptedPayload): String
}

class AndroidKeyStoreCipher(private val keyAlias: String = DEFAULT_ALIAS) : NoteCipher {
    private companion object {
        const val DEFAULT_ALIAS = "dutiful.journal.v1"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    private val key: SecretKey by lazy {
        synchronized(AndroidKeyStoreCipher::class.java) {
            val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
            store.getKey(keyAlias, null) as? SecretKey ?: KeyGenerator.getInstance(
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
        }
    }

    override fun encrypt(plaintext: String): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return EncryptedPayload(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), cipher.iv)
    }

    override fun decrypt(payload: EncryptedPayload): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload.iv))
        return cipher.doFinal(payload.ciphertext).toString(Charsets.UTF_8)
    }
}
