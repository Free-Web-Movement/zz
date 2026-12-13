package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.MainApplication
import io.github.freewebmovement.zz.R
import io.github.freewebmovement.zz.ui.common.Divider
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.StatusText
import io.github.freewebmovement.zz.ui.i18n.LocalAppStrings
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg
import org.json.JSONObject
import rs.zz.coin.FwmcService

private enum class ServicePage {
    List,
    Placeholder,
}

/**
 * 底部「服务」tab。
 *
 * 服务列表中的每个服务都有独立入口，详情页按「设置 / 服务器信息 / 运行信息」
 * 三部分组织。HTTP/SOCKS/FRP 等保留入口，后续以代理形式接入外部服务。
 */
@Composable
fun ServiceContent() {
    var page by remember { mutableStateOf(ServicePage.List) }
    var placeholderName by remember { mutableStateOf("") }

    when (page) {
        ServicePage.List -> ServiceListScreen(
            onOpenPlaceholder = { name ->
                placeholderName = name
                page = ServicePage.Placeholder
            },
        )
        ServicePage.Placeholder -> ServicePlaceholderScreen(
            name = placeholderName,
            onBack = { page = ServicePage.List },
        )
    }
}

private data class ServiceItem(
    val name: String,
    val type: String,
    val nativeResource: String?,
    val protocol: String?,
    val port: Int?,
    val running: Boolean,
    val endpoint: String?,
    val unit: String?,
    val capacity: Double?,
)

private fun loadServices(): List<ServiceItem> = runCatching {
    val root = JSONObject(FwmcService.list())
    val arr = root.optJSONArray("services") ?: return emptyList()
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val metrics = o.optJSONObject("metrics")
        ServiceItem(
            name = o.optString("name"),
            type = o.optString("type"),
            nativeResource = o.optString("native_resource").ifBlank { null },
            protocol = o.optString("proxy_protocol").ifBlank { null },
            port = if (o.isNull("port")) null else o.optInt("port"),
            running = o.optBoolean("running"),
            endpoint = o.optString("endpoint").ifBlank { null },
            unit = metrics?.optString("unit")?.ifBlank { null },
            capacity = metrics?.let { if (it.isNull("capacity")) null else it.optDouble("capacity") },
        )
    }
}.getOrDefault(emptyList())

@Composable
private fun ServiceListScreen(
    onOpenPlaceholder: (String) -> Unit,
) {
    val s = LocalAppStrings.current
    val sv = s.service
    val app = MainApplication.getApp()
    var revision by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    val services = remember(revision) { loadServices() }
    val natives = services.filter { it.type == "native" }
    val proxies = services.filter { it.type == "proxy" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = sv.subtitle,
            fontSize = 12.sp,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )

        ServiceEntry(
            name = sv.staticFile,
            desc = s.peer.sharePort,
            icon = R.drawable.ic_mine_local_server_share,
            active = app.settings.network.staticFileEnabled,
            onClick = { onOpenPlaceholder(sv.staticFile) },
        )

        if (natives.isNotEmpty()) {
            ServiceSectionHeader(sv.nativeServices)
            natives.forEach { item -> NativeServiceRow(item) }
        }

        ServiceSectionHeader(sv.proxyServices)
        if (proxies.isEmpty()) {
            Text(
                text = sv.noProxyServices,
                fontSize = 13.sp,
                color = TextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBg)
                    .padding(start = 52.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            )
        } else {
            proxies.forEach { item ->
                ProxyServiceRow(
                    item = item,
                    onToggle = {
                        if (item.running) {
                            FwmcService.stop(item.name)
                        } else {
                            FwmcService.start(item.name, "")
                        }
                        revision++
                    },
                    onDelete = {
                        FwmcService.stop(item.name)
                        FwmcService.unregister(item.name)
                        revision++
                    },
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .clickable { showAdd = true }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = sv.addProxyEntry,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
        }

        if (showAdd) {
            AddProxyDialog(
                sv = sv,
                onDismiss = { showAdd = false },
                onAdded = { showAdd = false; revision++ },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun NativeServiceRow(item: ServiceItem) {
    val sv = LocalAppStrings.current.service
    val label = nativeLabel(item.nativeResource, sv)
    val capacity = item.capacity
    val desc = if (capacity != null && !item.unit.isNullOrBlank()) {
        String.format(sv.capacityTemplate, formatCapacity(capacity), item.unit)
    } else {
        sv.alwaysOn
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(id = nativeIcon(item.nativeResource)),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Text(
                text = desc,
                fontSize = 11.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        StatusText(
            active = true,
            activeLabel = sv.alwaysOn,
            inactiveLabel = sv.stopped,
        )
    }
}

@Composable
private fun ProxyServiceRow(
    item: ServiceItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val sv = LocalAppStrings.current.service
    val label = when (item.protocol) {
        "http" -> sv.httpProxy
        "socks5" -> sv.socksProxy
        "socks4" -> sv.socks4Proxy
        else -> item.name
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_server),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Text(
                text = item.endpoint ?: sv.unavailable,
                fontSize = 11.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        StatusText(
            active = item.running,
            activeLabel = sv.running,
            inactiveLabel = sv.stopped,
        )
        Icon(
            painter = painterResource(
                id = if (item.running) R.drawable.ic_pause else R.drawable.ic_play
            ),
            contentDescription = if (item.running) sv.stopped else sv.running,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current.common.delete,
                tint = TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 添加次生服务（HTTP / SOCKS5 / SOCKS4 端口转发）。 */
@Composable
private fun AddProxyDialog(
    sv: io.github.freewebmovement.zz.ui.i18n.ServiceStrings,
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf("http") }
    var description by remember { mutableStateOf("") }
    val portValid = portText.toIntOrNull()?.let { it in 1..65535 } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sv.addProxyTitle) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(sv.proxyName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text(sv.proxyPort) },
                    singleLine = true,
                    isError = portText.isNotEmpty() && !portValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = sv.proxyProtocol,
                    fontSize = 12.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Row {
                    listOf("http" to sv.httpProxy, "socks5" to sv.socksProxy, "socks4" to sv.socks4Proxy)
                        .forEach { (value, label) ->
                            TextButton(onClick = { protocol = value }) {
                                Text(
                                    text = label,
                                    color = if (protocol == value) MaterialTheme.colorScheme.primary else TextSecondary,
                                    fontWeight = if (protocol == value) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(sv.proxyDescription) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && portValid,
                onClick = {
                    val ok = runCatching {
                        JSONObject(
                            FwmcService.registerProxy(
                                name.trim(), protocol, portText.toInt(), description.trim(),
                            )
                        ).optBoolean("success", false)
                    }.getOrDefault(false)
                    android.widget.Toast.makeText(
                        ctx,
                        if (ok) sv.proxyAdded else sv.proxyAddFailed,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    if (ok) onAdded()
                },
            ) { Text(s.common.add) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.common.cancel) }
        },
    )
}

private fun nativeLabel(resource: String?, sv: io.github.freewebmovement.zz.ui.i18n.ServiceStrings): String =
    when (resource) {
        "memory" -> sv.nativeMemory
        "storage" -> sv.nativeStorage
        "compute" -> sv.nativeCompute
        "network_ip" -> sv.nativeNetworkIp
        "bandwidth" -> sv.nativeBandwidth
        "aex_network" -> sv.nativeAexNetwork
        "chat" -> sv.nativeChat
        else -> resource ?: ""
    }

private fun nativeIcon(resource: String?): Int = when (resource) {
    "memory", "bandwidth" -> R.drawable.ic_data
    "storage" -> R.drawable.ic_mine_local_server
    "compute" -> R.drawable.ic_settings
    "network_ip" -> R.drawable.ic_server
    "aex_network" -> R.drawable.ic_app
    else -> R.drawable.ic_server
}

private fun formatCapacity(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format("%.1f", value)

@Composable
private fun ServiceSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun ServiceEntry(
    name: String,
    desc: String,
    icon: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    val sv = LocalAppStrings.current.service
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(id = icon),
            contentDescription = name,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Text(
                text = desc,
                fontSize = 11.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        StatusText(
            active = active,
            activeLabel = sv.running,
            inactiveLabel = sv.stopped,
        )
        Text("  ›", color = TextMuted)
    }
}

@Composable
fun ServicePlaceholderScreen(name: String, onBack: () -> Unit) {
    val sv = LocalAppStrings.current.service
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(name, onBack)
        SectionCard(title = sv.settings) { EmptyHint(sv.unavailable) }
        SectionCard(title = sv.serverInfo) { EmptyHint(sv.emptyValue) }
        SectionCard(title = sv.runningInfo) { EmptyHint(sv.notRunning) }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
