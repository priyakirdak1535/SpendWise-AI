package com.spendwise.ai.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages SQLCipher database passphrase encryption via the Android Keystore.
 *
 * Security Model:
 * 1. Database passphrase is 32 cryptographically random bytes (256-bit).
 * 2. It is NEVER hard-coded in source code or resources.
 * 3. The passphrase is encrypted with AES/GCM/NoPadding using a hardware-backed
 *    key stored in "AndroidKeyStore".
 * 4. Only the cipher-text and 12-byte GCM initialization vector (IV) are written to disk.
 * 5. On data deletion, both the file and the Keystore key are destroyed.
 */
class KeyStoreManager(private val context: Context) {

    companion object {
        private const val KEY_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "SpendWiseMasterKey"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val PASSPHRASE_FILE = "spendwise_db_pass.enc"
        private const val PASSPHRASE_BYTES_LENGTH = 32
    }

    /**
     * Retrieves or generates the SQLCipher database passphrase.
     * Returns the 32-byte raw passphrase as ByteArray.
     */
    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        val file = File(context.filesDir, PASSPHRASE_FILE)
        if (file.exists() && file.length() > GCM_IV_LENGTH) {
            try {
                return decryptPassphrase(file)
            } catch (e: Exception) {
                // If corrupted or Keystore key lost, fail securely rather than proceeding unencrypted
                throw SecurityException("Failed to decrypt database passphrase with Keystore key", e)
            }
        }

        // Generate new random passphrase
        val rawPassphrase = ByteArray(PASSPHRASE_BYTES_LENGTH)
        SecureRandom().nextBytes(rawPassphrase)

        // Encrypt with Keystore key and save
        encryptAndSavePassphrase(rawPassphrase, file)
        return rawPassphrase
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEY_PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            val entry = keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry
            return entry.secretKey
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptAndSavePassphrase(rawPassphrase: ByteArray, file: File) {
        val secretKey = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)

        val iv = cipher.iv
        val encrypted = cipher.doFinal(rawPassphrase)

        FileOutputStream(file).use { fos ->
            fos.write(iv)
            fos.write(encrypted)
            fos.flush()
        }
    }

    private fun decryptPassphrase(file: File): ByteArray {
        val bytes = FileInputStream(file).use { it.readBytes() }
        if (bytes.size <= GCM_IV_LENGTH) {
            throw IllegalStateException("Encrypted passphrase file is truncated.")
        }

        val iv = bytes.copyOfRange(0, GCM_IV_LENGTH)
        val cipherText = bytes.copyOfRange(GCM_IV_LENGTH, bytes.size)

        val secretKey = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)

        return cipher.doFinal(cipherText)
    }

    /**
     * Checks if the Keystore key exists.
     */
    fun isKeyInKeystore(): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(KEY_PROVIDER).apply { load(null) }
            keyStore.containsAlias(KEY_ALIAS)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Physically wipes the encrypted passphrase file and removes Keystore keys.
     */
    @Synchronized
    fun wipe() {
        val file = File(context.filesDir, PASSPHRASE_FILE)
        if (file.exists()) {
            // Overwrite with zeros before deletion
            val len = file.length().toInt()
            if (len > 0) {
                FileOutputStream(file).use { it.write(ByteArray(len)) }
            }
            file.delete()
        }

        try {
            val keyStore = KeyStore.getInstance(KEY_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        } catch (_: Exception) {
        }
    }
}

