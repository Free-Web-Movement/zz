package io.github.freewebmovement.zz.ui.content

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.MainApplication
import io.github.freewebmovement.zz.ui.common.Divider
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.InfoGrid
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.SectionLabel
import io.github.freewebmovement.zz.ui.common.StatusText
import io.github.freewebmovement.zz.ui.common.formatRawAmount
import io.github.freewebmovement.zz.ui.common.rawBalanceFromJson
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.common.shortAddr
import io.github.freewebmovement.zz.ui.i18n.LocalAppStrings
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.OnlineGreen
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import io.github.freewebmovement.android.noui.ProfileSync
import io.github.freewebmovement.android.noui.UserProfileData

private data class SeedRow(
    val address: String, // 后端返回的 ip:port（用于显示）
    val ip: String, // 纯 IP（用于 deleteSeed 按 Ip 列精确匹配）
    val port: Int,
    val protocol: String,
    val active: Boolean,
    val lastSeen: String,
    val nodeId: String = "",
)

private data class ChainRow(
    val address: String,
    val online: Boolean,
    val onlineMinutes: Long,
    val tickCount: Long,
    val weight: String,
    val isCurrent: Boolean,
    val ip: String = "",
    val port: Int = 0,
    val isPublicIp: Boolean = false,
)

private data class RingMember(val ip: String, val port: Int, val nodeId: String, val active: Boolean)

/** 见证参与者（见证链条目）：参与见证的节点记录。 */
private data class WitnessParticipant(
    val address: String,
    val ip: String = "",
    val port: Int = 0,
    val isPublicIp: Boolean = false,
    val tickCount: Long = 0,
    val isFullTime: Boolean = false,
    val isOnline: Boolean = false,
    val isCurrent: Boolean = false,
    val weight: String = "",
    val name: String = "",
    val avatar: String = "",
    val profile: UserProfileData? = null,
)

private data class WitnessData(
    val tickCount: Long = 0,
    val epoch: Long = 0,
    val epochTick: Long = 0,
    val ticksPerEpoch: Long = 0,
    val nextTickSeconds: Long = 0,
    val ringActiveHash: String = "",
    val ringActiveEpoch: Long = 0,
    val ringActiveMembers: List<RingMember> = emptyList(),
    val ringLockedHash: String = "",
    val ringLockedEpoch: Long = 0,
    val ringLockedMembers: List<RingMember> = emptyList(),
    val chain: List<ChainRow> = emptyList(),
    val tickRecords: List<TickRecord> = emptyList(),
    val tickMax: Long = 0,
    val tickRings: List<TickRing> = emptyList(),
    val participants: List<WitnessParticipant> = emptyList(),
)

/** 见证链页面缓存：先显示缓存，服务器/本地数据刷新后只更新变化项。 */
private object WitnessChainCache {
    var historyAddrs: List<String> = emptyList()
    var onlineAddrs: Set<String> = emptySet()
    var connPeers: Map<String, WitnessParticipant> = emptyMap()
    var parentBase: String? = null
    var preferredSeedBase: String? = null
    var balances: Map<String, String> = emptyMap()
    var profiles: Map<String, UserProfileData> = emptyMap()
    /** 增量累积的见证者集合（key = address|ip:port，空 ip 时 key = address）。只增不减。 */
    var stableParticipants: LinkedHashMap<String, WitnessParticipant> = linkedMapOf()
}

private fun witnessKey(address: String, ip: String, port: Int): String =
    if (address.isEmpty()) "" else if (ip.isNotEmpty() || port > 0) "$address|$ip:$port" else address

/** 合并单个见证者：保留首次出现的数据（IP/分组/昵称），动态数值只增不减。 */
private fun mergeWitnessParticipant(
    prev: WitnessParticipant?,
    incoming: WitnessParticipant,
): WitnessParticipant {
    if (prev == null) return incoming
    val weight = if (
        incoming.weight.isNotEmpty() &&
        incoming.weight != "0" &&
        (prev.weight.isEmpty() || prev.weight == "0")
    ) incoming.weight else prev.weight.ifEmpty { incoming.weight }
    return prev.copy(
        ip = prev.ip.ifEmpty { incoming.ip },
        port = if (prev.port > 0) prev.port else incoming.port,
        isPublicIp = prev.isPublicIp || incoming.isPublicIp,
        tickCount = maxOf(prev.tickCount, incoming.tickCount),
        isFullTime = prev.isFullTime || incoming.isFullTime,
        isOnline = prev.isOnline || incoming.isOnline,
        isCurrent = incoming.isCurrent || prev.isCurrent,
        weight = weight,
        name = prev.name.ifEmpty { incoming.name },
        avatar = prev.avatar.ifEmpty { incoming.avatar },
        profile = incoming.profile ?: prev.profile,
    )
}

/**
 * 把新拉取的见证者并入增量缓存：
 * - 已有条目永不删除、首次出现顺序不变；
 * - 同一钱包地址可以同时出现在多个 IP/节点上（每个 ip:port 独立一条）；
 * - 地址从「无 IP 占位」升级为具体 ip:port 时迁移占位条目，避免重复/闪烁。
 */
private fun mergeStableWitnesses(
    cache: LinkedHashMap<String, WitnessParticipant>,
    incoming: List<WitnessParticipant>,
): List<WitnessParticipant> {
    val byAddrWithIp = cache.keys.filter { it.contains('|') }
    for (p in incoming) {
        if (p.address.isEmpty()) continue
        val key = witnessKey(p.address, p.ip, p.port)
        if (key != p.address && cache.containsKey(p.address)) {
            // 无 IP 占位条目升级为具体 IP 条目。
            val placeholder = cache.remove(p.address)
            val upgraded = mergeWitnessParticipant(
                placeholder,
                p.copy(ip = p.ip.ifEmpty { placeholder?.ip ?: "" }),
            )
            cache[key] = mergeWitnessParticipant(cache[key], upgraded)
            continue
        }
        if (key == p.address && (cache.containsKey(p.address) || byAddrWithIp.any { it.startsWith("${p.address}|") })) {
            // 已有带 IP 的同地址条目时，不再新增裸地址占位。
            val targetKey = if (cache.containsKey(p.address)) p.address
                else cache.keys.first { it.startsWith("${p.address}|") }
            cache[targetKey] = mergeWitnessParticipant(cache[targetKey], p)
            continue
        }
        cache[key] = mergeWitnessParticipant(cache[key], p)
    }
    return cache.values.toList()
}

private data class TickRecord(
    val address: String,
    val tickCount: Long,
    val isFullTime: Boolean,
)

/** 每个 tick 保存的锁定环快照。 */
private data class TickRing(
    val tickIndex: Long,
    val ringHash: String,
    val members: List<String>,
)

/**
 * 当前纪元已经过去的 tick 总数（1 基，与 fwmc 的 `epoch_tick` 一致）。
 *
 * tick 列表按「墙钟已到达的 tick」展示，而不是只展示本机实际记录到的环：
 * 边缘节点刚启动时本地 tick 记录很少，但纪元内更早的 tick 编号依然存在。
 * 记录环与 tick 槽位按 [TickRing.tickIndex] 合并，缺失的槽位显示为未记录。
 */
private fun totalTicks(witness: WitnessData): Int {
    val recordedMax = witness.tickRings.maxOfOrNull { it.tickIndex } ?: 0L
    val total = maxOf(witness.epochTick, witness.tickCount, recordedMax)
    val cap = if (witness.ticksPerEpoch > 0) witness.ticksPerEpoch else Long.MAX_VALUE
    return total.coerceIn(0L, cap).toInt()
}

/** 网络见证链的一条记录（= 一个 tick 的环快照）。 */
private data class ChainMember(
    val ip: String,
    val port: Int,
    val nodeId: String,
)

private data class TickChainEntry(
    val tickIndex: Long,
    val time: String,
    val hash: String,
    val preHash: String,
    val publicMembers: List<ChainMember>,
    val privateMembers: List<ChainMember>,
)

/** 子页面通用头部：返回箭头 + 标题。 */
@Composable
fun SubPageHeader(title: String, onBack: () -> Unit) {
    val s = LocalAppStrings.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(CardBg)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.common.back)
        }
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

/** 把本机公开 profile（昵称 + Base64 头像 data URI）推送到公网父节点。 */
private suspend fun pushProfileToParent(parent: String, selfAddress: String) {
    withContext(Dispatchers.IO) {
        runCatching {
            val addr = java.net.URLEncoder.encode(selfAddress, "UTF-8")
            val raw = JSONObject(FwmcApi.getProfile(selfAddress)).optJSONObject("profile") ?: return@runCatching
            // 头像以 Base64 data URI 随 profile 一起传播，父节点原样保存并下发，
            // 接收方解码 Base64 后显示。
            postHttp(
                "http://$parent/api/profile?address=$addr",
                raw.toString().toByteArray(),
                "application/json",
            )
        }
    }
}

private fun postHttp(url: String, body: ByteArray, contentType: String) {
    var conn: HttpURLConnection? = null
    try {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 6000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", contentType)
        }
        conn.outputStream.use { it.write(body) }
        conn.responseCode
    } catch (_: Exception) {
        // 父节点暂不可达时下次再推
    } finally {
        conn?.disconnect()
    }
}

/** 从公网父节点拉取指定地址的公开资料（昵称 + 头像 data URI）。 */
private suspend fun fetchServerProfile(baseUrl: String, address: String): Pair<String, String>? =
    withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val encoded = java.net.URLEncoder.encode(address, "UTF-8")
            conn = (URL("http://$baseUrl/api/profile?address=$encoded").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 4000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body).optJSONObject("profile")
            if (o != null) {
                val name = o.optString("nickname").ifEmpty { o.optString("name") }
                val avatar = o.optString("avatar_path")
                if (name.isNotEmpty() || avatar.isNotEmpty()) name to avatar else null
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

/** 从公网 seed 拉取 /api/data 的见证链数据（服务器同步视图）。 */
private suspend fun fetchServerWitness(baseUrl: String): WitnessData? = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        conn = (URL("http://$baseUrl/api/data").openConnection() as HttpURLConnection)
        conn.connectTimeout = 4000
        conn.readTimeout = 6000
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        parseWitness(JSONObject(body))
    } catch (_: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}

/**
 * 从公网 seed 拉取全网逐 tick 见证链。
 * 本地节点是边缘节点，本地 tick 链不完整；以公网 seed 的链为准。
 */
private suspend fun fetchTickChain(baseUrl: String, epoch: Long): List<TickChainEntry> =
    withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("http://$baseUrl/api/ledger/ticks?epoch=$epoch&limit=200").openConnection() as HttpURLConnection)
            conn.connectTimeout = 4000
            conn.readTimeout = 6000
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            val arr = obj.optJSONArray("items") ?: return@withContext emptyList()
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                fun members(key: String): List<ChainMember> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return (0 until a.length()).map { j ->
                        val m = a.getJSONObject(j)
                        ChainMember(
                            ip = m.optString("ip"),
                            port = m.optInt("port"),
                            nodeId = m.optString("node_id"),
                        )
                    }
                }
                TickChainEntry(
                    tickIndex = o.optLong("tick_index"),
                    time = o.optString("time"),
                    hash = o.optString("hash"),
                    preHash = o.optString("pre_hash"),
                    publicMembers = members("public_members"),
                    privateMembers = members("private_members"),
                )
            }.sortedBy { it.tickIndex }
        } catch (e: Exception) {
            android.util.Log.e("zz-chain", "fetchTickChain failed: ${e.javaClass.simpleName}: ${e.message}")
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

/**
 * 网络 tab = 公共网络信息：链状态 / Peer 节点 / 见证环 / 区块浏览。
 * 本机服务器相关入口见「我的」页。
 */
@Composable
fun PeerContent(onOpenChat: (String, String) -> Unit = { _, _ -> }) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running

    var myAddress by remember { mutableStateOf("") }
    var lastProfilePushKey by remember { mutableStateOf("") }
    var lastProfilePushAt by remember { mutableStateOf(0L) }
    var witness by remember { mutableStateOf(WitnessData()) }
    var seeds by remember { mutableStateOf<List<SeedRow>>(emptyList()) }
    var seedBalances by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var tickChain by remember { mutableStateOf<List<TickChainEntry>>(emptyList()) }
    var showChain by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var showTickList by remember { mutableStateOf(false) }
    var showRingDetail by remember { mutableStateOf<String?>(null) }
    var showData by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf<String?>(null) }
    var seedsRefreshKey by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }

    // 系统返回键与页内返回箭头保持同一层级语义：
    // 先退子页，再退纪元等二级页，最后才交给系统退出网络 tab。
    BackHandler(
        enabled = showData || showTickList || showChain ||
            showRingDetail != null || section != null,
    ) {
        when {
            showData -> showData = false
            showTickList -> showTickList = false
            showChain -> showChain = false
            showRingDetail != null -> showRingDetail = null
            section != null -> section = null
        }
    }

    LaunchedEffect(running, seedsRefreshKey) {
        var lastServerWitness: WitnessData? = null
        while (running) {
            runCatching {
                val obj = JSONObject(FwmcApi.getData())
                if (!obj.optBoolean("success", false)) {
                    errorMsg = obj.optString("error", s.common.loadFailed)
                    return@runCatching
                }
                errorMsg = ""
                myAddress = obj.optString("my_address")
                val localWitness = parseWitness(obj)
                val baseSeeds = obj.optJSONArray("seeds")?.let { arr ->
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val addr = o.optString("address")
                        val p = o.optInt("port", 0)
                        SeedRow(
                            address = addr,
                            // address 形如 "ip:port"（IPv6 为 "::1:port"），去除末尾端口得纯 IP
                            ip = if (p > 0) addr.removeSuffix(":$p") else addr.substringBeforeLast(':'),
                            port = p,
                            protocol = o.optString("protocol"),
                            active = o.optBoolean("is_active", false),
                            lastSeen = o.optString("last_seen"),
                            nodeId = o.optString("node_id"),
                        )
                    }
                } ?: emptyList()
                // 已连接成功的种子来源（用于判定是否已真正接入网络）。
                val linkedSeedIps = runCatching {
                    val arr = JSONObject(FwmcApi.getConnections()).optJSONArray("peers")
                        ?: return@runCatching emptyList<String>()
                    val list = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val p = arr.getJSONObject(i)
                        val hasLink = p.optBoolean("connected", false) ||
                            p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                        val ip = p.optString("ip")
                        if (hasLink && ip.isNotEmpty()) list.add(ip)
                    }
                    list.sorted()
                }.getOrDefault(emptyList())
                // 连接成功后：把见证环中的公网节点全部并入种子服务器列表。
                val ring = witness.ringLockedMembers.ifEmpty { witness.ringActiveMembers }
                val ringSeeds = if (linkedSeedIps.isNotEmpty()) {
                    ring
                        .filter { it.port > 0 && isPublicHost(it.ip) }
                        .map {
                            SeedRow(
                                address = "${it.ip}:${it.port}",
                                ip = it.ip,
                                port = it.port,
                                protocol = "external",
                                active = it.active,
                                lastSeen = "ring",
                                nodeId = it.nodeId,
                            )
                        }
                } else emptyList()
                val merged = (baseSeeds + ringSeeds).distinctBy { it.ip to it.port }
                seeds = merged
                // 见证链从公网 seed 拉取全网逐 tick 链（本地节点视图不完整）。
                // 优先用手机实际连接的公网 seed 作为同步源（即它的父节点），
                // 这样显示的是该父服务器下的子见证链，而不是任意第一个 seed。
                // 固定使用上一次的父节点（只要仍在线），避免多连接时在多个 seed 间切换视图。
                val connectedSeed = WitnessChainCache.preferredSeedBase
                    ?.takeIf { it in linkedSeedIps }
                    ?: linkedSeedIps.firstOrNull()
                val seedBase = connectedSeed
                    ?: merged.firstOrNull { it.protocol == "external" && it.active }?.address
                    ?: merged.firstOrNull { it.protocol == "external" }?.address
                if (seedBase != null) WitnessChainCache.preferredSeedBase = seedBase
                // 见证链以服务器同步结果为准：从公网 seed 拉取 /api/data，
                // 避免每台手机各自用本地视图导致两台手机见证链不一致。
                // 父节点暂时请求失败时沿用上一次的服务器视图，不能退回本地视图造成闪烁。
                // 本地发现的参与者（含本机/本地子见证环节点）增量并入，不覆盖服务器数据。
                if (seedBase != null) {
                    val serverWitness = fetchServerWitness(seedBase)
                    if (serverWitness != null) lastServerWitness = serverWitness
                    val base = lastServerWitness
                    witness = if (base != null) {
                        val mergedParticipants = (base.participants + localWitness.participants)
                            .distinctBy { witnessKey(it.address, it.ip, it.port) }
                        base.copy(
                            tickRings = localWitness.tickRings,
                            participants = mergedParticipants,
                        )
                    } else {
                        localWitness
                    }
                } else {
                    witness = localWitness
                }
                // 把本机公开资料推送到实际连接的公网父节点，父节点据此保存
                // 子节点的 ip:port、地址与 profile（昵称/头像），供见证链/详情展示。
                if (seedBase != null && myAddress.isNotEmpty()) {
                    val key = seedBase + "|" + myAddress
                    val now = System.currentTimeMillis()
                    if (key != lastProfilePushKey || now - lastProfilePushAt > 300_000L) {
                        lastProfilePushKey = key
                        lastProfilePushAt = now
                        pushProfileToParent(seedBase, myAddress)
                    }
                }
                val needChain = tickChain.isEmpty() || tickChain.last().tickIndex < witness.epochTick
                if (seedBase != null && needChain) {
                    val pendingEpoch = witness.ringLockedEpoch.takeIf { it > 0 } ?: (witness.epoch + 1)
                    val chain = fetchTickChain(seedBase, pendingEpoch)
                    if (chain.isNotEmpty()) tickChain = chain
                }
                // 拉取每个钱包地址的余额（用于种子列表展示）。
                val ids = merged.map { it.nodeId }.filter { it.isNotBlank() }.distinct()
                if (ids.isNotEmpty()) {
                    val map = mutableMapOf<String, String>()
                    for (id in ids) {
                        runCatching {
                            map[id] = formatRawAmount(rawBalanceFromJson(FwmcApi.getBalance(id)))
                        }
                    }
                    if (map.isNotEmpty()) seedBalances = map
                }
            }
            // 测试模式下 tick 加速，缩短轮询以便 UI 及时反映当前 tick。
            delay(if (MainApplication.getApp().settings.debug.epochTestMode) 1000L else 5000L)
        }
    }

    if (showData) {
        NetworkDataScreen(onBack = { showData = false })
        return
    }
    if (showTickList) {
        TickRingListScreen(witness = witness, onBack = { showTickList = false })
        return
    }
    if (showChain) {
        WitnessChainScreen(
            w = witness,
            myAddress = myAddress,
            onBack = { showChain = false },
            onChat = { addr, name -> onOpenChat(addr, name) },
        )
        return
    }
    showRingDetail?.let { which ->
        RingDetailScreen(which = which, witness = witness, onBack = { showRingDetail = null })
        return
    }

    when (section) {
        "seeds" -> {
            SeedsScreen(
                seeds = seeds,
                balances = seedBalances,
                onBack = { section = null },
                onChanged = { seedsRefreshKey++ },
            )
            return
        }
        "chain" -> {
            Column(modifier = Modifier.fillMaxSize().background(io.github.freewebmovement.zz.ui.theme.WxBg).verticalScroll(rememberScrollState())) {
                SubPageHeader(s.peer.blockChain, onBack = { section = null })
                BlockchainBlocksSection()
                Spacer(modifier = Modifier.height(12.dp))
                GenesisCard()
                ExplorerCard(myAddress)
                Spacer(modifier = Modifier.height(12.dp))
            }
            return
        }
    }

    // 网络主页：二级目录入口（数据量大，分开展示；种子服务器后续分页）
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        when {
            !running -> SectionCard { Text(s.server.nodeNotRunningHint, color = TextSecondary) }
            errorMsg.isNotEmpty() -> SectionCard { Text(errorMsg, color = MaterialTheme.colorScheme.error) }
        }

        // 纪元内部内容直接放在网络首屏，独立成组，便于浏览进度/见证环/Tick 链
        SectionLabel(s.peer.epoch)
        EpochCard(
            w = witness,
            onOpenChain = { showChain = true },
            onOpenTickList = { showTickList = true },
            onOpenRingMembers = { which -> showRingDetail = which },
        )
        Spacer(modifier = Modifier.height(8.dp))
        PeerMenuRow(title = s.peer.seedServer, subtitle = "${seeds.size}", onClick = { section = "seeds" })
        PeerMenuRow(title = s.peer.blockChain, subtitle = "", onClick = { section = "chain" })
        PeerMenuRow(title = s.ledger.transactions, subtitle = "", onClick = { showData = true })
        Spacer(modifier = Modifier.height(8.dp))
        PeerMenuRow(
            title = s.peer.clearPublicData,
            subtitle = "",
            danger = true,
            onClick = { showClearDialog = true },
        )
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showClearDialog) {
        var ack by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(s.peer.clearPublicData) },
            text = {
                Column {
                    Text(s.peer.clearPublicDataConfirm, fontSize = 13.sp, color = TextSecondary)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        Checkbox(checked = ack, onCheckedChange = { ack = it })
                        Text(s.peer.clearPublicDataAck, fontSize = 12.sp, color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = ack,
                    onClick = {
                        showClearDialog = false
                        io.github.freewebmovement.android.noui.FwmcService.clear(ctx)
                        android.widget.Toast.makeText(
                            ctx,
                            s.server.clearNetworkDataSuccess,
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                ) {
                    Text(s.common.delete, color = if (ack) MaterialTheme.colorScheme.error else TextSecondary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text(s.common.cancel) }
            },
        )
    }
}

private data class DataEntry(val index: Int, val label: String, val icon: Int)

@Composable
private fun PeerMenuRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 15.sp,
                color = if (danger) MaterialTheme.colorScheme.error else TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 1.dp),
                    maxLines = 1,
                )
            }
        }
        Text("›", color = TextMuted, fontSize = 18.sp)
    }
}

/** 种子服务器独立页面（后续数量多，支持分页）。 */
@Composable
private fun SeedsScreen(
    seeds: List<SeedRow>,
    balances: Map<String, String>,
    onBack: () -> Unit,
    onChanged: () -> Unit = {},
) {
    val s = LocalAppStrings.current
    val pageSize = 20
    var page by remember { mutableIntStateOf(0) }
    val totalPages = maxOf(1, (seeds.size + pageSize - 1) / pageSize)
    val safePage = page.coerceIn(0, totalPages - 1)
    val pageItems = seeds.drop(safePage * pageSize).take(pageSize)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(s.peer.seedServer, onBack = onBack)
        SeedsCard(pageItems, balances = balances, onChanged = onChanged)
        if (totalPages > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { if (safePage > 0) page = safePage - 1 }, enabled = safePage > 0) {
                    Text(s.common.back)
                }
                Text(
                    "${safePage + 1} / $totalPages",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                TextButton(onClick = { if (safePage < totalPages - 1) page = safePage + 1 }, enabled = safePage < totalPages - 1) {
                    Text(">")
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** 网络 tab 内的账本数据：手机端用带图标的列表，不用 tab。 */
@Composable
private fun NetworkDataScreen(onBack: () -> Unit) {
    val s = LocalAppStrings.current
    val ledger = s.ledger
    // 只保留交易
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg),
    ) {
        SubPageHeader(s.ledger.transactions, onBack = onBack)
        Box(modifier = Modifier.weight(1f)) {
            DataContent(tab = 1, onTabChange = { })
        }
    }
}

// ============================================================
//  我的 · 服务器子页（节点控制 + 余额/地址）
// ============================================================

/** 「我的 → 服务器」：节点控制 + 网络信息 + 位置 + 服务列表。 */
@Composable
fun ServerScreen(
    onBack: () -> Unit = {},
) {
    val app = MainApplication.getApp()
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running

    var publicIps by remember { mutableStateOf<List<String>>(emptyList()) }
    var privateIps by remember { mutableStateOf<List<String>>(emptyList()) }
    var locationEnabled by remember { mutableStateOf(app.settings.network.locationEnabled) }
    var locationText by remember { mutableStateOf("") }

    LaunchedEffect(running) {
        while (running) {
            try {
                val raw = FwmcApi.getWeights()
                val obj = JSONObject(raw)
                if (obj.optBoolean("success", false)) {
                    publicIps = toStringList(obj.optJSONArray("external_ips"))
                    privateIps = toStringList(obj.optJSONArray("inner_ips"))
                }
                // JNI get_all_ips 在 Android 上可能返回空（ip addr show 无权限），回退到 Java NetworkInterface
                if (privateIps.isEmpty()) {
                    try {
                        val ips = java.net.NetworkInterface.getNetworkInterfaces()?.toList()
                            ?.filter { !it.isLoopback && it.isUp && it.inetAddresses.hasMoreElements() }
                            ?.flatMap { it.inetAddresses.toList() }
                            ?.filter { it is java.net.Inet4Address && !it.isLoopbackAddress }
                            ?.map { it.hostAddress ?: "" }
                            ?.filter { it.isNotEmpty() }
                            ?: emptyList()
                        if (ips.isNotEmpty()) {
                            privateIps = ips.map { it }
                        }
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                android.util.Log.w("ServerScreen", "getWeights failed", e)
            }
            try {
                val obj = JSONObject(FwmcApi.getData())
                if (obj.optBoolean("success", false)) {
                    locationText = obj.optString("location", "")
                }
            } catch (e: Exception) {
                android.util.Log.w("ServerScreen", "getData failed", e)
            }
            delay(5000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(s.server.title, onBack)

        // 节点控制（启动/停止/端口）
        ServerControlCard(running = running, port = node.port, address = "", privateIps = privateIps)

        if (running) {
            // 网络信息
            SectionCard(title = s.server.networkInfo) {
                InfoGrid(listOf(s.server.runningPort to "${node.port}"))
                Divider()
                Text(s.server.publicIp, fontSize = 12.sp, color = TextSecondary)
                if (publicIps.isNotEmpty()) {
                    publicIps.forEach { ip ->
                        MonoText(text = ip.split(":").first(), fontSize = 11, color = TextPrimary)
                    }
                } else {
                    Text("  " + s.common.none, fontSize = 12.sp, color = TextMuted)
                }
                Divider()
                Text(s.server.privateIp, fontSize = 12.sp, color = TextSecondary)
                if (privateIps.isNotEmpty()) {
                    privateIps.forEach { ip ->
                        MonoText(text = ip.split(":").first(), fontSize = 11, color = TextPrimary)
                    }
                } else {
                    Text("  " + s.common.none, fontSize = 12.sp, color = TextMuted)
                }
            }

            // 位置信息
            SectionCard(title = s.peer.location) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.peer.locationService, fontSize = 14.sp, color = TextPrimary)
                        Text(
                            text = if (locationEnabled) s.peer.locationNote else s.common.stopped,
                            fontSize = 11.sp,
                            color = TextMuted,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = locationEnabled,
                        onCheckedChange = {
                            locationEnabled = it
                            app.settings.network.locationEnabled = it
                        },
                    )
                }
                if (locationEnabled && locationText.isNotEmpty()) {
                    Divider()
                    Text(locationText, fontSize = 12.sp, color = TextSecondary)
                }
            }

        }

        // 提供的服务
        SectionCard(title = s.server.serviceProvided) {
            ServiceRow(s.peer.staticFileServer, app.settings.network.staticFileEnabled)
            Divider()
            ServiceRow("HTTP Proxy", false)
            Divider()
            ServiceRow("SOCKS Proxy", false)
            Divider()
            ServiceRow(s.peer.frpService, false)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ServiceRow(name: String, enabled: Boolean) {
    val s = LocalAppStrings.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(name, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        StatusText(
            active = enabled,
            activeLabel = s.common.running,
            inactiveLabel = s.common.disabled,
        )
    }
}

// ============================================================
//  我的 · 静态服务器配置子页
// ============================================================

/** 「我的 → 静态服务器配置」：启用开关 + 根目录选择。 */
@Composable
fun StaticFileScreen(onBack: () -> Unit = {}) {
    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(s.peer.staticConfig, onBack)
        StaticFileCard()
        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** 静态文件服务器设置：与节点共用同一端口；默认目录 = fwmc 数据目录/www。 */
@Composable
private fun StaticFileCard() {
    val app = MainApplication.getApp()
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(app.settings.network.staticFileEnabled) }
    var rootDir by remember {
        mutableStateOf(app.settings.network.staticFileRoot.ifEmpty { defaultWwwDir(ctx) })
    }
    var showTip by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val path = treeUriToPath(uri)
        if (path != null) {
            rootDir = path
            app.settings.network.staticFileRoot = path
            showTip = s.peer.selectedTemplate.format(path)
        } else {
            showTip = s.server.internalStorageOnly
        }
    }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.common.enable, fontSize = 14.sp, color = TextPrimary)
                Text(
                    text = s.peer.sharePort,
                    fontSize = 11.sp,
                    color = TextMuted,
                )
            }
            androidx.compose.material3.Switch(
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    app.settings.network.staticFileEnabled = it
                    if (it && rootDir.isEmpty()) {
                        rootDir = defaultWwwDir(ctx)
                        app.settings.network.staticFileRoot = rootDir
                    }
                },
            )
        }
        Divider()
        Row(verticalAlignment = Alignment.Top) {
            Text(s.server.dirPrefixed, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(top = 2.dp))
            SelectionContainer {
                MonoText(
                    text = rootDir.ifEmpty { defaultWwwDir(ctx) },
                    fontSize = 10,
                    color = TextSecondary,
                    maxLines = 3,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        Row(modifier = Modifier.padding(top = 6.dp)) {
            Text(
                text = s.server.chooseDir,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { picker.launch(null) }.padding(end = 18.dp),
            )
            Text(
                text = s.peer.restoreDefaultDir,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    rootDir = defaultWwwDir(ctx)
                    app.settings.network.staticFileRoot = rootDir
                    showTip = s.server.defaultDirRecovered
                },
            )
        }
        if (showTip.isNotEmpty()) {
            Text(showTip, fontSize = 10.sp, color = TextMuted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** 默认静态目录：fwmc 数据目录的 www 子目录（自动创建）。 */
private fun defaultWwwDir(ctx: android.content.Context): String {
    val d = java.io.File(ctx.filesDir, "fwmc/www")
    d.mkdirs()
    return d.absolutePath
}

/** SAF tree URI → 真实文件路径（仅支持内部存储 primary）。 */
private fun treeUriToPath(uri: android.net.Uri): String? {
    val docId = runCatching {
        android.provider.DocumentsContract.getTreeDocumentId(uri)
    }.getOrNull() ?: return null
    if (!docId.startsWith("primary:")) return null
    val rel = docId.removePrefix("primary:")
    val base = android.os.Environment.getExternalStorageDirectory().absolutePath
    return if (rel.isEmpty()) base else "$base/$rel"
}

// ============================================================
//  我的 · 资源与权重配置子页
// ============================================================

/** 「我的 → 资源与权重配置」：手机硬件资源分配 + IP 权重。 */
@Composable
fun WeightsScreen(onBack: () -> Unit = {}) {
    val app = MainApplication.getApp()
    val s = LocalAppStrings.current
    val ctx = LocalContext.current

    // 设备真实硬件数据
    var totalDisk by remember { mutableLongStateOf(0L) }
    var availDisk by remember { mutableLongStateOf(0L) }
    var cpuCores by remember { mutableIntStateOf(0) }
    var cpuFreq by remember { mutableStateOf("") }
    var totalMem by remember { mutableLongStateOf(0L) }
    var availMem by remember { mutableLongStateOf(0L) }

    // 用户分配量（持久化到 KVSettings）
    var diskAlloc by remember { mutableIntStateOf(app.settings.network.diskAllocation) }
    var cpuAlloc by remember { mutableIntStateOf(app.settings.network.cpuAllocation) }
    var memAlloc by remember { mutableIntStateOf(app.settings.network.memAllocation) }
    var gpuAlloc by remember { mutableIntStateOf(app.settings.network.gpuAllocation) }
    var bleAlloc by remember { mutableIntStateOf(app.settings.network.bleAllocation) }
    var wifiAlloc by remember { mutableIntStateOf(app.settings.network.wifiAllocation) }

    var ipData by remember { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(Unit) {
        runCatching {
            // 磁盘
            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
            totalDisk = stat.totalBytes / (1024 * 1024)
            availDisk = stat.availableBytes / (1024 * 1024)
            // CPU
            cpuCores = Runtime.getRuntime().availableProcessors()
            cpuFreq = runCatching {
                java.io.File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
                    .readText().trim().toLongOrNull()?.let { "${it / 1000} MHz" } ?: s.common.unknown
            }.getOrDefault(s.common.unknown)
            // 内存
            val mi = android.os.Debug.MemoryInfo()
            android.os.Debug.getMemoryInfo(mi)
            val r = Runtime.getRuntime()
            totalMem = r.maxMemory() / (1024 * 1024)
            availMem = r.freeMemory() / (1024 * 1024)
        }
        runCatching {
            val obj = JSONObject(FwmcApi.getWeights())
            if (obj.optBoolean("success", false)) {
                ipData = obj
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(s.mine.weightsRow, onBack)

        // 节点权重总览
        val wr = ipData?.optJSONObject("resources")
        SectionCard(title = s.server.nodeWeight) {
            if (wr == null) {
                EmptyHint(s.server.noData)
            } else {
                val totalWeight = wr.optString("composite_weight", "0")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.peer.totalWeight, fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text(totalWeight, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Divider()
                WeightDetailRow(s.peer.publicIpCount, wr.optString("public_ip_count", "0"), wr.optString("public_ip_weight", "0"))
                WeightDetailRow(s.peer.privateIpCount, wr.optString("private_ip_count", "0"), wr.optString("private_ip_weight", "0"))
                WeightDetailRow(s.peer.publicIpv6, wr.optString("public_ipv6_count", "0"), wr.optString("public_ipv6_weight", "0"))
                WeightDetailRow(s.peer.storage, "${wr.optDouble("storage_tb", 0.0)} GB", wr.optString("storage_weight", "0"))
                WeightDetailRow(s.peer.bandwidth, "${wr.optLong("bandwidth_bytes", 0) / (1024 * 1024)} MB", wr.optString("bandwidth_weight", "0"))
                val cpuTicks = wr.optLong("cpu_time_ticks", 0)
                val cpuMin = cpuTicks / 6000
                WeightDetailRow(s.peer.cpuTime, s.peer.cpuMinTemplate.format(cpuMin), wr.optString("cpu_weight", "0"))
                val memKb = wr.optLong("memory_kb", 0)
                WeightDetailRow(s.peer.memory, "${memKb / 1024} MB", wr.optString("memory_weight", "0"))
                WeightDetailRow(s.peer.apiLabel, s.peer.apiPerDayTemplate.format(wr.optLong("api_requests", 0)), wr.optString("api_weight", "0"))
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.peer.witnessEligibility, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                    StatusText(
                        active = wr.optBoolean("witness_participation", false),
                        activeLabel = s.peer.eligible,
                        inactiveLabel = s.peer.noPublicEgress,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 磁盘
        SectionCard(title = s.peer.disk) {
            InfoGrid(listOf(
                s.peer.totalCapacity to "$totalDisk MB",
                s.peer.available to "$availDisk MB",
            ))
            Divider()
            EditableResourceRow(
                label = s.peer.waitAlloc,
                value = diskAlloc.toLong(),
                unit = "MB",
                maxValue = totalDisk,
                onValueChanged = {
                    diskAlloc = it.toInt()
                    app.settings.network.diskAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // CPU
        SectionCard(title = "CPU") {
            InfoGrid(listOf(
                s.peer.coresCount to s.peer.coresTemplate.format(cpuCores),
                s.peer.frequency to cpuFreq,
            ))
            Divider()
            EditableResourceRow(
                label = s.peer.allocCores,
                value = cpuAlloc.toLong(),
                unit = s.peer.cores,
                maxValue = cpuCores.toLong(),
                onValueChanged = {
                    cpuAlloc = it.toInt()
                    app.settings.network.cpuAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 内存
        SectionCard(title = s.peer.memory) {
            InfoGrid(listOf(
                s.peer.totalCapacity to "$totalMem MB",
                s.peer.available to "$availMem MB",
            ))
            Divider()
            EditableResourceRow(
                label = s.peer.waitAlloc,
                value = memAlloc.toLong(),
                unit = "MB",
                maxValue = totalMem,
                onValueChanged = {
                    memAlloc = it.toInt()
                    app.settings.network.memAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // GPU
        SectionCard(title = "GPU") {
            val gpuName = remember {
                runCatching {
                    val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                    val gl = pm.isPowerSaveMode // placeholder — real GPU name needs GL surface
                    s.peer.gpu
                }.getOrDefault(s.peer.gpu)
            }
            InfoGrid(listOf(s.peer.capability to s.peer.gpuNote))
            Divider()
            EditableResourceRow(
                label = s.peer.allocation,
                value = gpuAlloc.toLong(),
                unit = s.peer.cores,
                maxValue = 16,
                onValueChanged = {
                    gpuAlloc = it.toInt()
                    app.settings.network.gpuAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 蓝牙
        SectionCard(title = s.peer.bluetooth) {
            val bleSupported = remember {
                runCatching { ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE) }.getOrDefault(false)
            }
            val bleEnabled = remember {
                runCatching {
                    val bm = ctx.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
                    bm?.adapter?.isEnabled == true
                }.getOrDefault(false)
            }
            InfoGrid(listOf(
                s.peer.bleSupport to if (bleSupported) s.common.yes else s.common.no,
                s.peer.status to if (bleEnabled) s.common.switchedOn else s.common.stopped,
            ))
            Divider()
            EditableResourceRow(
                label = s.peer.allocChannels,
                value = bleAlloc.toLong(),
                unit = s.peer.countUnit,
                maxValue = 8,
                onValueChanged = {
                    bleAlloc = it.toInt()
                    app.settings.network.bleAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // WiFi
        SectionCard(title = "WiFi") {
            val wifiInfo = remember {
                runCatching {
                    val wm = ctx.applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                    val info = wm?.connectionInfo
                    val ssid = info?.ssid?.removePrefix("\"")?.removeSuffix("\"") ?: s.peer.notConnected
                    val speed = info?.linkSpeed ?: 0
                    Pair(ssid, speed)
                }.getOrDefault(Pair(s.common.unknown, 0))
            }
            InfoGrid(listOf(
                s.peer.network to wifiInfo.first,
                s.peer.rate to if (wifiInfo.second > 0) "${wifiInfo.second} Mbps" else s.common.unknown,
            ))
            Divider()
            EditableResourceRow(
                label = s.peer.allocBandwidth,
                value = wifiAlloc.toLong(),
                unit = "Mbps",
                maxValue = 1000,
                onValueChanged = {
                    wifiAlloc = it.toInt()
                    app.settings.network.wifiAllocation = it.toInt()
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // IP 资源
        val r = ipData?.optJSONObject("resources")
        SectionCard(title = s.peer.ipResources) {
            if (r == null) {
                EmptyHint(s.server.noData)
            } else {
                val publicCount = r.optLong("public_ip_count")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.server.publicNet, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.width(64.dp))
                    Text(
                        text = if (publicCount > 0) s.peer.hasPublic.format(publicCount) else s.common.none,
                        fontSize = 12.sp,
                        color = if (publicCount > 0) OnlineGreen else TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(s.peer.weightValue.format(r.optString("public_ip_weight")), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.server.privateNet, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.width(64.dp))
                    Text(
                        text = if (r.optLong("private_ip_count") > 0) s.common.have else s.common.none,
                        fontSize = 12.sp,
                        color = if (r.optLong("private_ip_count") > 0) OnlineGreen else TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(s.peer.weightValue.format(r.optString("private_ip_weight")), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.peer.witnessEligibility, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                    StatusText(
                        active = r.optBoolean("witness_participation", false),
                        activeLabel = s.peer.eligible,
                        inactiveLabel = s.peer.noPublicEgress,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun EditableResourceRow(
    label: String,
    value: Long,
    unit: String,
    maxValue: Long,
    onValueChanged: (Long) -> Unit,
) {
    val s = LocalAppStrings.current
    var editing by remember { mutableStateOf(false) }
    var textValue by remember { mutableStateOf(value.toString()) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.width(64.dp))
        if (editing) {
            OutlinedTextField(
                value = textValue,
                onValueChange = { textValue = it.filter { c -> c.isDigit() } },
                modifier = Modifier.weight(1f),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                singleLine = true,
            )
            Text(unit, fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(start = 4.dp))
            Text(
                text = s.common.save,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable {
                        val v = textValue.toLongOrNull()?.coerceIn(0, maxValue) ?: 0
                        onValueChanged(v)
                        editing = false
                    },
            )
        } else {
            Text(
                text = "$value $unit",
                fontSize = 13.sp,
                color = TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        textValue = value.toString()
                        editing = true
                    },
            )
            Text(s.common.edit, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    textValue = value.toString()
                    editing = true
                })
        }
    }
}

@Composable
private fun WeightDetailRow(label: String, value: String, weight: String) {
    val s = LocalAppStrings.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp)) {
        Text(label, fontSize = 13.sp, color = TextSecondary, modifier = Modifier.width(80.dp))
        Text(value, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Text(s.peer.weightValue.format(weight), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    }
}

// ============================================================
//  服务器管理（启动/停止/端口/Web 分享）
// ============================================================

@Composable
private fun ServerControlCard(running: Boolean, port: Int, address: String, privateIps: List<String> = emptyList()) {
    val app = MainApplication.getApp()
    val s = LocalAppStrings.current
    val context = LocalContext.current
    var bump by remember { mutableIntStateOf(0) }
    var showPortEditor by remember { mutableStateOf(false) }

    SectionCard(title = s.server.serverMgmt) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            StatusText(active = running, activeLabel = s.common.running, inactiveLabel = s.mine.notRunning)
            Text(
                text = if (running && port > 0) "  " + s.peer.port + " $port" else "",
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    if (running) io.github.freewebmovement.android.noui.FwmcService.stop(context)
                    else io.github.freewebmovement.android.noui.FwmcService.start(context)
                    bump++
                },
                colors = if (running) {
                    ButtonDefaults.buttonColors(containerColor = Color(0xFFE64340))
                } else {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                },
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (running) s.server.stopNode else s.server.startNode)
            }
        }
        if (address.isNotEmpty()) {
            Divider()
            Row(verticalAlignment = Alignment.Top) {
                Text(s.peer.addr, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(top = 2.dp))
                SelectionContainer {
                    MonoText(
                        text = address,
                        fontSize = 11,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                val ctx = LocalContext.current
                Icon(
                    painter = painterResource(id = io.github.freewebmovement.zz.R.drawable.ic_copy),
                    contentDescription = s.common.copy,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(18.dp)
                        .clickable {
                            clip.setText(androidx.compose.ui.text.AnnotatedString(address))
                            android.widget.Toast.makeText(ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT).show()
                        },
                )
            }
        }
        Divider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { showPortEditor = true },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.server.servicePort, fontSize = 14.sp, color = TextPrimary)
                Text(
                    text = s.server.currentPortTemplate.format(if (port > 0) port else app.settings.network.port),
                    fontSize = 11.sp,
                    color = TextMuted,
                )
            }
            Text(s.server.modify + "  ›", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        }
        Divider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.peer.webService, fontSize = 14.sp, color = TextPrimary)
                val lanIp = privateIps.firstOrNull()?.split(":")?.firstOrNull() ?: ""
                Text(
                    text = if (running && port > 0 && lanIp.isNotEmpty()) s.peer.lanUrl.format(lanIp, port) else if (running && port > 0) s.peer.localUrl.format(port) else s.server.nodeProvidesWeb,
                    fontSize = 11.sp,
                    color = TextMuted,
                )
            }
            if (running && port > 0) {
                Row {
                    Text(
                        text = s.appContent.browser,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            val lanIp = privateIps.firstOrNull()?.split(":")?.firstOrNull() ?: ""
                            if (lanIp.isNotEmpty()) {
                                val uri = android.net.Uri.parse("http://$lanIp:$port/")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                        }.padding(6.dp),
                    )
                    Text(
                        text = s.server.share,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            val lanIp = privateIps.firstOrNull()?.split(":")?.firstOrNull() ?: ""
                            val url = if (lanIp.isNotEmpty()) "http://$lanIp:$port/" else "http://:${port}/"
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, url)
                            }
                            context.startActivity(Intent.createChooser(send, s.server.shareWebUi))
                        }.padding(6.dp),
                    )
                }
            }
        }
    }

    if (showPortEditor) {
        PortEditDialog(
            current = if (port > 0) port.toString() else app.settings.network.port.toString(),
            onDismiss = { showPortEditor = false },
            onApply = { newPort ->
                showPortEditor = false
                app.settings.network.port = newPort
                val ctx = io.github.freewebmovement.android.noui.MyApp.getContext()
                io.github.freewebmovement.android.noui.FwmcService.stop(ctx)
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    kotlinx.coroutines.delay(500)
                    io.github.freewebmovement.android.noui.FwmcService.start(ctx)
                }
                bump++
            },
        )
    }
}

@Composable
private fun PortEditDialog(current: String, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    val s = LocalAppStrings.current
    var portText by remember { mutableStateOf(current) }
    // idle=无效输入 checking=检测中 free=可用 busy=被占用 self=未变更
    var state by remember { mutableStateOf("idle") }

    LaunchedEffect(portText) {
        val p = portText.toIntOrNull()
        when {
            p == null || p <= 1024 || p > 65535 || p.toString() != portText -> state = "idle"
            current.toIntOrNull() != null && p == current.toIntOrNull() -> state = "self"
            else -> {
                state = "checking"
                delay(400)
                val free = runCatching {
                    org.json.JSONObject(rs.zz.coin.FwmcApi.checkPort(p)).optBoolean("success", false)
                }.getOrDefault(false)
                state = if (free) "free" else "busy"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.server.modifyPort) },
        text = {
            Column {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text(s.server.portRange) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                val hint = when (state) {
                    "checking" -> s.server.checkingPort
                    "free" -> s.server.portAvailable
                    "busy" -> s.server.portOccupied
                    "self" -> s.server.unchangedPort
                    else -> ""
                }
                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        fontSize = 12.sp,
                        color = when (state) {
                            "free" -> Color(0xFF2E7D32)
                            "busy" -> Color(0xFFC62828)
                            else -> TextSecondary
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text(
                    text = s.server.resetDefaultPort.format(io.github.freewebmovement.peer.system.NetworkSetting.DEFAULT_SERVER_PORT),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable {
                            portText = io.github.freewebmovement.peer.system.NetworkSetting.DEFAULT_SERVER_PORT.toString()
                        },
                )
            }
        },
        confirmButton = {
            val enabled = state == "free" || state == "self"
            TextButton(
                onClick = {
                    val p = portText.toIntOrNull() ?: return@TextButton
                    if ((p > 1024 && p < 65536) && enabled) onApply(p)
                },
                enabled = enabled,
            ) {
                Text(s.server.saveAndRestart, color = if (enabled) MaterialTheme.colorScheme.primary else TextSecondary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.common.cancel) } },
    )
}

// ============================================================
//  状态 / 连接 / 见证 / 节点 / 种子 / 权重
// ============================================================

@Composable
private fun GenesisCard() {
    val s = LocalAppStrings.current
    var genesis by remember { mutableStateOf<JSONObject?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) {
        scope.launch {
            runCatching {
                val raw = FwmcApi.getGenesis()
                val obj = JSONObject(raw)
                if (obj.optBoolean("success", false)) genesis = obj
            }
        }
    }
    SectionCard(title = s.peer.genesisCard) {
        val g = genesis
        if (g == null) {
            EmptyHint(s.common.loading)
        } else {
            val coinScale = java.math.BigInteger("10000000000")
            fun scaledBig(key: String): java.math.BigInteger =
                runCatching { java.math.BigInteger(g.optString(key, "0")) }.getOrElse { java.math.BigInteger.ZERO }
            fun whole(v: java.math.BigInteger): String = formatWholeAmount(v.divide(coinScale))
            val total = scaledBig("total_supply")
            val genesisSupply = scaledBig("genesis_supply")
            val remaining = scaledBig("remaining_supply")
            val witnessIssued = total.subtract(genesisSupply).subtract(remaining).coerceAtLeast(java.math.BigInteger.ZERO)

            // 非币量信息
            InfoGrid(
                listOf(
                    s.peer.coinSymbol to g.optString("coin_symbol", ""),
                    s.peer.releaseCycle to s.peer.releaseYears.format(g.optLong("release_years", 0)),
                )
            )
            Divider()
            // 币量信息：按行纵向排列，长数字避免挤压换行错乱。
            listOf(
                s.peer.totalSupply to "${whole(total)} zZ",
                s.peer.genesisIssuance to "${whole(genesisSupply)} zZ",
                s.peer.currentWitnessIssuance to "${whole(witnessIssued)} zZ",
                s.peer.remainingSupply to "${whole(remaining)} zZ",
            ).forEach { (label, value) ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(label, fontSize = 12.sp, color = TextSecondary)
                    Text(
                        value,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                    )
                }
            }
            Divider()
            Text(s.peer.initialAllocation, fontSize = 12.sp, color = TextSecondary)
            val allocs = g.optJSONArray("allocations")
            if (allocs != null) {
                val genesisSupply = runCatching { java.math.BigInteger(g.optString("genesis_supply")) }
                    .getOrElse { java.math.BigInteger.ZERO }
                val totalWeight = (0 until allocs.length()).fold(java.math.BigInteger.ZERO) { acc, i ->
                    acc + runCatching { java.math.BigInteger(allocs.getJSONObject(i).optString("weight", "0")) }
                        .getOrElse { java.math.BigInteger.ZERO }
                }
                (0 until allocs.length()).forEach { i ->
                    val a = allocs.getJSONObject(i)
                    val w = runCatching { java.math.BigInteger(a.optString("weight", "0")) }
                        .getOrElse { java.math.BigInteger.ZERO }
                    val amountScaled = if (totalWeight > java.math.BigInteger.ZERO) {
                        genesisSupply.multiply(w).divide(totalWeight)
                    } else java.math.BigInteger.ZERO
                    // 10 位小数（COIN_SCALE=10^10），初始分配应为整数币量，去掉小数部分显示。
                    val coinScale = java.math.BigInteger("10000000000")
                    val amountWhole = amountScaled.divide(coinScale)
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    ) {
                        MonoText(
                            text = a.optString("address"),
                            fontSize = 10,
                            color = TextPrimary,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            MonoText(
                                text = "${formatWholeAmount(amountWhole)} zZ",
                                fontSize = 10,
                                color = TextPrimary,
                            )
                            MonoText(
                                text = "${a.optString("percentage")}%",
                                fontSize = 10,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
/** 纪元卡片：嵌套 纪元状态 / 见证环 / Tick 列表入口（均为当前纪元的衍生物）。 */
private fun EpochCard(
    w: WitnessData,
    onOpenChain: () -> Unit = {},
    onOpenTickList: () -> Unit,
    onOpenRingMembers: (which: String) -> Unit,
) {
    val s = LocalAppStrings.current
    SectionCard(title = s.peer.epochInfo.format(w.epoch)) {
        // 纪元进度
        val epochPct = if (w.ticksPerEpoch > 0) w.epochTick.toFloat() / w.ticksPerEpoch else 0f
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(s.peer.currentEpoch.format(w.epochTick, w.ticksPerEpoch), fontSize = 12.sp, color = TextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { epochPct },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        // Tick 状态（当前 tick 内的进度）
        val tickInterval = 900L // 15 min default
        val secondsIntoTick = tickInterval - w.nextTickSeconds.coerceIn(0, tickInterval)
        val tickMinutes = secondsIntoTick / 60
        val tickPct = if (tickInterval > 0) secondsIntoTick.toFloat() / tickInterval else 0f
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(s.peer.tickStatus.format(tickMinutes, 15), fontSize = 12.sp, color = TextSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { tickPct },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        Divider()

        // 见证环（当前 tick 的节点组合）——成员多，入口进入子页查看完整列表
        Text(s.peer.witnessRing, fontSize = 12.sp, color = TextSecondary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = { onOpenRingMembers("active") })
                .padding(vertical = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.peer.activeRing, fontSize = 11.sp, color = TextSecondary)
                SelectionContainer {
                    MonoText(
                        text = w.ringActiveHash.ifEmpty { "-" },
                        fontSize = 10,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
                Text(s.peer.membersCount.format(w.ringActiveMembers.size), fontSize = 10.sp, color = TextMuted)
            }
            Text(s.peer.view + "  ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        }
        if (w.ringLockedHash.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onOpenRingMembers("locked") })
                    .padding(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.peer.lockedRingEpoch.format(w.ringLockedEpoch), fontSize = 11.sp, color = TextSecondary)
                    SelectionContainer {
                        MonoText(text = w.ringLockedHash, fontSize = 10, color = TextMuted, maxLines = 1)
                    }
                    Text(s.peer.membersCount.format(w.ringLockedMembers.size), fontSize = 10.sp, color = TextMuted)
                }
                Text(s.peer.view + "  ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }

        Divider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenChain)
                .padding(vertical = 4.dp),
        ) {
            Text(s.peer.witnessChainTemplate.format(w.participants.size), fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
            Text(s.peer.view + "  ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        }

        Divider()

        // Tick 列表入口（完整列表在子页显示，因为一天数据量大且每个环有很多地址）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenTickList)
                .padding(vertical = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.peer.tickList, fontSize = 12.sp, color = TextSecondary)
                Text(
                    text = s.peer.ringEpochSummary.format(w.epochTick, w.ticksPerEpoch, w.tickRings.size),
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            }
            Text(s.peer.viewAll + "  ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        }
        if (w.tickRings.isNotEmpty()) {
            val latest = w.tickRings.last()
            Text(
                text = s.peer.latestRing.format(latest.tickIndex, latest.members.size),
                fontSize = 10.sp,
                color = TextMuted,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** Tick 列表子页：显示当前纪元所有 tick 入口，点击进入该 tick 的成员列表。 */
@Composable
private fun TickRingListScreen(witness: WitnessData, onBack: () -> Unit) {
    val s = LocalAppStrings.current
    var selectedTick by remember { mutableStateOf<TickRing?>(null) }

    BackHandler(enabled = selectedTick != null) { selectedTick = null }

    if (selectedTick != null) {
        TickMemberScreen(tick = selectedTick!!, onBack = { selectedTick = null })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        val total = totalTicks(witness)
        val byIndex = witness.tickRings.associateBy { it.tickIndex }
        val slots: List<Pair<Long, TickRing?>> =
            if (total > 0) (1..total).map { it.toLong() to byIndex[it.toLong()] } else emptyList()
        val headerTitle = if (total <= 0) s.peer.tickList else s.peer.tickRecords.format(total)
        SubPageHeader(title = headerTitle, onBack = onBack)

        if (slots.isEmpty()) {
            SectionCard { Text(s.peer.noTickRecords, fontSize = 13.sp, color = TextSecondary) }
        } else {
            SectionCard {
                slots.forEach { (index, ring) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = ring != null) { selectedTick = ring }
                            .padding(vertical = 6.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                s.peer.tickHeader.format(index),
                                fontSize = 13.sp,
                                color = if (ring != null) TextPrimary else TextMuted,
                            )
                            Text(
                                if (ring != null) s.peer.membersCount.format(ring.members.size) else s.peer.tickNotRecorded,
                                fontSize = 10.sp,
                                color = TextMuted,
                            )
                        }
                        if (ring != null) {
                            Text(s.peer.view + "  ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 单个 tick 的成员列表子页（复用统一成员列表模板）。 */
@Composable
private fun TickMemberScreen(tick: TickRing, onBack: () -> Unit) {
    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(title = s.peer.tickHeader.format(tick.tickIndex), onBack = onBack)
        MemberListCard(
            title = s.peer.lockedRingMembers.format(tick.members.size),
            items = tick.members.map { m -> MemberItem(label = "", address = m) },
            emptyHint = s.common.empty,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 可复制的地址行：点击复制完整地址。 */
@Composable
private fun CopyableAddress(address: String) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("address", address))
                android.widget.Toast.makeText(ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT).show()
            }
            .padding(vertical = 4.dp),
    ) {
        SelectionContainer {
            MonoText(text = address, fontSize = 11, color = TextPrimary, maxLines = 1)
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(s.common.copy, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
    }
}

/** 环成员子页：活跃环 / 锁定环 / 见证链 共用统一的成员列表模板。 */
@Composable
private fun RingDetailScreen(which: String, witness: WitnessData, onBack: () -> Unit) {
    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        val title = when (which) {
            "active" -> s.peer.activeRingMembers
            "locked" -> s.peer.lockedRing
            "chain" -> s.peer.witnessChain
            else -> s.peer.memberCount
        }
        SubPageHeader(title = title, onBack = onBack)

        val items = when (which) {
            "active" -> witness.ringActiveMembers.map { m ->
                MemberItem(label = "${m.ip}:${m.port}", address = m.nodeId)
            }
            "locked" -> witness.ringLockedMembers.map { m ->
                MemberItem(label = "${m.ip}:${m.port}", address = m.nodeId)
            }
            "chain" -> witness.chain.map { c ->
                MemberItem(
                    label = c.address,
                    address = c.address,
                    subtitle = s.peer.onlineMinutes.format(c.onlineMinutes, c.tickCount, c.weight),
                )
            }
            else -> emptyList()
        }
        MemberListCard(
            title = s.peer.ringDetailTitle.format(title, items.size),
            items = items,
            emptyHint = s.common.empty,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 见证链：历史上出现过的所有见证者的当前信息（也是当前查询工具）。 */
@Composable
private fun WitnessChainScreen(
    w: WitnessData,
    myAddress: String,
    onBack: () -> Unit,
    onChat: (String, String) -> Unit,
) {
    val s = LocalAppStrings.current
    var balances by remember { mutableStateOf(WitnessChainCache.balances) }
    var historyAddrs by remember { mutableStateOf(WitnessChainCache.historyAddrs) }
    var onlineAddrs by remember { mutableStateOf(WitnessChainCache.onlineAddrs) }
    var connPeers by remember { mutableStateOf(WitnessChainCache.connPeers) }
    var parentBase by remember { mutableStateOf(WitnessChainCache.parentBase) }
    var profiles by remember { mutableStateOf(WitnessChainCache.profiles) }
    var stableParticipants by remember {
        mutableStateOf(WitnessChainCache.stableParticipants.values.toList())
    }

    LaunchedEffect(myAddress) {
        if (myAddress.isEmpty()) return@LaunchedEffect
        runCatching { ProfileSync.pushSelfProfile() }
    }

    // 历史见证者（跨 epoch，只增不减）+ 当前在线状态 + 本地连接对端（保证两台手机都能显示）
    LaunchedEffect(Unit) {
        val addrs = withContext(Dispatchers.IO) {
            val urls = mutableListOf("http://127.0.0.1:20260/api/ledger/witnesses?limit=500")
            WitnessChainCache.preferredSeedBase?.takeIf { it.isNotEmpty() }?.let {
                urls.add("http://$it/api/ledger/witnesses?limit=500")
            }
            val out = linkedSetOf<String>()
            for (u in urls) {
                runCatching {
                    val conn = (java.net.URL(u).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 3000
                        readTimeout = 3000
                    }
                    try {
                        val text = conn.inputStream.bufferedReader().readText()
                        val arr = org.json.JSONObject(text).optJSONArray("witnesses")
                        for (i in 0 until (arr?.length() ?: 0)) {
                            arr?.optJSONObject(i)?.optString("address")
                                ?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
                        }
                    } finally { conn.disconnect() }
                }
            }
            out.toList()
        }
        if (addrs.isNotEmpty()) {
            // 增量合并，绝不用新结果覆盖掉旧历史（集合只增不减）。
            val merged = (historyAddrs + addrs).distinct()
            if (merged != historyAddrs) {
                historyAddrs = merged
                WitnessChainCache.historyAddrs = merged
            }
        }
        val conn = withContext(Dispatchers.IO) {
            runCatching {
                val obj = org.json.JSONObject(rs.zz.coin.FwmcApi.getConnections())
                val peers = obj.optJSONArray("peers") ?: return@runCatching Triple(emptySet<String>(), emptyMap<String, WitnessParticipant>(), null)
                val online = linkedSetOf<String>()
                val map = linkedMapOf<String, WitnessParticipant>()
                var foundParent: String? = null
                for (i in 0 until peers.length()) {
                    val p = peers.optJSONObject(i) ?: continue
                    val addr = p.optString("wallet_addr", "").ifEmpty { p.optString("node_id", "") }
                    if (addr.isEmpty()) continue
                    val anyLink = p.optBoolean("connected", false) || p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                    val ipRaw = p.optString("ip", "")
                    val ip = ipRaw.substringBefore(":")
                    val external = isPublicHost(ip)
                    // 内网节点单连接即在线；公网节点必须双向 connected。
                    val hasConn = if (external) p.optBoolean("connected", false) else anyLink
                    if (hasConn) online.add(addr)
                    if (anyLink && ipRaw.isNotEmpty() && foundParent == null) foundParent = ipRaw
                    val port = ipRaw.substringAfter(":", "").toIntOrNull() ?: 0
                    map[addr] = WitnessParticipant(
                        address = addr,
                        ip = ip,
                        port = port,
                        isPublicIp = external,
                        isOnline = hasConn,
                    )
                }
                Triple(online.toSet(), map.toMap(), foundParent)
            }.getOrDefault(Triple(emptySet(), emptyMap<String, WitnessParticipant>(), null))
        }
        if (conn.first != onlineAddrs) {
            onlineAddrs = conn.first
            WitnessChainCache.onlineAddrs = conn.first
        }
        if (conn.second != connPeers) {
            connPeers = conn.second
            WitnessChainCache.connPeers = conn.second
        }
        if (conn.third != parentBase) {
            parentBase = conn.third
            WitnessChainCache.parentBase = conn.third
        }
    }

    // 见证链只显示服务器/本地见证数据中的参与者；连接列表只用于补充在线状态/地址。
    // 增量累积到 WitnessChainCache.stableParticipants：只增不减、顺序/分组稳定；
    // 同一地址可同时出现在多个 IP 上（每个 ip:port 独立条目）。
    LaunchedEffect(w.participants, connPeers, onlineAddrs, profiles) {
        val incoming = mutableListOf<WitnessParticipant>()
        for (p0 in w.participants) {
            var p = p0
            val prof = profiles[p.address]
            if (prof != null) {
                p = p.copy(
                    name = prof.displayName.ifEmpty { p.name },
                    avatar = prof.avatar.ifEmpty { p.avatar },
                    profile = prof,
                )
            }
            val fromConn = connPeers[p.address]
            if (fromConn != null) {
                p = p.copy(
                    ip = p.ip.ifEmpty { fromConn.ip },
                    port = if (p.port > 0) p.port else fromConn.port,
                    isPublicIp = p.isPublicIp || fromConn.isPublicIp,
                    isOnline = p.isOnline || fromConn.isOnline,
                )
            }
            if (onlineAddrs.contains(p.address)) p = p.copy(isOnline = true)
            incoming.add(p)
        }
        val merged = mergeStableWitnesses(WitnessChainCache.stableParticipants, incoming)
        if (merged != stableParticipants) stableParticipants = merged
    }
    val allParticipants = stableParticipants

    // 按地址拉取币量与公开资料（昵称 + Base64 头像）：先显示缓存，刷新后只更新变化项。
    val participantAddrs = (allParticipants.map { it.address } + listOfNotNull(myAddress.takeIf { it.isNotEmpty() })).distinct()
    LaunchedEffect(participantAddrs, parentBase) {
        if (participantAddrs.isEmpty()) return@LaunchedEffect
        // 先从磁盘/本地缓存预填，避免昵称/头像先灰后亮（含自己/他人）。
        val localProf = participantAddrs.mapNotNull { addr ->
            val p = ProfileSync.cached(addr) ?: profiles[addr] ?: WitnessChainCache.profiles[addr]
                ?: runCatching {
                    val isSelf = addr == myAddress
                    if (isSelf) {
                        val raw = JSONObject(FwmcApi.getProfile(addr))
                        val o = raw.optJSONObject("profile") ?: return@runCatching null
                        val name = o.optString("nickname").ifEmpty { o.optString("name") }
                        val avatar = o.optString("avatar_path")
                        if (name.isNotEmpty() || avatar.startsWith("data:image")) {
                            UserProfileData(name = o.optString("name"), nickname = o.optString("nickname"), avatar = avatar)
                        } else null
                    } else null
                }.getOrNull()
            if (p != null) addr to p else null
        }.toMap()
        if (localProf.isNotEmpty()) {
            val next = WitnessChainCache.profiles + localProf
            if (next != WitnessChainCache.profiles) {
                WitnessChainCache.profiles = next
                profiles = next
            } else if (profiles != next) {
                profiles = next
            }
        }
        while (true) {
            val balDelta = mutableMapOf<String, String>()
            val profDelta = mutableMapOf<String, UserProfileData>()
            for (addr in participantAddrs) {
                val pair = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = rs.zz.coin.FwmcApi.getBalance(addr).trim()
                        val bal = formatRawAmount(rawBalanceFromJson(raw))
                        val prof = ProfileSync.resolve(addr)
                        bal to prof
                    }.getOrNull()
                } ?: continue
                val bal = pair.first
                if (bal.isNotEmpty() && balances[addr] != bal && WitnessChainCache.balances[addr] != bal) {
                    balDelta[addr] = bal
                } else if (bal.isNotEmpty() && !balances.containsKey(addr)) {
                    balDelta[addr] = bal
                }
                val pf = pair.second
                if (pf != null && profiles[addr] != pf && WitnessChainCache.profiles[addr] != pf) {
                    profDelta[addr] = pf
                } else if (pf != null && !profiles.containsKey(addr)) {
                    profDelta[addr] = pf
                }
            }
            if (balDelta.isNotEmpty()) {
                val next = WitnessChainCache.balances + balDelta
                WitnessChainCache.balances = next
                balances = next
            }
            if (profDelta.isNotEmpty()) {
                val next = WitnessChainCache.profiles + profDelta
                WitnessChainCache.profiles = next
                profiles = next
            }
            delay(5000)
        }
    }

    val publicOnes = allParticipants.filter { it.isPublicIp }
    val privateOnes = allParticipants.filter { !it.isPublicIp }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(io.github.freewebmovement.zz.ui.theme.WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(title = s.peer.witnessChainTemplate.format(allParticipants.size), onBack = onBack)
        SectionCard {
            if (allParticipants.isEmpty()) {
                Text(s.common.empty, fontSize = 12.sp, color = TextMuted)
            } else {
                Text(s.server.publicNet + " (${publicOnes.size})", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                if (publicOnes.isEmpty()) {
                    Text(s.common.empty, fontSize = 11.sp, color = TextMuted)
                } else {
                    publicOnes.forEachIndexed { idx, p ->
                        if (idx > 0) Divider()
                        WitnessParticipantRow(p, balances[p.address], myAddress, s, onChat)
                    }
                }

                if (privateOnes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(s.server.privateNet + " (${privateOnes.size})", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    privateOnes.forEachIndexed { idx, p ->
                        if (idx > 0) Divider()
                        WitnessParticipantRow(p, balances[p.address], myAddress, s, onChat)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun WitnessParticipantRow(
    p: WitnessParticipant,
    balance: String?,
    myAddress: String,
    s: io.github.freewebmovement.zz.ui.i18n.AppStrings,
    onChat: (String, String) -> Unit,
) {
    val online = p.isOnline || p.isCurrent
    val statusColor = if (online) Color(0xFF2E7D32) else TextMuted
    val statusText = if (online) s.common.online else s.common.unknown
    val ipLabel = when {
        p.ip.isNotEmpty() && p.port > 0 -> "${p.ip}:${p.port}"
        p.ip.isNotEmpty() -> p.ip
        else -> "-"
    }
    val displayName = p.name.ifEmpty { shortAddr(p.address) }
    val isSelf = myAddress.isNotEmpty() && p.address == myAddress
    SelectionContainer {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            io.github.freewebmovement.zz.ui.common.Avatar(
                name = displayName,
                dataUri = p.avatar.ifEmpty { null },
                size = 40.dp,
                status = online,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isSelf) "$displayName (${s.common.me})" else displayName,
                        fontSize = 13.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(statusText, fontSize = 10.sp, color = statusColor)
                }
                Text(ipLabel, fontSize = 10.sp, color = TextMuted)
                Text("钱包地址: ${p.address}", fontSize = 10.sp, color = TextMuted)
                val meta = listOfNotNull(
                    if (p.weight.isNotEmpty()) "weight ${p.weight}" else null,
                    if (p.isCurrent) "active" else null,
                ).joinToString("  ")
                if (meta.isNotEmpty()) {
                    Text(text = meta, fontSize = 10.sp, color = TextMuted)
                }
                if (!balance.isNullOrEmpty()) {
                    Text("$balance zz", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
            if (!isSelf && p.address.isNotEmpty()) {
                IconButton(onClick = { onChat(p.address, p.name) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = s.connections.chat,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** 成员条目：标签 + 可复制地址 + 可选副标题。 */
private data class MemberItem(
    val label: String,
    val address: String,
    val subtitle: String = "",
)

/** 统一的成员列表模板：每个条目显示 标签 + 可复制地址 + 可选副标题。 */
@Composable
private fun MemberListCard(
    title: String,
    items: List<MemberItem>,
    emptyHint: String,
) {
    SectionCard {
        if (items.isEmpty()) {
            Text(emptyHint, fontSize = 12.sp, color = TextMuted)
        } else {
            items.forEach { item ->
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    if (item.label.isNotEmpty()) {
                        Text(item.label, fontSize = 11.sp, color = TextPrimary)
                    }
                    CopyableAddress(address = item.address)
                    if (item.subtitle.isNotEmpty()) {
                        Text(
                            text = item.subtitle,
                            fontSize = 10.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatWholeAmount(v: java.math.BigInteger): String {
    val s = v.toString()
    // 千分位分组，便于读大额整数币量。
    val neg = s.startsWith("-")
    val digits = if (neg) s.substring(1) else s
    val sb = StringBuilder()
    var count = 0
    for (i in digits.length - 1 downTo 0) {
        sb.append(digits[i])
        count++
        if (count % 3 == 0 && i != 0) sb.append(',')
    }
    val grouped = sb.reverse().toString()
    return if (neg) "-$grouped" else grouped
}

private data class SeedGroup(
    val nodeId: String,
    val seeds: List<SeedRow>,
)

private fun groupSeedsByNode(seeds: List<SeedRow>): List<SeedGroup> {
    val ordered = mutableListOf<SeedGroup>()
    val byKey = linkedMapOf<String, MutableList<SeedRow>>()
    for (seed in seeds) {
        val key = if (seed.nodeId.isNotBlank()) "nid:${seed.nodeId}" else "addr:${seed.ip}:${seed.port}"
        byKey.getOrPut(key) { mutableListOf() }.add(seed)
    }
    for ((_, list) in byKey) {
        val nodeId = list.first().nodeId
        // 同一钱包地址的多个 IP 组合到一起；IP 按地址排序，稳定展示。
        ordered += SeedGroup(nodeId = nodeId, seeds = list.sortedBy { it.address })
    }
    return ordered
}

@Composable
private fun SeedsCard(seeds: List<SeedRow>, balances: Map<String, String> = emptyMap(), onChanged: () -> Unit) {
    val s = LocalAppStrings.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SeedRow?>(null) }
    var showInner by remember { mutableStateOf(false) }

    // 外网（含 IPv6）为主显，内网为辅显（默认折叠）
    val externalSeeds = seeds.filter { it.protocol != "inner" }
    val innerSeeds = seeds.filter { it.protocol == "inner" }
    val externalGroups = groupSeedsByNode(externalSeeds)
    val innerGroups = groupSeedsByNode(innerSeeds)

    SectionCard(
        title = s.peer.seedServerCount.format(seeds.size),
        trailing = {
            Text(
                text = "+ " + s.common.add,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { showAdd = true }.padding(4.dp),
            )
        },
    ) {
        if (seeds.isEmpty()) {
            EmptyHint(s.peer.seedsEmpty)
        } else {
            // 外网种子：主显完整行
            Text(
                text = s.peer.externalSeedsTitle.format(externalSeeds.size),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
            )
            if (externalGroups.isEmpty()) {
                EmptyHint(s.peer.externalSeedsEmpty)
            } else {
                externalGroups.forEach { group ->
                    SeedGroupItem(group = group, balance = balances[group.nodeId], onDelete = { deleteTarget = it })
                }
            }

            // 内网种子：辅显，默认折叠，弱化展示
            Divider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showInner = !showInner }
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = s.peer.innerSeedsTitle.format(innerSeeds.size),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (showInner) s.peer.hideInnerSeeds else s.peer.showInnerSeeds,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (showInner) {
                if (innerGroups.isEmpty()) {
                    EmptyHint(s.peer.innerSeedsEmpty)
                } else {
                    innerGroups.forEach { group ->
                        SeedGroupItem(group = group, balance = balances[group.nodeId], dimmed = true, onDelete = { deleteTarget = it })
                    }
                }
            }
        }
    }

    if (showAdd) {
        SeedAddDialog(
            onDismiss = { showAdd = false },
            onConfirm = { ip, port ->
                showAdd = false
                scope.launch { FwmcApi.addSeed(ip, port); onChanged() }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(s.peer.deleteSeed) },
            text = { Text(s.peer.deleteSeedConfirm.format(target.ip, target.port)) },
            confirmButton = {
                TextButton(onClick = {
                    val t = target
                    deleteTarget = null
                    scope.launch { FwmcApi.deleteSeed(t.ip, t.port); onChanged() }
                }) { Text(s.common.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(s.common.cancel) } },
        )
    }
}

@Composable
private fun SeedGroupItem(group: SeedGroup, balance: String? = null, dimmed: Boolean = false, onDelete: (SeedRow) -> Unit) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    val active = group.seeds.any { it.active }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. 钱包地址（一个节点一个钱包）
        MonoText(
            text = group.nodeId.ifBlank { "unknown" },
            fontSize = 11,
            color = if (dimmed) TextSecondary else TextPrimary,
            maxLines = 2,
            modifier = Modifier.clickable {
                copyTextToClipboard(ctx, group.nodeId, s.common.copied)
            },
        )
        // 2. 余额
        if (balance != null) {
            Text(
                text = "$balance zZ",
                fontSize = 11.sp,
                color = if (dimmed) TextSecondary else TextPrimary,
                fontWeight = FontWeight.Medium,
            )
        }
        // 3. 在线状态（节点级，仅显示一次）
        StatusText(active = active)
        // 4. IP 列表（每个 IP 单独测速，速度与 IP 同一行）
        group.seeds.forEach { seed ->
            SeedIpRow(seed = seed, dimmed = dimmed, onDelete = { onDelete(seed) })
        }
    }
}

@Composable
private fun SeedIpRow(seed: SeedRow, dimmed: Boolean = false, onDelete: () -> Unit) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    var latencyMs by remember(seed.address) { mutableStateOf<Long?>(null) }
    var tested by remember(seed.address) { mutableStateOf(false) }
    LaunchedEffect(seed.address) {
        latencyMs = measureSeedLatency(seed.address)
        tested = true
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
    ) {
        MonoText(
            text = seed.address,
            fontSize = 12,
            color = if (dimmed) TextSecondary else TextPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f).clickable {
                copyTextToClipboard(ctx, seed.address, s.common.copied)
            },
        )
        Text(
            text = when {
                !tested -> "…"
                latencyMs != null -> "${latencyMs} ms"
                else -> "—"
            },
            fontSize = 10.sp,
            color = if (latencyMs != null) OnlineGreen else TextMuted,
            modifier = Modifier.padding(start = 8.dp),
        )
        Text(
            text = s.common.delete,
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier
                .clickable(onClick = onDelete)
                .padding(start = 8.dp, end = 2.dp),
        )
    }
}

/** 点击复制地址 / IP 等文本。 */
private fun copyTextToClipboard(ctx: android.content.Context, text: String, toast: String) {
    if (text.isBlank()) return
    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
    android.widget.Toast.makeText(ctx, toast, android.widget.Toast.LENGTH_SHORT).show()
}

/** 测试种子服务器访问速度：HTTP GET /api/version 的往返耗时（毫秒）。 */
private suspend fun measureSeedLatency(address: String): Long? = withContext(Dispatchers.IO) {
    if (address.isBlank()) return@withContext null
    var conn: java.net.HttpURLConnection? = null
    try {
        conn = java.net.URL("http://$address/api/version").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 1500
        conn.readTimeout = 2000
        conn.requestMethod = "GET"
        val start = System.nanoTime()
        val code = conn.responseCode
        if (code in 200..399) (System.nanoTime() - start) / 1_000_000 else null
    } catch (_: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}

@Composable
private fun SeedAddDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    val s = LocalAppStrings.current
    var ip by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.peer.addSeedServer) },
        text = {
            Column {
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it.trim() },
                    label = { Text(s.common.ipAddress) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text(s.peer.port) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = port.toIntOrNull() ?: return@TextButton
                if (ip.isNotBlank() && p > 0) onConfirm(ip, p)
            }) { Text(s.common.ok, color = MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.common.cancel) } },
    )
}

@Composable
private fun StatusDotBig(active: Boolean) {
    val common = LocalAppStrings.current.common
    Surface(shape = RoundedCornerShape(4.dp), color = if (active) OnlineGreen.copy(alpha = 0.15f) else Color(0xFFE0E0E0)) {
        Text(
            text = if (active) common.online else common.offline,
            fontSize = 9.sp,
            color = if (active) OnlineGreen else TextMuted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun WeightsCard() {
    val s = LocalAppStrings.current
    var resourcesJson by remember { mutableStateOf<JSONObject?>(null) }
    var innerIps by remember { mutableStateOf<List<String>>(emptyList()) }
    var externalIps by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        runCatching {
            val obj = JSONObject(FwmcApi.getWeights())
            if (obj.optBoolean("success", false)) {
                resourcesJson = obj.optJSONObject("resources")
                innerIps = toStringList(obj.optJSONArray("inner_ips"))
                externalIps = toStringList(obj.optJSONArray("external_ips"))
            }
        }
    }

    val r = resourcesJson
    SectionCard(title = s.peer.resourceWeight) {
        if (r == null) {
            EmptyHint(s.peer.noWeightData)
        } else {
            InfoGrid(
                listOf(
                    s.peer.publicIpCount to r.optString("public_ip_count"),
                    s.peer.privateIpCount to r.optString("private_ip_count"),
                    s.peer.publicIpv6 to r.optString("public_ipv6_count"),
                )
            )
            Divider()
            InfoGrid(
                listOf(
                    s.peer.publicWeight to r.optString("public_ip_weight"),
                    s.peer.privateWeight to r.optString("private_ip_weight"),
                    s.peer.ipv6Weight to r.optString("public_ipv6_weight"),
                )
            )
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = s.peer.witnessEligibility,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                StatusText(
                    active = r.optBoolean("witness_participation", false),
                    activeLabel = s.peer.eligible,
                    inactiveLabel = s.peer.noPublicEgress,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = s.peer.compositeWeight,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = r.optString("witness_composite_weight", "-"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (innerIps.isNotEmpty() || externalIps.isNotEmpty()) {
                Divider()
                Text(s.server.localServiceAddr, fontSize = 12.sp, color = TextSecondary)
                (externalIps + innerIps).forEach { ip ->
                    MonoText(text = "http://$ip/", fontSize = 10, color = TextSecondary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp),
    )
}

/** ④ 区块浏览：地址余额 + 交易记录（getAddressInfo）。 */
@Composable
private fun ExplorerCard(myAddress: String) {
    val s = LocalAppStrings.current
    var query by remember(myAddress) { mutableStateOf(myAddress) }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun doQuery(addr: String) {
        if (addr.isBlank()) return
        loading = true; err = ""
        scope.launch {
            val r = runCatching { JSONObject(FwmcApi.getAddressInfo(addr.trim())) }
            loading = false
            r.onSuccess { obj ->
                // ok_json 不含 success 字段；err_json 才有 success=false
                if (obj.optBoolean("success", true) && !obj.has("error")) result = obj
                else err = obj.optString("error", s.common.queryFailed)
            }.onFailure { err = it.message ?: s.common.queryFailed }
        }
    }

    SectionCard(title = s.peer.blockBrowser) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(s.peer.inputAddrQuery, fontSize = 12.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { doQuery(query) },
                enabled = !loading && query.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (loading) s.peer.querying else s.appContent.query)
            }
        }
        if (myAddress.isNotEmpty() && query != myAddress) {
            Text(
                text = s.peer.queryAddr,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp).clickable { doQuery(myAddress) },
            )
        }
        if (err.isNotEmpty()) {
            Text(err, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
        }
        val r = result
        if (r != null) {
            Divider()
            InfoGrid(
                listOf(
                    s.peer.addrBalance to formatRawAmount(rawBalanceFromJson(r.toString())),
                    s.peer.totalTxs to (r.optJSONArray("transactions")?.length() ?: 0).toString(),
                )
            )
            val txs = r.optJSONArray("transactions")
            if (txs != null && txs.length() > 0) {
                Divider()
                Text(s.peer.txsCount, fontSize = 12.sp, color = TextSecondary)
                (0 until txs.length()).forEach { i ->
                    val t = txs.getJSONObject(i)
                    val amount = t.optString("amount")
                    val dir = if (t.optString("from_address") == query.trim()) "-" else "+"
                    Column(modifier = Modifier.padding(vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$dir${formatRawAmount(amount)}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dir == "+") OnlineGreen else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            ) {
                                Text(
                                    t.optString("tx_type", "tx"),
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(s.peer.txFromLine.format(t.optString("from_address")), fontSize = 9.sp, color = TextMuted, maxLines = 1)
                        Text(s.peer.txToLine.format(t.optString("to_address")), fontSize = 9.sp, color = TextMuted, maxLines = 1)
                        val ts = t.optLong("timestamp", 0)
                        if (ts > 0) {
                            Text(
                                text = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                                    .format(java.util.Date(ts * 1000)),
                                fontSize = 9.sp,
                                color = TextMuted,
                            )
                        }
                        val hash = t.optString("hash")
                        if (hash.isNotEmpty()) {
                            SelectionContainer {
                                MonoText(text = "hash ${hash.take(24)}…", fontSize = 9, color = TextMuted, maxLines = 1)
                            }
                        }
                    }
                    if (i < txs.length() - 1) Divider()
                }
            } else {
                Divider()
                EmptyHint(s.peer.noTxForAddr)
            }
        }
    }
}

// ============================================================
//  Parsing helpers
// ============================================================

private fun parseWitness(obj: JSONObject): WitnessData {
    fun members(arr: JSONArray?): List<RingMember> =
        arr?.let { a ->
            (0 until a.length()).map { i ->
                val m = a.getJSONObject(i)
                RingMember(
                    ip = m.optString("ip"),
                    port = m.optInt("port", 0),
                    nodeId = m.optString("node_id"),
                    active = m.optBoolean("is_active", false),
                )
            }
        } ?: emptyList()

    val ra = obj.optJSONObject("witness_ring_active")
    val rl = obj.optJSONObject("witness_ring_locked")
    val tickRecords = obj.optJSONArray("witness_tick_records")?.let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TickRecord(
                address = o.optString("address"),
                tickCount = o.optLong("tick_count", 0),
                isFullTime = o.optBoolean("is_full_time", false),
            )
        }
    } ?: emptyList()
    val chain = obj.optJSONObject("witness_chain")?.let { objChain ->
        objChain.keys().asSequence().mapNotNull { k ->
            val o = objChain.optJSONObject(k) ?: return@mapNotNull null
            ChainRow(
                address = o.optString("address", k),
                online = o.optBoolean("is_online", false),
                onlineMinutes = o.optLong("online_minutes", 0),
                tickCount = o.optLong("tick_count", 0),
                weight = o.optString("weight"),
                isCurrent = o.optBoolean("is_current", false),
                ip = o.optString("ip", ""),
                port = o.optInt("port", 0),
                isPublicIp = o.optBoolean("is_public_ip", false),
            )
        }.toList()
    } ?: obj.optJSONArray("witness_chain")?.let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ChainRow(
                address = o.optString("address"),
                online = o.optBoolean("is_online", false),
                onlineMinutes = o.optLong("online_minutes", 0),
                tickCount = o.optLong("tick_count", 0),
                weight = o.optString("weight"),
                isCurrent = o.optBoolean("is_current", false),
                ip = o.optString("ip", ""),
                port = o.optInt("port", 0),
                isPublicIp = o.optBoolean("is_public_ip", false),
            )
        }
    } ?: emptyList()

    // 见证链参与者：合并 tickRecords / witness_chain / ring 成员信息。
    // 同一地址可以同时出现在多个节点/多个 IP 上：ring 成员按 (node_id, ip, port)
    // 全部保留，不能按地址合并成一个而丢失其它节点。
    val ringAll = members(ra?.optJSONArray("members")) + members(rl?.optJSONArray("members"))
    val chainByAddr = chain.associateBy { it.address }
    val tickByAddr = tickRecords.associateBy { it.address }
    val participants = mutableListOf<WitnessParticipant>()
    val seenKeys = hashSetOf<String>()
    val ringAddrSet = ringAll.map { it.nodeId }.filter { it.isNotEmpty() }.toSet()
    for (m in ringAll) {
        if (m.nodeId.isEmpty()) continue
        val key = witnessKey(m.nodeId, m.ip, m.port)
        if (!seenKeys.add(key)) continue
        val tr = tickByAddr[m.nodeId]
        val cr = chainByAddr[m.nodeId]
        participants.add(
            WitnessParticipant(
                address = m.nodeId,
                ip = m.ip,
                port = m.port,
                isPublicIp = isPublicHost(m.ip) || (cr?.isPublicIp == true),
                tickCount = maxOf(tr?.tickCount ?: 0, cr?.tickCount ?: 0),
                isFullTime = tr?.isFullTime ?: false,
                isOnline = cr?.online ?: true,
                isCurrent = cr?.isCurrent ?: true,
                weight = cr?.weight ?: "",
            )
        )
    }
    val handledAddrs = ringAll.map { it.nodeId }.toSet()
    val allAddrs = linkedSetOf<String>().apply {
        addAll(tickByAddr.keys)
        addAll(chainByAddr.keys)
        addAll(ringAll.map { it.nodeId }.filter { it.isNotEmpty() })
    }
    for (addr in allAddrs) {
        if (addr in handledAddrs) continue
        val tr = tickByAddr[addr]
        val cr = chainByAddr[addr]
        val ip = cr?.ip ?: ""
        val port = cr?.port ?: 0
        val key = witnessKey(addr, ip, port)
        if (!seenKeys.add(key)) continue
        val inRing = ringAddrSet.contains(addr)
        participants.add(
            WitnessParticipant(
                address = addr,
                ip = ip,
                port = port,
                isPublicIp = isPublicHost(ip) || (cr?.isPublicIp == true),
                tickCount = tr?.tickCount ?: cr?.tickCount ?: 0,
                isFullTime = tr?.isFullTime ?: false,
                isOnline = cr?.online ?: inRing,
                isCurrent = cr?.isCurrent ?: inRing,
                weight = cr?.weight ?: "",
            )
        )
    }
    participants.sortWith(
        compareByDescending<WitnessParticipant> { it.isPublicIp }
            .thenByDescending { it.tickCount }
    )

    return WitnessData(
        tickCount = obj.optLong("tick_count", 0),
        epoch = obj.optLong("epoch", 0),
        epochTick = obj.optLong("epoch_tick", 0),
        ticksPerEpoch = obj.optLong("ticks_per_epoch", 0),
        nextTickSeconds = obj.optLong("next_tick_seconds", 0),
        ringActiveHash = ra?.optString("ring_hash") ?: "",
        ringActiveEpoch = ra?.optLong("epoch", 0) ?: 0,
        ringActiveMembers = members(ra?.optJSONArray("members")),
        ringLockedHash = rl?.optString("ring_hash") ?: "",
        ringLockedEpoch = rl?.optLong("epoch", 0) ?: 0,
        ringLockedMembers = members(rl?.optJSONArray("members")),
        chain = chain,
        tickRecords = tickRecords,
        tickMax = obj.optLong("witness_tick_max", 0),
        tickRings = obj.optJSONArray("tick_rings")?.let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TickRing(
                    tickIndex = o.optLong("tick_index", 0),
                    ringHash = o.optString("ring_hash"),
                    members = o.optJSONArray("members")?.let { mArr ->
                        (0 until mArr.length()).mapNotNull { j -> runCatching { mArr.getString(j) }.getOrNull() }
                    } ?: emptyList(),
                )
            }
        } ?: emptyList(),
        participants = participants,
    )
}

private fun toStringList(arr: JSONArray?): List<String> {
    arr ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i -> runCatching { arr.getString(i) }.getOrNull() }
}


/** 是否为公网地址（用于把见证环成员并入 seed 展示）。 */
private fun isPublicHost(ip: String): Boolean {
    if (ip.isBlank()) return false
    if (ip.contains(':')) {
        // IPv6：排除回环/链路本地/ULA
        val v = ip.lowercase()
        return v != "::1" && v != "::" && !v.startsWith("fe80") && !v.startsWith("fc") && !v.startsWith("fd")
    }
    val parts = ip.split('.')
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
