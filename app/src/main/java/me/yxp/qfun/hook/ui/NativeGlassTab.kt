package me.yxp.qfun.hook.ui

import android.view.GestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.core.view.children
import androidx.core.view.descendants
import com.tencent.mobileqq.quibadge.QUIBadge
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.getObjectByTypeOrNull
import me.yxp.qfun.utils.reflect.getObjectOrNull

internal class NativeGlassTab(val tag: String, val tabView: View) {
    private val views = (tabView as? ViewGroup)?.descendants.orEmpty()
    val badge = views.filterIsInstance<QUIBadge>().firstOrNull()
    private val item = badge?.parent as? ViewGroup
    private val nativeIcon = views.firstOrNull { iconClass?.isInstance(it) == true }
        ?: item?.children?.filterIsInstance<ImageView>()?.firstOrNull { it.drawable != null }
    val icon = nativeIcon
    val label = (item ?: nativeIcon?.parent as? ViewGroup)?.children?.filterIsInstance<TextView>()
        ?.firstOrNull { it.text.isNotBlank() }

    var drawableIcon by mutableStateOf<View?>(null, neverEqualPolicy())
        private set

    fun refreshIcon() {
        val source = icon ?: return
        if (source.width <= 0 || source.height <= 0) return
        if (drawableIcon == null || source.isDirty) drawableIcon = source
    }

    fun performClick(): Boolean {
        val target = item?.takeIf { it.hasOnClickListeners() } ?: tabView
        return target.performClick()
    }

    fun doubleTapListener(): GestureDetector.OnDoubleTapListener? =
        nativeIcon?.getObjectByTypeOrNull<GestureDetector.OnDoubleTapListener>()
            ?: badge?.getObjectOrNull("mOnDoubleTapListener") as? GestureDetector.OnDoubleTapListener

    companion object {
        val iconClass = "com.tencent.mobileqq.widget.TabDragAnimationView".clazz
    }
}
