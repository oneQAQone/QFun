package me.yxp.qfun.ui.feature.home

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.yxp.qfun.LauncherActivity
import me.yxp.qfun.utils.hook.hookstatus.HookStatus
import me.yxp.qfun.utils.net.SocialConfigManager
import me.yxp.qfun.utils.qq.HostInfo

class HomeViewModel : ViewModel() {

    var isActivated by mutableStateOf(false)
        private set

    var frameworkInfo by mutableStateOf("")
        private set

    var isIconVisible by mutableStateOf(true)
        private set

    var showHideConfirmDialog by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch(Dispatchers.IO) {
            SocialConfigManager.fetchSocialConfig()
        }
    }

    fun refreshStatus(context: Context) {
        isActivated = checkHookStatus()
        frameworkInfo = resolveFrameworkInfo(isActivated)
        updateIconState(context)
    }

    fun onToggleIconClick(context: Context) {
        if (isIconVisible) {
            showHideConfirmDialog = true
        } else {
            setLauncherIconEnabled(context, true)
        }
    }

    fun dismissHideConfirm() {
        showHideConfirmDialog = false
    }

    fun confirmHideIcon(context: Context) {
        showHideConfirmDialog = false
        setLauncherIconEnabled(context, false)
    }

    private fun updateIconState(context: Context) {
        val component = ComponentName(context, LauncherActivity::class.java)
        val state = context.packageManager.getComponentEnabledSetting(component)
        isIconVisible = state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    private fun setLauncherIconEnabled(context: Context, enable: Boolean) {
        val component = ComponentName(context, LauncherActivity::class.java)
        val newState = if (enable) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        try {
            context.packageManager.setComponentEnabledSetting(component, newState, 0)
            Toast.makeText(
                context,
                if (enable) "图标已恢复" else "图标已隐藏",
                Toast.LENGTH_LONG
            ).show()
            isIconVisible = enable
        } catch (_: Exception) {
        }
    }

    private fun checkHookStatus(): Boolean {
        val legacyEnabled = HookStatus.isModuleEnabled() || HostInfo.isInHostProcess
        val xposedService = HookStatus.getXposedService().value
        val targetScope = setOf(HostInfo.PACKAGE_NAME_QQ, HostInfo.PACKAGE_NAME_TIM)
        val modernEnabled = xposedService?.scope?.intersect(targetScope)?.isNotEmpty() == true
        return legacyEnabled || modernEnabled
    }

    private fun resolveFrameworkInfo(activated: Boolean): String {
        if (!activated) {
            return HookStatus.getHookProviderNameForLegacyApi()
        }
        val xposedService = HookStatus.getXposedService().value
        return if (xposedService != null) {
            "${xposedService.frameworkName} ${xposedService.frameworkVersion} (${xposedService.frameworkVersionCode}), API ${xposedService.apiVersion}"
        } else {
            HookStatus.getHookProviderNameForLegacyApi()
        }
    }
}
