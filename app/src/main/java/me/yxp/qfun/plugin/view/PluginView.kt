package me.yxp.qfun.plugin.view

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupWindow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.widget.ImageViewCompat
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import me.yxp.qfun.R
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.ui.core.compatibility.QFunBottomDialog
import me.yxp.qfun.ui.core.theme.AccentGreen
import me.yxp.qfun.ui.core.theme.Dimens
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.utils.io.ObjectStore
import me.yxp.qfun.utils.log.PluginError
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import me.yxp.qfun.utils.reflect.TAG
import me.yxp.qfun.utils.ui.ThemeHelper
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class PluginView(private val activity: Activity) {
    private var popupWindow: PopupWindow? = null
    private var floatBtn: View? = null
    private var lastX = 0
    private var lastY = 0
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var initialTouchX = 0
    private var initialTouchY = 0
    private var isDragging = false

    private val prefs by lazy { QQCurrentEnv.globalPreference }

    fun show() {
        ThemeHelper.applyTheme(activity)
        if (popupWindow != null) return

        val metrics = activity.resources.displayMetrics
        val savedX = prefs.getInt("plugin_float_x", -1)
        val savedY = prefs.getInt("plugin_float_y", -1)
        val size = dp2px(35f)

        if (savedX == -1 || savedY == -1) {
            lastX = (metrics.widthPixels - size) / 2
            lastY = (metrics.heightPixels - size) / 2
        } else {
            lastX = savedX
            lastY = savedY
        }

        val imageView = ImageView(activity).apply {
            val customIconFile = File("${QQCurrentEnv.currentDir}data/plugin")
            if (customIconFile.exists()) {
                try {
                    val bitmap = BitmapFactory.decodeFile(customIconFile.absolutePath)
                    setImageBitmap(bitmap)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                } catch (_: Exception) {
                    setImageResource(R.drawable.ic_float_ball)
                }
            } else {
                setImageResource(R.drawable.ic_float_ball)
                val isNight = ThemeHelper.isNightMode()
                val tintColor = if (isNight) Color.WHITE else Color.BLACK
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(tintColor))
                imageTintList = ColorStateList.valueOf(tintColor)
            }
            layoutParams = ViewGroup.LayoutParams(size, size)
        }

        floatBtn = imageView
        popupWindow = PopupWindow(imageView, size, size, false).apply {
            isOutsideTouchable = false
            isFocusable = false
            elevation = 0f
        }

        setupTouchListener()

        ModuleScope.launchMain {
            try {
                ensurePositionInScreen()
                popupWindow?.showAtLocation(
                    activity.window.decorView,
                    Gravity.NO_GRAVITY,
                    lastX,
                    lastY
                )
            } catch (_: Exception) {
            }
        }
    }

    fun dismiss() {
        ModuleScope.launchMain {
            popupWindow?.dismiss()
            popupWindow = null
        }
    }

    private fun ensurePositionInScreen() {
        val metrics = activity.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val offset = dp2px(40f)
        if (lastX < 0) lastX = 0
        if (lastX > width - offset) lastX = width - offset
        if (lastY < 0) lastY = 0
        if (lastY > height - offset) lastY = height - offset
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchListener() {
        floatBtn?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    initialTouchX = lastX
                    initialTouchY = lastY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchStartX
                    val dy = event.rawY - touchStartY
                    if (abs(dx) > 10 || abs(dy) > 10) isDragging = true
                    if (isDragging) {
                        lastX = (initialTouchX + dx).toInt()
                        lastY = (initialTouchY + dy).toInt()
                        popupWindow?.update(lastX, lastY, -1, -1)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        prefs.edit().apply {
                            putInt("plugin_float_x", lastX)
                            putInt("plugin_float_y", lastY)
                            apply()
                        }
                    } else {
                        showMenu()
                    }
                    true
                }

                else -> false
            }
        }
    }

    fun showMenu() {
        if (activity.isFinishing || activity.isDestroyed) return
        ThemeHelper.applyTheme(activity)
        val currentContact = PluginViewLoader.currentContact
        val blocks = PluginMenuOrder.sort(
            PluginManager.plugins.filter { !it.compiler?.menuItems.isNullOrEmpty() }
        ).mapNotNull { plugin ->
            val compiler = plugin.compiler ?: return@mapNotNull null
            PluginMenuBlock(
                pluginId = plugin.id,
                name = plugin.name,
                actions = compiler.menuItems.map { (name, method) ->
                    PluginAction(name) {
                        ModuleScope.launchIO(TAG) {
                            if (compiler.menuItems[name] != method) return@launchIO
                            compiler.callback.invokeMenuItem(
                                method,
                                currentContact.chatType,
                                currentContact.peerUin,
                                currentContact.peerName,
                                Contact(
                                    currentContact.chatType,
                                    currentContact.peerUid,
                                    currentContact.guild
                                )
                            )
                        }
                    }
                }
            )
        }
        QFunBottomDialog(activity) { dismiss ->
            PluginMenuContent(blocks, dismiss) { pluginId ->
                val plugin = PluginManager.plugins.find { it.id == pluginId }
                if (plugin != null) {
                    Toasts.qqToast(2, "正在重载: ${plugin.name}...")
                    dismiss()
                    ModuleScope.launchIO(TAG) {
                        try {
                            if (PluginManager.reloadPlugin(plugin)) {
                                Toasts.qqToast(2, "${plugin.name} 重载成功")
                            }
                        } catch (e: Exception) {
                            PluginError.evalError(e, plugin)
                        }
                    }
                }
            }
        }.show()
    }

    private fun dp2px(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, activity.resources.displayMetrics
        ).toInt()
    }
}

private class PluginMenuBlock(
    val pluginId: String,
    val name: String,
    val actions: List<PluginAction>
)

private class PluginAction(val name: String, val onClick: () -> Unit)

@Composable
private fun PluginMenuContent(
    initialBlocks: List<PluginMenuBlock>,
    onDismiss: () -> Unit,
    onReloadPlugin: (String) -> Unit
) {
    val colors = QFunTheme.colors
    var blocks by remember { mutableStateOf(initialBlocks) }
    var isSorting by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(Dimens.PaddingLarge)
    ) {
        Box(Modifier.fillMaxWidth()) {
            Text(
                text = if (isSorting) "排序脚本" else "脚本菜单",
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(),
                color = colors.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (isSorting || blocks.size > 1) {
                Text(
                    text = if (isSorting) "完成" else "排序",
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { isSorting = !isSorting }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    color = colors.accentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(Dimens.PaddingSmall))
        Text(
            text = if (isSorting) "拖动三横线调整顺序，松手即保存" else "点击脚本名称可重新加载",
            modifier = Modifier.fillMaxWidth(),
            color = colors.textSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = colors.textSecondary.copy(0.1f))
        Spacer(Modifier.height(20.dp))
        when {
            blocks.isEmpty() -> Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp), Alignment.Center
            ) {
                Text("暂无运行中的脚本菜单", fontSize = 14.sp, color = colors.textSecondary)
            }

            isSorting -> PluginSortList(blocks) { from, to ->
                blocks = blocks.toMutableList().apply { add(to, removeAt(from)) }
                PluginMenuOrder.save(blocks.map { it.pluginId })
            }

            else -> LazyColumn(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.PaddingMedium)
            ) {
                blocks.forEach { block ->
                    item {
                        PluginHeaderItem(block.name) { onReloadPlugin(block.pluginId) }
                    }
                    items(block.actions) { action ->
                        PluginActionItem(action.name) {
                            action.onClick()
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginHeaderItem(name: String, onClick: () -> Unit) {
    Text(
        text = name,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp, 14.dp),
        color = AccentGreen,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun PluginActionItem(name: String, onClick: () -> Unit) {
    val colors = QFunTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardBackground)
            .clickable(onClick = onClick)
            .padding(Dimens.CardCornerRadius, 18.dp), Alignment.Center
    ) {
        Text(name, fontSize = 15.sp, color = colors.textPrimary)
    }
}

@Composable
private fun PluginSortList(blocks: List<PluginMenuBlock>, onMove: (Int, Int) -> Unit) {
    val colors = QFunTheme.colors
    val rowHeight = 48.dp
    val gap = Dimens.PaddingMedium
    val density = LocalDensity.current
    val stride = with(density) { (rowHeight + gap).toPx() }
    val edgeThreshold = with(density) { 48.dp.toPx() }
    val scrollState = rememberScrollState()
    var viewportHeight by remember { mutableStateOf(0) }
    var dragIndex by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }
    var grabY by remember { mutableStateOf(0f) }
    val target = if (dragIndex < 0) -1
    else (dragIndex + (dragOffset / stride).roundToInt()).coerceIn(0, blocks.lastIndex)

    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { viewportHeight = it.size.height }
            .verticalScroll(scrollState)
    ) {
        blocks.forEachIndexed { index, block ->
            val shift = when {
                index == dragIndex -> dragOffset
                index > dragIndex && index <= target -> -stride
                index < dragIndex && index >= target -> stride
                else -> 0f
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .zIndex(if (index == dragIndex) 1f else 0f)
                    .graphicsLayer { translationY = shift }
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardBackground),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(48.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragIndex = index
                                    dragOffset = 0f
                                    grabY = offset.y
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val pointerY =
                                        index * stride + grabY + dragOffset - scrollState.value
                                    val step = when {
                                        pointerY < edgeThreshold && amount.y < 0 -> amount.y
                                        pointerY > viewportHeight - edgeThreshold && amount.y > 0 -> amount.y
                                        else -> 0f
                                    }
                                    if (step != 0f) dragOffset += scrollState.dispatchRawDelta(step)
                                },
                                onDragCancel = {
                                    dragIndex = -1
                                    dragOffset = 0f
                                },
                                onDragEnd = {
                                    val from = dragIndex
                                    val to = (from + (dragOffset / stride).roundToInt())
                                        .coerceIn(0, blocks.lastIndex)
                                    dragIndex = -1
                                    dragOffset = 0f
                                    if (from in blocks.indices && to != from) onMove(from, to)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(3) {
                            Box(
                                Modifier
                                    .width(14.dp)
                                    .height(2.dp)
                                    .background(colors.textSecondary, RoundedCornerShape(1.dp))
                            )
                        }
                    }
                }
                Text(
                    text = block.name,
                    modifier = Modifier.padding(end = 16.dp),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (index != blocks.lastIndex) Spacer(Modifier.height(gap))
        }
    }
}

private object PluginMenuOrder {
    private const val FILE = "PluginMenuOrder"
    private val serializer = ListSerializer(String.serializer())

    fun sort(plugins: List<PluginInfo>): List<PluginInfo> {
        val order = ObjectStore.load("data", FILE, serializer).orEmpty()
        val rank = order.withIndex().associate { (index, id) -> id to index }
        return plugins.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    }

    fun save(pluginIds: List<String>) {
        ObjectStore.save("data", FILE, pluginIds, serializer)
    }
}
