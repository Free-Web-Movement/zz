package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.ui.common.Avatar
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.UnreadBadge
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary

import kotlinx.coroutines.launch
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import io.github.freewebmovement.android.noui.ProfileSync
import io.github.freewebmovement.android.noui.UserProfileData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * 联系人 tab: contact list with add/delete and direct chat entry.
 */
@Composable
fun ContactsContent() {
    val sessionKey = "${FwmcSession.current?.first ?: ""}|${rememberFwmcNodeSnapshot().address}"
    var selectedChat by remember(sessionKey) { mutableStateOf<Pair<String, String>?>(null) }
    if (selectedChat != null) {
        ChatScreen(
            contact = selectedChat!!.first,
            name = selectedChat!!.second,
            onBack = { selectedChat = null },
        )
    } else {
        ContactList(onOpenChat = { addr, name -> selectedChat = addr to name })
    }
}

private object ContactListCache {
    private var owner: String = ""
    var contacts: List<ContactRow> = emptyList()
    var online: Set<String> = emptySet()
    var balances: Map<String, String> = emptyMap()

    fun bind(ownerKey: String) {
        if (owner != ownerKey) {
            owner = ownerKey
            contacts = emptyList()
            online = emptySet()
            balances = emptyMap()
        }
    }
}

@Composable
private fun ContactList(onOpenChat: (String, String) -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running
    val sessionKey = "${FwmcSession.current?.first ?: ""}|${node.address}"
    val scope = rememberCoroutineScope()
    ContactListCache.bind(sessionKey)
    var contacts by remember(sessionKey) { mutableStateOf(ContactListCache.contacts) }
    var onlineAddrs by remember(sessionKey) { mutableStateOf(ContactListCache.online) }
    var balances by remember(sessionKey) { mutableStateOf(ContactListCache.balances) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ContactRow?>(null) }
    var detailsTarget by remember { mutableStateOf<ContactRow?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(running, refresh, sessionKey) {
        if (!running) return@LaunchedEffect
        while (true) {
            val rawContacts = parseContacts(FwmcApi.getContacts())
            // 先显示本地联系人列表；用已有缓存/上一轮资料/本地profile补齐，避免先空后有的闪烁。
            val prevByAddr = contacts.associateBy { it.address }
            val localMerged = rawContacts.map { c ->
                val prof = ProfileSync.cached(c.address) ?: prevByAddr[c.address]?.profile
                if (prof != null) c.copy(
                    name = prof.displayName.ifEmpty { c.name },
                    avatar = prof.avatar.ifEmpty { c.avatar },
                    profile = prof,
                ) else c
            }
            if (contacts != localMerged) {
                contacts = localMerged
                ContactListCache.contacts = localMerged
            }
            val onlineNow = runCatching {
                io.github.freewebmovement.android.noui.OnlineStatus.onlineAddresses()
            }.getOrDefault(emptySet())
            if (onlineAddrs != onlineNow) {
                onlineAddrs = onlineNow
                ContactListCache.online = onlineNow
            }
            val map = mutableMapOf<String, String>()
            for (c in contacts) {
                val bal = runCatching {
                    io.github.freewebmovement.zz.ui.common.formatRawAmount(
                        io.github.freewebmovement.zz.ui.common.rawBalanceFromJson(FwmcApi.getBalance(c.address))
                    )
                }.getOrDefault("")
                if (bal.isNotEmpty()) map[c.address] = bal
            }
            if (balances != map) {
                balances = map
                ContactListCache.balances = map
            }
            // 仅对本地尚无资料的联系人拉取远端资料；已有本地资料不随轮询变化。
            val needProfile = rawContacts.filter { c -> c.profile == null && ProfileSync.cached(c.address) == null }
            if (needProfile.isNotEmpty()) {
                val profileMap = coroutineScope {
                    needProfile.map { c ->
                        async(Dispatchers.IO) {
                            val p = runCatching { ProfileSync.resolve(c.address) }.getOrNull()
                            if (p != null) c.address to p else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
                if (profileMap.isNotEmpty()) {
                    val updated = localMerged.map { c ->
                        val p = profileMap[c.address] ?: c.profile
                        if (p != null) c.copy(
                            name = p.displayName.ifEmpty { c.name },
                            avatar = p.avatar.ifEmpty { c.avatar },
                            profile = p,
                        ) else c
                    }
                    if (updated != contacts) {
                        contacts = updated
                        ContactListCache.contacts = updated
                    }
                }
            }
            delay(5000)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(io.github.freewebmovement.zz.ui.theme.WxBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = s.contacts.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary,
                modifier = Modifier.weight(1f))
            Text(
                text = "+ ${s.common.add}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { showAddDialog = true }.padding(6.dp),
            )
        }
        when {
            !running -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.contacts.nodeNotRunning, color = TextSecondary)
            }
            contacts.isEmpty() -> EmptyHint(s.contacts.noContacts)
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(contacts, key = { it.address }) { c ->
                    val isOnline = onlineAddrs.contains(c.address)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CardBg)
                            .clickable { onOpenChat(c.address, c.name.ifEmpty { s.contacts.noNickname }) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Avatar(name = c.name.ifEmpty { c.address }, dataUri = c.avatar, size = 46.dp, status = isOnline)
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = c.name.ifEmpty { s.contacts.noNickname },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false),
                                )

                            }
                            val bal = balances[c.address]
                            if (!bal.isNullOrEmpty()) {
                                Text(
                                    text = "${s.contacts.balance}: $bal zz",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        UnreadBadge(c.unread)
                        var showMenu by remember(c.address) { mutableStateOf(false) }
                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = s.contacts.details,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(s.contacts.details) },
                                    onClick = { showMenu = false; detailsTarget = c },
                                )
                                DropdownMenuItem(
                                    text = { Text(s.common.delete) },
                                    onClick = { showMenu = false; deleteTarget = c },
                                )
                            }
                        }
                    }
                }
                item { Box(modifier = Modifier.padding(bottom = 12.dp)) }
            }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, addr ->
                showAddDialog = false
                scope.launch {
                    FwmcApi.addContact(name, addr)
                    refresh++
                }
            },
        )
    }

    detailsTarget?.let { target ->
        PeerDetailsDialog(
            address = target.address,
            name = target.name,
            avatar = target.avatar,
            profile = target.profile,
            onDismiss = { detailsTarget = null },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(s.contacts.deleteContact) },
            text = { Text(s.contacts.deleteConfirm.format(target.name.ifEmpty { target.address.take(12) + ".." })) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        FwmcApi.deleteContact(target.address)
                        refresh++
                    }
                }) { Text(s.common.delete, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(s.common.cancel) }
            },
        )
    }
}
