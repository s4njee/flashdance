package dev.flashdance.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The password in a file, encrypted with a key that never leaves the device's key store. */
class AndroidSecrets(
    context: Context,
) : Secrets {
    private val file = File(context.noBackupFilesDir, "sync")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    override suspend fun get(): String? =
        withContext(Dispatchers.IO) {
            try {
                val (iv, text) = file.readText().split(' ').map { Base64.decode(it, Base64.NO_WRAP) }
                val cipher = Cipher.getInstance(CIPHER)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
                cipher.doFinal(text).decodeToString()
            } catch (_: IOException) {
                null
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IndexOutOfBoundsException) {
                null
            }
        }

    override suspend fun put(secret: String) =
        withContext(Dispatchers.IO) {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val parts = listOf(cipher.iv, cipher.doFinal(secret.encodeToByteArray()))
            file.writeText(parts.joinToString(" ") { Base64.encodeToString(it, Base64.NO_WRAP) })
        }

    override suspend fun remove() {
        withContext(Dispatchers.IO) { file.delete() }
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val NAME = "sync"
        const val CIPHER = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}
