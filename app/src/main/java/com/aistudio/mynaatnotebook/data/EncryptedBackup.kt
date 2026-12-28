package com.aistudio.mynaatnotebook.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Emergency encrypted backup for the app-lock lockout screen.
 *
 * Streams AES-GCM encryption and decryption in 64 KiB chunks so large audio
 * libraries never load the entire backup ZIP into heap memory (B3).
 * Wire format is unchanged: `IV (12 bytes) || ciphertext || GCM tag (16 bytes)`.
 */
@Singleton
class EncryptedBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupManager: BackupManager
) {
    companion object {
        private const val KEY_ALIAS = "naatbook_emergency_key"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12
        private const val AUTH_VALIDITY_SECONDS = 300
        private const val STREAM_BUFFER_SIZE = 64 * 1024
        const val EMERGENCY_EXTENSION = "enc"
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS)
            .setInvalidatedByBiometricEnrollment(false)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    /** Encrypt [plain] as IV || ciphertext (GCM tag appended by the cipher). */
    fun encrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        }
        return iv + cipher.doFinal(plain)
    }

    /** Decrypt an [encrypt] output back to the original bytes. */
    fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > IV_BYTES) { "Emergency file too short" }
        val iv = blob.copyOfRange(0, IV_BYTES)
        val cipherText = blob.copyOfRange(IV_BYTES, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        }
        return cipher.doFinal(cipherText)
    }

    /**
     * Stage a full backup ZIP, stream-encrypt it, and publish it as
     * Download/NaatBook/<fileName>.enc via MediaStore.
     */
    suspend fun exportEncryptedBackup(fileName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "The emergency file needs Android 10 or newer — use Drive sync instead"
                }
                val stagedZip = File(context.cacheDir, "emergency-${UUID.randomUUID()}.zip")
                var pendingUri: Uri? = null
                try {
                    backupManager.exportBackupToFile(stagedZip).getOrThrow()
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            backupManager.appFolderRelativePath
                        )
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                    ) ?: throw IOException("Could not create the emergency file in Downloads")
                    pendingUri = uri

                    val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.ENCRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                    }
                    var plainBytes = 0L
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(iv)
                        CipherOutputStream(out, cipher).use { cipherOut ->
                            FileInputStream(stagedZip).use { input ->
                                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    cipherOut.write(buffer, 0, n)
                                    plainBytes += n
                                }
                            }
                        }
                    } ?: throw IOException("Could not write the emergency file")
                    check(plainBytes > 0L) { "Could not write the emergency file" }

                    context.contentResolver.update(
                        uri,
                        ContentValues().apply {
                            put(MediaStore.Downloads.IS_PENDING, 0)
                        },
                        null,
                        null
                    )
                    pendingUri = null
                    "Download/NaatBook/$fileName"
                } finally {
                    stagedZip.delete()
                    pendingUri?.let { uri ->
                        runCatching { context.contentResolver.delete(uri, null, null) }
                    }
                }
            }
        }

    /**
     * Stream-decrypt a picked .enc emergency file into a temp ZIP in cacheDir.
     * Deletes the partial temp file on any error or authentication failure.
     */
    suspend fun decryptToTempZip(uri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = File(context.cacheDir, "emergency-import-${UUID.randomUUID()}.zip")
                try {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Could not read the emergency file")
                    input.use { stream ->
                        val iv = ByteArray(IV_BYTES)
                        var read = 0
                        while (read < IV_BYTES) {
                            val n = stream.read(iv, read, IV_BYTES - read)
                            if (n < 0) throw IOException("Emergency file too short")
                            read += n
                        }
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                            init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                        }
                        CipherInputStream(stream, cipher).use { cipherIn ->
                            FileOutputStream(temp).use { out ->
                                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                                while (true) {
                                    val n = cipherIn.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                }
                                out.fd.sync()
                            }
                        }
                    }
                    temp
                } catch (t: Throwable) {
                    runCatching { temp.delete() }
                    throw t
                }
            }
        }
}

/** Pure PIN helpers: the PIN itself is never stored, only this salted hash. */
object PinHash {
    fun salt(): String = ByteArray(16)
        .also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }

    fun hash(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun matches(pin: String, salt: String, expectedHash: String): Boolean =
        hash(pin, salt) == expectedHash

    fun isValidPin(pin: String): Boolean =
        pin.length == 4 && pin.all { it.isDigit() }
}

/**
 * Escalating delay after wrong PIN attempts. Pure function, unit-tested.
 */
object LockAttemptPolicy {
    fun delayAfterFailures(failures: Int): Long = when {
        failures < 3 -> 0L
        failures == 3 -> 30_000L
        failures == 4 -> 60_000L
        failures == 5 -> 300_000L
        else -> 900_000L
    }
}

/**
 * Auto-lock decision on returning to the foreground. Pure function, unit-tested.
 */
object AutoLockPolicy {
    fun shouldRelock(
        lockEnabled: Boolean,
        autoLockMinutes: Int,
        backgroundedAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!lockEnabled) return false
        if (autoLockMinutes <= 0) return true
        if (backgroundedAtMs <= 0L) return true
        return nowMs - backgroundedAtMs >= autoLockMinutes * 60_000L
    }
}
