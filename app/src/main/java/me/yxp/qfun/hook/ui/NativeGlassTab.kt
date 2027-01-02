package me.yxp.qfun.hook.ui

import android.view.GestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.core.view.children
import androidx.core.view.descendants
import com.tencent.mobileqq.quibadge.QUIBadge
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findFieldOrNull
import me.yxp.qfun.utils.reflect.getObjectByTypeOrNull
import me.yxp.qfun.utils.reflect.getObjectOrNull

internal data class NativeIconFrame(
    val view: View,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

internal class NativeGlassTab(val tag: String, val tabView: View) {
    private val views = (tabView as? ViewGroup)?.descendants.orEmpty()
    val badge = views.filterIsInstance<QUIBadge>().firstOrNull()
    private val item = badge?.parent as? ViewGroup
    private val nativeIcon = views.firstOrNull { iconClass?.isInstance(it) == true }
    val icon = nativeIcon ?: item?.children?.filterIsInstance<ImageView>()?.firstOrNull { it.drawable != null }
    val label = (item ?: icon?.parent as? ViewGroup)?.children?.filterIsInstance<TextView>()
        ?.firstOrNull { it.text.isNotBlank() }

    var labelColor by mutableIntStateOf(label?.currentTextColor ?: 0)
        private set
    var iconFrame by mutableStateOf<NativeIconFrame?>(null, neverEqualPolicy())
        private set

    fun refreshIcon() {
        val source = icon ?: return
        label?.let { labelColor = it.currentTextColor }
        val left = source.paddingLeft
        val top = source.paddingTop
        val right = source.width - source.paddingRight
        val bottom = source.height - source.paddingBottom
        val width = nativeIcon?.let { widthField?.getInt(it) } ?: (right - left)
        val height = nativeIcon?.let { heightField?.getInt(it) } ?: (bottom - top)
        if (width <= 0 || height <= 0) return

        val gravity = nativeIcon?.let { gravityField?.getInt(it) }
        val x = when (gravity) {
            3 -> left
            4 -> right - width
            else -> (left + right) / 2 - width / 2
        }
        val y = when (gravity) {
            1 -> top
            2 -> bottom - height
            else -> (top + bottom) / 2 - height / 2
        }

        val previous = iconFrame
        if (previous == null || previous.left != x || previous.top != y ||
            previous.width != width || previous.height != height
        ) {
            iconFrame = NativeIconFrame(source, x, y, width, height)
        } else if (source.isDirty) {
            iconFrame = previous
        }
    }

    fun performClick(): Boolean {
        val target = item?.takeIf { it.hasOnClickListeners() } ?: tabView
        return target.performClick()
    }

    fun doubleTapListener(): GestureDetector.OnDoubleTapListener? =
        icon?.getObjectByTypeOrNull<GestureDetector.OnDoubleTapListener>()
            ?: badge?.getObjectOrNull("mOnDoubleTapListener") as? GestureDetector.OnDoubleTapListener

    companion object {
        val iconClass = "com.tencent.mobileqq.widget.TabDragAnimationView".clazz
        private val gravityField = iconField("e")
        private val widthField = iconField("x")
        private val heightField = iconField("y")

        private fun iconField(fieldName: String) = iconClass?.findFieldOrNull {
            name = fieldName
            isStatic = false
        }?.takeIf { it.type == Int::class.javaPrimitiveType }
    }
}
