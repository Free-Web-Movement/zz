package io.github.freewebmovement.zz.ui.content.user

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freewebmovement.zz.BuildConfig
import io.github.freewebmovement.zz.ui.common.SectionCard
import io.github.freewebmovement.zz.ui.content.SubPageHeader
import io.github.freewebmovement.zz.ui.i18n.LocalAppStrings
import io.github.freewebmovement.zz.ui.theme.TextPrimary
import io.github.freewebmovement.zz.ui.theme.TextSecondary
import io.github.freewebmovement.zz.ui.theme.WxBg

/** 关于页：应用信息与相关项目。 */
@Composable
fun AboutScreen(onBack: () -> Unit = {}) {
    val s = LocalAppStrings.current
    val ctx = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WxBg)
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(title = s.about.title, onBack = onBack)

        SectionCard {
            Text(s.about.appName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(
                s.about.versionTemplate.format(BuildConfig.VERSION_NAME),
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                s.about.appDesc,
                fontSize = 13.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        SectionCard(title = s.about.coreTitle) {
            Text(s.about.coreBody, fontSize = 13.sp, color = TextSecondary)
        }

        SectionCard(title = s.about.relatedTitle) {
            val lines = s.about.relatedBody.split("\n")
            lines.forEach { line ->
                when {
                    line.isBlank() -> Spacer(modifier = Modifier.height(6.dp))
                    line.startsWith("http") -> Text(
                        text = line,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .clickable { openUrl(ctx, line) },
                    )
                    else -> Text(
                        text = line,
                        fontSize = 13.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        SectionCard(title = s.about.websiteTitle) {
            Text(
                text = s.about.website,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { openUrl(ctx, s.about.website) },
            )
        }

        SectionCard(title = s.about.licenseTitle) {
            Text(s.about.licenseBody, fontSize = 12.sp, color = TextSecondary)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 用系统浏览器打开链接。 */
private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
