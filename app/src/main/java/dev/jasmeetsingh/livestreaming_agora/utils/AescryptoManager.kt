package dev.jasmeetsingh.livestreaming_agora.utils

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AESCryptoManager @Inject constructor() {

    companion object {
        private const val ALGORITHM = "AES/CBC/PKCS5Padding"
        private const val KEY_ALGORITHM = "AES"
        private const val KEY_DERIVATION = "PBKDF2WithHmacSHA256"
        private const val KEY_LENGTH = 256
        private const val IV_LENGTH = 16
        private const val SALT_LENGTH = 16
        private const val ITERATION_COUNT = 65536

        // In production, store this securely (e.g., Android Keystore backed)
        // This is a passphrase used to derive the AES key
        private const val SECRET_PASSPHRASE = "LiveStreamPro_2024_SecureKey!"
    }

    /**
     * Derives AES-256 key from passphrase using PBKDF2
     */
    private fun deriveKey(salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance(KEY_DERIVATION)
        val spec = PBEKeySpec(
            SECRET_PASSPHRASE.toCharArray(),
            salt,
            ITERATION_COUNT,
            KEY_LENGTH
        )
        val secretKey = factory.generateSecret(spec)
        return SecretKeySpec(secretKey.encoded, KEY_ALGORITHM)
    }

    /**
     * Encrypts a file using AES-256-CBC
     * File format: [16 bytes salt][16 bytes IV][encrypted data]
     */
    fun encryptFile(inputFile: File, outputFile: File) {
        val random = SecureRandom()

        // Generate random salt and IV
        val salt = ByteArray(SALT_LENGTH).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }

        val key = deriveKey(salt)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(iv))

        FileOutputStream(outputFile).use { fos ->
            // Write salt and IV first
            fos.write(salt)
            fos.write(iv)

            // Encrypt and write data
            CipherOutputStream(fos, cipher).use { cos ->
                FileInputStream(inputFile).use { fis ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (fis.read(buffer).also { bytesRead = it } != -1) {
                        cos.write(buffer, 0, bytesRead)
                    }
                }
            }
        }
    }

    /**
     * Returns a CipherInputStream that decrypts on-the-fly
     * Used by Media3 DataSource for streaming decryption
     */
    fun getDecryptStream(encryptedFile: File): CipherInputStream {
        val fis = FileInputStream(encryptedFile)

        // Read salt and IV from file header
        val salt = ByteArray(SALT_LENGTH)
        val iv = ByteArray(IV_LENGTH)
        fis.read(salt)
        fis.read(iv)

        val key = deriveKey(salt)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))

        return CipherInputStream(fis, cipher)
    }

    /**
     * Decrypts entire file to a temp file (fallback for non-streaming playback)
     */
    fun decryptToFile(encryptedFile: File, outputFile: File) {
        getDecryptStream(encryptedFile).use { cis ->
            FileOutputStream(outputFile).use { fos ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (cis.read(buffer).also { bytesRead = it } != -1) {
                    fos.write(buffer, 0, bytesRead)
                }
            }
        }
    }
}