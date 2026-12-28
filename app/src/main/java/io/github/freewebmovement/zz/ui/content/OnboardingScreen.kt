package io.github.freewebmovement.zz.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/** 首次启动的导引流程：介绍 → 节点与网络 → 创建帐号。完成后自动进入主界面。 */
@Composable
fun OnboardingScreen() {
    val s = io.github.freewebmovement.zz.ui.i18n.LocalAppStrings.current
    val o = s.onboarding
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val titles = listOf(o.welcomeTitle, o.networkTitle, o.accountTitle)
    val bodies = listOf(o.welcomeBody, o.networkBody, o.accountBody)
    val last = titles.size - 1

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
                if (step == last) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(name, { name = it }, label = { Text(s.login.accountName) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        password,
                        { password = it },
                        label = { Text(s.login.passwordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (msg.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { step--; msg = "" }, enabled = step > 0) { Text(s.common.back) }
            if (step < last) {
                Button(onClick = { step++ }) { Text(o.next) }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            val r = runCatching { JSONObject(FwmcApi.createAccount(name.trim(), password)) }
                                .getOrDefault(JSONObject())
                            if (r.optBoolean("success")) {
                                FwmcSession.refresh()
                            } else {
                                msg = r.optString("error", s.login.operationFailed)
                            }
                        }
                    },
                    enabled = name.isNotBlank(),
                ) { Text(s.login.createAccount) }
            }
        }
    }
}
