package me.yxp.qfun.plugin.loader

import me.yxp.qfun.common.ModuleLoader
import me.yxp.qfun.utils.reflect.ClassUtils
import java.net.URL
import java.util.Collections
import java.util.Enumeration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class FixClassLoader : ClassLoader(getSystemClassLoader()) {
    private val loaders = CopyOnWriteArrayList(
        listOfNotNull(getSystemClassLoader(), ClassUtils.moduleClassLoader, ClassUtils.hostClassLoader,
            ModuleLoader::class.java.classLoader).distinct()
    )
    private val sharedLoaderCount = loaders.size
    private val classCache = ConcurrentHashMap<String, Class<*>>()

    private fun loadFromLoaders(name: String): Class<*>? {
        classCache[name]?.let { return it }
        for (loader in loaders) {
            try {
                val clazz = loader.loadClass(name)
                if (classCache.size < 512) classCache[name] = clazz
                return clazz
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    override fun findClass(name: String): Class<*>? = loadFromLoaders(name)

    override fun getResource(name: String): URL? {
        for (loader in loaders) {
            val resource = loader.getResource(name)
            if (resource != null) {
                return resource
            }
        }
        return super.getResource(name)
    }

    override fun getResources(name: String): Enumeration<URL> {
        val urlList = ArrayList<URL>()
        for (loader in loaders) {
            try {
                val resources = loader.getResources(name)
                while (resources.hasMoreElements()) {
                    urlList.add(resources.nextElement())
                }
            } catch (_: Exception) {
                continue
            }
        }
        return Collections.enumeration(urlList)
    }

    public override fun loadClass(name: String, resolve: Boolean): Class<*> =
        loadFromLoaders(name) ?: throw ClassNotFoundException(name)

    fun addClassLoader(classLoader: ClassLoader) {
        loaders.addIfAbsent(classLoader)
    }

    internal fun pluginLoaders(): List<ClassLoader> = loaders.drop(sharedLoaderCount)

    fun clearCache() = classCache.clear()
}
