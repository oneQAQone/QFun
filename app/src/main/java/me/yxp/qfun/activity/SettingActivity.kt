package me.yxp.qfun.activity

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import me.yxp.qfun.hook.MainHook
import me.yxp.qfun.hook.chat.RepeatMsg
import me.yxp.qfun.ui.feature.settings.SettingsScreen
import me.yxp.qfun.ui.feature.settings.SettingsViewModel
import me.yxp.qfun.utils.net.SocialConfigManager
import me.yxp.qfun.utils.qq.AppRestartUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("DEPRECATION")
class SettingActivity : BaseComposeActivity() {

    private val viewModel by lazy { ViewModelProvider(this)[SettingsViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setQFunContent {
            SettingsScreen(
                viewModel = viewModel,
                themeMode = themeMode,
                onThemeModeSelect = ::applyThemeMode,
                backgroundMode = backgroundMode,
                customBgPreview = customBgBitmap,
                onBackgroundModeSelect = ::applyBackgroundMode,
                onPickCustomBackground = ::startPickCustomBackground,
                styleConfig = styleConfig,
                onStyleConfigChange = ::applyStyleConfig,
                onImportConfig = ::startImportConfig,
                onExportConfig = ::startExportConfig,
                onDexRefind = { viewModel.findDexMethods(this) },
                onPickRepeatIcon = ::startPickRepeatIcon,
                onOpenUrl = ::openUrl,
                onGithubClick = { openUrl(SocialConfigManager.githubRepo) },
                onTelegramClick = { openUrl(SocialConfigManager.telegramUrl) },
                onGroupClick = { openUrl(SocialConfigManager.qqGroupUrl) },
                onConfirmRestart = ::confirmRestart,
                onFinish = ::finish
            )
        }
    }

    override fun onDestroy() {
        MainHook.processDataForCurrent("save")
        super.onDestroy()
    }

    private fun startExportConfig() {
        val dateStr = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val fileName = "QFun_Backup_${QQCurrentEnv.currentUin}_$dateStr.zip"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        startActivityForResult(intent, REQUEST_CODE_EXPORT)
    }

    private fun startImportConfig() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_CODE_IMPORT)
    }

    private fun startPickRepeatIcon() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, REQUEST_CODE_IMAGE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: return

        when (requestCode) {
            REQUEST_CODE_EXPORT -> viewModel.performExport(this, uri)
            REQUEST_CODE_IMPORT -> viewModel.performImport(this, uri)
            REQUEST_CODE_IMAGE -> handleImagePick(uri)
        }
    }

    private fun handleImagePick(uri: Uri) {
        runCatching {
            val decoded = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: error("无法解码图片")
            RepeatMsg.bitmap = decoded
            viewModel.notifyRepeatIconChanged()
            Toasts.qqToast(2, "加一图标导入成功")
        }.onFailure {
            Toasts.qqToast(1, "加一图标导入失败")
        }
    }

    private fun openUrl(url: String) =
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }

    private fun confirmRestart() {
        AppRestartUtils.restartApp(this)
    }

    companion object {
        private const val REQUEST_CODE_EXPORT = 1001
        private const val REQUEST_CODE_IMPORT = 1002
        const val REQUEST_CODE_IMAGE = 1003
    }
}
