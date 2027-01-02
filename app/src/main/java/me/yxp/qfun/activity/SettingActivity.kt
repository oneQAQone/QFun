package me.yxp.qfun.activity

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.yxp.qfun.BuildConfig
import me.yxp.qfun.hook.MainHook
import me.yxp.qfun.hook.chat.RepeatMsg
import me.yxp.qfun.ui.feature.settings.SettingsScreen
import me.yxp.qfun.ui.feature.settings.SettingsViewModel
import me.yxp.qfun.utils.log.LogExportManager
import me.yxp.qfun.utils.net.SocialConfigManager
import me.yxp.qfun.utils.qq.AppRestartUtils
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("DEPRECATION")
class SettingActivity : BaseComposeActivity() {

    private val viewModel by lazy { ViewModelProvider(this)[SettingsViewModel::class.java] }
    private var isExportingLogs = false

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
                onExportLogs = ::startExportLogs,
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

    private fun startExportLogs() {
        if (isExportingLogs) return
        isExportingLogs = true
        lifecycleScope.launch {
            try {
                LogExportManager.createArchive(this@SettingActivity).fold(
                    onSuccess = { shareLogArchive(it) },
                    onFailure = { Toasts.qqToast(1, "日志导出失败: ${it.message}") }
                )
            } finally {
                isExportingLogs = false
            }
        }
    }

    private suspend fun shareLogArchive(file: File) {
        try {
            val uri = withContext(Dispatchers.IO) { createShareUri(file) }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("QFun logs", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserIntent = Intent.createChooser(shareIntent, "分享日志").apply {
                clipData = ClipData.newRawUri("QFun logs", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(chooserIntent)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: ActivityNotFoundException) {
            Toasts.qqToast(1, "没有可用的分享应用")
        } catch (error: Exception) {
            Toasts.qqToast(1, "日志分享失败: ${error.message}")
        }
    }

    private fun createShareUri(file: File): Uri {
        val hostContext = runCatching { HostInfo.hostContext }
            .getOrNull()
            ?.takeIf { it.packageName != BuildConfig.APPLICATION_ID }
        return if (hostContext != null) {
            copyToHostMediaStore(hostContext, file)
        } else {
            FileProvider.getUriForFile(
                this,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                file
            )
        }
    }

    private fun copyToHostMediaStore(context: android.content.Context, file: File): Uri {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/QFun")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("宿主无法创建共享文件")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                } ?: error("宿主无法写入共享文件")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (resolver.update(uri, values, null, null) <= 0) {
                    error("宿主无法完成共享文件")
                }
                return uri
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        }

        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDirectory = File(downloads, "QFun")
        if (!targetDirectory.exists() && !targetDirectory.mkdirs()) {
            error("宿主无法创建共享目录")
        }
        val targetFile = File(targetDirectory, file.name)
        try {
            file.copyTo(targetFile, true)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DATA, targetFile.absolutePath)
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            }
            return resolver.insert(MediaStore.Files.getContentUri("external"), values)
                ?: error("宿主无法创建共享文件")
        } catch (error: Exception) {
            targetFile.delete()
            throw error
        }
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
