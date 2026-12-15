package io.github.ahmadrahahleh91.authx.appauth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import io.github.ahmadrahahleh91.authx.*
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** App-private, non-backed-up file encrypted using a non-exportable Android Keystore key. */
internal class AndroidSessionVault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "authx-session-v1.enc"))
    private val alias = "authx-session-v1"
    private val aad = "authx-session-v1".toByteArray(Charsets.UTF_8)
    internal class Record(val descriptor: String, val state: String)
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    internal fun read(): Record? = safe {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@safe null
        val bytes = file.readFully()
        check(bytes.size in 30..4_000_000 && bytes[0] == 1.toByte())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
        cipher.updateAAD(aad)
        val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(13, bytes.size)), Charsets.UTF_8))
        Record(json.getString("config"), json.getString("state"))
    }
    internal fun write(descriptor: String, state: String): Unit = safe {
        val json = JSONObject().put("config", descriptor).put("state", state).toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true)); cipher.updateAAD(aad)
        check(cipher.iv.size == 12)
        val data = byteArrayOf(1) + cipher.iv + cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        check(data.size <= 4_000_000)
        val stream = file.startWrite()
        try { stream.write(data); file.finishWrite(stream) } catch (e: Exception) { file.failWrite(stream); throw e }
    }
    internal fun clear(): Unit = safe {
        // Destroy the key as well, so an undeleted ciphertext is not restorable.
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(alias)) store.deleteEntry(alias)
        file.delete()
        check(!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists())
    }
    private inline fun <T> safe(block: () -> T): T = try { block() } catch (_: Exception) { throw AuthException(AuthErrorCode.STORAGE_FAILED) }
}
