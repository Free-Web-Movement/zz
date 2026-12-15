package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.ui.common.Avatar
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.UnreadBadge
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.theme.AppTheme
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.LineColor
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg

import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import io.github.freewebmovement.android.noui.ProfileSync
import io.github.freewebmovement.android.noui.UserProfileData
import io.github.freewebmovement.zz.ui.common.ChatHeaderState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================
//  Data
// ============================================================

internal data class ContactRow(
    val address: String,
    val name: String,
    val avatar: String?,
    val unread: Int,
    val profile: UserProfileData? = null,
)

private data class ConvRow(
    val address: String,
    val lastContent: String,
    val lastTimestamp: Long,
    val unread: Int,
)

private data class ChatMsg(
    val content: String,
    val isSent: Boolean,
    val status: String,
    val timestamp: Long,
)

private data class SessionItem(
    val address: String,
    val name: String,
    val avatar: String?,
    val preview: String,
    val timestamp: Long,
    val unread: Int,
    val online: Boolean = false,
    val profile: UserProfileData? = null,
)

internal fun parseContacts(raw: String): List<ContactRow> = runCatching {
    val obj = JSONObject(raw)
    if (!obj.optBoolean("success", false)) return emptyList()
    obj.optJSONArray("contacts")?.let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val nickname = o.optString("nickname")
            val rawName = o.optString("name")
            val fromRegistry = o.optBoolean("from_registry", false)
            // 优先昵称；联系人名若是自动生成的“Witness:地址/钱包地址”或来自
            // registry 的地址截断，则不当作显示名，交给 UI 用短地址兜底。
            val displayName = when {
                nickname.isNotEmpty() -> nickname
                fromRegistry -> ""
                rawName.startsWith("Witness:") -> ""
                rawName.startsWith("FWMC:Zz:") -> ""
                else -> rawName
            }
            ContactRow(
                address = o.optString("address"),
                name = displayName,
                avatar = o.optString("avatar_path", "").ifEmpty { null },
                unread = o.optInt("unread_count", 0),
            )
        }
    } ?: emptyList()
}.getOrDefault(emptyList())

private fun parseConversations(raw: String): List<ConvRow> = runCatching {
    val obj = JSONObject(raw)
    if (!obj.optBoolean("success", false)) return emptyList()
    obj.optJSONArray("conversations")?.let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ConvRow(
                address = o.optString("contact_address"),
                lastContent = o.optString("last_content"),
                lastTimestamp = o.optLong("last_timestamp", 0),
                unread = o.optInt("unread_count", 0),
            )
        }
    } ?: emptyList()
}.getOrDefault(emptyList())

private fun parseMessages(raw: String): List<ChatMsg> = runCatching {
    val obj = JSONObject(raw)
    if (!obj.optBoolean("success", false)) return emptyList()
    obj.optJSONArray("messages")?.let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ChatMsg(
                content = o.optString("content"),
                isSent = o.optBoolean("is_sent", false),
                status = o.optString("status"),
                timestamp = o.optLong("timestamp", 0) * 1000,
            )
        }
    } ?: emptyList()
}.getOrDefault(emptyList())

/** 微信式单一会话列表：联系人与历史会话按最近时间合并排序。 */
private fun mergeSessions(
    contacts: List<ContactRow>,
    convs: List<ConvRow>,
    noNickname: String,
    online: Set<String>,
    profiles: Map<String, UserProfileData> = emptyMap(),
): List<SessionItem> {
    val convByAddr = convs.associateBy { it.address }
    val items = mutableListOf<SessionItem>()
    val seen = mutableSetOf<String>()
    contacts.forEach { c ->
        // 聊天列表只展示真正有过消息的会话；通讯录/见证链里的节点未聊过不进入聊天列表。
        val conv = convByAddr[c.address] ?: return@forEach
        seen.add(c.address)
        items.add(
            SessionItem(
                address = c.address,
                name = c.name.ifEmpty { noNickname },
                avatar = c.avatar,
                preview = conv?.lastContent ?: "",
                timestamp = conv?.lastTimestamp ?: 0,
                unread = maxOf(c.unread, conv?.unread ?: 0),
                online = online.contains(c.address),
                profile = c.profile,
            )
        )
    }
    convs.forEach { c ->
        if (!seen.contains(c.address)) {
            val prof = profiles[c.address]
            items.add(
                SessionItem(
                    address = c.address,
                    name = prof?.displayName?.ifEmpty { noNickname } ?: noNickname,
                    avatar = prof?.avatar?.ifEmpty { null },
                    preview = c.lastContent,
                    timestamp = c.lastTimestamp,
                    unread = c.unread,
                    online = online.contains(c.address),
                    profile = prof,
                )
            )
        }
    }
    return items.sortedByDescending { it.timestamp }
}

private val FMT_HM = SimpleDateFormat("HH:mm", Locale.getDefault())
private val FMT_FULL_TIME = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

private fun formatListTime(epochSec: Long, yesterdayLabel: String, listDatePattern: String): String {
    if (epochSec <= 0) return ""
    val cal = java.util.Calendar.getInstance()
    val todayStart = cal.apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val t = epochSec * 1000
    return when {
        t >= todayStart -> FMT_HM.format(Date(t))
        t >= todayStart - 86400_000L -> "$yesterdayLabel ${FMT_HM.format(Date(t))}"
        else -> SimpleDateFormat(listDatePattern, Locale.getDefault()).format(Date(t))
    }
}

// ============================================================
//  Tab root: session list <-> chat screen
// ============================================================

@Composable
fun MessageContent(initialChat: Pair<String, String>? = null) {
    var selected by remember { mutableStateOf(initialChat) }
    if (selected == null) {
        SessionList(onOpen = { addr, name -> selected = addr to name })
    } else {
        ChatScreen(
            contact = selected!!.first,
            name = selected!!.second,
            onBack = { selected = null },
        )
    }
}

// ============================================================
//  Session list
// ============================================================

private object SessionListCache {
    var sessions: List<SessionItem> = emptyList()
}

@Composable
private fun SessionList(onOpen: (String, String) -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running
    var sessions by remember { mutableStateOf(SessionListCache.sessions) }

    suspend fun loadSessions() {
        val rawContacts = parseContacts(FwmcApi.getContacts())
        val convs = parseConversations(FwmcApi.getConversations())
        val online = runCatching {
            val peers = JSONObject(FwmcApi.getConnections()).optJSONArray("peers")
                ?: return@runCatching emptySet<String>()
            (0 until peers.length()).mapNotNull { i ->
                val p = peers.getJSONObject(i)
                val addr = p.optString("wallet_addr").ifEmpty { p.optString("node_id") }
                val connected = p.optBoolean("connected", false) ||
                    p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                if (connected && addr.isNotEmpty()) addr else null
            }.toSet()
        }.getOrDefault(emptySet())
        val allAddrs = (rawContacts.map { it.address } + convs.map { it.address }).distinct()
        val prevByAddr = sessions.associateBy { it.address }
        val cachedProfiles = allAddrs.mapNotNull { addr ->
            val p = ProfileSync.cached(addr) ?: prevByAddr[addr]?.profile ?: runCatching { ProfileSync.local(addr) }.getOrNull()
            if (p != null) addr to p else null
        }.toMap()
        val contactsWithCache = rawContacts.map { c ->
            val p = cachedProfiles[c.address]
            if (p != null) c.copy(
                name = p.displayName.ifEmpty { c.name },
                avatar = p.avatar.ifEmpty { c.avatar },
                profile = p,
            ) else c
        }
        // 先立即显示本地（含缓存资料）数据，不被服务器资料拉取阻塞。
        val localSessions = mergeSessions(contactsWithCache, convs, s.contacts.noNickname, online, cachedProfiles)
        if (localSessions != sessions) {
            sessions = localSessions
            SessionListCache.sessions = localSessions
        }
        if (allAddrs.isEmpty()) return
        val profileMap = coroutineScope {
            allAddrs.map { addr ->
                async(Dispatchers.IO) {
                    val p = runCatching { ProfileSync.resolve(addr) }.getOrNull()
                    if (p != null) addr to p else null
                }
            }.awaitAll().filterNotNull().toMap()
        }
        if (profileMap.isNotEmpty()) {
            val contacts = contactsWithCache.map { c ->
                val p = profileMap[c.address] ?: c.profile
                if (p != null) c.copy(
                    name = p.displayName.ifEmpty { c.name },
                    avatar = p.avatar.ifEmpty { c.avatar },
                    profile = p,
                ) else c
            }
            val updatedSessions = mergeSessions(contacts, convs, s.contacts.noNickname, online, profileMap)
            if (sessions != updatedSessions) {
                sessions = updatedSessions
                SessionListCache.sessions = updatedSessions
            }
        }
    }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        loadSessions()
        while (true) {
            delay(4000)
            loadSessions()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(WxBg)) {
        if (!running) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.message.nodeNotRunning, color = TextSecondary, textAlign = TextAlign.Center)
            }
        } else if (sessions.isEmpty()) {
            EmptyHint(s.message.noSessions)
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(sessions, key = { it.address }) { s ->
                    SessionRow(s) { onOpen(s.address, s.name) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 72.dp)
                            .height(0.5.dp)
                            .background(LineColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    if (value.isNotBlank()) DetailRow(label, value)
}

/** 节点详情：完整 profile 字段、钱包地址（可复制）、IP、在线状态。 */
@Composable
internal fun PeerDetailsDialog(
    address: String,
    name: String,
    avatar: String?,
    profile: UserProfileData? = null,
    onDismiss: () -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val ctx = LocalContext.current
    var ip by remember(address) { mutableStateOf("") }
    var online by remember(address) { mutableStateOf(false) }
    var liveProfile by remember(address) { mutableStateOf(profile ?: ProfileSync.cached(address)) }
    LaunchedEffect(address) {
        val cached = ProfileSync.cached(address) ?: ProfileSync.local(address)
        if (cached != null && liveProfile != cached) liveProfile = cached
        runCatching { ProfileSync.resolve(address) }.getOrNull()?.let { if (liveProfile != it) liveProfile = it }
    }
    LaunchedEffect(address) {
        runCatching {
            val obj = JSONObject(FwmcApi.getConnections())
            val peers = obj.optJSONArray("peers")
            if (peers != null) {
                for (i in 0 until peers.length()) {
                    val p = peers.getJSONObject(i)
                    val a = p.optString("wallet_addr").ifEmpty { p.optString("node_id") }
                    if (a == address) {
                        ip = p.optString("ip")
                        online = p.optBoolean("connected", false) ||
                            p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                    }
                }
            }
            if (ip.isEmpty()) {
                val nodes = JSONObject(FwmcApi.getNodes()).optJSONArray("nodes")
                if (nodes != null) {
                    for (i in 0 until nodes.length()) {
                        val o = nodes.getJSONObject(i)
                        if (o.optString("address") == address) {
                            ip = o.optString("ip")
                            online = o.optBoolean("connected", false)
                        }
                    }
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.contacts.nodeDetails) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                DetailRow(s.message.name, name.ifEmpty { s.contacts.noNickname })
                liveProfile?.let { p ->
                    val genderText = when (p.gender) {
                        "male" -> s.profile.male
                        "female" -> s.profile.female
                        "confidential" -> s.profile.confidential
                        else -> p.gender
                    }
                    ProfileRow(s.profile.nickname, p.displayName)
                    ProfileRow(s.profile.gender, genderText)
                    ProfileRow(s.profile.age, if (p.age > 0) p.age.toString() else p.age.toString().takeIf { p.age > 0 } ?: "")
                    ProfileRow(s.profile.height, if (p.heightCm > 0) p.heightCm.toString() else "")
                    ProfileRow(s.profile.weight, if (p.weightKg > 0) p.weightKg.toString() else "")
                    ProfileRow(s.profile.bloodType, p.bloodType)
                    ProfileRow(s.profile.education, p.education)
                    ProfileRow(s.profile.zodiac, p.zodiac)
                    ProfileRow(s.profile.ethnicity, p.ethnicity)
                    ProfileRow(s.profile.occupation, p.occupation)
                    ProfileRow(s.profile.country, p.country)
                    ProfileRow(s.profile.provinceState, p.province)
                    ProfileRow(s.profile.city, p.city)
                    ProfileRow(s.profile.districtCounty, p.county)
                    ProfileRow(s.profile.townTownship, p.town)
                    ProfileRow(s.profile.villageCommunity, p.village)
                    ProfileRow(s.profile.detailAddress, p.homeAddress)
                    ProfileRow(s.fwmcProfile.bio, p.notes)
                }
                DetailRow(s.contacts.walletAddress, address, mono = true, onClick = {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("address", address))
                    android.widget.Toast.makeText(ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT).show()
                })
                DetailRow(s.common.ipAddress, ip.ifEmpty { "—" })
                DetailRow(
                    s.contacts.online,
                    if (online) s.contacts.online else s.contacts.offline,
                    valueColor = if (online) Color(0xFF2E7D32) else TextMuted,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.common.close) } },
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = TextPrimary,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
    ) {
        Text(label, fontSize = 12.sp, color = TextMuted, modifier = Modifier.widthIn(min = 72.dp))
        if (mono) {
            MonoText(text = value, fontSize = 11, color = valueColor, modifier = Modifier.weight(1f))
        } else {
            Text(value, fontSize = 13.sp, color = valueColor, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SessionRow(s: SessionItem, onClick: () -> Unit) {
    val str = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var showDetails by remember(s.address) { mutableStateOf(false) }
    var showMenu by remember(s.address) { mutableStateOf(false) }
    if (showDetails) {
        PeerDetailsDialog(address = s.address, name = s.name, avatar = s.avatar, profile = s.profile, onDismiss = { showDetails = false })
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Avatar(name = s.name, dataUri = s.avatar, size = 48.dp, status = s.online)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = s.name,
                fontSize = 16.sp,
                color = TextPrimary,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = s.preview.ifEmpty { str.message.startChat },
                fontSize = 13.sp,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        // 时间与三点菜单固定在右侧同一列并右对齐，不随文案/未读数变化而移动。
        Column(
            modifier = Modifier.width(64.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = formatListTime(s.timestamp, str.message.yesterday, str.message.listDateFormat),
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.CenterEnd) {
                    UnreadBadge(s.unread)
                }
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = str.contacts.details,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(str.contacts.details) },
                            onClick = { showMenu = false; showDetails = true },
                        )
                    }
                }
            }
        }
    }
}

// ============================================================
//  Chat screen
// ============================================================

private val EMOJIS = listOf(
    "😀","😁","😂","🤣","😊","😍","😘","😜","🤔","😎",
    "😢","😭","😡","🥳","🤗","😴","🙄","😏","🤝","👍",
    "👎","👏","🙏","💪","🔥","❤️","💔","✨","🎉","🎁",
    "🌹","🍀","☀️","🌙","⚡","🌈","🍕","🍺","☕","⚽",
)

private sealed class ChatEntry {
    data class Time(val text: String) : ChatEntry()
    data class Msg(val msg: ChatMsg) : ChatEntry()
}

/** 消息间隔超过 5 分钟时插入居中时间标签（微信样式）。 */
private fun decorate(msgs: List<ChatMsg>): List<ChatEntry> {
    val out = mutableListOf<ChatEntry>()
    var last = 0L
    msgs.forEach { m ->
        if (out.isEmpty() || m.timestamp - last >= 5 * 60_000L) {
            out.add(ChatEntry.Time(FMT_FULL_TIME.format(Date(m.timestamp))))
        }
        out.add(ChatEntry.Msg(m))
        last = m.timestamp
    }
    return out
}

@Composable
fun ChatScreen(contact: String, name: String, onBack: () -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var msgs by remember { mutableStateOf<List<ChatMsg>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val errorColor = MaterialTheme.colorScheme.error
    var peerProfile by remember(contact) { mutableStateOf<UserProfileData?>(ProfileSync.cached(contact)) }
    var showProfile by remember(contact) { mutableStateOf(false) }
    val displayName = peerProfile?.displayName?.ifEmpty { name }?.ifEmpty {
        io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current.contacts.noNickname
    } ?: name.ifEmpty { io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current.contacts.noNickname }

    val displayAvatar = peerProfile?.avatar?.ifEmpty { null }
    DisposableEffect(contact, displayName, displayAvatar, peerProfile) {
        ChatHeaderState.title = displayName
        ChatHeaderState.avatar = displayAvatar
        ChatHeaderState.profile = peerProfile
        ChatHeaderState.onInfoClick = { showProfile = true }
        ChatHeaderState.onBack = onBack
        onDispose {
            if (ChatHeaderState.title == displayName) {
                ChatHeaderState.title = null
                ChatHeaderState.avatar = null
                ChatHeaderState.profile = null
                ChatHeaderState.onInfoClick = null
                ChatHeaderState.onBack = null
            }
        }
    }
    if (showProfile) {
        PeerDetailsDialog(
            address = contact,
            name = displayName,
            avatar = displayAvatar,
            profile = peerProfile,
            onDismiss = { showProfile = false },
        )
    }

    LaunchedEffect(contact) {
        // 先用内存/本地缓存立即渲染，再后台刷新；有变化才更新。
        val local = ProfileSync.cached(contact) ?: ProfileSync.local(contact)
        if (local != null && peerProfile != local) peerProfile = local
        while (true) {
            runCatching { ProfileSync.resolve(contact) }.getOrNull()?.let { p ->
                if (peerProfile != p) peerProfile = p
            }
            delay(3000)
        }
    }

    LaunchedEffect(contact, refresh) {
        msgs = parseMessages(FwmcApi.getChatMessages(contact))
    }
    LaunchedEffect(contact) {
        while (true) {
            delay(4000)
            msgs = parseMessages(FwmcApi.getChatMessages(contact))
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(WxBg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        // messages
        val entries = remember(msgs) { decorate(msgs) }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp),
        ) {
            if (entries.isEmpty()) {
                item { EmptyHint(s.message.noMessages) }
            }
            items(entries.asReversed()) { entry ->
                when (entry) {
                    is ChatEntry.Time -> CenterTime(entry.text)
                    is ChatEntry.Msg -> Bubble(entry.msg)
                }
            }
        }
        // emoji picker
        if (showEmoji) {
            Surface(color = CardBg) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(10),
                    modifier = Modifier.fillMaxWidth().height(160.dp).padding(6.dp),
                ) {
                    items(EMOJIS) { e ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { input += e },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = e, fontSize = 20.sp)
                        }
                    }
                }
            }
        }
        // input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = "😊",
                fontSize = 24.sp,
                modifier = Modifier
                    .clickable { showEmoji = !showEmoji }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(s.message.inputHint, color = TextMuted) },
                modifier = Modifier.weight(1f),
                maxLines = 4,
                shape = RoundedCornerShape(8.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = LineColor,
                    focusedBorderColor = AppTheme.preset.primary,
                ),
            )
            Button(
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty()) return@Button
                    input = ""
                    scope.launch {
                        FwmcApi.sendChat(contact, text)
                        refresh++
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text(s.message.send)
            }
        }
    }
}

@Composable
private fun CenterTime(text: String) {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(text = text, fontSize = 11.sp, color = TextMuted)
    }
}

@Composable
private fun Bubble(msg: ChatMsg) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = if (msg.isSent) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 12.dp, topEnd = 12.dp,
                bottomStart = if (msg.isSent) 12.dp else 4.dp,
                bottomEnd = if (msg.isSent) 4.dp else 12.dp,
            ),
            color = if (msg.isSent) AppTheme.preset.bubble else CardBg,
        ) {
            Text(
                text = msg.content,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                color = TextPrimary,
                modifier = Modifier
                    .widthIn(max = 272.dp)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
internal fun AddContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, address: String) -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.message.addContact) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.message.name) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(s.message.fwmcAddress) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank() && address.isNotBlank()) onConfirm(name.trim(), address.trim()) },
            ) { Text(s.common.confirm, color = MaterialTheme.colorScheme.primary) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.common.cancel) }
        },
    )
}
