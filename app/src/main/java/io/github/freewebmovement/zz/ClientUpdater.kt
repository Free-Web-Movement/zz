package io.github.freewebmovement.zz

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import io.github.freewebmovement.android.noui.ProfileSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object ClientUpdater {
    private const val UPDATE_DIR = "update"

    private suspend fun fetchJson(url: String): JSONObject? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun download(url: String, target: File): Boolean {
        var conn: HttpURLConnection? = null
        val tmp = File(target.parentFile, target.name + ".tmp")
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 60000
            }
            if (conn.responseCode != 200) return false
            conn.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        } catch (_: Exception) {
            tmp.delete()
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun install(context: Context, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                context.getString(R.string.update_install_permission),
                Toast.LENGTH_LONG,
            ).show()
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apk,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Toast.makeText(
                context,
                context.getString(R.string.update_install),
                Toast.LENGTH_LONG,
            ).show()
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.update_failed), Toast.LENGTH_LONG).show()
        }
    }

    private fun seedBases(context: Context): List<String> {
        val file = File(File(context.filesDir, "fwmc"), "seeds.txt")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
        }.getOrDefault(emptyList())
    }

    /** 检查已连接节点/种子服务器提供的客户端版本；版本过低时下载并拉起安装。 */
    suspend fun checkAndInstall(context: Context) {
        val bases = withContext(Dispatchers.IO) {
            val out = mutableListOf<String>()
            var found: String? = null
            repeat(5) {
                found = runCatching { ProfileSync.parentBase() }.getOrNull()
                if (!found.isNullOrEmpty()) return@repeat
                delay(3000)
            }
            if (!found.isNullOrEmpty()) out.add(found)
            for (s in seedBases(context)) {
                if (!out.contains(s)) out.add(s)
            }
            out
        }
        if (bases.isEmpty()) return

        var base = ""
        var manifest: JSONObject? = null
        var remoteCode = 0L
        for (candidate in bases) {
            val m = fetchJson("http://$candidate/api/client/version") ?: continue
            if (!m.optBoolean("success", false)) continue
            val code = m.optLong("version_code", 0L)
            if (code > BuildConfig.VERSION_CODE.toLong()) {
                base = candidate
                manifest = m
                remoteCode = code
                break
            }
        }
        if (base.isEmpty() || manifest == null) return
        val expectedSha = manifest.optString("sha256", "").lowercase()
        val expectedSize = manifest.optLong("size", 0L)
        val downloadPath = manifest.optString("download", "/api/client/apk")
        val url = if (downloadPath.startsWith("http")) downloadPath else "http://$base$downloadPath"

        val dir = File(context.filesDir, UPDATE_DIR).apply { mkdirs() }
        val apk = File(dir, "zz-$remoteCode.apk")
        val ready = withContext(Dispatchers.IO) {
            if (apk.exists() &&
                (expectedSize <= 0L || apk.length() == expectedSize) &&
                (expectedSha.isEmpty() || sha256(apk) == expectedSha)
            ) {
                true
            } else {
                download(url, apk) &&
                    (expectedSize <= 0L || apk.length() == expectedSize) &&
                    (expectedSha.isEmpty() || sha256(apk) == expectedSha)
            }
        }
        if (!ready) {
            Toast.makeText(context, context.getString(R.string.update_failed), Toast.LENGTH_SHORT).show()
            return
        }
        withContext(Dispatchers.Main) { install(context, apk) }
    }
}
