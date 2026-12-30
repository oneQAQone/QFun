package me.yxp.qfun.utils.ui

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import com.tencent.mobileqq.vas.theme.api.ThemeUtil
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv

object ThemeHelper {
    private const val KEY_THEME_MODE = "theme_mode"

    const val MODE_AUTO = 0
    const val MODE_LIGHT = 1
    const val MODE_DARK = 2

    fun getThemeMode(context: Context? = null): Int {
        return UiPreferences.resolve(context)?.getInt(KEY_THEME_MODE, MODE_AUTO) ?: MODE_AUTO
    }

    fun setThemeMode(mode: Int, context: Context? = null) {
        UiPreferences.resolve(context)?.edit { putInt(KEY_THEME_MODE, mode) }
    }

    fun isNightMode(context: Context? = null): Boolean {
        return when (getThemeMode(context)) {
            MODE_LIGHT -> false
            MODE_DARK -> true
            else -> isSystemOrHostNight(context)
        }
    }

    private fun isSystemOrHostNight(context: Context?): Boolean {
        if (HostInfo.isInHostProcess) {
            val hostNight = runCatching {
                ThemeUtil.isInNightMode(QQCurrentEnv.qQAppInterface)
            }.getOrNull()
            if (hostNight != null) return hostNight
        }
        val uiMode = context?.resources?.configuration?.uiMode ?: return false
        return (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    @Suppress("DEPRECATION")
    fun applyTheme(context: Context) {
        val isNight = isNightMode(context)
        val res = context.resources
        val config = Configuration(res.configuration)
        val mode = if (isNight) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = mode or (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv())
        res.updateConfiguration(config, null)
    }
}
