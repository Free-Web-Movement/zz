package io.github.freewebmovement.zz.ui.topbar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.freewebmovement.zz.ui.common.Avatar
import androidx.compose.ui.tooling.preview.Preview
import io.github.freewebmovement.zz.R
import io.github.freewebmovement.zz.ui.common.ContentType
import io.github.freewebmovement.zz.ui.common.TabType
import io.github.freewebmovement.zz.ui.getTitle
import io.github.freewebmovement.zz.ui.common.ChatHeaderState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionTopBar(
    selectedTab: TabType,
    stacked: ContentType,
) {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = io.github.freewebmovement.zz.ui.theme.CardBg,
            titleContentColor = io.github.freewebmovement.zz.ui.theme.TextPrimary,
        ),
        title = {
            val chatTitle = ChatHeaderState.title
            if (chatTitle != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(enabled = ChatHeaderState.onInfoClick != null) {
                        ChatHeaderState.onInfoClick?.invoke()
                    },
                ) {
                    Avatar(name = chatTitle, dataUri = ChatHeaderState.avatar, size = 28.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(chatTitle)
                }
            } else {
                Text(getTitle(selectedTab))
            }
        },
        navigationIcon = {
            IconButton(onClick = {
                ChatHeaderState.onBack?.invoke()
            }) {
                if (ChatHeaderState.onBack != null || stacked == ContentType.Stacked) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = s.common.back
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = { /* do something */ }) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = s.common.search
                )
            }
            IconButton(onClick = { /* do something */ }) {
                Icon(
                    imageVector = Icons.Filled.AddCircle,
                    contentDescription = s.common.add
                )
            }
        }
    )
}

@Preview
@Composable
private fun Preview() {
    SessionTopBar(TabType.Sessions, ContentType.NonStacked)
}