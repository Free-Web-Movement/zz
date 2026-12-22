package io.github.freewebmovement.zz.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot
import io.github.freewebmovement.zz.ui.content.FwmcSession
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.freewebmovement.zz.ui.common.ChatHeaderState
import io.github.freewebmovement.zz.ui.common.ContentType
import io.github.freewebmovement.zz.ui.common.PageType
import io.github.freewebmovement.zz.ui.common.TabType
import io.github.freewebmovement.zz.ui.content.Tabs


@Composable
fun TabView() {
    var selectedTab by remember { mutableStateOf(TabType.Sessions) }
    var stacked by remember { mutableStateOf(ContentType.NonStacked) }
    var page by remember { mutableStateOf(PageType.MineMain) }
    var chatRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    val node = rememberFwmcNodeSnapshot()
    val sessionKey = "${FwmcSession.current?.first ?: ""}|${node.address}"

    // 切换地址/帐号后清除尚未打开的聊天请求，避免把旧帐号的聊天带过去。
    LaunchedEffect(sessionKey) {
        chatRequest = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(
            selectedTab = selectedTab,
            stacked = stacked,
            page = page,
            updater = { vPage, vStacked ->
                stacked = vStacked
                page = vPage
            }
        )
        Tabs(
            selectedTab = selectedTab,
            modifier = Modifier.weight(1f),
            page = page,
            pendingChat = chatRequest,
            onOpenChat = { addr, name ->
                chatRequest = addr to name
                selectedTab = TabType.Sessions
            },
            updater = { vPage, vStacked ->
                stacked = vStacked
                page = vPage
            }
        )
        if (ChatHeaderState.title == null) {
            BottomBar(
                selectedTab = selectedTab,
                onClickTab = {
                    selectedTab = it
                    chatRequest = null
                    stacked = ContentType.NonStacked
                    page = when (selectedTab) {
                        TabType.Mine -> PageType.MineMain
                        TabType.Sessions -> PageType.SessionMain
                        TabType.Contacts -> PageType.ContactMain
                        TabType.Peers -> PageType.PeerMain
                        TabType.Service -> PageType.ServiceMain
                    }
                },
            )
        }
    }
}

@Preview(locale = "en")
@Composable
private fun Preview() {
    TabView()
}

@Preview(locale = "zh")
@Composable
private fun PreviewZH() {
    TabView()
}
