package me.yxp.qfun.utils.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import me.yxp.qfun.ui.designsystem.theme.UiAccentPreset
import me.yxp.qfun.ui.designsystem.theme.UiCornerStyle
import me.yxp.qfun.ui.designsystem.theme.UiMotionSpeed
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv

/**
 * Shared global UI preference resolver across the QQ/TIM host process and standalone QFun process.
 */
object UiPreferences {
    private const val STANDALONE_PREF_NAME = "qfun_ui_prefs"
    private const val KEY_LIQUID_GLASS_ENABLED = "ui_liquid_glass_enabled"
    private const val KEY_CORNER_STYLE = "ui_corner_style"
    private const val KEY_CORNER_SCALE = "ui_corner_scale"
    private const val KEY_BLUR_SCALE = "ui_blur_scale"
    private const val KEY_TINT_SCALE = "ui_tint_scale"
    private const val KEY_REFRACTION_SCALE = "ui_refraction_scale"
    private const val KEY_ACCENT_PRESET = "ui_accent_preset"
    private const val KEY_MOTION_SPEED = "ui_motion_speed"

    internal fun resolve(context: Context? = null): SharedPreferences? {
        if (HostInfo.isInHostProcess) {
            return runCatching { QQCurrentEnv.globalPreference }.getOrNull()
        }
        return context?.applicationContext?.getSharedPreferences(
            STANDALONE_PREF_NAME,
            Context.MODE_PRIVATE
        )
    }

    fun loadStyleConfig(context: Context? = null): UiStyleConfig {
        val prefs = resolve(context) ?: return UiStyleConfig.Default
        val defaults = UiStyleConfig.Default
        return UiStyleConfig(
            liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS_ENABLED, defaults.liquidGlassEnabled),
            cornerStyle = UiCornerStyle.fromKey(prefs.getInt(KEY_CORNER_STYLE, defaults.cornerStyle.key)),
            cornerScale = prefs.getFloat(KEY_CORNER_SCALE, defaults.cornerScale),
            blurScale = prefs.getFloat(KEY_BLUR_SCALE, defaults.blurScale),
            tintScale = prefs.getFloat(KEY_TINT_SCALE, defaults.tintScale),
            refractionScale = prefs.getFloat(KEY_REFRACTION_SCALE, defaults.refractionScale),
            accentPreset = UiAccentPreset.fromKey(prefs.getInt(KEY_ACCENT_PRESET, defaults.accentPreset.key)),
            motionSpeed = UiMotionSpeed.fromKey(prefs.getInt(KEY_MOTION_SPEED, defaults.motionSpeed.key))
        ).normalized()
    }

    fun saveStyleConfig(config: UiStyleConfig, context: Context? = null) {
        val normalized = config.normalized()
        resolve(context)?.edit {
            putBoolean(KEY_LIQUID_GLASS_ENABLED, normalized.liquidGlassEnabled)
            putInt(KEY_CORNER_STYLE, normalized.cornerStyle.key)
            putFloat(KEY_CORNER_SCALE, normalized.cornerScale)
            putFloat(KEY_BLUR_SCALE, normalized.blurScale)
            putFloat(KEY_TINT_SCALE, normalized.tintScale)
            putFloat(KEY_REFRACTION_SCALE, normalized.refractionScale)
            putInt(KEY_ACCENT_PRESET, normalized.accentPreset.key)
            putInt(KEY_MOTION_SPEED, normalized.motionSpeed.key)
        }
    }
}
