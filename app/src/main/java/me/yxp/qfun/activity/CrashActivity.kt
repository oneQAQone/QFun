package me.yxp.qfun.activity

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.ViewModelProvider
import me.yxp.qfun.ui.feature.crash.CrashPayload
import me.yxp.qfun.ui.feature.crash.CrashScreen
import me.yxp.qfun.ui.feature.crash.CrashViewModel
import me.yxp.qfun.utils.qq.AppRestartUtils
import me.yxp.qfun.utils.qq.HostInfo

class CrashActivity : BaseComposeActivity() {

    private val viewModel by lazy { ViewModelProvider(this)[CrashViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                restartApp()
            }
        })

        val payload = CrashPayload(
            hostName = intent.getStringExtra("hostName") ?: HostInfo.hostName,
            blamedModule = intent.getStringExtra("blamedModule") ?: "Unknown",
            exceptionType = intent.getStringExtra("exceptionType") ?: "Error",
            summary = intent.getStringExtra("summary") ?: "",
            reportPath = intent.getStringExtra("reportPath") ?: "",
            stackTrace = intent.getStringExtra("stackTrace") ?: ""
        )

        setQFunContent {
            CrashScreen(
                payload = payload,
                viewModel = viewModel,
                onRestart = ::restartApp
            )
        }
    }

    private fun restartApp() {
        AppRestartUtils.restartApp(this, "恢复中...")
    }
}
