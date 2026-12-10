package me.yxp.qfun.activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.MsgTool
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import java.io.File

@Suppress("DEPRECATION")
class SystemFilePickActivity : BaseComposeActivity() {

    private var chatType: Int = 0
    private var peerUin: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chatType = intent.getIntExtra(EXTRA_CHAT_TYPE, 0)
        peerUin = intent.getStringExtra(EXTRA_PEER_UIN).orEmpty()
        if (savedInstanceState == null) {
            val pickIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            runCatching {
                startActivityForResult(pickIntent, REQUEST_CODE_PICK_FILE)
            }.onFailure {
                LogUtils.e("SystemFilePick", it)
                finish()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_CODE_PICK_FILE && resultCode == RESULT_OK && uri != null && peerUin.isNotEmpty()) {
            val type = chatType
            val uin = peerUin
            ModuleScope.launchIO("SystemFilePick") {
                runCatching {
                    val path = copyToCache(uri)
                    MsgTool.sendFile(uin, path, type)
                    Toasts.qqToast(2, "文件已发送")
                }.onFailure {
                    LogUtils.e("SystemFilePick", it)
                    Toasts.qqToast(1, "文件发送失败")
                }
            }
        }
        finish()
    }

    private fun copyToCache(uri: Uri): String {
        var displayName = ""
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) displayName = it.getString(0).orEmpty()
        }
        val safeName = displayName.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .ifEmpty { "file_${System.currentTimeMillis()}" }
        val dir = File("${QQCurrentEnv.currentDir}cache/file").apply { mkdirs() }
        val dest = File(dir, if (File(dir, safeName).exists()) "${System.currentTimeMillis()}_$safeName" else safeName)
        contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法打开所选文件")
        if (!dest.exists() || dest.length() == 0L) throw IllegalStateException("文件保存失败")
        return dest.absolutePath
    }

    companion object {
        const val EXTRA_CHAT_TYPE = "chatType"
        const val EXTRA_PEER_UIN = "peerUin"
        private const val REQUEST_CODE_PICK_FILE = 1005
    }
}
