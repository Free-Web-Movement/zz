package io.github.freewebmovement.zz.ui.content.user

import android.content.Context
import android.net.Uri
import android.util.Base64
import java.io.File
import java.security.MessageDigest

private fun ByteArray.toHexDigest(): String =
    MessageDigest.getInstance("MD5").digest(this).joinToString("") { "%02x".format(it) }.take(10)

/** Android 侧头像显示缓存：<filesDir>/avatar_cache/<地址>.jpg，界面用 file:// URI 必定可读。 */
internal object AvatarLocalStore {

    private fun fileFor(ctx: Context, address: String): File {
        val safe = address.replace(Regex("[^A-Za-z0-9]"), "_").ifEmpty { "unknown" }
        return File(File(ctx.filesDir, "avatar_cache").apply { mkdirs() }, "$safe.jpg")
    }

    private fun metaFor(f: File): File = File(f.parentFile, f.name + ".src")

    private fun uriWithKey(f: File, key: String): Uri =
        Uri.fromFile(f).buildUpon().appendQueryParameter("v", key).build()

    /** 本地已缓存头像：直接返回 file URI，不解码不写盘。 */
    fun existingUri(ctx: Context, address: String): Uri? {
        if (address.isEmpty()) return null
        val f = fileFor(ctx, address)
        if (!f.isFile || f.length() <= 0) return null
        val key = runCatching { metaFor(f).readText().trim() }.getOrNull()
        return if (!key.isNullOrEmpty()) uriWithKey(f, key) else Uri.fromFile(f)
    }

    /** 保存 JPEG 字节并返回可显示的本地 URI；内容未变时不重写。 */
    fun saveJpeg(ctx: Context, address: String, jpeg: ByteArray): Uri {
        val f = fileFor(ctx, address)
        val key = jpeg.toHexDigest()
        val old = runCatching { metaFor(f).readText().trim() }.getOrNull()
        if (!(f.isFile && f.length() > 0 && old == key)) {
            f.writeBytes(jpeg)
            runCatching { metaFor(f).writeText(key) }
        }
        return uriWithKey(f, key)
    }

    /** 将资料接口返回的 data:image base64 转成本地文件 URI；相同内容不解码不重写。 */
    fun fromDataUrl(ctx: Context, address: String, dataUrl: String): Uri? {
        val b64 = dataUrl.takeIf { it.startsWith("data:image") }?.substringAfter("base64,", "") ?: return null
        if (b64.isEmpty()) return null
        val f = fileFor(ctx, address)
        val key = b64.length.toString() + "_" + b64.hashCode().toString()
        val old = runCatching { metaFor(f).readText().trim() }.getOrNull()
        if (f.isFile && f.length() > 0 && old == key) return uriWithKey(f, key)
        val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return null
        return runCatching {
            f.writeBytes(bytes)
            metaFor(f).writeText(key)
            uriWithKey(f, key)
        }.getOrNull()
    }
}
