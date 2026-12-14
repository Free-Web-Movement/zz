package io.github.freewebmovement.android.noui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * 跨节点公开资料（昵称 + Base64 头像）同步：
 * - 本机资料以 Base64 data URI 随 profile 推送到所连接的父节点；
 * - 读取远端资料时从父节点 /api/profile 拉取并解码后的 data URI 返回。
 */
object ProfileSync {
    private data class Entry(val at: Long, val name: String, val avatar: String)
    private val cache = ConcurrentHashMap<String, Entry>()
    @Volatile private var lastPushFingerprint: String = ""
    @Volatile private var lastPushAt: Long = 0L
    private const val CACHE_TTL_MS = 2000L

    private fun normalizeAvatar(raw: String): String {
        val a = raw.trim()
        if (a.isEmpty()) return ""
        if (a.startsWith("data:image")) return a
        if (a.length > 64 && a.matches(Regex("^[A-Za-z0-9+/=\\s]+$"))) {
            return "data:image/jpeg;base64,$a"
        }
        return ""
    }

    private fun parseProfile(raw: String): Pair<String, String>? {
        val o = JSONObject(raw).optJSONObject("profile") ?: return null
        val name = o.optString("nickname").ifEmpty { o.optString("name") }
        val avatar = normalizeAvatar(o.optString("avatar_path"))
        if (name.isEmpty() && avatar.isEmpty()) return null
        return name to avatar
    }

    suspend fun parentBase(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject(FwmcApi.getConnections())
            val peers = obj.optJSONArray("peers") ?: return@runCatching null
            for (i in 0 until peers.length()) {
                val p = peers.optJSONObject(i) ?: continue
                val hasLink = p.optBoolean("connected", false) ||
                    p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                val ip = p.optString("ip")
                if (hasLink && ip.isNotEmpty() && ip != "127.0.0.1:20260") return@runCatching ip
            }
            null
        }.getOrNull()
    }

    suspend fun fetchServerProfile(base: String, address: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(address, "UTF-8")
                conn = (URL("http://$base/api/profile?address=$encoded").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 4000
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseProfile(body)
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    /**
     * 所有地址（包括自己）的头像与昵称都通过 API 获取并更新：
     * 优先从父节点 GET /api/profile?address= 取 Base64 data URI 资料，
     * 缺失时再用本地节点 API 补齐。
     */
    suspend fun resolve(address: String, force: Boolean = false): Pair<String, String>? {
        if (address.isEmpty()) return null
        val now = System.currentTimeMillis()
        if (!force) {
            val e = cache[address]
            if (e != null && now - e.at <= CACHE_TTL_MS) return e.name to e.avatar
        }
        var name = ""
        var avatar = ""
        val base = parentBase()
        if (!base.isNullOrEmpty()) {
            val remote = fetchServerProfile(base, address)
            if (remote != null) {
                name = remote.first
                avatar = remote.second
            }
        }
        if (name.isEmpty() || avatar.isEmpty()) {
            val local = runCatching { parseProfile(FwmcApi.getProfile(address)) }.getOrNull()
            if (local != null) {
                if (name.isEmpty()) name = local.first
                if (avatar.isEmpty()) avatar = local.second
            }
        }
        if (name.isEmpty() && avatar.isEmpty()) return null
        cache[address] = Entry(now, name, avatar)
        return name to avatar
    }

    suspend fun refresh(address: String): Pair<String, String>? = resolve(address, force = true)

    /** 把当前账号资料（含 Base64 头像）推送到父节点；资料变化或间隔超过 30s 才发。 */
    suspend fun pushSelfProfile(force: Boolean = false) {
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = JSONObject(FwmcApi.getProfile("")).optJSONObject("profile") ?: return@runCatching
                val name = raw.optString("nickname").ifEmpty { raw.optString("name") }
                val avatar = normalizeAvatar(raw.optString("avatar_path"))
                if (avatar.isNotEmpty()) raw.put("avatar_path", avatar)
                val fp = name + "|" + avatar.length + "|" + avatar.hashCode()
                val now = System.currentTimeMillis()
                if (!force && fp == lastPushFingerprint && now - lastPushAt < 30_000L) return@runCatching
                val base = parentBase() ?: return@runCatching
                val self = JSONObject(FwmcApi.getData()).optString("my_address")
                if (self.isEmpty()) return@runCatching
                val encoded = URLEncoder.encode(self, "UTF-8")
                postJson("http://$base/api/profile?address=$encoded", raw.toString().toByteArray())
                lastPushFingerprint = fp
                lastPushAt = now
            }
        }
    }

    private fun postJson(url: String, body: ByteArray) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 6000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(body) }
            conn.responseCode
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
    }
}
