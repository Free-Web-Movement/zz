package io.github.freewebmovement.zz.ui.content

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.SubTabs
import io.github.freewebmovement.zz.ui.common.formatRawAmount
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.content.user.WalletsScreen
import io.github.freewebmovement.zz.ui.theme.AppTheme
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.IncomeGreen
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import java.math.BigInteger

private val COIN_SCALE = BigInteger("10000000000")

private data class TxRow(
    val id: Long,
    val txType: String,
    val from: String,
    val to: String,
    val amount: String,
    val fee: String,
    val timestamp: Long,
    val hash: String,
)

private fun parseTxs(raw: String, addr: String): List<TxRow> = runCatching {
    val obj = JSONObject(raw)
    if (obj.has("success") && !obj.optBoolean("success", true)) return emptyList()
    val arr = obj.optJSONArray("transactions") ?: return emptyList()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        TxRow(
            id = o.optLong("id", 0),
            txType = o.optString("tx_type"),
            from = o.optString("from_address"),
            to = o.optString("to_address"),
            amount = o.opt("amount")?.toString().orEmpty(),
            fee = o.opt("fee")?.toString().orEmpty(),
            timestamp = o.optLong("timestamp", 0) * 1000,
            hash = o.optString("hash"),
        )
    }
}.getOrDefault(emptyList()).filter { it.from == addr || it.to == addr }
    .sortedWith(compareByDescending<TxRow> { it.timestamp }.thenByDescending { it.id })

/** Parse human ZZ input (e.g. "1.25") into raw 10-decimal units as Long. */
private fun parseCoinInputToRaw(text: String): Long? {
    val t = text.trim()
    if (t.isEmpty()) return null
    if (!Regex("^\\d+(\\.\\d{0,10})?$").matches(t)) return null
    val parts = t.split('.', limit = 2)
    val whole = parts[0].toBigIntegerOrNull() ?: return null
    val fracStr = if (parts.size > 1) parts[1].padEnd(10, '0') else "0000000000"
    val frac = fracStr.toBigIntegerOrNull() ?: return null
    val raw = whole.multiply(COIN_SCALE).add(frac)
    if (raw > BigInteger.valueOf(Long.MAX_VALUE)) return null
    return raw.toLong()
}

/**
 * 钱包页（我的 -> 钱包）: 当前手机账号余额 + 转账 / 余额变化记录 / 地址浏览器；
 * 管理多钱包入口在页头（进入 WalletsScreen）。
 */
@Composable
fun WalletScreen(onBack: () -> Unit = {}) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val node = rememberFwmcNodeSnapshot()
    val running = node.running
    var showManage by remember { mutableStateOf(false) }
    var balance by remember { mutableStateOf(BigInteger.ZERO) }
    var myAddress by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var exportPhrase by remember { mutableStateOf<String?>(null) }
    val exportScope = rememberCoroutineScope()
    val exportClip = LocalClipboardManager.current
    val exportCtx = LocalContext.current

    LaunchedEffect(running, refreshTick) {
        while (true) {
            if (running) {
                runCatching {
                    val obj = JSONObject(FwmcApi.getData())
                    if (obj.optBoolean("success", false)) {
                        val bal = obj.opt("my_balance")?.toString()?.toBigIntegerOrNull()
                            ?: BigInteger.ZERO
                        if (bal != balance) balance = bal
                        val addr = obj.optString("my_address")
                        if (addr.isNotEmpty() && addr != myAddress) myAddress = addr
                    }
                }
            }
            delay(3000)
        }
    }

    if (showManage) {
        WalletsScreen(onBack = { showManage = false })
        return@WalletScreen
    }

    Column(modifier = Modifier.fillMaxSize().background(WxBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(CardBg).padding(start = 4.dp, end = 8.dp, top = 28.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.common.back)
            }
            Text(
                s.tabs.wallet,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                s.wallets.exportMnemonic,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable {
                        exportScope.launch {
                            val r = runCatching {
                                JSONObject(FwmcApi.exportWalletMnemonic(myAddress))
                            }.getOrDefault(JSONObject())
                            if (r.optBoolean("success")) {
                                exportPhrase = r.optString("mnemonic")
                            } else {
                                Toast.makeText(
                                    exportCtx,
                                    r.optString("error", s.wallets.exportFailed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Text(
                s.mine.manageCreate + "  ›",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { showManage = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        exportPhrase?.let { phrase ->
            AlertDialog(
                onDismissRequest = { exportPhrase = null },
                title = { Text(s.wallets.exportMnemonicTitle) },
                text = {
                    SelectionContainer {
                        Text(phrase, fontSize = 14.sp, color = TextPrimary)
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            exportClip.setText(AnnotatedString(phrase))
                            Toast.makeText(exportCtx, s.common.copied, Toast.LENGTH_SHORT).show()
                        }) { Text(s.common.copy) }
                        TextButton(onClick = { exportPhrase = null }) { Text(s.wallets.done) }
                    }
                },
            )
        }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (running) {
                BalanceHero(balance = balance, address = myAddress)
            } else {
                SectionCard {
                    Text(s.appContent.nodeNotRunning, color = TextSecondary)
                }
            }
            WalletTabs(
                running = running,
                myAddress = myAddress,
                refreshKey = refreshTick,
                onBalanceChanged = { refreshTick++ },
            )
        }
    }
}

@Composable
private fun BalanceHero(balance: BigInteger, address: String) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(AppTheme.preset.primary, AppTheme.preset.primaryDark)))
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Text(text = s.appContent.totalBalance, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            Text(
                text = formatRawAmount(balance),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (address.isNotEmpty()) {
                Text(
                    text = s.appContent.receiveAddress,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 10.dp),
                )
                SelectionContainer {
                    MonoText(
                        text = address,
                        fontSize = 11,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 2,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable {
                                clipboard.setText(AnnotatedString(address))
                                Toast.makeText(context, s.common.copied, Toast.LENGTH_SHORT).show()
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletTabs(running: Boolean, myAddress: String, refreshKey: Int, onBalanceChanged: () -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var tab by remember { mutableStateOf(1) }
    SubTabs(
        tabs = listOf(s.appContent.transfer, s.appContent.accountTxs, s.appContent.addressExplorer),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        0 -> TransferSection(running = running, onBalanceChanged = onBalanceChanged)
        1 -> HistorySection(running = running, myAddress = myAddress, refreshKey = refreshKey)
        else -> ExplorerSection(running = running)
    }
}

// ---------------- 转账 ----------------

@Composable
private fun TransferSection(running: Boolean, onBalanceChanged: () -> Unit) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var toAddr by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var resultMsg by remember { mutableStateOf("") }
    var resultOk by remember { mutableStateOf(false) }
    val rawAmount = parseCoinInputToRaw(amountText)

    SectionCard(title = s.appContent.transfer) {
        OutlinedTextField(
            value = toAddr,
            onValueChange = { toAddr = it },
            label = { Text(s.appContent.receiveAddress) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(s.appContent.amountLabel) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        )
        Button(
            enabled = !sending && running && toAddr.isNotBlank() && rawAmount != null && rawAmount > 0,
            onClick = {
                val amount = rawAmount ?: return@Button
                sending = true
                resultMsg = ""
                scope.launch {
                    val raw = FwmcApi.transfer(toAddr.trim(), amount)
                    sending = false
                    val obj = runCatching { JSONObject(raw) }.getOrNull()
                    val ok = obj?.optBoolean("success", false) == true
                    if (ok) {
                        resultMsg = s.appContent.transferSuccessTemplate.format(obj?.optString("tx_hash"))
                        resultOk = true
                        toAddr = ""
                        amountText = ""
                        Toast.makeText(context, s.appContent.transferSuccess, Toast.LENGTH_SHORT).show()
                        onBalanceChanged()
                    } else {
                        resultMsg = s.appContent.errorTemplate.format(obj?.optString("error", s.appContent.requestFailed))
                        resultOk = false
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(if (sending) s.appContent.sending else s.appContent.send)
        }
        if (resultMsg.isNotEmpty()) {
            Text(
                text = resultMsg,
                fontSize = 12.sp,
                color = if (resultOk) IncomeGreen else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// ---------------- 当前帐号余额变化记录 ----------------

@Composable
private fun HistorySection(running: Boolean, myAddress: String, refreshKey: Int) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    var txs by remember { mutableStateOf<List<TxRow>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(running, myAddress, refreshKey) {
        // 先清空旧地址状态，避免地址切换时短暂显示错账。
        txs = emptyList()
        loaded = false
        while (true) {
            if (running && myAddress.isNotEmpty()) {
                val parsed = parseTxs(FwmcApi.getAddressInfo(myAddress), myAddress)
                if (parsed != txs) txs = parsed
                loaded = true
            }
            delay(3000)
        }
    }

    SectionCard(title = s.appContent.accountTxs) {
        Text(
            text = s.appContent.accountTxsHint,
            fontSize = 11.sp,
            color = TextMuted,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        when {
            !running -> Text(s.appContent.nodeOffline, color = TextSecondary, fontSize = 13.sp)
            loaded && txs.isEmpty() -> EmptyHint(s.appContent.noTxs)
            else -> txs.forEach { tx ->
                val amt = tx.amount.toBigIntegerOrNull() ?: BigInteger.ZERO
                val fee = tx.fee.toBigIntegerOrNull() ?: BigInteger.ZERO
                val incoming = tx.to == myAddress && tx.from != myAddress
                val outgoing = tx.from == myAddress && tx.to != myAddress
                val delta = when {
                    incoming -> amt
                    outgoing -> amt.add(fee).negate()
                    else -> BigInteger.ZERO
                }
                val positive = delta.signum() >= 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                tx.txType == "mint" -> s.appContent.mint
                                incoming -> s.appContent.incomingLabel
                                outgoing -> s.appContent.outgoingLabel
                                else -> tx.txType
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        )
                        MonoText(
                            text = if (incoming) s.appContent.txFrom.format(tx.from.take(16))
                            else s.appContent.txTo.format(tx.to.take(16)),
                            fontSize = 11,
                            color = TextSecondary,
                        )
                        Text(
                            text = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(tx.timestamp)),
                            fontSize = 11.sp,
                            color = TextMuted,
                        )
                        if (tx.hash.isNotEmpty()) {
                            MonoText(text = tx.hash.take(20) + "..", fontSize = 9, color = TextMuted)
                        }
                    }
                    Text(
                        text = "${if (positive) "+" else "-"}${formatRawAmount(delta.abs())} zZ",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (positive) IncomeGreen else Color(0xFFE64340),
                    )
                }
            }
        }
    }
}

// ---------------- 地址浏览器 ----------------

@Composable
private fun ExplorerSection(running: Boolean) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var resultBalance by remember { mutableStateOf<BigInteger?>(null) }
    var txs by remember { mutableStateOf<List<TxRow>>(emptyList()) }
    var err by remember { mutableStateOf("") }

    SectionCard(title = s.appContent.addressExplorer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(s.appContent.inputFwmcAddress) },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(
                enabled = running && query.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    err = ""
                    resultBalance = null
                    txs = emptyList()
                    scope.launch {
                        val raw = FwmcApi.getAddressInfo(query.trim())
                        runCatching {
                            val obj = JSONObject(raw)
                            if (obj.has("balance") || obj.optBoolean("success", false)) {
                                resultBalance = obj.opt("balance")?.toString()?.toBigIntegerOrNull()
                                    ?: BigInteger.ZERO
                                txs = parseTxs(raw, query.trim())
                            } else {
                                err = obj.optString("error", s.appContent.queryFailed)
                            }
                        }.onFailure { err = it.message ?: s.appContent.parseFailed }
                    }
                },
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(s.appContent.query) }
        }
        err.ifEmpty { null }?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        resultBalance?.let { bal ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = s.appContent.balanceTemplate.format(formatRawAmount(bal)),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.preset.primaryDark,
            )
        }
        if (txs.isNotEmpty()) {
            Text(
                text = s.appContent.recentTxs.format(txs.size),
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            txs.take(20).forEach { tx ->
                val outgoing = tx.from == query.trim()
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(
                        text = "${if (outgoing) "-" else "+"}${formatRawAmount(tx.amount)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (outgoing) Color(0xFFE64340) else IncomeGreen,
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        MonoText(text = "from ${tx.from.take(14)}..", fontSize = 10, color = TextSecondary, maxLines = 1)
                        MonoText(text = "to   ${tx.to.take(14)}..", fontSize = 10, color = TextSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}
