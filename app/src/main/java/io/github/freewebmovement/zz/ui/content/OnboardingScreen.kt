package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/** 首次启动的导引流程：介绍 → 节点与网络 → 创建帐号 → 保存助记词。 */
@Composable
fun OnboardingScreen() {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val o = s.onboarding
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var mnemonic by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val titles = listOf(o.welcomeTitle, o.networkTitle, o.accountTitle, o.mnemonicTitle)
    val bodies = listOf(o.welcomeBody, o.networkBody, o.accountBody, o.mnemonicBody)
    val accountStep = 2
    val mnemonicStep = 3

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("FWMC", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("${step + 1} / ${titles.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        Card(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text(titles[step], fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(bodies[step], fontSize = 14.sp)
                if (step == accountStep) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(name, { name = it }, label = { Text(s.login.accountName) }, modifier = Modifier.fillMaxWidth())
                    if (msg.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
                if (step == mnemonicStep) {
                    Spacer(Modifier.height(16.dp))
                    SelectionContainer {
                        Text(
                            mnemonic,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(mnemonic)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(o.copyMnemonic) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                onClick = { step--; msg = "" },
                enabled = step > 0 && step != mnemonicStep,
            ) { Text(s.common.back) }
            when (step) {
                accountStep -> Button(
                    onClick = {
                        scope.launch {
                            // 创建帐号 = 创建钱包（含默认 Profile），钱包地址即帐号 ID。
                            val r = runCatching { JSONObject(FwmcApi.createAccount(name.trim(), "")) }
                                .getOrDefault(JSONObject())
                            if (r.optBoolean("success")) {
                                val m = runCatching { JSONObject(FwmcApi.exportWalletMnemonic(name.trim(), "")) }
                                    .getOrDefault(JSONObject())
                                mnemonic = m.optString("mnemonic", "")
                                if (mnemonic.isBlank()) {
                                    msg = m.optString("error", s.login.operationFailed)
                                } else {
                                    msg = ""
                                    step = mnemonicStep
                                }
                            } else {
                                msg = r.optString("error", s.login.operationFailed)
                            }
                        }
                    },
                    enabled = name.isNotBlank(),
                ) { Text(s.login.createAccount) }
                mnemonicStep -> Button(
                    onClick = { scope.launch { FwmcSession.refresh(context) } },
                    enabled = mnemonic.isNotBlank(),
                ) { Text(o.mnemonicSaved) }
                else -> Button(onClick = { step++ }) { Text(o.next) }
            }
        }
    }
}
