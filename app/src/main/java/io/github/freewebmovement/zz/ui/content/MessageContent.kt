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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import java.math.BigDecimal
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
    val kind: String = "text",
    val amountRaw: String = "",
    val note: String = "",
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

private data class GroupMember(
    val addr: String,
    val role: String,
    val status: String,
)

private data class GroupRow(
    val groupId: String,
    val name: String,
    val description: String,
    val ownerAddr: String,
    val members: List<String>,
    val memberDetails: List<GroupMember> = emptyList(),
    val avatarPath: String?,
    val myStatus: String = "active",
    val myRole: String = "member",
    val isOwner: Boolean = false,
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

private const val ZZ_TX_PREFIX = "__ZZ_TX__:"
private const val ZZ_RED_PREFIX = "__ZZ_RED__:"

private fun parseSpecialContent(raw: String): Triple<String, String, String>? {
    val (kind, body) = when {
        raw.startsWith(ZZ_TX_PREFIX) -> "transfer" to raw.removePrefix(ZZ_TX_PREFIX)
        raw.startsWith(ZZ_RED_PREFIX) -> "red_envelope" to raw.removePrefix(ZZ_RED_PREFIX)
        else -> return null
    }
    return runCatching {
        val o = JSONObject(body)
        Triple(kind, o.opt("amount")?.toString().orEmpty(), o.optString("note", ""))
    }.getOrNull()
}

private fun encodeSpecial(kind: String, amountRaw: String, note: String): String {
    val prefix = if (kind == "red_envelope") ZZ_RED_PREFIX else ZZ_TX_PREFIX
    val o = JSONObject().put("amount", amountRaw).put("note", note)
    return prefix + o.toString()
}

private val COIN_SCALE_DEC = BigDecimal("10000000000")

private fun parseCoinAmount(text: String): Long? {
    val v = runCatching { BigDecimal(text.trim()) }.getOrNull() ?: return null
    if (v <= BigDecimal.ZERO) return null
    val raw = runCatching { v.multiply(COIN_SCALE_DEC).stripTrailingZeros().longValueExact() }.getOrNull() ?: return null
    return if (raw > 0) raw else null
}


private fun parseGroups(raw: String, myAddress: String): List<GroupRow> = runCatching {
    val obj = JSONObject(raw)
    if (!obj.optBoolean("success", false)) return emptyList()
    obj.optJSONArray("groups")?.let { arr ->
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val gid = o.optString("group_id")
            if (gid.isEmpty()) return@mapNotNull null
            val membersArr = o.optJSONArray("members")
            val details = buildList {
                if (membersArr != null) for (j in 0 until membersArr.length()) {
                    val m = membersArr.getJSONObject(j)
                    val a = m.optString("member_addr")
                    if (a.isNotEmpty()) add(
                        GroupMember(
                            addr = a,
                            role = m.optString("role", "member"),
                            status = m.optString("status", "active"),
                        )
                    )
                }
            }
            val owner = o.optString("owner_addr")
            GroupRow(
                groupId = gid,
                name = o.optString("name"),
                description = o.optString("description"),
                avatarPath = o.optString("avatar_path", "").ifEmpty { null },
                ownerAddr = owner,
                members = details.map { it.addr },
                memberDetails = details,
                myStatus = o.optString("my_status", ""),
                myRole = o.optString("my_role", if (owner.isNotEmpty() && owner == myAddress) "owner" else "member"),
                isOwner = owner.isNotEmpty() && owner == myAddress,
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
            val rawContent = o.optString("content")
            val parsed = parseSpecialContent(rawContent)
            ChatMsg(
                content = parsed?.third ?: rawContent,
                isSent = o.optBoolean("is_sent", false),
                status = o.optString("status"),
                timestamp = o.optLong("timestamp", 0) * 1000,
                kind = parsed?.first ?: "text",
                amountRaw = parsed?.second ?: "",
                note = parsed?.third ?: "",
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

private sealed class ChatTarget {
    data class Direct(val address: String, val name: String) : ChatTarget()
    data class Group(val groupId: String, val name: String) : ChatTarget()
}

@Composable
fun MessageContent(initialChat: Pair<String, String>? = null) {
    var selected by remember { mutableStateOf<ChatTarget?>(initialChat?.let { ChatTarget.Direct(it.first, it.second) }) }
    when (val t = selected) {
        null -> SessionList(
            onOpen = { addr, name -> selected = ChatTarget.Direct(addr, name) },
            onOpenGroup = { id, name -> selected = ChatTarget.Group(id, name) },
        )
        is ChatTarget.Direct -> ChatScreen(
            contact = t.address,
            name = t.name,
            onBack = { selected = null },
        )
        is ChatTarget.Group -> GroupChatScreen(
            groupId = t.groupId,
            name = t.name,
            onBack = { selected = null },
        )
    }
}

// ============================================================
//  Session list
// ============================================================

private object ChatMsgsCache {
    private val map = HashMap<String, List<ChatMsg>>()
    fun get(contact: String): List<ChatMsg> = map[contact] ?: emptyList()
    fun put(contact: String, msgs: List<ChatMsg>) {
        if (map[contact] != msgs) map[contact] = msgs
    }
}

private object SessionListCache {
    private var owner: String = ""
    var sessions: List<SessionItem> = emptyList()
        private set

    fun get(ownerKey: String): List<SessionItem> {
        if (owner != ownerKey) {
            owner = ownerKey
            sessions = emptyList()
        }
        return sessions
    }

    fun put(ownerKey: String, value: List<SessionItem>) {
        owner = ownerKey
        sessions = value
    }
}

@Composable
private fun SessionList(onOpen: (String, String) -> Unit, onOpenGroup: (String, String) -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running
    val sessionKey = "${FwmcSession.current?.first ?: ""}|${node.address}"
    var sessions by remember(sessionKey) { mutableStateOf(SessionListCache.get(sessionKey)) }
    var groups by remember(sessionKey) { mutableStateOf<List<GroupRow>>(emptyList()) }
    var showCreate by remember { mutableStateOf(false) }
    var showJoin by remember { mutableStateOf(false) }
    var editGroup by remember { mutableStateOf<GroupRow?>(null) }
    var deleteGroup by remember { mutableStateOf<GroupRow?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun loadSessions() {
        val rawContacts = parseContacts(FwmcApi.getContacts())
        val convs = parseConversations(FwmcApi.getConversations())
        val myAddr = runCatching { JSONObject(FwmcApi.getData()).optString("my_address") }.getOrDefault("")
        val groupRaw = runCatching { FwmcApi.getGroups() }.getOrDefault("{}")
        val parsedGroups = parseGroups(groupRaw, myAddr)
        if (parsedGroups != groups) groups = parsedGroups
        val online = runCatching {
            io.github.freewebmovement.android.noui.OnlineStatus.onlineAddresses()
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
            SessionListCache.put(sessionKey, localSessions)
        }
        if (allAddrs.isEmpty()) return
        // 已有本地缓存资料的联系人不再重复远端拉取，避免列表随轮询变化。
        val needProfile = allAddrs.filter { addr ->
            ProfileSync.cached(addr) == null && prevByAddr[addr]?.profile == null
        }
        if (needProfile.isEmpty()) return
        val profileMap = coroutineScope {
            needProfile.map { addr ->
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
                SessionListCache.put(sessionKey, updatedSessions)
            }
        }
    }

    LaunchedEffect(running, sessionKey) {
        if (!running) return@LaunchedEffect
        loadSessions()
        while (true) {
            delay(4000)
            loadSessions()
        }
    }

    if (showCreate) {
        GroupEditDialog(
            title = s.message.createGroup,
            initial = null,
            myAddress = node.address,
            onDismiss = { showCreate = false },
            onSaved = { showCreate = false; scope.launch { loadSessions() } },
        )
    }
    if (showJoin) {
        JoinGroupDialog(
            onDismiss = { showJoin = false },
            onJoined = { showJoin = false; scope.launch { loadSessions() } },
        )
    }
    editGroup?.let { g ->
        GroupEditDialog(
            title = s.message.editGroup,
            initial = g,
            myAddress = node.address,
            onDismiss = { editGroup = null },
            onSaved = { editGroup = null; scope.launch { loadSessions() } },
        )
    }
    deleteGroup?.let { g ->
        AlertDialog(
            onDismissRequest = { deleteGroup = null },
            title = { Text(s.message.deleteGroup) },
            text = { Text(s.message.confirmDeleteGroup) },
            confirmButton = {
                TextButton(onClick = {
                    val target = g
                    deleteGroup = null
                    scope.launch {
                        runCatching { FwmcApi.deleteGroup(target.groupId) }
                        loadSessions()
                    }
                }) { Text(s.common.confirm, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteGroup = null }) { Text(s.common.cancel) } },
        )
    }

    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf(s.tabs.sessions, s.message.groups)

    Column(modifier = Modifier.fillMaxSize().background(WxBg)) {
        if (!running) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.message.nodeNotRunning, color = TextSecondary, textAlign = TextAlign.Center)
            }
        } else {
            io.github.freewebmovement.zz.ui.common.SubTabs(tabs = tabs, selected = tab, onSelect = { tab = it })
            when (tab) {
                0 -> {
                    if (sessions.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyHint(s.message.noSessions)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(sessions, key = { it.address }) { item ->
                                SessionRow(item) { onOpen(item.address, item.name) }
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
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.message.groups, fontSize = 15.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(s.message.joinGroup, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, modifier = Modifier.clickable { showJoin = true }.padding(horizontal = 8.dp))
                            Text("+", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp, modifier = Modifier.clickable { showCreate = true }.padding(horizontal = 8.dp))
                        }
                        if (groups.isEmpty()) {
                            EmptyHint(s.message.noGroups)
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(groups, key = { "g:" + it.groupId }) { g ->
                                    GroupRowItem(
                                        g = g,
                                        onOpen = { onOpenGroup(g.groupId, g.name.ifEmpty { g.groupId }) },
                                        onEdit = { editGroup = g },
                                        onDelete = { deleteGroup = g },
                                        onInviteDecide = { approve ->
                                            scope.launch {
                                                FwmcApi.decideGroupInvite(g.groupId, g.ownerAddr, approve)
                                                loadSessions()
                                            }
                                        },
                                    )
                                    Box(modifier = Modifier.fillMaxWidth().padding(start = 72.dp).height(0.5.dp).background(LineColor))
                                }
                            }
                        }
                    }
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
                        }
                    }
                }
            }
            online = runCatching {
                io.github.freewebmovement.android.noui.OnlineStatus.onlineAddresses().contains(address)
            }.getOrDefault(false)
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
            val previewParsed = parseSpecialContent(s.preview)
            val previewText = when (previewParsed?.first) {
                "transfer" -> "[${str.message.transfer}] ${io.github.freewebmovement.zz.ui.common.formatRawAmount(previewParsed.second)} zZ"
                "red_envelope" -> "[${str.message.redEnvelope}]"
                else -> s.preview
            }
            Text(
                text = previewText.ifEmpty { str.message.startChat },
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
    var msgs by remember(contact) { mutableStateOf(ChatMsgsCache.get(contact)) }
    var input by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var actionKind by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var sendingGift by remember { mutableStateOf(false) }
    var giftError by remember { mutableStateOf("") }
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

    suspend fun reloadMessages() {
        val next = parseMessages(FwmcApi.getChatMessages(contact))
        if (next != msgs) {
            msgs = next
            ChatMsgsCache.put(contact, next)
        }
    }
    LaunchedEffect(contact, refresh) { reloadMessages() }
    LaunchedEffect(contact) {
        while (true) {
            delay(4000)
            reloadMessages()
        }
    }

    actionKind?.let { kind ->
        AlertDialog(
            onDismissRequest = { if (!sendingGift) actionKind = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(),
            title = null,
            text = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                            placeholder = { Text(s.message.amount, maxLines = 1, fontSize = 14.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            placeholder = { Text(s.message.noteOptional, maxLines = 1, fontSize = 14.sp) },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        )
                    }
                    if (giftError.isNotEmpty()) {
                        Text(
                            text = giftError,
                            color = errorColor,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !sendingGift && parseCoinAmount(amountText) != null,
                    onClick = {
                        val raw = parseCoinAmount(amountText) ?: return@TextButton
                        sendingGift = true
                        giftError = ""
                        scope.launch {
                            val res = FwmcApi.transfer(contact, raw)
                            val obj = runCatching { JSONObject(res) }.getOrNull()
                            val ok = obj?.optBoolean("success", false) == true
                            if (ok) {
                                runCatching { FwmcApi.sendChat(contact, encodeSpecial(kind, raw.toString(), noteText.trim())) }
                                sendingGift = false
                                actionKind = null
                                amountText = ""
                                noteText = ""
                                refresh++
                            } else {
                                sendingGift = false
                                giftError = obj?.optString("error", "").orEmpty().ifEmpty { s.appContent.requestFailed }
                            }
                        }
                    },
                ) { Text(if (sendingGift) s.appContent.sending else s.common.confirm, color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { actionKind = null }) { Text(s.common.cancel) }
            },
        )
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
        if (showActions) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBg)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.message.transfer,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable {
                            showActions = false
                            amountText = ""
                            noteText = ""
                            giftError = ""
                            actionKind = "transfer"
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                Text(
                    text = s.message.redEnvelope,
                    fontSize = 14.sp,
                    color = Color(0xFFD9534F),
                    modifier = Modifier
                        .clickable {
                            showActions = false
                            amountText = ""
                            noteText = ""
                            giftError = ""
                            actionKind = "red_envelope"
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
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
                text = "+",
                fontSize = 24.sp,
                modifier = Modifier
                    .clickable { showActions = !showActions }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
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
private fun GroupRowItem(
    g: GroupRow,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInviteDecide: (Boolean) -> Unit,
) {
    val str = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var showMenu by remember(g.groupId) { mutableStateOf(false) }
    val isInvited = g.myStatus == "invited"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .then(if (isInvited) Modifier else Modifier.clickable(onClick = onOpen))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Avatar(name = g.name.ifEmpty { g.groupId }, dataUri = g.avatarPath, size = 48.dp, status = false)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(g.name.ifEmpty { g.groupId }, fontSize = 16.sp, color = TextPrimary, maxLines = 1)
            Text(
                when {
                    isInvited -> "${str.message.invited} · ${str.message.owner}: ${g.ownerAddr.takeLast(8)}"
                    g.description.isNotBlank() -> g.description
                    else -> str.message.memberCount.format(g.memberDetails.count { it.status == "active" })
                },
                fontSize = 13.sp, color = TextSecondary, maxLines = 1, modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (isInvited) {
            TextButton(onClick = { onInviteDecide(false) }) { Text(str.message.reject) }
            TextButton(onClick = { onInviteDecide(true) }) { Text(str.message.accept) }
        } else {
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = str.common.edit, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text(str.message.editGroup) }, onClick = { showMenu = false; onEdit() })
                    DropdownMenuItem(text = { Text(str.message.deleteGroup) }, onClick = { showMenu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun GroupEditDialog(
    title: String,
    initial: GroupRow?,
    myAddress: String,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var name by remember(initial?.groupId) { mutableStateOf(initial?.name ?: "") }
    var desc by remember(initial?.groupId) { mutableStateOf(initial?.description ?: "") }
    val groupId = remember(initial?.groupId) { initial?.groupId ?: java.util.UUID.randomUUID().toString() }
    var avatar by remember(initial?.groupId) { mutableStateOf(initial?.avatarPath ?: "") }
    var avatarBase64 by remember(initial?.groupId) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }

    val avatarPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { picked: android.net.Uri? ->
        if (picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = runCatching {
                ctx.contentResolver.openInputStream(picked)?.use { input ->
                    val bmp = android.graphics.BitmapFactory.decodeStream(input) ?: return@use null
                    val maxDim = 512
                    val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
                    val scaled = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(
                        bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true
                    ) else bmp
                    val out = java.io.ByteArrayOutputStream()
                    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    if (scaled !== bmp) scaled.recycle()
                    bmp.recycle()
                    out.toByteArray()
                }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                avatarBase64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                avatar = "data:image/jpeg;base64,$avatarBase64"
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color(0xFFE8E8E8), RoundedCornerShape(28.dp))
                            .clickable {
                                avatarPicker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val avatarModel = remember(avatar) {
                            if (avatar.startsWith("data:image")) {
                                val b64 = avatar.substringAfter(",", "")
                                runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
                            } else null
                        }
                        if (avatarModel != null) {
                            val bmp = remember(avatar) { runCatching { android.graphics.BitmapFactory.decodeByteArray(avatarModel, 0, avatarModel.size) }.getOrNull() }
                            if (bmp != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = s.profile.avatar,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(28.dp)),
                                )
                            } else {
                                Text(name.trim().ifEmpty { "G" }.take(1).uppercase(), fontSize = 20.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text(
                                text = name.trim().ifEmpty { "G" }.take(1).uppercase(),
                                fontSize = 20.sp, color = TextSecondary, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.message.groupId, fontSize = 12.sp, color = TextSecondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WxBg, RoundedCornerShape(6.dp))
                                .clickable {
                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("groupId", groupId))
                                    android.widget.Toast.makeText(ctx, s.common.copied, android.widget.Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(groupId, fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 2)
                            Spacer(Modifier.width(8.dp))
                            Text(s.common.copy, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(s.message.groupIdHint, fontSize = 11.sp, color = TextMuted, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.message.groupName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(s.message.groupDesc) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                )
                if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && name.trim().isNotEmpty(), onClick = {
                saving = true; err = ""
                scope.launch {
                    val membersCsv = initial?.members?.filter { it != myAddress }?.joinToString(",") ?: ""
                    val avatarToSave = if (avatarBase64 != null) "data:image/jpeg;base64,$avatarBase64" else (initial?.avatarPath ?: "")
                    // 新建群必须承接上一个群创建产生的 hash（群操作链表 pre_hash）
                    val preHash = if (initial == null) {
                        runCatching { JSONObject(FwmcApi.getGroupOpHead()).optString("last_create_hash") }.getOrDefault("")
                    } else ""
                    val res = FwmcApi.upsertGroup(groupId, name.trim(), desc.trim(), avatarToSave, membersCsv, preHash)
                    val ok = runCatching { JSONObject(res).optBoolean("success", false) }.getOrDefault(false)
                    if (ok) {
                        onSaved()
                    } else {
                        err = runCatching { JSONObject(res).optString("error") }.getOrDefault(s.appContent.requestFailed)
                        saving = false
                    }
                }
            }) { Text(s.common.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.common.cancel) } },
    )
}

@Composable
private fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onJoined: () -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupId by remember { mutableStateOf("") }
    var ownerAddr by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(s.message.joinGroup) },
        text = {
            Column {
                OutlinedTextField(
                    value = groupId,
                    onValueChange = { groupId = it },
                    label = { Text(s.message.groupId) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ownerAddr,
                    onValueChange = { ownerAddr = it },
                    label = { Text(s.message.groupOwnerAddr) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && groupId.trim().isNotEmpty() && ownerAddr.trim().isNotEmpty(),
                onClick = {
                    saving = true; err = ""
                    scope.launch {
                        val res = FwmcApi.requestJoinGroup(groupId.trim(), ownerAddr.trim())
                        val ok = runCatching { JSONObject(res).optBoolean("success", false) }.getOrDefault(false)
                        if (ok) {
                            android.widget.Toast.makeText(ctx, s.message.joinRequestSent, android.widget.Toast.LENGTH_SHORT).show()
                            onJoined()
                        } else {
                            err = runCatching { JSONObject(res).optString("error") }.getOrDefault(s.appContent.requestFailed)
                            saving = false
                        }
                    }
                },
            ) { Text(s.common.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.common.cancel) } },
    )
}

@Composable
private fun InviteMemberDialog(
    groupId: String,
    onDismiss: () -> Unit,
    onInvited: () -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var addr by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(s.message.inviteMember) },
        text = {
            Column {
                OutlinedTextField(
                    value = addr,
                    onValueChange = { addr = it },
                    label = { Text(s.message.inviteMemberHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && addr.trim().isNotEmpty(),
                onClick = {
                    saving = true; err = ""
                    scope.launch {
                        val res = FwmcApi.inviteGroupMember(groupId, addr.trim())
                        val ok = runCatching { JSONObject(res).optBoolean("success", false) }.getOrDefault(false)
                        if (ok) {
                            android.widget.Toast.makeText(ctx, s.message.inviteSent, android.widget.Toast.LENGTH_SHORT).show()
                            onInvited()
                        } else {
                            err = runCatching { JSONObject(res).optString("error") }.getOrDefault(s.appContent.requestFailed)
                            saving = false
                        }
                    }
                },
            ) { Text(s.common.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.common.cancel) } },
    )
}

@Composable
private fun GroupMembersDialog(
    group: GroupRow,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingAction by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) } // addr, action(remove/ban/setAdmin), bool
    val myRole = if (group.isOwner) "owner" else group.myRole
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.message.groupMembers) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                val visible = group.memberDetails.filter { it.status != "left" && it.status != "rejected" }
                if (visible.isEmpty()) {
                    Text(s.message.noGroups, color = TextMuted, fontSize = 13.sp)
                }
                for (m in visible) {
                    val roleLabel = when {
                        m.status == "invited" -> s.message.invited
                        m.status == "banned" -> s.message.banned
                        m.role == "owner" -> s.message.owner
                        m.role == "admin" -> s.message.admin
                        else -> s.message.members
                    }
                    val canManageTarget = m.status == "active" && m.addr != group.ownerAddr && m.role != "owner" && m.addr != ""
                    val isAdmin = m.role == "admin"
                    val canRemoveBan = canManageTarget && (group.isOwner || (myRole == "admin" && !isAdmin))
                    val canSetAdmin = group.isOwner && canManageTarget
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.addr.takeLast(12), fontSize = 13.sp, color = TextPrimary)
                            Text(roleLabel, fontSize = 11.sp, color = TextMuted)
                        }
                        if (canSetAdmin) {
                            TextButton(onClick = { pendingAction = Triple(m.addr, "setAdmin", !isAdmin) }) {
                                Text(if (isAdmin) s.message.unsetAdmin else s.message.setAdmin, fontSize = 11.sp)
                            }
                        }
                        if (canRemoveBan) {
                            TextButton(onClick = { pendingAction = Triple(m.addr, "remove", false) }) { Text(s.message.removeMember, fontSize = 11.sp) }
                            TextButton(onClick = { pendingAction = Triple(m.addr, "ban", true) }) { Text(s.message.banMember, fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.common.confirm) } },
    )
    pendingAction?.let { (addr, action, flag) ->
        val title = when (action) {
            "ban" -> s.message.banMember
            "remove" -> s.message.removeMember
            else -> if (flag) s.message.setAdmin else s.message.unsetAdmin
        }
        val body = when (action) {
            "ban" -> s.message.confirmBanMember
            "remove" -> s.message.confirmRemoveMember
            else -> if (flag) s.message.setAdmin else s.message.unsetAdmin
        }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    pendingAction = null
                    scope.launch {
                        val res = when (action) {
                            "ban" -> FwmcApi.banGroupMember(group.groupId, addr)
                            "remove" -> FwmcApi.removeGroupMember(group.groupId, addr)
                            else -> FwmcApi.setGroupAdmin(group.groupId, addr, flag)
                        }
                        val ok = runCatching { JSONObject(res).optBoolean("success", false) }.getOrDefault(false)
                        if (ok) {
                            val msg = when (action) {
                                "ban" -> s.message.memberBanned
                                "remove" -> s.message.memberRemoved
                                else -> if (flag) s.message.adminSet else s.message.adminUnset
                            }
                            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                            onChanged()
                        }
                    }
                }) { Text(s.common.confirm, color = if (action == "ban") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { pendingAction = null }) { Text(s.common.cancel) } },
        )
    }
}

@Composable
fun GroupChatScreen(groupId: String, name: String, onBack: () -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var msgs by remember(groupId) { mutableStateOf<List<ChatMsg>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var showInvite by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    var groupInfo by remember(groupId) { mutableStateOf<GroupRow?>(null) }
    var myAddr by remember(groupId) { mutableStateOf("") }
    var joinRequests by remember(groupId) { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()

    DisposableEffect(groupId, name) {
        ChatHeaderState.title = name
        ChatHeaderState.avatar = null
        ChatHeaderState.profile = null
        ChatHeaderState.onInfoClick = null
        ChatHeaderState.onBack = onBack
        onDispose {
            if (ChatHeaderState.title == name) {
                ChatHeaderState.title = null
                ChatHeaderState.avatar = null
                ChatHeaderState.profile = null
                ChatHeaderState.onInfoClick = null
                ChatHeaderState.onBack = null
            }
        }
    }

    suspend fun reload() {
        val next = parseMessages(FwmcApi.getGroupMessages(groupId))
        if (next != msgs) msgs = next
        if (myAddr.isEmpty()) {
            myAddr = runCatching { JSONObject(FwmcApi.getData()).optString("my_address") }.getOrDefault("")
        }
        val gRaw = runCatching { FwmcApi.getGroups() }.getOrDefault("{}")
        val g = parseGroups(gRaw, myAddr).firstOrNull { it.groupId == groupId }
        if (g != null && g != groupInfo) groupInfo = g
        if (g?.isOwner == true) {
            val req = runCatching {
                val o = JSONObject(FwmcApi.getGroupJoinRequests(groupId))
                val arr = o.optJSONArray("requests")
                buildList {
                    if (arr != null) for (i in 0 until arr.length()) {
                        val m = arr.getJSONObject(i).optString("member_addr")
                        if (m.isNotEmpty()) add(m)
                    }
                }
            }.getOrDefault(emptyList())
            if (req != joinRequests) joinRequests = req
        }
    }
    LaunchedEffect(groupId, refresh) { reload() }
    LaunchedEffect(groupId) { while (true) { delay(4000); reload() } }

    if (showInvite) {
        InviteMemberDialog(
            groupId = groupId,
            onDismiss = { showInvite = false },
            onInvited = { showInvite = false; refresh++ },
        )
    }
    groupInfo?.let { g ->
        if (showMembers) {
            GroupMembersDialog(
                group = g,
                onDismiss = { showMembers = false },
                onChanged = { refresh++ },
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(WxBg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        val info = groupInfo
        val isManager = info != null && (info.isOwner || info.myRole == "admin")
        val canManage = isManager
        if (canManage) {
            Row(
                modifier = Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.message.memberCount.format(info!!.memberDetails.count { it.status == "active" }),
                    fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                TextButton(onClick = { showInvite = true }) { Text(s.message.inviteMember, fontSize = 13.sp) }
                TextButton(onClick = { showMembers = true }) { Text(s.message.groupMembers, fontSize = 13.sp) }
            }
        }
        if ((groupInfo?.isOwner == true || groupInfo?.myRole == "admin") && joinRequests.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(s.message.joinRequests, fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                for (addr in joinRequests) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(addr.takeLast(12), fontSize = 13.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            scope.launch {
                                FwmcApi.decideGroupJoin(groupId, addr, false)
                                refresh++
                            }
                        }) { Text(s.message.reject, fontSize = 12.sp) }
                        TextButton(onClick = {
                            scope.launch {
                                FwmcApi.decideGroupJoin(groupId, addr, true)
                                refresh++
                            }
                        }) { Text(s.message.accept, fontSize = 12.sp) }
                    }
                }
            }
        }
        val entries = remember(msgs) { decorate(msgs) }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp),
        ) {
            if (entries.isEmpty()) item { EmptyHint(s.message.noMessages) }
            items(entries.asReversed()) { entry ->
                when (entry) {
                    is ChatEntry.Time -> CenterTime(entry.text)
                    is ChatEntry.Msg -> Bubble(entry.msg)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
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
                    scope.launch { FwmcApi.sendGroupMessage(groupId, text); refresh++ }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(s.message.send) }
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
    val str = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val isTransfer = msg.kind == "transfer"
    val isRed = msg.kind == "red_envelope"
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
            color = when {
                isRed -> Color(0xFFD9534F)
                isTransfer -> Color(0xFFF5A623)
                msg.isSent -> AppTheme.preset.bubble
                else -> CardBg
            },
        ) {
            if (isTransfer || isRed) {
                val amount = runCatching {
                    io.github.freewebmovement.zz.ui.common.formatRawAmount(msg.amountRaw)
                }.getOrDefault("0")
                val statusText = if (msg.isSent) {
                    if (isRed) str.message.redEnvelopeSent else str.message.transferSent
                } else {
                    if (isRed) str.message.redEnvelopeReceived else str.message.transferReceived
                }
                var showNote by remember(msg.timestamp, msg.content) { mutableStateOf(false) }
                if (showNote && msg.note.isNotBlank()) {
                    AlertDialog(
                        onDismissRequest = { showNote = false },
                        title = { Text(str.message.noteLabel) },
                        text = { Text(msg.note) },
                        confirmButton = {
                            TextButton(onClick = { showNote = false }) { Text(str.common.confirm) }
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .widthIn(min = 220.dp, max = 320.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$amount zZ",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (msg.note.isNotBlank()) {
                            TextButton(
                                onClick = { showNote = true },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                            ) {
                                Text(
                                    text = str.message.noteLabel,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.95f),
                                )
                            }
                        }
                        Text(
                            text = statusText,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        )
                    }
                }
            } else {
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
