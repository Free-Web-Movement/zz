package io.github.freewebmovement.zz.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import io.github.freewebmovement.zz.ClientUpdater
import io.github.freewebmovement.zz.ui.content.FwmcSession
import io.github.freewebmovement.zz.ui.content.OnboardingScreen
import io.github.freewebmovement.zz.ui.theme.AppTheme
import io.github.freewebmovement.zz.ui.theme.ZzTheme

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            io.github.freewebmovement.android.noui.SystemStatusNotifier.showIdle(this)
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestNotificationPermission()

        val preference = io.github.freewebmovement.zz.MainApplication.getApp().preference
        AppTheme.load(preference)
        io.github.freewebmovement.android.noui.SystemStatusNotifier.showIdle(this)
        io.github.freewebmovement.zz.ui.i18n.AppLang.load(preference)
        io.github.freewebmovement.zz.ui.i18n.AppLang.syncWebLang()
        setContent {
            ZzTheme {
                io.github.freewebmovement.zz.ui.i18n.AppLangProvider {
                    LaunchedEffect(Unit) {
                        // 节点在后台线程异步启动，未就绪时反复重试直到读到本地账号状态。
                        while (FwmcSession.hasAccounts == null) {
                            FwmcSession.refresh(applicationContext)
                            if (FwmcSession.hasAccounts == null) delay(500)
                        }
                        runCatching { ClientUpdater.checkAndInstall(applicationContext) }
                    }
                    Scaffold(modifier = Modifier.fillMaxSize()) {
                        when (FwmcSession.hasAccounts) {
                            true -> TabView()
                            false -> OnboardingScreen()
                            null -> Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator() }
                        }
                    }
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}