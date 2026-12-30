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
import androidx.core.content.edit
import androidx.core.widget.ImageViewCompat
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import me.yxp.qfun.R
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.ui.host.HostUiBridge
import me.yxp.qfun.ui.host.PluginMenuActionUi
import me.yxp.qfun.ui.host.PluginMenuBlockUi
import me.yxp.qfun.utils.io.ObjectStore
import me.yxp.qfun.utils.log.PluginError
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import me.yxp.qfun.utils.reflect.TAG
import me.yxp.qfun.utils.ui.ThemeHelper
import java.io.File
import kotlin.math.abs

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
                val isNight = ThemeHelper.isNightMode(activity)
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
                        prefs.edit {
                            putInt("plugin_float_x", lastX)
                            putInt("plugin_float_y", lastY)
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
            PluginManager.plugins.filter { it.isRunning && it.compiler.menuItems.isNotEmpty() }
        ).map { plugin ->
            PluginMenuBlockUi(
                pluginId = plugin.id,
                name = plugin.name,
                actions = plugin.compiler.menuItems.map { (name, method) ->
                    PluginMenuActionUi(name) {
                        ModuleScope.launchIO(TAG) {
                            plugin.compiler.callback.invokeMenuItem(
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

        HostUiBridge.showPluginMenuSheet(
            activity = activity,
            blocks = blocks,
            onReloadPlugin = { pluginId ->
                val plugin = PluginManager.plugins.find { it.id == pluginId }
                if (plugin != null) {
                    Toasts.qqToast(2, "正在重载: ${plugin.name}...")
                    ModuleScope.launchIO(TAG) {
                        try {
                            PluginManager.reloadPlugin(plugin)
                            Toasts.qqToast(2, "${plugin.name} 重载成功")
                        } catch (e: Exception) {
                            PluginError.evalError(e, plugin)
                        }
                    }
                }
            },
            onOrderChanged = PluginMenuOrder::save
        )
    }

    private fun dp2px(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, activity.resources.displayMetrics
        ).toInt()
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
