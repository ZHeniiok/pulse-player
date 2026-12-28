package com.pulse.player.recognition

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Opt-in only. No key or token in shared preferences, saved instance state or backups. */
internal class AudDKeyStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "audd.token"))
    private val alias = "pulse.audd"
    private val provider = "AndroidKeyStore"
    private val algorithm = "AES/GCM/NoPadding"

    fun hasToken() = file.baseFile.exists()
    fun forget() = file.delete()

    private fun getKey() = KeyStore.getInstance(provider).run {
        load(null)
        getKey(alias, null) as? SecretKey
    }

    fun read(): String {
        if (!hasToken()) return ""
        return runCatching {
            val data = file.readFully()
            val cipher = Cipher.getInstance(algorithm)
            cipher.init(Cipher.DECRYPT_MODE, requireNotNull(getKey()), GCMParameterSpec(128, data, 0, 12))
            String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun save(token: String): Boolean = runCatching {
        require(token.isNotBlank())
        val key = getKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, provider).run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == 12)
        val bytes = cipher.iv + cipher.doFinal(token.trim().toByteArray())
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        true
    }.getOrDefault(false)
}
