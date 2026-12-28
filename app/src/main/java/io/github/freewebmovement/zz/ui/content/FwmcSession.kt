package io.github.freewebmovement.zz.ui.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/**
 * 当前激活帐号（null = 未选中）。本机有帐号即视为已登录。
 * [hasAccounts]：null = 尚未读取；true = 已有帐号（直接进入主界面）；false = 新用户（进入导引）。
 */
object FwmcSession {
    var current by mutableStateOf<Pair<String, String>?>(null)
    var hasAccounts by mutableStateOf<Boolean?>(null)

    suspend fun refresh() {
        val o = runCatching { JSONObject(FwmcApi.currentAccount()) }.getOrNull()
        current = if (o?.optBoolean("success") == true && o.has("id")) {
            o.optString("id") to o.optString("name")
        } else null
        val list = runCatching { JSONObject(FwmcApi.listAccounts()) }.getOrNull()
        if (list?.optBoolean("success") == true && list.has("accounts")) {
            hasAccounts = (list.optJSONArray("accounts")?.length() ?: 0) > 0
        }
    }
}
