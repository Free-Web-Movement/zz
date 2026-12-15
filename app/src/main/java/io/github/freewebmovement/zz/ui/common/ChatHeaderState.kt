package io.github.freewebmovement.zz.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.freewebmovement.android.noui.UserProfileData

/** 聊天子页顶部标题：打开具体会话时显示对方昵称/头像，点击查看用户详情。 */
object ChatHeaderState {
    var title by mutableStateOf<String?>(null)
    var avatar by mutableStateOf<String?>(null)
    var profile by mutableStateOf<UserProfileData?>(null)
    var onInfoClick by mutableStateOf<(() -> Unit)?>(null)
    var onBack by mutableStateOf<(() -> Unit)?>(null)
}
