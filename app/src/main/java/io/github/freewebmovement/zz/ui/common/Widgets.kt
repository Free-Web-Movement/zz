package io.github.freewebmovement.zz.ui.common

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.R
import io.github.freewebmovement.zz.ui.theme.BadgeRed
import io.github.freewebmovement.zz.ui.theme.CardBg
import io.github.freewebmovement.zz.ui.theme.LineColor
import io.github.freewebmovement.zz.ui.theme.OnlineGreen
import io.github.freewebmovement.zz.ui.theme.TextMuted
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import kotlin.math.absoluteValue

private val AVATAR_COLORS = listOf(
    Color(0xFF07C160), Color(0xFF2196F3), Color(0xFFFF9800), Color(0xFF9C27B0),
    Color(0xFF00BCD4), Color(0xFFF44336), Color(0xFF3F51B5), Color(0xFF009688),
)

fun avatarColor(seed: String): Color =
    AVATAR_COLORS[seed.hashCode().absoluteValue % AVATAR_COLORS.size]

private val COIN_SCALE_BI = java.math.BigInteger("10000000000")

/** Raw ledger amount (10 decimal coin units) -> human-readable string. */
fun formatRawAmount(raw: java.math.BigInteger): String {
    val neg = raw.signum() < 0
    val abs = raw.abs()
    val whole = abs / COIN_SCALE_BI
    val frac = (abs % COIN_SCALE_BI).toString().padStart(10, '0').trimEnd('0')
    val text = if (frac.isEmpty()) whole.toString() else "$whole.$frac"
    return if (neg) "-$text" else text
}

fun formatRawAmount(raw: String): String =
    raw.trim().toBigIntegerOrNull()?.let { formatRawAmount(it) } ?: "0"

/** Raw ledger amount as Long -> human-readable string (10 decimals). */
fun formatAmount(raw: Long): String = formatRawAmount(java.math.BigInteger.valueOf(raw))

/** 从余额 JSON 文本中直接提取原始整数字符串，避免大额 u128 被 JSONObject 转成 Long/Double 后溢出。 */
fun rawBalanceFromJson(raw: String): String {
    val text = raw.trim()
    if (!text.startsWith("{")) return text
    for (key in listOf("balance", "my_balance", "value", "data")) {
        val pattern = "\"" + key + "\"" + "\\s*:\\s*\"?([0-9]+)\"?"
        val m = Regex(pattern).find(text)
        if (m != null) return m.groupValues[1]
    }
    return "0"
}

/** Shorten a long address for list display. */
fun shortAddr(addr: String, keep: Int = 14): String =
    if (addr.length <= keep * 2) addr else addr.take(keep) + ".."

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp),
        color = CardBg,
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)) {
            if (title != null || trailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title ?: "",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = TextPrimary,
                    )
                    if (trailing != null) trailing()
                }
                Box(modifier = Modifier.padding(bottom = 2.dp))
            }
            content()
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = TextSecondary,
        modifier = modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
fun InfoItem(label: String, value: String, mono: Boolean = false) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, fontSize = 11.sp, color = TextSecondary)
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) FontFamily.Monospace else null,
            color = TextPrimary,
        )
    }
}

@Composable
fun InfoGrid(items: List<Pair<String, String>>, columns: Int = 3) {
    items.chunked(columns).forEach { rowItems ->
        Row(modifier = Modifier.fillMaxWidth()) {
            rowItems.forEach { (label, value) ->
                Box(modifier = Modifier.weight(1f)) { InfoItem(label, value) }
            }
            repeat(columns - rowItems.size) {
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun StatusDot(active: Boolean, size: Dp = 8.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) OnlineGreen else TextMuted),
    )
}

@Composable
fun StatusText(active: Boolean, activeLabel: String? = null, inactiveLabel: String? = null) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(active)
        Text(
            text = when {
                active -> activeLabel ?: s.common.active
                else -> inactiveLabel ?: s.common.offline
            },
            fontSize = 12.sp,
            color = if (active) OnlineGreen else TextMuted,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
fun UnreadBadge(count: Int) {
    if (count > 0) {
        Surface(shape = CircleShape, color = BadgeRed) {
            Text(
                text = if (count > 99) "99+" else count.toString(),
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

private object AvatarBitmapCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    fun key(dataUri: String): String = dataUri.length.toString() + ":" + dataUri.hashCode() + ":" + dataUri.take(32)
    fun get(dataUri: String): android.graphics.Bitmap? = map[key(dataUri)]
    fun put(dataUri: String, bmp: android.graphics.Bitmap) { map[key(dataUri)] = bmp }
}

/**
 * Circular avatar: decodes a `data:image/...;base64,...` URI when available,
 * otherwise renders the first character of [name] on a stable colored circle.
 */
@Composable
fun Avatar(name: String, dataUri: String?, size: Dp, status: Boolean? = null) {
    val bitmap = remember(dataUri) {
        if (dataUri.isNullOrEmpty()) null
        else AvatarBitmapCache.get(dataUri) ?: runCatching {
            val b64 = when {
                dataUri.startsWith("data:image") -> dataUri.substringAfter("base64,", "")
                dataUri.length > 64 && dataUri.matches(Regex("^[A-Za-z0-9+/=\\s]+$")) -> dataUri
                else -> null
            }
            if (b64.isNullOrEmpty()) null
            else {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { AvatarBitmapCache.put(dataUri, it) }
            }
        }.getOrNull()
    }
    val shownName = name.ifEmpty { "?" }
    Box {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = shownName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_default_avatar),
                contentDescription = shownName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        }
        if (status != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.30f)
                    .clip(CircleShape)
                    .background(if (status) OnlineGreen else Color(0xFFBDBDBD))
                    .border(2.dp, Color.White, CircleShape),
            )
        }
    }
}

@Composable
fun MonoText(
    text: String,
    fontSize: Int = 12,
    color: Color = TextPrimary,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        fontSize = fontSize.sp,
        fontFamily = FontFamily.Monospace,
        color = color,
        maxLines = maxLines,
        modifier = modifier,
    )
}

@Composable
fun EmptyHint(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = TextMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
    )
}

@Composable
fun SubTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    TabRow(
        selectedTabIndex = selected,
        containerColor = CardBg,
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        tabs.forEachIndexed { i, label ->
            Tab(
                selected = selected == i,
                onClick = { onSelect(i) },
                text = { Text(label) },
            )
        }
    }
}

@Composable
fun Divider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .height(0.5.dp)
            .background(LineColor),
    )
}

@Composable
fun KeyValueRow(key: String, value: String, mono: Boolean = true) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = key,
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier.weight(0.35f),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontFamily = if (mono) FontFamily.Monospace else null,
            color = TextPrimary,
            modifier = Modifier.weight(0.65f),
        )
    }
}
