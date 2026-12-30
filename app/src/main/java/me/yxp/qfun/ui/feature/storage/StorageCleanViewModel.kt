package me.yxp.qfun.ui.feature.storage

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.ui.designsystem.components.primitives.QFunBadgeGlyph
import me.yxp.qfun.ui.designsystem.theme.BrandBlueLight
import me.yxp.qfun.ui.designsystem.theme.SemanticOrangeLight
import me.yxp.qfun.ui.designsystem.theme.SemanticPurple
import me.yxp.qfun.ui.designsystem.theme.SemanticTeal
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import java.io.File
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

enum class StorageCategory(
    val title: String,
    val glyph: QFunBadgeGlyph,
    val barColor: Color
) {
    Media("媒体与聊天", QFunBadgeGlyph.StorageMedia, BrandBlueLight),
    Decor("装扮与表情", QFunBadgeGlyph.StorageDecor, SemanticPurple),
    Feed("看点与动态", QFunBadgeGlyph.StorageFeed, SemanticOrangeLight),
    Web("小程序与网页", QFunBadgeGlyph.StorageWeb, SemanticTeal),
    System("日志与系统缓存", QFunBadgeGlyph.StorageSystem, Color(0xFF8E8E93))
}

@Immutable
data class StorageCleanEntry(
    val name: String,
    val templatePath: String,
    val category: StorageCategory
)

@Immutable
data class StorageCategorySummary(
    val category: StorageCategory,
    val bytes: Long
)

sealed interface StorageConfirmAction {
    data class Single(val name: String) : StorageConfirmAction
    data class Batch(val names: List<String>, val estimatedBytes: Long) : StorageConfirmAction
}

class StorageCleanViewModel : ViewModel() {

    val sizeMap = mutableStateMapOf<String, Long?>()

    var cleaningItem by mutableStateOf<String?>(null)
        private set

    var isBatchCleaning by mutableStateOf(false)
        private set

    var confirmAction by mutableStateOf<StorageConfirmAction?>(null)
        private set

    var searchQuery by mutableStateOf("")
    var sortBySize by mutableStateOf(true)
    var hideEmpty by mutableStateOf(false)

    var isMultiSelectMode by mutableStateOf(false)
        private set

    var selectedNames by mutableStateOf<Set<String>>(emptySet())
        private set

    val visibleEntries by derivedStateOf {
        ENTRIES
            .filter { entry ->
                searchQuery.isEmpty() || entry.name.contains(searchQuery, ignoreCase = true)
            }
            .filter { entry ->
                if (!hideEmpty) true else (sizeMap[entry.name] ?: 1L) > 0L
            }
            .let { list ->
                if (sortBySize) {
                    list.sortedByDescending { sizeMap[it.name] ?: -1L }
                } else {
                    list
                }
            }
    }

    val groupedEntries by derivedStateOf {
        StorageCategory.entries.mapNotNull { cat ->
            val items = visibleEntries.filter { it.category == cat }
            if (items.isNotEmpty()) cat to items else null
        }
    }

    val categorySummaries by derivedStateOf {
        StorageCategory.entries.map { cat ->
            val sum = ENTRIES
                .filter { it.category == cat }
                .sumOf { sizeMap[it.name] ?: 0L }
            StorageCategorySummary(cat, sum)
        }
    }

    val totalScannedBytes by derivedStateOf {
        sizeMap.values.filterNotNull().sum()
    }

    val scannedCount by derivedStateOf {
        sizeMap.size
    }

    val totalItemCount: Int
        get() = ENTRIES.size

    val selectedBytes by derivedStateOf {
        selectedNames.sumOf { sizeMap[it] ?: 0L }
    }

    init {
        scanAll()
    }

    fun toggleMultiSelectMode() {
        isMultiSelectMode = !isMultiSelectMode
        if (!isMultiSelectMode) selectedNames = emptySet()
    }

    fun exitMultiSelectMode() {
        isMultiSelectMode = false
        selectedNames = emptySet()
    }

    fun toggleSelect(name: String) {
        selectedNames = if (name in selectedNames) selectedNames - name else selectedNames + name
    }

    fun selectAllNonEmpty() {
        selectedNames = visibleEntries
            .filter { (sizeMap[it.name] ?: 0L) > 0L }
            .map { it.name }
            .toSet()
    }

    fun requestSingleClean(name: String) {
        if (cleaningItem == null && !isBatchCleaning) {
            confirmAction = StorageConfirmAction.Single(name)
        }
    }

    fun requestBatchClean() {
        if (selectedNames.isNotEmpty() && !isBatchCleaning) {
            confirmAction = StorageConfirmAction.Batch(selectedNames.toList(), selectedBytes)
        }
    }

    fun dismissConfirm() {
        confirmAction = null
    }

    fun executeConfirmedClean() {
        val action = confirmAction ?: return
        confirmAction = null
        when (action) {
            is StorageConfirmAction.Single -> {
                val entry = ENTRY_BY_NAME[action.name] ?: return
                ModuleScope.launch {
                    cleanSingle(entry.name, resolvePath(entry.templatePath))
                }
            }

            is StorageConfirmAction.Batch -> {
                ModuleScope.launch {
                    cleanBatch(action.names)
                }
            }
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
        return String.format(
            Locale.getDefault(),
            "%.2f %s",
            bytes / 1024.0.pow(digitGroups.toDouble()),
            units[digitGroups]
        )
    }

    private fun scanAll() {
        viewModelScope.launch {
            val semaphore = Semaphore(4)
            ENTRIES.forEach { entry ->
                launch {
                    semaphore.withPermit {
                        val size = withContext(Dispatchers.IO) {
                            runCatching { FileUtils.getDirSize(File(resolvePath(entry.templatePath))) }
                                .getOrDefault(0L)
                        }
                        sizeMap[entry.name] = size
                    }
                }
            }
        }
    }

    private suspend fun cleanSingle(name: String, path: String) {
        cleaningItem = name
        withContext(Dispatchers.IO) {
            try {
                FileUtils.clearDir(File(path))
                withContext(Dispatchers.Main) { sizeMap[name] = 0L }
                Toasts.qqToast(4, "已清理: $name")
            } catch (e: Exception) {
                Toasts.qqToast(1, "清理失败: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) { cleaningItem = null }
            }
        }
    }

    private suspend fun cleanBatch(names: List<String>) {
        isBatchCleaning = true
        var succeeded = 0
        withContext(Dispatchers.IO) {
            names.forEach { name ->
                val entry = ENTRY_BY_NAME[name] ?: return@forEach
                val ok = runCatching { FileUtils.clearDir(File(resolvePath(entry.templatePath))) }.isSuccess
                if (ok) {
                    succeeded += 1
                    withContext(Dispatchers.Main) { sizeMap[name] = 0L }
                }
            }
        }
        withContext(Dispatchers.Main) {
            isBatchCleaning = false
            selectedNames = emptySet()
            isMultiSelectMode = false
        }
        Toasts.qqToast(4, "已清理 $succeeded/${names.size} 项缓存")
    }

    private fun resolvePath(template: String): String {
        val extra = HostInfo.hostContext.getExternalFilesDir(null)?.parentFile?.absolutePath
            ?: "/storage/emulated/0/Android/data/${HostInfo.packageName}"
        val private = HostInfo.hostContext.filesDir.parent
            ?: HostInfo.hostContext.filesDir.absolutePath
        return template
            .replace("%extra%", extra)
            .replace("%private%", private)
            .replace("%uin%", QQCurrentEnv.currentUin)
    }

    companion object {
        private val ENTRIES: List<StorageCleanEntry> = listOf(
            // Media & Chat
            StorageCleanEntry("聊天图片缓存", "%extra%/Tencent/MobileQQ/chatpic", StorageCategory.Media),
            StorageCleanEntry("图片缓存", "%extra%/Tencent/MobileQQ/diskcache", StorageCategory.Media),
            StorageCleanEntry("热图缓存", "%extra%/Tencent/MobileQQ/hotpic", StorageCategory.Media),
            StorageCleanEntry("头像缓存", "%extra%/Tencent/MobileQQ/head", StorageCategory.Media),
            StorageCleanEntry("短视频缓存", "%extra%/Tencent/MobileQQ/shortvideo", StorageCategory.Media),
            StorageCleanEntry("语音缓存", "%extra%/Tencent/MobileQQ/%uin%/ptt", StorageCategory.Media),
            StorageCleanEntry("相片预发送缓存", "%extra%/Tencent/MobileQQ/photo", StorageCategory.Media),
            StorageCleanEntry("消息截图缓存", "%extra%/Tencent/MobileQQ/aio_long_shot", StorageCategory.Media),
            StorageCleanEntry("缩略图(?)", "%extra%/Tencent/MobileQQ/thumb", StorageCategory.Media),
            StorageCleanEntry("不知道哪里的图片缓存", "%extra%/Tencent/MobileQQ/troopphoto", StorageCategory.Media),
            StorageCleanEntry("图片编辑器缓存", "%extra%/Tencent/QQ_Images", StorageCategory.Media),
            StorageCleanEntry("照片编辑器", "%extra%/files/ae", StorageCategory.Media),
            StorageCleanEntry("视频编辑器缓存", "%extra%/files/video", StorageCategory.Media),
            StorageCleanEntry("涂鸦缓存", "%extra%/Tencent/MobileQQ/Scribble", StorageCategory.Media),
            StorageCleanEntry("作图缓存", "%extra%/Tencent/MobileQQ/zhitu", StorageCategory.Media),

            // Decor & Emoticons
            StorageCleanEntry("收藏表情缓存", "%extra%/Tencent/QQ_Favorite", StorageCategory.Decor),
            StorageCleanEntry("原创表情缓存", "%extra%/Tencent/MobileQQ/.emotionsm", StorageCategory.Decor),
            StorageCleanEntry("超级QQ秀缓存", "%extra%/files/QQShowDownload", StorageCategory.Decor),
            StorageCleanEntry("超级QQ秀缓存2", "%extra%/files/zootopia_download", StorageCategory.Decor),
            StorageCleanEntry("QQ秀", "%extra%/Tencent/MobileQQ/.apollo", StorageCategory.Decor),
            StorageCleanEntry("礼物,花里胡哨的VIP图标缓存", "%private%/files/vas_material_folder", StorageCategory.Decor),
            StorageCleanEntry("不知道哪里的lottie缓存", "%extra%/Tencent/MobileQQ/vas", StorageCategory.Decor),
            StorageCleanEntry("消息气泡缓存", "%private%/files/bubble_info", StorageCategory.Decor),
            StorageCleanEntry("特效字体缓存", "%extra%/Tencent/MobileQQ/.font_effect", StorageCategory.Decor),
            StorageCleanEntry("字体缓存", "%extra%/Tencent/MobileQQ/.font_info", StorageCategory.Decor),
            StorageCleanEntry("头像框缓存", "%extra%/Tencent/MobileQQ/.pendant", StorageCategory.Decor),
            StorageCleanEntry("资料卡缓存", "%extra%/Tencent/MobileQQ/.profilecard", StorageCategory.Decor),
            StorageCleanEntry("铭牌标志缓存", "%extra%/Tencent/MobileQQ/.card", StorageCategory.Decor),
            StorageCleanEntry("炫彩群名片缓存", "%extra%/Tencent/MobileQQ/.CorlorNick", StorageCategory.Decor),
            StorageCleanEntry("入群特效缓存", "%extra%/Tencent/MobileQQ/.troop", StorageCategory.Decor),
            StorageCleanEntry("戳一戳缓存", "%extra%/Tencent/MobileQQ/.vaspoke", StorageCategory.Decor),
            StorageCleanEntry("群聊段位标志缓存", "%extra%/Tencent/MobileQQ/troopgamecard", StorageCategory.Decor),

            // Feed & Social
            StorageCleanEntry("看点缓存", "%extra%/files/qcircle", StorageCategory.Feed),
            StorageCleanEntry("看点缓存2", "%extra%/qcircle", StorageCategory.Feed),
            StorageCleanEntry("频道图片缓存", "%extra%/files/guild", StorageCategory.Feed),
            StorageCleanEntry("QQ空间缓存", "%extra%/qzone", StorageCategory.Feed),
            StorageCleanEntry("开屏广告缓存(?)", "%extra%/Tencent/QQ_Shortvideos", StorageCategory.Feed),
            StorageCleanEntry("一起听歌缓存", "%extra%/files/ListenTogether_v828", StorageCategory.Feed),

            // MiniApps & Web
            StorageCleanEntry("WebView_Cache", "%private%/app_x5webview/Cache", StorageCategory.Web),
            StorageCleanEntry("tbs_cache", "%extra%/files/tbs", StorageCategory.Web),
            StorageCleanEntry("小程序缓存,日志", "%extra%/Tencent/mini", StorageCategory.Web),
            StorageCleanEntry("miniAppSdk_Lib_cache", "%extra%/Tencent/wxminiapp", StorageCategory.Web),
            StorageCleanEntry("已下载的小程序", "%private%/files/mini", StorageCategory.Web),
            StorageCleanEntry("Json卡片缓存", "%private%/files/ArkApp/Cache", StorageCategory.Web),
            StorageCleanEntry("地图缓存文件", "%extra%/files/tencentmapsdk", StorageCategory.Web),
            StorageCleanEntry("QQ钱包缓存", "%extra%/files/QWallet", StorageCategory.Web),

            // System & Logs
            StorageCleanEntry("默认外部cache目录", "%extra%/cache", StorageCategory.System),
            StorageCleanEntry("默认内部cache目录", "%private%/cache", StorageCategory.System),
            StorageCleanEntry("flutter_lib_and_res", "%extra%/Tencent/MobileQQ/pddata", StorageCategory.System),
            StorageCleanEntry("pddata", "%private%/files/pddata", StorageCategory.System),
            StorageCleanEntry("未知内部缓存", "%private%/files/files", StorageCategory.System),
            StorageCleanEntry("app_logs", "%extra%/files/tencent/", StorageCategory.System),
            StorageCleanEntry("tbs_log", "%extra%/files/commonlog", StorageCategory.System),
            StorageCleanEntry("Process_Log", "%extra%/files/onelog", StorageCategory.System),
            StorageCleanEntry("appsdk_cache", "%extra%/files/opensdk_tmp", StorageCategory.System),
            StorageCleanEntry("msf_report_log", "%extra%/Tencent/audio", StorageCategory.System)
        )

        private val ENTRY_BY_NAME = ENTRIES.associateBy { it.name }
    }
}
