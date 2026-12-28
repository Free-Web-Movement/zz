package io.github.freewebmovement.zz.ui.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import java.io.File
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/**
 * 当前帐号 = 绑定（主）钱包；帐号 ID 即钱包地址。
 * [current]：(钱包地址, 名称)，null = 没有绑定钱包。
 * [hasAccounts]：null = 尚未读取；true = 已有钱包/帐号（直接进入主界面）；false = 新用户（进入导引）。
 */
object FwmcSession {
    var current by mutableStateOf<Pair<String, String>?>(null)
    var hasAccounts by mutableStateOf<Boolean?>(null)

    /**
     * 节点启动时会自动生成默认钱包，因此「本地已存在用户创建的帐号」以
     * `users/accounts.json` 是否存在为准；仅此情况跳过导引。
     */
    suspend fun refresh(context: Context? = null) {
        val o = runCatching { JSONObject(FwmcApi.listWallets()) }.getOrNull()
        if (o?.optBoolean("success") == true && o.has("wallets")) {
            val arr = o.optJSONArray("wallets")
            val list = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }
            hasAccounts = context?.let {
                File(it.filesDir, "fwmc/users/accounts.json").exists()
            } ?: list.isNotEmpty()
            current = list.firstOrNull { it.optBoolean("bound") }
                ?.let { it.optString("address") to it.optString("name") }
        }
    }
}
