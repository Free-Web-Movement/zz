package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import io.github.freewebmovement.zz.ui.common.ContentType
import io.github.freewebmovement.zz.ui.common.PageType
import io.github.freewebmovement.zz.ui.common.TabType
import io.github.freewebmovement.zz.ui.common.rememberFwmcNodeSnapshot


@Composable
fun Tabs(
    modifier: Modifier = Modifier,
    selectedTab: TabType,
    page: PageType,
    pendingChat: Pair<String, String>? = null,
    onOpenChat: (String, String) -> Unit = { _, _ -> },
    updater: (page: PageType, value: ContentType) -> Unit
) {
    // 切换地址/帐号后，重置会话页与联系人页的界面状态（打开的聊天、列表等）。
    val node = rememberFwmcNodeSnapshot()
    val sessionKey = "${FwmcSession.current?.first ?: ""}|${node.address}"
    Box(modifier = modifier.fillMaxSize()) {
        key(sessionKey) {
            when (selectedTab) {
                TabType.Sessions -> MessageContent(initialChat = pendingChat)
                TabType.Contacts -> ContactsContent()
                TabType.Peers -> PeerContent(onOpenChat = onOpenChat)
                TabType.Service -> ServiceContent()
                TabType.Mine -> MinContent(page, updater, onOpenChat)
            }
        }
    }
}
