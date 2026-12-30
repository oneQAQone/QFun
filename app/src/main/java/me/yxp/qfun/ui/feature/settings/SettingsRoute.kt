package me.yxp.qfun.ui.feature.settings

import androidx.compose.runtime.Immutable

@Immutable
sealed interface SettingsRoute {
    data object Categories : SettingsRoute
    data class CategoryDetail(val categoryName: String) : SettingsRoute
    data class ConfigPage(val configKey: String) : SettingsRoute
    data object Tools : SettingsRoute
    data object UiTuning : SettingsRoute
}

@Immutable
sealed interface SettingsOverlay {
    data class ConfigSheet(val configKey: String) : SettingsOverlay
    data class ConfigDialog(val configKey: String) : SettingsOverlay
    data object UpdateLog : SettingsOverlay
    data object Donate : SettingsOverlay
    data object RestartPrompt : SettingsOverlay
    data class AppUpdate(
        val releaseDate: String,
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String
    ) : SettingsOverlay
}
