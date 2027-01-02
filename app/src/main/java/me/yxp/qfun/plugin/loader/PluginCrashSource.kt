package me.yxp.qfun.plugin.loader

import bsh.BshClassManager
import bsh.classpath.BshScriptClassLoader
import bsh.classpath.ClassManagerImpl
import java.util.concurrent.CopyOnWriteArrayList

internal class PluginCrashSource(
    val id: String,
    val name: String,
    val directory: String,
    val loaders: List<ClassLoader> = emptyList(),
    classManager: BshClassManager? = null
) {
    private val scriptLoader = (classManager as? ClassManagerImpl)?.let { manager ->
        try {
            val field = ClassManagerImpl::class.java.getDeclaredField("scriptClassLoader")
            field.isAccessible = true
            field.get(manager) as? BshScriptClassLoader
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun scriptClass(className: String): Class<*>? {
        val loader = scriptLoader ?: return null
        val type = loader.findScriptClass(className) ?: return null
        val owner = type.classLoader ?: return null
        return type.takeIf { it.name == className && (owner === loader || owner.parent === loader) }
    }

    companion object {
        private val active = CopyOnWriteArrayList<() -> PluginCrashSource>()

        fun register(source: () -> PluginCrashSource): AutoCloseable {
            active.add(source)
            return AutoCloseable { active.remove(source) }
        }

        fun snapshot(): List<PluginCrashSource> = active.map { it() }
    }
}
