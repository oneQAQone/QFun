package me.yxp.qfun.utils.log

import bsh.EvalError
import me.yxp.qfun.plugin.loader.PluginCrashSource
import java.io.File
import java.util.IdentityHashMap

internal class CrashAttribution(
    moduleLoader: ClassLoader,
    hostLoader: ClassLoader?,
    private val hostName: String,
    private val hostPackage: String,
    private val plugins: List<PluginCrashSource>,
    private val appName: (String) -> String
) {
    data class Analysis(val blamedModule: String, val report: String)

    private data class Cause(val error: Throwable, val script: String?)
    private data class Frame(val owner: String?, val loader: String)

    private val owners = IdentityHashMap<ClassLoader, MutableList<String>>()

    init {
        owners[moduleLoader] = mutableListOf("QFun")
        if (hostLoader != null) owners.getOrPut(hostLoader) { mutableListOf() }.add(hostName)
        for (plugin in plugins) {
            for (loader in plugin.loaders) {
                owners.getOrPut(loader) { mutableListOf() }.add(plugin.label)
            }
        }
    }

    private val PluginCrashSource.label: String
        get() = if (name.isBlank() || name == id) id else "$name ($id)"

    private fun scriptOwner(error: EvalError, report: StringBuilder): String {
        val path = report.lookup(error.javaClass.name) { error.errorSourceFile } ?: return UNKNOWN
        val file = File(path).normalize()
        return plugins.singleOrNull { file.startsWith(File(it.directory)) }?.label ?: UNKNOWN
    }

    fun analyze(error: Throwable, contextLoader: ClassLoader?): Analysis {
        val report = StringBuilder("----Traces Analysis-----\n\n")
        val causes = mutableListOf<Cause>()
        var current: Throwable? = error
        var script: String? = null
        while (current != null && causes.size < MAX_CAUSES && causes.none { it.error === current }) {
            if (current is EvalError) script = scriptOwner(current, report)
            causes.add(Cause(current, script))
            current = current.cause
        }
        if (current != null) report.appendLine("   Cause cycle or depth limit reached")

        val probes = owners.keys.toMutableList()
        for (loader in causes.map { it.error.javaClass.classLoader } + contextLoader) {
            if (loader != null && loader !== BOOT && probes.none { it === loader }) probes.add(loader)
        }
        val frames = mutableMapOf<String, Frame>()
        val classLimit = MAX_LOOKUPS / (probes.size + plugins.size)
        val external = IdentityHashMap<ClassLoader, List<String>>()
        var blamed: String? = null
        var remaining = MAX_FRAMES
        trace@ for ((cause, source) in causes.asReversed()) {
            report.appendLine(cause.javaClass.name)
            if (cause is EvalError) {
                report.appendLine("   Script: $source")
                if (blamed == null) blamed = source
            }
            for (element in cause.stackTrace) {
                if (remaining-- <= 0) {
                    report.appendLine("   Frame limit reached")
                    break@trace
                }
                val name = element.className
                if (frames.size >= classLimit && name !in frames) {
                    report.appendLine("   Class lookup limit reached")
                    break@trace
                }
                val frame = frames.getOrPut(name) { resolve(name, probes, external, report) }
                report.appendLine("at $element")
                report.appendLine("   Loader: ${frame.loader}")
                if (blamed == null) {
                    blamed = if (name.startsWith("bsh.") && frame.owner == "QFun") {
                        source ?: UNKNOWN
                    } else {
                        frame.owner
                    }
                }
            }
        }
        return Analysis(blamed ?: UNKNOWN, report.toString())
    }

    private fun resolve(
        name: String,
        probes: List<ClassLoader>,
        external: IdentityHashMap<ClassLoader, List<String>>,
        report: StringBuilder
    ): Frame {
        val definitions = IdentityHashMap<ClassLoader, List<String>>()
        for (plugin in plugins) {
            val type = report.lookup(plugin.label) { plugin.scriptClass(name) } ?: continue
            val loader = type.classLoader ?: continue
            definitions[loader] = definitions[loader].orEmpty() + plugin.label
        }
        var bootClass = false
        for (probe in probes) {
            val type = report.lookup(probe.identity) { probe.loadClass(name) } ?: continue
            if (type.name != name) continue
            val loader = type.classLoader
            if (loader == null || loader === BOOT) {
                bootClass = true
                continue
            }
            if (definitions.containsKey(loader)) continue
            definitions[loader] = owners[loader] ?: external.getOrPut(loader) {
                report.lookup(loader.identity) {
                    val codePaths = loader.toString().substringBefore("nativeLibraryDirectories")
                    APK_PACKAGE.findAll(codePaths).map { it.groupValues[1] }.distinct()
                        .map { if (it == hostPackage) hostName else appName(it) }.toList()
                }.orEmpty()
            }
        }
        if (definitions.isEmpty()) {
            return if (bootClass) Frame(null, "BootClassLoader") else Frame(UNKNOWN, "NoClassLoader/Unknown")
        }
        val entry = definitions.entries.singleOrNull()
        if (bootClass || entry == null || entry.value.size > 1) {
            val choices = definitions.entries.joinToString { (loader, names) -> "${loader.identity} $names" }
            return Frame(UNKNOWN, "AmbiguousClassLoader/Unknown $choices")
        }
        val owner = entry.value.singleOrNull() ?: UNKNOWN
        return Frame(owner, "${entry.key.identity} -> $owner")
    }

    private val ClassLoader.identity: String
        get() = "${javaClass.name}@${System.identityHashCode(this).toString(16)}"

    private inline fun <T> StringBuilder.lookup(source: String, query: () -> T?): T? {
        return try {
            query()
        } catch (_: ClassNotFoundException) {
            null
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError || failure is ThreadDeath) throw failure
            appendLine("   SourceFailure: $source (${failure.javaClass.name})")
            null
        }
    }

    private companion object {
        const val UNKNOWN = "Unknown"
        const val MAX_CAUSES = 16
        const val MAX_FRAMES = 256
        const val MAX_LOOKUPS = 2048
        val BOOT: ClassLoader? = Any::class.java.classLoader
        val APK_PACKAGE = Regex("""/data/app/(?:~~[^/]+/)?([A-Za-z0-9_.]+)-[^/"]+/[^/"]+[.]apk\b""")
    }
}
