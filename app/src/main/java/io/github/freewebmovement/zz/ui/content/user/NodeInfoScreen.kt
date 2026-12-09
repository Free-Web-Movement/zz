package io.github.freewebmovement.zz.ui.content.user

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.R
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.StatusDot
import io.github.freewebmovement.zz.ui.common.formatAmount
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.i18n.LocalAppStrings
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.OnlineGreen
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg
import kotlinx.coroutines.delay
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/**
 * 节点信息页：展示本节点的地址、运行状态、余额、epoch/tick 进度以及节点/连接/钱包数量。
 * 数据全部来自 fwmc 权限 API（getData / getLedgerSummary / getConnections / getNodes / listWallets）。
 */
@Composable
fun NodeInfoScreen(onBack: () -> Unit = {}) {
    val s = LocalAppStrings.current
    val node = rememberFwmcNodeSnapshot()

    var address by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var balance by remember { mutableStateOf(0L) }
    var settledEpoch by remember { mutableStateOf(0L) }
    var pendingEpoch by remember { mutableStateOf(0L) }
    var tick by remember { mutableStateOf(0L) }
    var ticksPerEpoch by remember { mutableStateOf(96L) }
    var settled by remember { mutableStateOf(false) }
    var peerCount by remember { mutableStateOf(0) }
    var connCount by remember { mutableStateOf(0) }
    var nodeCount by remember { mutableStateOf(0) }
    var walletCount by remember { mutableStateOf(0) }
    var ringMembers by remember { mutableStateOf<List<RingMember>>(emptyList()) }

    LaunchedEffect(node.running) {
        while (true) {
            if (node.running) {
                runCatching {
                    val d = JSONObject(FwmcApi.getData())
                    if (d.optBoolean("success", false)) {
                        balance = d.optLong("my_balance", 0L)
                        settledEpoch = d.optLong("epoch", settledEpoch)
                        address = d.optString("my_address").ifEmpty { address }
                        val v = d.optString("version")
                        if (v.isNotEmpty()) version = v
                    }
                }
                runCatching {
                    val l = JSONObject(FwmcApi.getLedgerSummary())
                    if (l.optBoolean("success", false)) {
                        val ce = l.optJSONObject("current_epoch")
                        if (ce != null) {
                            pendingEpoch = ce.optLong("epoch", pendingEpoch)
                            tick = ce.optLong("tick_count", tick)
                            settled = ce.optBoolean("settled", settled)
                        }
                        ticksPerEpoch = l.optLong("ticks_per_epoch", ticksPerEpoch)
                        if (address.isEmpty()) address = l.optString("my_address")
                    }
                }
                runCatching {
                    val c = JSONObject(FwmcApi.getConnections())
                    if (c.optBoolean("success", false)) {
                        val peers = c.optJSONArray("peers")
                        peerCount = peers?.length() ?: 0
                        var ok = 0
                        if (peers != null) {
                            for (i in 0 until peers.length()) {
                                if (peers.getJSONObject(i).optBoolean("connected", false)) ok++
                            }
                        }
                        connCount = ok
                        val v = c.optString("version")
                        if (v.isNotEmpty()) version = v
                    }
                }
                runCatching {
                    val n = JSONObject(FwmcApi.getNodes())
                    if (n.optBoolean("success", false)) {
                        nodeCount = n.optJSONArray("nodes")?.length() ?: 0
                    }
                }
                runCatching {
                    val w = JSONObject(FwmcApi.listWallets())
                    if (w.optBoolean("success", false)) {
                        walletCount = w.optJSONArray("wallets")?.length() ?: 0
                    }
                }
                runCatching {
                    val r = JSONObject(FwmcApi.getLedgerRings())
                    if (r.optBoolean("success", false)) {
                        ringMembers = parseRingMembers(r.optJSONArray("current"))
                    }
                }
            }
            delay(5000)
        }
    }

    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.common.back)
            }
            Text(
                s.nodeInfo.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
        }

        SectionCard(title = s.nodeInfo.title) {
            InfoLine(
                label = s.nodeInfo.running,
                value = if (node.running) s.nodeInfo.running else s.nodeInfo.stopped,
                valueColor = if (node.running) OnlineGreen else TextMuted,
            )
            InfoLine(label = s.nodeInfo.version, value = version.ifEmpty { "—" })
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    s.nodeInfo.nodeAddress,
                    fontSize = 12.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(end = 10.dp),
                )
                MonoText(
                    text = address.ifEmpty { "—" },
                    fontSize = 10,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (address.isNotEmpty()) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_copy),
                        contentDescription = s.nodeInfo.copyAddress,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp)
                            .clickable {
                                clipboard.setText(AnnotatedString(address))
                                android.widget.Toast.makeText(
                                    ctx,
                                    s.common.copied,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                    )
                }
            }
        }

        SectionCard(title = s.nodeInfo.balance) {
            Text(
                "${formatAmount(balance)} ZZ",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        SectionCard(title = s.nodeInfo.epoch) {
            InfoLine(label = s.nodeInfo.epoch, value = settledEpoch.toString())
            InfoLine(label = s.nodeInfo.pendingEpoch, value = pendingEpoch.toString())
            InfoLine(
                label = s.nodeInfo.tick,
                value = "$tick / $ticksPerEpoch",
            )
            InfoLine(
                label = s.nodeInfo.settled,
                value = if (settled) s.nodeInfo.settled else s.nodeInfo.unsettled,
                valueColor = if (settled) OnlineGreen else TextMuted,
            )
        }

        SectionCard(title = s.nodeInfo.peers) {
            InfoLine(label = s.nodeInfo.peers, value = peerCount.toString())
            InfoLine(
                label = s.nodeInfo.connections,
                value = connCount.toString(),
                valueColor = if (connCount > 0) OnlineGreen else TextMuted,
            )
            InfoLine(label = s.nodeInfo.wallets, value = walletCount.toString())
        }

        SectionCard(title = s.nodeInfo.ringPublicIps.format(ringMembers.size)) {
            if (ringMembers.isEmpty()) {
                Text(
                    s.nodeInfo.ringEmpty,
                    fontSize = 13.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                ringMembers.forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            MonoText(text = "${m.ip}:${m.port}", fontSize = 12, color = TextPrimary)
                            Text(
                                shortAddress(m.nodeId),
                                fontSize = 9.sp,
                                color = TextMuted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        StatusDot(active = m.active)
                    }
                }
            }
        }

        androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 16.dp))
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = TextPrimary,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = TextMuted, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = valueColor, fontWeight = FontWeight.Medium)
    }
}


private data class RingMember(
    val ip: String,
    val port: Int,
    val nodeId: String,
    val active: Boolean,
)

/** 解析 `/api/ledger/rings` 的 current 数组：优先取 locked 环，否则 active 环。 */
private fun parseRingMembers(arr: org.json.JSONArray?): List<RingMember> {
    if (arr == null) return emptyList()
    val locked = mutableListOf<RingMember>()
    val active = mutableListOf<RingMember>()
    for (i in 0 until arr.length()) {
        val ring = arr.optJSONObject(i) ?: continue
        val type = ring.optString("ring_type")
        val members = ring.optJSONArray("members") ?: continue
        val target = if (type == "locked") locked else active
        for (j in 0 until members.length()) {
            val m = members.optJSONObject(j) ?: continue
            val ip = m.optString("ip")
            if (ip.isEmpty()) continue
            if (ip.startsWith("127.") || ip == "0.0.0.0" || ip == "::1") continue
            target.add(
                RingMember(
                    ip = ip,
                    port = m.optInt("port", 0),
                    nodeId = m.optString("node_id"),
                    active = m.optBoolean("is_active", true),
                ),
            )
        }
    }
    return if (locked.isNotEmpty()) locked else active
}

private fun shortAddress(addr: String): String =
    if (addr.length <= 22) addr else addr.take(12) + "…" + addr.takeLast(8)
