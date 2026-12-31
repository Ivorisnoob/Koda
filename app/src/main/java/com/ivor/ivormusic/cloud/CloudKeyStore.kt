package com.ivor.ivormusic.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.ivor.ivormusic.util.KLog
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Where a profile's Koda Cloud keys file is kept: encrypted with an AES key
 * that lives in the Android Keystore and never leaves it, in the app's private
 * files. The keys file holds the device's signing and sealing keys and the
 * account's secrets (koda-cloud `client/README.md`), so it is the one Koda
 * Cloud file that is never in a backup: `cloud/` is excluded from both backup
 * rule sets, and a restored device joins again rather than wearing another
 * device's identity.
 */
internal class CloudKeyStore(context: Context, profileId: String) {
    private val file = File(CloudFiles.folder(context, profileId), "keys.bin")

    fun read(): String? {
        if (!file.exists()) return null
        return try {
            val data = file.readBytes()
            val ivLength = data[0].toInt()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 1, ivLength))
            String(cipher.doFinal(data, 1 + ivLength, data.size - 1 - ivLength))
        } catch (e: Exception) {
            KLog.e(TAG, "Koda Cloud keys didn't open", e)
            null
        }
    }

    fun save(keys: String) {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = cipher.iv
            val sealed = cipher.doFinal(keys.toByteArray())
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "keys.bin.tmp")
            temp.writeBytes(byteArrayOf(iv.size.toByte()) + iv + sealed)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (e: Exception) {
            KLog.e(TAG, "Koda Cloud keys weren't saved", e)
        }
    }

    fun delete() {
        file.delete()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "KodaCloud"
        const val ALIAS = "koda_cloud_keys"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** A profile's Koda Cloud files: keys (sealed), the client's state, the mirror and the history. */
internal object CloudFiles {
    fun folder(context: Context, profileId: String): File =
        File(context.applicationContext.filesDir, "cloud/$profileId")

    /** Whether [profileId] is in a Koda Cloud account here, open or not: its keys are what says so. */
    fun hasAccount(context: Context, profileId: String): Boolean =
        profileId.isNotEmpty() && File(folder(context, profileId), "keys.bin").exists()
}
