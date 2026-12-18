package io.github.freewebmovement.zz.ui.content.user

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.ui.common.Divider
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.StatusDot
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.OnlineGreen
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import rs.zz.coin.FwmcApi

private data class PeerConn(
    val nodeId: String,
    val walletAddr: String,
    val ip: String,
    val allIps: List<String>,
    val inboundRemotePort: Int,
    val inboundLocalPort: Int,
    val outboundRemotePort: Int,
    val outboundLocalPort: Int,
    val connected: Boolean,
) {
    val bidirectional: Boolean get() = connected
}

/** 按对端节点聚合后的一条连接记录。 */
private data class ConnRow(
    val nodeId: String,
    val walletAddr: String,
    val ip: String,
    val allIps: List<String>,
    val outboundLocal: String,
    val outboundRemote: String,
    val inboundLocal: String,
    val inboundRemote: String,
    val bidirectional: Boolean,
)

private const val PAGE_SIZE = 20

@Composable
fun ConnectionsScreen(onBack: () -> Unit = {}, onChat: (String, String) -> Unit = { _, _ -> }) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val ctx = LocalContext.current
    var rows by remember { mutableStateOf<List<ConnRow>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(0) }
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errMsg by remember { mutableStateOf("") }
    val toggleExpand = { id: String ->
        expandedIds = if (id in expandedIds) expandedIds - id else expandedIds + id
    }

    LaunchedEffect(Unit) {
        while (true) {
            runCatching {
                val obj = JSONObject(FwmcApi.getConnections())
                if (obj.optBoolean("success", false)) {
                    errMsg = ""
                    val peers = parsePeers(obj.optJSONArray("peers"))
                    // 只展示实际存在连接（连出或连入）的节点；仅有发现记录、
                    // 没有任何端口对的节点不显示。
                    rows = mergeByNode(peers).filter {
                        it.outboundRemote.isNotEmpty() || it.inboundRemote.isNotEmpty()
                    }
                } else {
                    errMsg = obj.optString("error", s.connections.loadFailed)
                }
            }
            delay(5000)
        }
    }

    val chatAll = { addr: String ->
        if (addr.isNotEmpty()) onChat(addr, "")
    }
    val copyText = { text: String ->
        if (text.isNotEmpty()) {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
            android.widget.Toast.makeText(ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val totalPages = maxOf(1, (rows.size + PAGE_SIZE - 1) / PAGE_SIZE)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    val pageItems = rows.drop(safePage * PAGE_SIZE).take(PAGE_SIZE)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(CardBg)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.common.back)
            }
            Text(s.connections.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }

        val okCount = rows.count { row ->
            val hasLink = row.outboundRemote.isNotEmpty() || row.inboundRemote.isNotEmpty()
            hasLink && (if (isPublicPeer(row)) row.bidirectional else true)
        }
        SectionCard(title = s.connections.p2pConnections.format(rows.size)) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.connections.outbound, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                    Text(s.connections.localOutbound, fontSize = 9.sp, color = TextMuted)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.connections.inbound, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                    Text(s.connections.localListen, fontSize = 9.sp, color = TextMuted)
                }
                Text(s.connections.status, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
            }
            Divider()

            if (pageItems.isEmpty()) {
                Text(
                    if (errMsg.isNotEmpty()) errMsg else s.connections.none,
                    fontSize = 13.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                pageItems.forEach { row ->
                    val expanded = expandedIds.contains(row.nodeId)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clickable { toggleExpand(row.nodeId) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (row.outboundRemote.isNotEmpty()) {
                                    MonoText(text = "${row.outboundLocal} → ${row.outboundRemote}", fontSize = 9, color = TextPrimary)
                                } else {
                                    MonoText(text = "—", fontSize = 9, color = TextMuted)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                if (row.inboundRemote.isNotEmpty()) {
                                    MonoText(text = "${row.inboundLocal} ← ${row.inboundRemote}", fontSize = 9, color = TextPrimary)
                                } else {
                                    MonoText(text = "—", fontSize = 9, color = TextMuted)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val hasLink = row.outboundRemote.isNotEmpty() || row.inboundRemote.isNotEmpty()
                                val external = isPublicPeer(row)
                                // 内网节点单连接也在线；公网节点必须双向才算在线。
                                val online = hasLink && (if (external) row.bidirectional else true)
                                StatusDot(active = online)
                                Text(
                                    when {
                                        row.bidirectional -> s.connections.bidirectional
                                        online -> s.connections.onlineUnidirectional
                                        else -> s.connections.unidirectional
                                    },
                                    fontSize = 10.sp,
                                    color = if (online) OnlineGreen else TextMuted,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                if (row.nodeId.isNotEmpty()) {
                                    IconButton(onClick = { chatAll(row.walletAddr) }) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = s.connections.chat,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                        val fullAddr = row.walletAddr.ifEmpty { row.nodeId }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                        as android.content.ClipboardManager
                                    cm.setPrimaryClip(
                                        android.content.ClipData.newPlainText("address", fullAddr)
                                    )
                                    android.widget.Toast.makeText(
                                        ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoText(
                                text = fullAddr,
                                fontSize = 9,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = s.common.copy,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        if (row.ip.isNotEmpty()) {
                            Text(
                                text = row.ip,
                                fontSize = 9.sp,
                                color = TextSecondary,
                                modifier = Modifier
                                    .padding(bottom = 2.dp)
                                    .clickable { copyText(row.ip) },
                            )
                        }
                        if (expanded && row.allIps.size > 1) {
                            Text(
                                text = s.connections.allIps,
                                fontSize = 9.sp,
                                color = TextMuted,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                            row.allIps.forEach { addr ->
                                Text(
                                    text = addr,
                                    fontSize = 9.sp,
                                    color = TextSecondary,
                                    modifier = Modifier
                                        .padding(start = 8.dp, bottom = 1.dp)
                                        .clickable { copyText(addr) },
                                )
                            }
                        } else if (row.allIps.size > 1) {
                            Text(
                                text = "${s.connections.allIps} (${row.allIps.size})",
                                fontSize = 9.sp,
                                color = TextMuted,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }
                }
            }

            if (rows.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(s.connections.connectedCount.format(okCount), fontSize = 12.sp, color = OnlineGreen)
                }
            }

            if (totalPages > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (safePage > 0) s.connections.prev else "          ",
                        fontSize = 13.sp,
                        color = if (safePage > 0) MaterialTheme.colorScheme.primary else TextMuted,
                        modifier = Modifier.clickable(enabled = safePage > 0) { currentPage = safePage - 1 },
                    )
                    Text("  ${safePage + 1} / $totalPages  ", fontSize = 12.sp, color = TextMuted)
                    Text(
                        text = if (safePage < totalPages - 1) s.connections.next else "          ",
                        fontSize = 13.sp,
                        color = if (safePage < totalPages - 1) MaterialTheme.colorScheme.primary else TextMuted,
                        modifier = Modifier.clickable(enabled = safePage < totalPages - 1) { currentPage = safePage + 1 },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun parsePeers(arr: JSONArray?): List<PeerConn> {
    arr ?: return emptyList()
    val list = mutableListOf<PeerConn>()
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val nodeId = o.optString("node_id", "")
        if (nodeId.isEmpty()) continue
        val walletAddr = o.optString("wallet_addr", "").ifEmpty { nodeId }
        val allIps = mutableListOf<String>()
        o.optJSONArray("all_ips")?.let { a ->
            for (j in 0 until a.length()) allIps.add(a.getString(j))
        }
        val inbound = o.optJSONObject("inbound")
        val outbound = o.optJSONObject("outbound")
        list.add(
            PeerConn(
                nodeId = nodeId,
                walletAddr = walletAddr,
                ip = o.optString("ip", ""),
                allIps = allIps,
                inboundRemotePort = inbound?.optInt("remotePort", 0) ?: 0,
                inboundLocalPort = inbound?.optInt("localPort", 0) ?: 0,
                outboundRemotePort = outbound?.optInt("remotePort", 0) ?: 0,
                outboundLocalPort = outbound?.optInt("localPort", 0) ?: 0,
                connected = o.optBoolean("connected", false),
            ),
        )
    }
    return list
}

/**
 * 按 `node_id` 合并为一行：相同 id 的记录视为同一个节点。
 *
 * 节点身份是 `node_id`（服务对服务），IP 只是到达该节点的传输路径，
 * 因此同一个 id 的多条记录（多个 IP / 多条端口对）必须收敛成一行，
 * IP 汇总进 [ConnRow.allIps] 供详情展开显示。
 * `connected` 取或（任一方向端口对存在即该方向已建立）。
 */
private fun mergeByNode(peers: List<PeerConn>): List<ConnRow> {
    val merged = linkedMapOf<String, ConnRow>()
    val acc = linkedMapOf<String, MutableList<String>>()
    for (p in peers) {
        val existing = merged[p.nodeId]
        val ips = acc.getOrPut(p.nodeId) { mutableListOf() }
        // ip 优先（fwmc 已按公网优先排序），随后补齐 all_ips 其余地址
        if (p.ip.isNotEmpty() && !ips.contains(p.ip)) ips.add(p.ip)
        for (a in p.allIps) if (a.isNotEmpty() && !ips.contains(a)) ips.add(a)
        merged[p.nodeId] = if (existing == null) {
            p.toConnRow()
        } else {
            existing.copy(
                ip = p.ip.ifEmpty { existing.ip },
                outboundLocal = existing.outboundLocal.ifEmpty { p.outboundLocalPort.takeIf { it > 0 }?.toString().orEmpty() },
                outboundRemote = existing.outboundRemote.ifEmpty { p.outboundRemotePort.takeIf { it > 0 }?.toString().orEmpty() },
                inboundLocal = existing.inboundLocal.ifEmpty { p.inboundLocalPort.takeIf { it > 0 }?.toString().orEmpty() },
                inboundRemote = existing.inboundRemote.ifEmpty { p.inboundRemotePort.takeIf { it > 0 }?.toString().orEmpty() },
                bidirectional = existing.bidirectional || p.connected,
            )
        }
    }
    return merged.map { (id, row) -> row.copy(allIps = acc.getValue(id)) }
}

/** 把统一 `peers` 记录转为展示行：端口对 + ip + connected 状态。 */
private fun PeerConn.toConnRow(): ConnRow = ConnRow(
    nodeId = nodeId,
    walletAddr = walletAddr,
    ip = ip,
    allIps = allIps,
    outboundLocal = if (outboundLocalPort > 0) outboundLocalPort.toString() else "",
    outboundRemote = if (outboundRemotePort > 0) outboundRemotePort.toString() else "",
    inboundLocal = if (inboundLocalPort > 0) inboundLocalPort.toString() else "",
    inboundRemote = if (inboundRemotePort > 0) inboundRemotePort.toString() else "",
    bidirectional = connected,
)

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

private fun isPublicPeer(row: ConnRow): Boolean =
    isPublicHost(row.ip) || row.allIps.any { isPublicHost(it) }

private fun shortAddr(addr: String, keep: Int = 14): String =
    if (addr.length <= keep * 2) addr else addr.take(keep) + ".." + addr.takeLast(6)

/** 短地址作为聊天会话显示名。 */
private fun shortName(addr: String): String = shortAddr(addr, 8)

