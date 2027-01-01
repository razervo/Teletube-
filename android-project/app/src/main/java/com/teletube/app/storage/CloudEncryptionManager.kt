package com.teletube.app.storage

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional client-side AES-256-GCM envelope encryption for private Telegram Cloud uploads.
 * Envelope format: [MAGIC: 5 bytes "TTENC"] [VERSION: 1 byte = 1] [SALT: 16 bytes] [IV: 12 bytes] [CIPHERTEXT + 128-bit TAG]
 */
object CloudEncryptionManager {

    private val MAGIC = byteArrayOf('T'.code.toByte(), 'T'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val IO_BUFFER_SIZE = 128 * 1024

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || file.length() < MAGIC.size + 1 + SALT_BYTES + IV_BYTES) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(MAGIC.size)
                input.read(header) == MAGIC.size && header.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    fun encryptFile(source: File, destination: File, passphrase: String): Result<File> = runCatching {
        require(source.exists() && source.isFile) { "Source file missing." }
        require(passphrase.length >= 6) { "Encryption passphrase must be at least 6 characters." }
        destination.parentFile?.mkdirs()

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        }

        BufferedOutputStream(FileOutputStream(destination), IO_BUFFER_SIZE).use { rawOut ->
            rawOut.write(MAGIC)
            rawOut.write(byteArrayOf(FORMAT_VERSION))
            rawOut.write(salt)
            rawOut.write(iv)
            CipherOutputStream(rawOut, cipher).use { encOut ->
                BufferedInputStream(FileInputStream(source), IO_BUFFER_SIZE).use { input ->
                    val buf = ByteArray(IO_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        encOut.write(buf, 0, read)
                    }
                }
            }
        }
        destination
    }

    fun decryptFile(encryptedSource: File, destination: File, passphrase: String): Result<File> = runCatching {
        require(encryptedSource.exists() && encryptedSource.isFile) { "Encrypted file missing." }
        require(passphrase.isNotBlank()) { "Enter your encryption passphrase to decrypt this file." }
        destination.parentFile?.mkdirs()

        BufferedInputStream(FileInputStream(encryptedSource), IO_BUFFER_SIZE).use { rawIn ->
            val magic = ByteArray(MAGIC.size)
            require(rawIn.read(magic) == MAGIC.size && magic.contentEquals(MAGIC)) {
                "File is not a valid TeleTube encrypted archive."
            }
            val version = rawIn.read()
            require(version == FORMAT_VERSION.toInt()) { "Unsupported encryption format version." }
            val salt = ByteArray(SALT_BYTES)
            require(rawIn.read(salt) == SALT_BYTES) { "Corrupted encryption header (salt)." }
            val iv = ByteArray(IV_BYTES)
            require(rawIn.read(iv) == IV_BYTES) { "Corrupted encryption header (IV)." }

            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            }

            CipherInputStream(rawIn, cipher).use { decIn ->
                BufferedOutputStream(FileOutputStream(destination), IO_BUFFER_SIZE).use { out ->
                    val buf = ByteArray(IO_BUFFER_SIZE)
                    while (true) {
                        val read = decIn.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                }
            }
        }
        destination
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }
}
