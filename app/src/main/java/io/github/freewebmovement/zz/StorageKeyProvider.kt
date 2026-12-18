package io.github.freewebmovement.zz

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import rs.zz.coin.FwmcApi
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 使用 Android Keystore 保护本地存储主密钥，供 Rust 端对钱包/聊天/资料文件做静态加密。
 * 主密钥随机生成，仅以 Keystore AES-GCM 密文形式保存在 SharedPreferences 中。
 */
object StorageKeyProvider {
    private const val ALIAS = "zz_storage_master_v1"
    private const val PREFS = "zz_secure_prefs"
    private const val KEY_ENC = "storage_key_enc"

    fun install(context: Context) {
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val master: SecretKey = (ks.getKey(ALIAS, null) as? SecretKey) ?: run {
                val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                kg.init(
                    KeyGenParameterSpec.Builder(
                        ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                kg.generateKey()
            }
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val stored = prefs.getString(KEY_ENC, null)
            val dataKey: ByteArray = if (stored != null) {
                val raw = Base64.getDecoder().decode(stored)
                val iv = raw.copyOfRange(0, 12)
                val ct = raw.copyOfRange(12, raw.size)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, iv))
                c.doFinal(ct)
            } else {
                val key = ByteArray(32)
                SecureRandom().nextBytes(key)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.ENCRYPT_MODE, master)
                val iv = c.iv
                val ct = c.doFinal(key)
                prefs.edit().putString(KEY_ENC, Base64.getEncoder().encodeToString(iv + ct)).apply()
                key
            }
            FwmcApi.setStorageKey(dataKey)
        }.onFailure {
            Log.w("StorageKeyProvider", "keystore unavailable; fallback to local key file", it)
        }
    }
}
