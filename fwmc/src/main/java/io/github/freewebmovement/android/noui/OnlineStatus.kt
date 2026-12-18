package io.github.freewebmovement.android.noui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import java.net.HttpURLConnection
import java.net.URL

/**
 * 节点在线状态：除本地直连外，还合并父节点/公网 seed 的全网见证链在线状态。
 * 内网/NAT 节点往往只有一个入站或出站连接（不是双向），但仍应显示为在线。
 */
object OnlineStatus {
    @Volatile private var cached: Set<String> = emptySet()
    @Volatile private var cachedAt: Long = 0L
    private const val TTL_MS = 3000L

    private fun isPublicHost(raw: String): Boolean {
        if (raw.isBlank()) return false
        val host = raw.trim().removePrefix("[").substringBeforeLast("]")
            .let { if (it.count { c -> c == ':' } == 1) it.substringBefore(':') else it }
        if (host.isBlank()) return false
        if (host.contains(':')) {
            val v = host.lowercase()
            return v != "::1" && v != "::" && !v.startsWith("fe80") && !v.startsWith("fc") && !v.startsWith("fd")
        }
        val parts = host.split('.')
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        if (a == 10 || a == 127 || a == 0) return false
        if (a == 169 && b == 254) return false
        if (a == 172 && b in 16..31) return false
        if (a == 192 && b == 168) return false
        if (a == 100 && b in 64..127) return false
        return true
    }

    private fun fetchJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3500
            }
            if (conn.responseCode != 200) return null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun onlineAddresses(force: Boolean = false): Set<String> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - cachedAt <= TTL_MS) return@withContext cached
        val out = linkedSetOf<String>()

        // 1) 本地连接：只要存在任一方向连接（包含内网节点的单连接）即在线。
        runCatching {
            val peers = JSONObject(FwmcApi.getConnections()).optJSONArray("peers")
            if (peers != null) {
                for (i in 0 until peers.length()) {
                    val p = peers.optJSONObject(i) ?: continue
                    val addr = p.optString("wallet_addr").ifEmpty { p.optString("node_id") }
                    val ipRaw = p.optString("ip")
                    val allIps = p.optJSONArray("all_ips")
                    val external = isPublicHost(ipRaw) || (0 until (allIps?.length() ?: 0)).any { j ->
                        isPublicHost(allIps?.optString(j).orEmpty())
                    }
                    val anyLink = p.optBoolean("connected", false) ||
                        p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                    // 内网节点单方向连接即在线；公网节点必须双向 connected。
                    val online = if (external) p.optBoolean("connected", false) else anyLink
                    if (online && addr.isNotEmpty()) out.add(addr)
                }
            }
        }

        // 2) 父节点/seed 的见证链：包含未与本机直连的内网节点在线状态。
        val base = runCatching { ProfileSync.parentBase() }.getOrNull()
        if (!base.isNullOrEmpty()) {
            val data = fetchJson("http://$base/api/data")
            val chain = data?.optJSONObject("witness_chain")
            if (chain != null) {
                val keys = chain.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = chain.optJSONObject(k) ?: continue
                    val addr = v.optString("address", k)
                    if (v.optBoolean("is_online", false) || v.optBoolean("is_current", false)) {
                        if (addr.isNotEmpty()) out.add(addr)
                    }
                }
            }
            val nodes = data?.optJSONArray("nodes")
            if (nodes != null) {
                for (i in 0 until nodes.length()) {
                    val n = nodes.optJSONObject(i) ?: continue
                    val addr = n.optString("address")
                    if (n.optBoolean("is_connected", false) && addr.isNotEmpty()) out.add(addr)
                }
            }
        }

        cached = out
        cachedAt = now
        out
    }
}
