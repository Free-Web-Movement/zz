package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.freewebmovement.zz.ui.common.ContentType
import io.github.freewebmovement.zz.ui.common.PageType
import io.github.freewebmovement.zz.ui.common.TabType


@Composable
fun Tabs(
    modifier: Modifier = Modifier,
    selectedTab: TabType,
    page: PageType,
    pendingChat: Pair<String, String>? = null,
    onOpenChat: (String, String) -> Unit = { _, _ -> },
    updater: (page: PageType, value: ContentType) -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (selectedTab) {
            TabType.Sessions -> MessageContent(initialChat = pendingChat)
            TabType.Contacts -> ContactsContent()
            TabType.Peers -> PeerContent(onOpenChat = onOpenChat)
            TabType.Service -> ServiceContent()
            TabType.Mine -> MinContent(page, updater, onOpenChat)
        }
    }
}
