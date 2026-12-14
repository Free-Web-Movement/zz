package io.github.freewebmovement.zz.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 聊天子页顶部标题：打开具体会话时显示对方昵称，返回会话列表后恢复默认标题。 */
object ChatHeaderState {
    var title by mutableStateOf<String?>(null)
    var avatar by mutableStateOf<String?>(null)
    var onBack by mutableStateOf<(() -> Unit)?>(null)
}
