package me.yxp.qfun.ui.feature.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

@Immutable
data class CrashPayload(
    val hostName: String,
    val blamedModule: String,
    val exceptionType: String,
    val summary: String,
    val reportPath: String,
    val stackTrace: String
)

class CrashViewModel : ViewModel() {

    var isStackExpanded by mutableStateOf(false)
        private set

    fun toggleStackExpanded() {
        isStackExpanded = !isStackExpanded
    }

    fun copyReportPath(context: Context, path: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Log Path", path))
        Toast.makeText(context, "日志路径已复制", Toast.LENGTH_SHORT).show()
    }

    fun copyStackTrace(context: Context, stackTrace: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Stack Trace", stackTrace))
        Toast.makeText(context, "堆栈信息已复制", Toast.LENGTH_SHORT).show()
    }
}
