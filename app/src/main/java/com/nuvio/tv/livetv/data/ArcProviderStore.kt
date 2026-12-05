package com.nuvio.tv.livetv.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.nuvio.tv.livetv.model.PlaylistSource
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Opt-in local credential storage. AES-GCM with a non-exportable Android Keystore key.
 * The encrypted file is excluded from Android Auto Backup and no credentials are logged.
 * One device-local provider for this preview (not per-profile or cloud synced).
 */
internal class ArcProviderStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "arc_iptv_provider.enc"))
    private val alias = "arc_iptv_provider_v1"

    private fun key(create: Boolean): SecretKey? {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keys.getKey(alias, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    @Synchronized fun write(source: PlaylistSource) {
        val json = JSONObject().put("url", source.url)
            .put("server", source.xtreamServer).put("username", source.xtreamUsername)
            .put("password", source.xtreamPassword)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, requireNotNull(key(true)))
        val bytes = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        require(iv.size == 12)
        val out = file.startWrite()
        try {
            out.write(1)
            out.write(iv)
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) { file.failWrite(out); throw e }
    }

    @Synchronized fun read(): PlaylistSource? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        require(bytes.size >= 29 && bytes[0].toInt() == 1)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, requireNotNull(key(false)),
            GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
        val json = JSONObject(String(cipher.doFinal(bytes, 13, bytes.size - 13), Charsets.UTF_8))
        return PlaylistSource("preview", "IPTV", json.optString("url"),
            xtreamServer = json.optString("server"), xtreamUsername = json.optString("username"),
            xtreamPassword = json.optString("password"))
    }

    @Synchronized fun clear() {
        file.delete()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }
}
