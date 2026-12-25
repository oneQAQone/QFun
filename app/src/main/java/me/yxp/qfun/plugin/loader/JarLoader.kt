package me.yxp.qfun.plugin.loader

import android.util.LruCache
import com.android.dx.cf.direct.DirectClassFile
import com.android.dx.cf.direct.StdAttributeFactory
import com.android.dx.command.dexer.DxContext
import com.android.dx.dex.DexOptions
import com.android.dx.dex.cf.CfOptions
import com.android.dx.dex.cf.CfTranslator
import com.android.dx.dex.file.DexFile
import dalvik.system.InMemoryDexClassLoader
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.reflect.ClassUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object JarLoader {

    // Cache translated bytes, never script ClassLoaders or static state. Large archives stream directly.
    private const val CACHE_BYTES = 8 * 1024 * 1024
    private val dexCache = object : LruCache<ByteBuffer, ByteArray>(CACHE_BYTES) {
        override fun sizeOf(key: ByteBuffer, value: ByteArray) = value.size
    }

    fun loadJar(jarPath: String): ClassLoader {
        val jarFile = File(jarPath)
        if (!jarFile.exists()) {
            throw java.io.FileNotFoundException(jarPath)
        }

        val dex = if (jarFile.length() > CACHE_BYTES) {
            FileInputStream(jarFile).use(::compileJarToDex)
        } else FileUtils.locked(jarFile.canonicalFile) {
            val bytes = jarFile.readBytes()
            val key = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(bytes))
            dexCache.get(key) ?: compileJarToDex(bytes.inputStream()).also {
                if (it.size <= CACHE_BYTES) dexCache.put(key, it)
            }
        }
        return InMemoryDexClassLoader(ByteBuffer.wrap(dex), ClassUtils.hostClassLoader)
    }

    private fun compileJarToDex(input: InputStream): ByteArray {
        val dexOptions = DexOptions()
        val finalDexFile = DexFile(dexOptions)
        val cfOptions = CfOptions()

        val context = DxContext()
        var count = 0
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(4096)

            while (entry != null) {
                if (entry.name.endsWith(".class") && entry.name != "module-info.class" &&
                    !entry.name.startsWith("META-INF/versions/")) {
                    val baos = ByteArrayOutputStream()
                    var len: Int
                    while (zis.read(buffer).also { len = it } != -1) {
                        baos.write(buffer, 0, len)
                    }
                    val classBytes = baos.toByteArray()

                    if (processClass(entry.name, classBytes, finalDexFile, dexOptions, cfOptions, context)) count++
                }
                entry = zis.nextEntry
            }
        }

        require(count > 0) { "JAR 中没有可加载的类" }
        return ByteArrayOutputStream().also { finalDexFile.writeTo(it, null, false) }.toByteArray()
    }

    private fun processClass(
        name: String,
        bytes: ByteArray,
        dexFile: DexFile,
        dexOptions: DexOptions,
        cfOptions: CfOptions,
        dxContext: DxContext
    ): Boolean {
        return try {
            val fixName = if (name.endsWith(".class")) name else "$name.class"
            val classFile = DirectClassFile(bytes, fixName, true)
            classFile.setAttributeFactory(StdAttributeFactory.THE_ONE)

            val classDefItem = CfTranslator.translate(
                dxContext,
                classFile,
                bytes,
                cfOptions,
                dexOptions,
                dexFile
            )
            dexFile.add(classDefItem)
            true
        } catch (_: Exception) {
            false
        }
    }
}