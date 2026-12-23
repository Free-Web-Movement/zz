package io.github.freewebmovement.zz.ui.content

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.ui.common.Divider
import io.github.freewebmovement.zz.ui.common.EmptyHint
import io.github.freewebmovement.zz.ui.common.KeyValueRow
import io.github.freewebmovement.zz.ui.common.MonoText
import io.github.freewebmovement.zz.ui.common.formatRawAmount
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.common.shortAddr
import io.github.freewebmovement.zz.ui.i18n.LedgerStrings
import io.github.freewebmovement.zz.ui.i18n.LocalAppStrings
import io.github.freewebmovement.zz.ui.theme.IncomeGreen
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import rs.zz.coin.FwmcApi

private fun JSONObject.items(): List<JSONObject> = runCatching {
    val arr = optJSONArray("items") ?: return emptyList()
    (0 until arr.length()).map { arr.getJSONObject(it) }
}.getOrDefault(emptyList())

private fun JSONObject.array(key: String): List<JSONObject> = runCatching {
    val arr = optJSONArray(key) ?: return emptyList()
    (0 until arr.length()).map { arr.getJSONObject(it) }
}.getOrDefault(emptyList())

private fun JSONObject.num(key: String): Long = optLong(key, 0)

private fun ok(raw: String): JSONObject? =
    runCatching { JSONObject(raw) }.getOrNull()?.takeIf { it.optBoolean("success", false) }

private const val LEDGER_REFRESH_INTERVAL_MS = 8_000L

/** 账本由 P2P 定期同步，界面持续轮询以立刻呈现服务器最新的 epoch / 区块 / 交易。 */
private suspend fun refreshLedger(load: suspend () -> Unit) {
    while (currentCoroutineContext().isActive) {
        load()
        delay(LEDGER_REFRESH_INTERVAL_MS)
    }
}

/**
 * 数据页：直接浏览本节点账本（概览 / 交易 / 纪元 / 区块 / 见证环 / 发币 / 余额）。
 *
 * 数据来自 JNI 账本 API（`FwmcApi.getLedger*`），与网页端同名账本接口
 * 返回的是同一份 JSON 契约。
 */
@Composable
fun DataContent(tab: Int = 0, onTabChange: (Int) -> Unit = {}) {
    val s = LocalAppStrings.current.ledger
    val running = rememberFwmcNodeSnapshot().running

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        if (!running) {
            SectionCard { Text(s.nodeNotRunning, color = TextSecondary) }
            return@Column
        }
        when (tab) {
            0 -> OverviewSection(s)
            1 -> TransactionsSection(s)
            2 -> EpochsSection(s)
            3 -> BlocksSection(s)
            4 -> RingsSection(s)
            5 -> RewardsSection(s)
            else -> BalancesSection(s)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

// ---------------- 概览 ----------------

@Composable
private fun OverviewSection(s: LedgerStrings) {
    var summary by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        refreshLedger {
            summary = ok(FwmcApi.getLedgerSummary())
            loaded = true
        }
    }

    val o = summary
    if (!loaded) {
        SectionCard(title = s.overview) { Text(s.noData, color = TextMuted, fontSize = 13.sp) }
        return
    }
    if (o == null) {
        SectionCard(title = s.overview) { Text(s.loadFailed, color = TextSecondary) }
        return
    }

    SectionCard(title = s.overview) {
        KeyValueRow(s.myBalance, o.optString("my_balance_display", "0.00"))
        KeyValueRow(s.address, shortAddr(o.optString("my_address"), 20))
    }
    SectionCard {
        KeyValueRow(s.txCount, o.num("tx_count").toString())
        KeyValueRow(s.rewardCount, o.num("reward_count").toString())
        KeyValueRow(s.epochRingCount, o.num("epoch_ring_count").toString())
        KeyValueRow(s.ticksPerEpoch, o.num("ticks_per_epoch").toString())
    }

    val latestEpoch = o.optJSONObject("latest_epoch")
    SectionCard(title = s.latestEpoch) {
        if (latestEpoch == null) {
            Text(s.noData, color = TextMuted, fontSize = 13.sp)
        } else {
            KeyValueRow(s.epochLabel, latestEpoch.num("epoch").toString())
            KeyValueRow(s.tickCount, latestEpoch.num("tick_count").toString())
            KeyValueRow(s.totalReward, latestEpoch.optString("total_reward_display"))
            KeyValueRow(s.hash, shortAddr(latestEpoch.optString("hash"), 18))
        }
    }

    val currentEpoch = o.optJSONObject("current_epoch")
    SectionCard(title = s.currentEpoch) {
        if (currentEpoch == null) {
            Text(s.noData, color = TextMuted, fontSize = 13.sp)
        } else {
            KeyValueRow(s.epochLabel, currentEpoch.num("epoch").toString())
            KeyValueRow(s.tickCount, currentEpoch.num("tick_count").toString())
            KeyValueRow(
                s.pending,
                if (currentEpoch.optBoolean("settled", false)) s.settled else s.pending,
            )
        }
    }

    val latestBlock = o.optJSONObject("latest_block")
    SectionCard(title = s.latestBlock) {
        if (latestBlock == null) {
            Text(s.noData, color = TextMuted, fontSize = 13.sp)
        } else {
            KeyValueRow(s.epochLabel, latestBlock.num("epoch").toString())
            KeyValueRow(s.blockHeight, latestBlock.num("height").toString())
            KeyValueRow(s.txCount, latestBlock.num("tx_count").toString())
            KeyValueRow(s.hash, shortAddr(latestBlock.optString("hash"), 18))
            KeyValueRow(s.time, latestBlock.optString("time"))
        }
    }
}

// ---------------- 交易 ----------------

@Composable
private fun TransactionsSection(s: LedgerStrings) {
    var address by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    var total by remember { mutableStateOf(0L) }
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(applied, page) {
        refreshLedger {
            val obj = ok(FwmcApi.getLedgerTransactions(applied, page, 20))
            if (obj != null) {
                items = obj.items()
                totalPages = obj.optInt("total_pages", 1).coerceAtLeast(1)
                total = obj.num("total")
            } else {
                items = emptyList()
            }
            loaded = true
        }
    }

    SectionCard(title = s.transactions) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(s.filterAddress, fontSize = 12.sp) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 12.sp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { page = 1; applied = address.trim() },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(s.query, fontSize = 12.sp) }
        }
        Text(
            text = s.totalTemplate.format(total),
            fontSize = 11.sp,
            color = TextSecondary,
            modifier = Modifier.padding(top = 6.dp),
        )
    }

    SectionCard {
        when {
            !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
            items.isEmpty() -> EmptyHint(s.noData)
            else -> items.forEach { TxRowView(s, it) }
        }
    }

    if (loaded && items.isNotEmpty()) {
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(enabled = page > 1, onClick = { page -= 1 }) { Text(s.prev) }
                Text(s.pageTemplate.format(page, totalPages), fontSize = 12.sp, color = TextSecondary)
                TextButton(enabled = page < totalPages, onClick = { page += 1 }) { Text(s.next) }
            }
        }
    }
}

@Composable
private fun TxRowView(s: LedgerStrings, tx: JSONObject) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tx.optString("tx_type"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = tx.optString("amount_display"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = IncomeGreen,
            )
        }
        MonoText(
            text = "${s.from} ${shortAddr(tx.optString("from"), 12)}",
            fontSize = 10,
            color = TextSecondary,
            maxLines = 1,
        )
        MonoText(
            text = "${s.to} ${shortAddr(tx.optString("to"), 12)}",
            fontSize = 10,
            color = TextSecondary,
            maxLines = 1,
        )
        Text(
            text = "${tx.optString("time")}  ·  ${s.epochLabel} ${tx.num("epoch")}",
            fontSize = 10.sp,
            color = TextMuted,
        )
    }
}

// ---------------- 纪元 ----------------

@Composable
private fun EpochsSection(s: LedgerStrings) {
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var detailEpoch by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        refreshLedger {
            items = ok(FwmcApi.getLedgerEpochs(100))?.items() ?: emptyList()
            loaded = true
        }
    }

    val de = detailEpoch
    if (de != null) {
        EpochDetailSection(epoch = de, onBack = { detailEpoch = null })
        return
    }

    SectionCard(title = s.epochs) {
        when {
            !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
            items.isEmpty() -> EmptyHint(s.noData)
            else -> items.forEach { e ->
                val settled = e.optBoolean("settled", false)
                val epoch = e.num("epoch")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { detailEpoch = epoch }
                        .padding(vertical = 5.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${s.epochLabel} $epoch",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (settled) s.settled else s.pending,
                            fontSize = 11.sp,
                            color = if (settled) IncomeGreen else TextSecondary,
                        )
                        Text(
                            text = "  ›",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = "${s.tickCount} ${e.num("tick_count")}  ·  " +
                            "${s.totalReward} ${e.optString("total_reward_display")}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                    Text(text = e.optString("start_time_display"), fontSize = 10.sp, color = TextMuted)
                }
            }
        }
    }
}

/** 纪元详情：核心是该纪元内部的全部交易记录。 */
@Composable
private fun EpochDetailSection(epoch: Long, onBack: () -> Unit) {
    val s = LocalAppStrings.current.ledger
    var page by remember(epoch) { mutableIntStateOf(1) }
    var totalPages by remember(epoch) { mutableIntStateOf(1) }
    var total by remember(epoch) { mutableStateOf(0L) }
    var items by remember(epoch) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var epochInfo by remember(epoch) { mutableStateOf<JSONObject?>(null) }
    var loaded by remember(epoch) { mutableStateOf(false) }

    LaunchedEffect(epoch, page) {
        refreshLedger {
            val obj = ok(FwmcApi.getLedgerTransactions("", page, 50, epoch))
            if (obj != null) {
                items = obj.items()
                totalPages = obj.optInt("total_pages", 1).coerceAtLeast(1)
                total = obj.num("total")
            } else {
                items = emptyList()
            }
            val epochs = ok(FwmcApi.getLedgerEpochs(200))?.items() ?: emptyList()
            epochInfo = epochs.firstOrNull { it.num("epoch") == epoch }
            loaded = true
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SubPageHeader(title = "${s.epochLabel} $epoch", onBack = onBack)
        val info = epochInfo
        if (info != null) {
            val settled = info.optBoolean("settled", false)
            SectionCard(title = "${s.epochLabel} $epoch") {
                KeyValueRow(s.tickCount, info.num("tick_count").toString())
                KeyValueRow(s.totalReward, info.optString("total_reward_display"))
                KeyValueRow(s.status, if (settled) s.settled else s.pending)
                KeyValueRow(s.time, info.optString("start_time_display"))
                if (info.optString("end_time_display").isNotEmpty()) {
                    KeyValueRow(s.endTime, info.optString("end_time_display"))
                }
                if (info.optString("hash").isNotEmpty()) {
                    KeyValueRow(s.hash, shortAddr(info.optString("hash"), 22))
                }
            }
        }
        SectionCard(title = "${s.transactions} · ${s.totalTemplate.format(total)}") {
            when {
                !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
                items.isEmpty() -> EmptyHint(s.noData)
                else -> items.forEachIndexed { idx, tx ->
                    if (idx > 0) Divider()
                    TxDetailRow(s, tx)
                }
            }
        }
        if (loaded && totalPages > 1) {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(enabled = page > 1, onClick = { page -= 1 }) { Text(s.prev) }
                    Text(s.pageTemplate.format(page, totalPages), fontSize = 12.sp, color = TextSecondary)
                    TextButton(enabled = page < totalPages, onClick = { page += 1 }) { Text(s.next) }
                }
            }
        }
    }
}

// ---------------- 区块 ----------------

@Composable
fun BlockchainBlocksSection() {
    val s = LocalAppStrings.current.ledger
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var genesis by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var dynamicBlocks by remember { mutableStateOf<Map<Long, List<JSONObject>>>(emptyMap()) }
    var jumpText by remember { mutableStateOf("") }
    var jumpMsg by remember { mutableStateOf("") }
    var detailEpoch by remember { mutableStateOf<Long?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(Unit) {
        refreshLedger {
            items = ok(FwmcApi.getLedgerBlocks(500))?.items() ?: emptyList()
            genesis = ok(FwmcApi.getGenesis())
            loaded = true
        }
    }
    val de = detailEpoch
    if (de != null) {
        EpochDetailSection(epoch = de, onBack = { detailEpoch = null })
        return
    }
    if (!loaded) {
        SectionCard(title = s.blocks) { Text(s.noData, color = TextMuted, fontSize = 13.sp) }
        return
    }

    // 区块链按 epoch 分页：每个 epoch 一页，最新 epoch 在前，epoch 0 为创世（初始分配）。
    val baseEpochs = (items.map { it.num("epoch") } + dynamicBlocks.keys).distinct()
    val epochs = (baseEpochs + 0L).distinct().sortedDescending()
    val safePage = page.coerceIn(0, maxOf(0, epochs.size - 1))
    val currentEpoch = epochs.getOrNull(safePage) ?: 0L
    val maxEpoch = baseEpochs.maxOrNull() ?: 0L

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(enabled = safePage > 0, onClick = { page = safePage - 1 }) { Text(s.prev) }
            Text(s.pageTemplate.format(safePage + 1, epochs.size), fontSize = 12.sp, color = TextSecondary)
            TextButton(enabled = safePage < epochs.size - 1, onClick = { page = safePage + 1 }) { Text(s.next) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = jumpText,
                onValueChange = { jumpText = it.filter { c -> c.isDigit() }.take(12) },
                label = { Text(s.jumpToEpoch, fontSize = 12.sp) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 12.sp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val target = jumpText.trim().toLongOrNull()
                    jumpMsg = ""
                    if (target == null || target < 0) {
                        jumpMsg = s.epochNotFound
                    } else if (epochs.contains(target)) {
                        page = epochs.indexOf(target)
                    } else if (target > maxEpoch) {
                        jumpMsg = s.epochNotFound
                    } else {
                        scope.launch {
                            val list = ok(FwmcApi.getLedgerBlockEpoch(target))?.items() ?: emptyList()
                            if (list.isEmpty()) {
                                jumpMsg = s.epochNotFound
                            } else {
                                dynamicBlocks = dynamicBlocks + (target to list)
                                val nextEpochs = (baseEpochs + target + 0L).distinct().sortedDescending()
                                page = nextEpochs.indexOf(target).coerceAtLeast(0)
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(s.jump, fontSize = 12.sp) }
        }
        if (jumpMsg.isNotEmpty()) {
            Text(jumpMsg, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 3.dp))
        }
    }

    if (currentEpoch == 0L) {
        val title = "${s.epochLabel} 0 · ${s.initialAllocation}"
        SectionCard(
            title = title,
            trailing = {
                Text(
                    text = "${s.transactions} ›",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { detailEpoch = 0L }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            },
        ) {
            GenesisAllocationList(s, genesis)
        }
    } else {
        val epochBlocks = (dynamicBlocks[currentEpoch] ?: items.filter { it.num("epoch") == currentEpoch })
            .sortedByDescending { it.num("height") }
        SectionCard(
            title = "${s.epochLabel} $currentEpoch",
            trailing = {
                Text(
                    text = "${s.transactions} ›",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { detailEpoch = currentEpoch }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            },
        ) {
            if (epochBlocks.isEmpty()) {
                EmptyHint(s.noData)
            } else {
                epochBlocks.forEachIndexed { idx, b ->
                    if (idx > 0) Divider()
                    BlockDetail(s, b)
                }
            }
        }
    }
}

@Composable
private fun GenesisAllocationList(s: LedgerStrings, genesis: JSONObject?) {
    val g = genesis
    if (g == null) {
        EmptyHint(s.noData)
        return
    }
    val allocations = g.optJSONArray("allocations")
    val supplyRaw = g.optString("genesis_supply").toBigIntegerOrNull() ?: java.math.BigInteger.ZERO
    var totalWeight = java.math.BigInteger.ZERO
    val weights = mutableListOf<java.math.BigInteger>()
    if (allocations != null) {
        for (i in 0 until allocations.length()) {
            val o = allocations.optJSONObject(i) ?: continue
            val w = o.optString("weight").toBigIntegerOrNull() ?: java.math.BigInteger.ZERO
            weights.add(w)
            totalWeight = totalWeight.add(w)
        }
    }
    Text(
        text = "${s.genesisBlock}: ${formatRawAmount(supplyRaw)} zZ",
        fontSize = 12.sp,
        color = TextSecondary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    if (allocations == null || allocations.length() == 0) {
        EmptyHint(s.noData)
        return
    }
    for (i in 0 until allocations.length()) {
        val o = allocations.optJSONObject(i) ?: continue
        val w = weights.getOrElse(i) { java.math.BigInteger.ZERO }
        val amount = if (totalWeight > java.math.BigInteger.ZERO)
            supplyRaw.multiply(w).divide(totalWeight) else java.math.BigInteger.ZERO
        if (i > 0) Divider()
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = o.optString("percentage") + "%",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatRawAmount(amount),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = IncomeGreen,
                )
            }
            MonoText(text = "${s.address}: ${o.optString("address")}", fontSize = 10, color = TextSecondary, maxLines = 2)
            Text(text = "${s.weight}: ${o.optString("weight")}", fontSize = 10.sp, color = TextMuted)
        }
    }
}

@Composable
private fun BlockDetail(s: LedgerStrings, b: JSONObject) {
    val key = "${b.num("epoch")}:${b.num("height")}:${b.optString("hash")}"
    var expanded by remember(key) { mutableStateOf(true) }
    var txPage by remember(key) { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 5.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${s.blockHeight} ${b.num("height")}",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${s.txCount} ${b.num("tx_count")}",
                fontSize = 11.sp,
                color = TextSecondary,
            )
        }
        Text(
            text = "${s.tickCount} ${b.num("tick_count")}  ·  " +
                "${s.totalAmount} ${b.optString("total_amount_display")}",
            fontSize = 11.sp,
            color = TextSecondary,
        )
        MonoText(text = "${s.hash}: ${b.optString("hash")}", fontSize = 9, color = TextMuted, maxLines = 2)
        MonoText(text = "${s.parentHash}: ${b.optString("pre_hash")}", fontSize = 9, color = TextMuted, maxLines = 2)
        if (b.optString("distribution_hash").isNotEmpty()) {
            MonoText(text = "${s.distributionHash}: ${b.optString("distribution_hash")}", fontSize = 9, color = TextMuted, maxLines = 2)
        }
        if (b.optString("tick_chain_tail").isNotEmpty()) {
            MonoText(text = "${s.tickChainTail}: ${b.optString("tick_chain_tail")}", fontSize = 9, color = TextMuted, maxLines = 2)
        }
        Text(text = "${s.time}: ${b.optString("time")}", fontSize = 10.sp, color = TextMuted)
        if (expanded) {
            val txs = b.optJSONArray("transactions")
            val count = txs?.length() ?: 0
            if (count > 0 && txs != null) {
                val pageSize = 20
                val totalPages = maxOf(1, (count + pageSize - 1) / pageSize)
                val safeTxPage = txPage.coerceIn(0, totalPages - 1)
                Text(
                    text = "${s.txDetails} ($count)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                )
                val start = safeTxPage * pageSize
                val end = minOf(count, start + pageSize)
                for (i in start until end) {
                    val tx = txs.optJSONObject(i) ?: continue
                    if (i > start) Divider()
                    TxDetailRow(s, tx)
                }
                if (totalPages > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(enabled = safeTxPage > 0, onClick = { txPage = safeTxPage - 1 }) { Text(s.prev) }
                        Text(s.pageTemplate.format(safeTxPage + 1, totalPages), fontSize = 11.sp, color = TextSecondary)
                        TextButton(enabled = safeTxPage < totalPages - 1, onClick = { txPage = safeTxPage + 1 }) { Text(s.next) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TxDetailRow(s: LedgerStrings, tx: JSONObject) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tx.optString("tx_type"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = tx.optString("amount_display"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = IncomeGreen,
            )
        }
        MonoText(text = "${s.from}: ${tx.optString("from")}", fontSize = 10, color = TextSecondary, maxLines = 2)
        MonoText(text = "${s.to}: ${tx.optString("to")}", fontSize = 10, color = TextSecondary, maxLines = 2)
        Text(
            text = "${s.fee} ${tx.optString("fee_display")}  ·  " +
                "${s.epochLabel} ${tx.num("epoch")}  ·  ${s.cycle} ${tx.num("cycle")}",
            fontSize = 10.sp,
            color = TextMuted,
        )
        MonoText(text = "${s.hash}: ${tx.optString("hash")}", fontSize = 9, color = TextMuted, maxLines = 2)
        MonoText(text = "${s.parentHash}: ${tx.optString("pre_hash")}", fontSize = 9, color = TextMuted, maxLines = 2)
        if (tx.optString("shard_key").isNotEmpty()) {
            MonoText(text = "${s.shardKey}: ${tx.optString("shard_key")}", fontSize = 9, color = TextMuted, maxLines = 1)
        }
        Text(text = tx.optString("time"), fontSize = 10.sp, color = TextMuted)
    }
}

@Composable
private fun BlocksSection(s: LedgerStrings) {
    BlockchainBlocksSection()
}

// ---------------- 见证环 ----------------

@Composable
private fun RingsSection(s: LedgerStrings) {
    var obj by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        refreshLedger {
            obj = ok(FwmcApi.getLedgerRings(0, 50))
            loaded = true
        }
    }

    val o = obj
    when {
        !loaded -> SectionCard { Text(s.noData, color = TextMuted, fontSize = 13.sp) }
        o == null -> SectionCard(title = s.rings) { Text(s.loadFailed, color = TextSecondary) }
        else -> {
            val current = o.array("current")
            SectionCard(title = s.rings) {
                if (current.isEmpty()) {
                    Text(s.noData, color = TextMuted, fontSize = 13.sp)
                } else {
                    current.forEach { r ->
                        val type = r.optString("ring_type")
                        Text(
                            text = if (type == "locked") s.lockedRing else s.activeRing,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        )
                        MonoText(text = r.optString("ring_hash"), fontSize = 10, color = TextSecondary)
                        Text(
                            text = "${s.memberCount} ${r.num("member_count")}  ·  " +
                                "${s.epochLabel} ${r.num("epoch")}",
                            fontSize = 11.sp,
                            color = TextSecondary,
                        )
                        r.array("members").forEach { m ->
                            MonoText(
                                text = "${m.optString("ip")}:${m.optInt("port")}  " +
                                    shortAddr(m.optString("node_id"), 10),
                                fontSize = 10,
                                color = TextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            val history = o.array("history")
            SectionCard(title = s.historyRings) {
                if (history.isEmpty()) {
                    Text(s.noData, color = TextMuted, fontSize = 13.sp)
                } else {
                    history.forEach { r ->
                        MonoText(text = r.optString("ring_hash"), fontSize = 10, color = TextSecondary)
                        Text(
                            text = "${s.epochLabel} ${r.num("epoch")}  ·  " +
                                "${s.memberCount} ${r.num("member_count")}  ·  ${r.optString("time")}",
                            fontSize = 11.sp,
                            color = TextSecondary,
                        )
                    }
                }
            }

            val records = o.array("tick_records")
            SectionCard(title = "${s.tickRecords} · ${s.epochLabel} ${o.num("record_epoch")}") {
                if (records.isEmpty()) {
                    Text(s.noData, color = TextMuted, fontSize = 13.sp)
                } else {
                    records.forEach { r ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoText(
                                text = shortAddr(r.optString("address"), 14),
                                fontSize = 12,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${s.tickCount} ${r.num("tick_count")}",
                                fontSize = 12.sp,
                                color = TextSecondary,
                            )
                            if (r.optBoolean("is_full_time", false)) {
                                Text(text = "  ${s.fullTime}", fontSize = 11.sp, color = IncomeGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- 发币 / 分配 ----------------

@Composable
private fun RewardsSection(s: LedgerStrings) {
    var rewards by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var allocations by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        refreshLedger {
            rewards = ok(FwmcApi.getLedgerRewards(0, 100))?.items() ?: emptyList()
            allocations = ok(FwmcApi.getLedgerAllocations(0, 100))?.items() ?: emptyList()
            loaded = true
        }
    }

    SectionCard(title = s.rewards) {
        when {
            !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
            rewards.isEmpty() -> EmptyHint(s.noData)
            else -> rewards.forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonoText(
                        text = shortAddr(r.optString("address"), 14),
                        fontSize = 12,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${s.epochLabel} ${r.num("epoch")}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                    Text(
                        text = "  ${r.optString("amount_display")}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = IncomeGreen,
                    )
                }
            }
        }
    }

    SectionCard(title = s.allocations) {
        when {
            !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
            allocations.isEmpty() -> EmptyHint(s.noData)
            else -> allocations.forEach { a ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MonoText(
                            text = shortAddr(a.optString("address"), 14),
                            fontSize = 12,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = a.optString("amount_display"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = IncomeGreen,
                        )
                    }
                    Text(
                        text = "${s.epochLabel} ${a.num("epoch")}  ·  " +
                            "${s.round} ${a.num("round")}  ·  ${s.weight} ${a.optString("weight")}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

// ---------------- 余额 ----------------

@Composable
private fun BalancesSection(s: LedgerStrings) {
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        refreshLedger {
            items = ok(FwmcApi.getLedgerBalances(100))?.items() ?: emptyList()
            loaded = true
        }
    }

    SectionCard(title = s.balances) {
        when {
            !loaded -> Text(s.noData, color = TextMuted, fontSize = 13.sp)
            items.isEmpty() -> EmptyHint(s.noData)
            else -> items.forEach { b ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = b.num("rank").toString(),
                        fontSize = 12.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    MonoText(
                        text = shortAddr(b.optString("address"), 14),
                        fontSize = 12,
                        color = if (b.optBoolean("is_me", false)) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            TextPrimary
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = b.optString("balance_display"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                }
            }
        }
    }
}
