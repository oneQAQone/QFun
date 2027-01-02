package me.yxp.qfun.lifecycle

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import me.yxp.qfun.utils.log.LogUtils
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArraySet

internal object HostActivityLifecycle : Application.ActivityLifecycleCallbacks {
    private val observers = CopyOnWriteArraySet<(Activity, Lifecycle.Event) -> Unit>()

    @Volatile
    private var resumed = emptyList<WeakReference<Activity>>()

    val currentActivity: Activity?
        get() = resumed.firstNotNullOfOrNull { ref ->
            ref.get()?.takeUnless { it.isFinishing || it.isDestroyed }
        }

    fun addObserver(observer: (Activity, Lifecycle.Event) -> Unit) {
        observers.add(observer)
    }

    fun removeObserver(observer: (Activity, Lifecycle.Event) -> Unit) {
        observers.remove(observer)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) =
        dispatch(activity, Lifecycle.Event.ON_CREATE)

    override fun onActivityStarted(activity: Activity) = dispatch(activity, Lifecycle.Event.ON_START)

    override fun onActivityResumed(activity: Activity) {
        resumed = listOf(WeakReference(activity)) + otherResumed(activity)
        dispatch(activity, Lifecycle.Event.ON_RESUME)
    }

    override fun onActivityPaused(activity: Activity) {
        resumed = otherResumed(activity)
        dispatch(activity, Lifecycle.Event.ON_PAUSE)
    }

    override fun onActivityStopped(activity: Activity) = dispatch(activity, Lifecycle.Event.ON_STOP)

    override fun onActivityDestroyed(activity: Activity) {
        resumed = otherResumed(activity)
        dispatch(activity, Lifecycle.Event.ON_DESTROY)
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private fun otherResumed(activity: Activity) = resumed.filter { reference ->
        val other = reference.get()
        other != null && other !== activity
    }

    private fun dispatch(activity: Activity, event: Lifecycle.Event) {
        observers.forEach { observer ->
            runCatching { observer(activity, event) }
                .onFailure { LogUtils.e("HostActivityLifecycle.$event", it) }
        }
    }
}
