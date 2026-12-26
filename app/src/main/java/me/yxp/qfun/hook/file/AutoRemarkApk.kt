package me.yxp.qfun.hook.file

import android.content.Intent
import android.os.SystemClock
import android.util.LruCache
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.UnknownFieldSet
import com.tencent.qphone.base.remote.FromServiceMsg
import com.tencent.qphone.base.remote.ToServiceMsg
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.loader.hookapi.Unhook
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.json.ProtoData
import me.yxp.qfun.utils.json.ProtoData.readLong
import me.yxp.qfun.utils.json.ProtoData.readMessage
import me.yxp.qfun.utils.json.ProtoData.readMessages
import me.yxp.qfun.utils.json.ProtoData.readString
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.setObject
import mqq.app.MSFServlet
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CMD_C2C_FILE_FINISH = "OidbSvcTrpcTcp.0xe37_800"
private const val CMD_GROUP_FILE_UPLOAD_INIT = "OidbSvcTrpcTcp.0x6d6_0"
private const val CMD_GROUP_FILE_UPLOAD_FINISH = "OidbSvcTrpcTcp.0x6d9_4"
private const val CMD_GROUP_FILE_INFO = "OidbSvcTrpcTcp.0x6d8_0"
private const val CMD_GROUP_FILE_RENAME = "OidbSvcTrpcTcp.0x9681_0"
private const val REQUEST_ID = "qfun.groupFile.requestId"
private const val MAX_TRACKED_UPLOADS = 128

private val apkCounterSuffixRegex = Regex("(?i)(\\.apk)(?:\\.\\d+|\\u200B)+$")
private val apkNameInvalidCharsRegex = Regex("[\\\\/:*?\"<>|]")

private fun normalizeApkName(name: String): String {
    if (name.endsWith(".apk", true) || !name.contains(".apk", true)) return name
    return apkCounterSuffixRegex.replace(name) { it.groupValues[1] }
}

@HookItemAnnotation(
    "上传apk重命名",
    "上传apk时自动重命名为应用名称_版本号.APK",
    HookCategory.FILE
)
object AutoRemarkApk : BaseSwitchHookItem(), SendMsgListener {
    private val nextRequestId = AtomicLong()
    @Volatile private var session: UploadSession? = null

    override var isEnable: Boolean
        get() = session != null
        set(value) {
            super.isEnable = value
            refresh()
        }

    override fun onHook() = refresh()

    @Synchronized
    fun refresh() {
        if (!isAvailable || !isInTargetProcess()) return
        val account = QQCurrentEnv.currentUin.takeIf { super.isEnable }
        if (account == session?.account) return
        val previous = session
        session = null
        previous?.close()
        if (account == null) return
        val current = UploadSession(account)
        try {
            current.install()
            session = current
        } catch (t: Throwable) {
            current.close()
            LogUtils.e(this, t)
        }
    }

    override fun onSend(elements: ArrayList<MsgElement>) {
        for (element in elements) {
            val file = element.fileElement ?: continue
            val name = normalizeApkName(file.fileName ?: continue)
            if (!name.endsWith(".apk", true)) continue
            file.fileName = resolveApkFileName(name, file.filePath)
        }
    }

    private fun resolveApkFileName(fallback: String, path: String?): String {
        if (path.isNullOrEmpty()) return fallback
        val names = session?.names ?: return fallback
        return try {
            val attributes = Files.readAttributes(File(path).toPath(), BasicFileAttributes::class.java)
            val context = HostInfo.hostContext
            val key = ApkKey(path, attributes.lastModifiedTime(), attributes.size(), context.resources.configuration.locales.toLanguageTags())
            names.get(key)?.let { return it }
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(path, 0) ?: return fallback
            val app = info.applicationInfo ?: return fallback
            app.sourceDir = path
            app.publicSourceDir = path
            val name = app.loadLabel(pm).toString().replace(apkNameInvalidCharsRegex, "").trim()
            if (name.isEmpty()) return fallback
            "${name}_${info.versionName ?: "未知版本"}.APK".also { names.put(key, it) }
        } catch (_: IOException) {
            fallback
        } catch (_: RuntimeException) {
            fallback
        }
    }

    private class UploadSession(val account: String) {
        val names = LruCache<ApkKey, String>(32)
        private val lifetime = SupervisorJob(ModuleScope.coroutineContext[Job])
        private val scope = CoroutineScope(ModuleScope.coroutineContext + Dispatchers.IO + lifetime)
        private val hooks = ArrayList<Unhook>(4)
        private val responseSequence by lazy { FromServiceMsg::class.java.getMethod("getAppSeq") }
        private val requests = Semaphore(4)
        private val replies = ConcurrentHashMap<Long, CompletableDeferred<ByteArray?>>()
        private val pending = UploadTable<Int, GroupUploadTarget>(scope, 2.minutes)
        private val uploads = UploadTable<String, GroupFileTask>(scope, 2.hours)

        fun close() {
            lifetime.cancel()
            hooks.forEach { runCatching { it.unhook() }.onFailure { LogUtils.e(AutoRemarkApk, it) } }
            hooks.clear()
            names.evictAll()
            pending.clear()
            uploads.clear()
            replies.clear()
        }

        fun install() {
            val send = MSFServlet::class.java.getDeclaredMethod("sendToMSF", Intent::class.java, ToServiceMsg::class.java)
            val receive = MSFServlet::class.java.getDeclaredMethod("onReceive", FromServiceMsg::class.java)
            hooks += send.hookBefore { param ->
                val msg = param.args[1] as? ToServiceMsg ?: return@hookBefore
                if (msg.serviceCmd != CMD_GROUP_FILE_RENAME || session !== this) return@hookBefore
                if (msg.extraData?.containsKey(REQUEST_ID) == true) return@hookBefore
                val buf = msg.wupBuffer ?: return@hookBefore
                val patched = ProtoData.rewriteStrings(buf, ::normalizeApkName, intArrayOf(4, 6))
                if (patched != null) msg.setObject("wupBuffer", patched)
            }
            hooks += send.hookAfter { param ->
                val msg = param.args[1] as? ToServiceMsg ?: return@hookAfter
                if (msg.serviceCmd == CMD_GROUP_FILE_UPLOAD_INIT && param.throwable == null && session === this) {
                    onUploadInitRequest(msg.appSeq, msg.wupBuffer ?: return@hookAfter)
                }
            }
            hooks += receive.hookBefore { param ->
                val msg = param.args[0] as? FromServiceMsg ?: return@hookBefore
                if (session !== this) return@hookBefore
                when (msg.serviceCmd) {
                    CMD_C2C_FILE_FINISH -> {
                        val patched = ProtoData.rewriteStrings(
                            msg.wupBuffer ?: return@hookBefore, ::normalizeApkName,
                            intArrayOf(4, 10, 40, 1, 5), intArrayOf(4, 10, 30, 7)
                        )
                        if (patched != null) msg.setObject("wupBuffer", patched)
                    }
                    CMD_GROUP_FILE_UPLOAD_INIT -> if (!pending.isEmpty()) {
                        val target = pending.take(responseSequence.invoke(msg) as Int) ?: return@hookBefore
                        onUploadInitResponse(target, msg.wupBuffer ?: return@hookBefore)
                    }
                    CMD_GROUP_FILE_UPLOAD_FINISH -> if (!uploads.isEmpty()) {
                        onUploadFinishResponse(msg.wupBuffer ?: return@hookBefore)
                    }
                }
            }
            hooks += receive.hookAfter { param ->
                if (replies.isEmpty()) return@hookAfter
                val msg = param.args[0] as? FromServiceMsg ?: return@hookAfter
                if (msg.serviceCmd != CMD_GROUP_FILE_RENAME && msg.serviceCmd != CMD_GROUP_FILE_INFO) return@hookAfter
                val intent = param.result as? Intent ?: return@hookAfter
                @Suppress("DEPRECATION")
                val request = intent.getParcelableExtra<ToServiceMsg>("ToServiceMsg") ?: return@hookAfter
                if (request.serviceCmd != msg.serviceCmd) return@hookAfter
                replies.remove(request.extraData.getLong(REQUEST_ID))?.complete(msg.wupBuffer)
            }
        }

        private fun onUploadInitRequest(sequence: Int, packet: ByteArray) {
            val name = normalizeApkName(ProtoData.readStringAtPath(packet, 4, 1, 6) ?: return)
            if (!name.endsWith(".apk", true)) return
            val body = oidbBody(packet) ?: return
            val request = readMessage(body, 1) ?: return
            val target = GroupUploadTarget(
                groupCode = readLong(request, 1)?.takeIf { it > 0 } ?: return,
                appId = readLong(request, 2)?.toInt() ?: 3,
                busId = readLong(request, 3)?.toInt() ?: 104,
                fileName = name,
                folder = readString(request, 5).orEmpty().ifBlank { "/" }
            )
            pending.put(sequence, target, replace = true)
        }

        private fun onUploadInitResponse(target: GroupUploadTarget, packet: ByteArray) {
            val response = readMessage(oidbBody(packet) ?: return, 1) ?: return
            if (!isSuccess(response)) return
            val fileId = readString(response, 7)?.trimStart('/') ?: return
            if (fileId.isEmpty()) return
            val busId = readLong(response, 6)?.toInt() ?: target.busId
            val file = GroupFileTask(fileId, target.copy(busId = busId))
            if (uploads.put(fileId, file)) file.preparation.start() else file.preparation.cancel()
        }

        private fun onUploadFinishResponse(packet: ByteArray) {
            val body = oidbBody(packet) ?: return
            val feeds = readMessage(body, 5) ?: readMessage(body, 4) ?: return
            val batchSucceeded = isSuccess(feeds)
            for (item in readMessages(feeds, 4)) {
                val id = readString(item, 3)?.trimStart('/') ?: continue
                val file = uploads.take(id) ?: continue
                if (batchSucceeded && isSuccess(item)) {
                    scope.launch {
                        file.preparation.join()
                        file.verifyAndRepair()
                    }
                } else {
                    file.preparation.cancel()
                }
            }
        }

        private inner class GroupFileTask(val fileId: String, val target: GroupUploadTarget) {
            val preparation = scope.launch(start = CoroutineStart.LAZY) {
                request(CMD_GROUP_FILE_RENAME, 38529, beforeFinish = true)
            }

            suspend fun verifyAndRepair() {
                val reply = request(CMD_GROUP_FILE_INFO, 1752) ?: return
                val response = readMessage(oidbBody(reply) ?: return, 1) ?: return
                if (!isSuccess(response)) return
                val info = readMessage(response, 4) ?: return
                if (readString(info, 1)?.trimStart('/') != fileId) return
                val name = readString(info, 2) ?: return
                if (name != target.fileName && normalizeApkName(name) == target.fileName) {
                    request(CMD_GROUP_FILE_RENAME, 38529)
                }
            }

            private fun encodeRequest(commandId: Int): ByteArray {
                val query = commandId == 1752
                val args = encode {
                    writeInt64(1, target.groupCode)
                    writeInt32(2, target.appId)
                    writeInt32(3, target.busId)
                    writeString(4, if (query) "/$fileId" else fileId)
                    if (query) writeInt32(5, 16777215) else {
                        writeString(5, target.folder)
                        writeString(6, target.fileName)
                    }
                }
                val body = if (query) encode { writeByteArray(1, args) } else args
                return encode {
                    writeInt32(1, commandId)
                    writeInt32(2, 0)
                    writeInt32(3, 0)
                    writeByteArray(4, body)
                    writeString(6, "android ${HostInfo.versionName}")
                }
            }

            private suspend fun request(cmd: String, commandId: Int, beforeFinish: Boolean = false): ByteArray? = requests.withPermit {
                currentCoroutineContext().ensureActive()
                if (beforeFinish && !uploads.contains(fileId, this)) return@withPermit null
                if (session !== this@UploadSession || account != QQCurrentEnv.currentUin) return@withPermit null
                val id = nextRequestId.incrementAndGet()
                val msg = ToServiceMsg("mobileqq.service", account, cmd).apply {
                    putWupBuffer(encodeRequest(commandId))
                    addAttribute("req_pb_protocol_flag", true)
                    extraData.putLong(REQUEST_ID, id)
                }
                val reply = CompletableDeferred<ByteArray?>()
                replies[id] = reply
                try {
                    QQCurrentEnv.qQAppInterface.sendToService(msg)
                    withTimeoutOrNull(5.seconds) { reply.await() }
                } finally {
                    replies.remove(id)
                }
            }
        }
    }

    private inline fun encode(write: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream(128)
        val output = CodedOutputStream.newInstance(bytes, 128)
        output.write()
        output.flush()
        return bytes.toByteArray()
    }

    private fun oidbBody(packet: ByteArray): UnknownFieldSet? {
        val root = ProtoData.readPacket(packet) ?: return null
        if (!isSuccess(root, 3)) return null
        return readMessage(root, 4)
    }

    private fun isSuccess(response: UnknownFieldSet, resultField: Int = 1) =
        (readLong(response, resultField) ?: 0L) == 0L

    private data class ApkKey(val path: String, val modified: FileTime, val size: Long, val locales: String)

    private class UploadTable<K, V : Any>(private val scope: CoroutineScope, private val ttl: Duration) {
        private class Entry<V>(val value: V, val expires: Long)
        private val entries = LinkedHashMap<K, Entry<V>>()
        private var cleanup: Job? = null

        @Synchronized fun isEmpty() = entries.isEmpty()

        @Synchronized fun contains(key: K, value: V) = entries[key]?.value === value

        @Synchronized fun put(key: K, value: V, replace: Boolean = false): Boolean {
            if (replace) entries.remove(key)
            if (entries.size >= MAX_TRACKED_UPLOADS || entries.containsKey(key)) return false
            entries[key] = Entry(value, SystemClock.elapsedRealtime() + ttl.inWholeMilliseconds)
            if (cleanup == null) scheduleCleanup(ttl.inWholeMilliseconds)
            return true
        }

        @Synchronized fun take(key: K): V? {
            val entry = entries.remove(key) ?: return null
            if (entries.isEmpty()) clear()
            return entry.value.takeIf { SystemClock.elapsedRealtime() < entry.expires }
        }

        @Synchronized fun clear() {
            cleanup?.cancel()
            cleanup = null
            entries.clear()
        }

        private fun scheduleCleanup(wait: Long) {
            cleanup = scope.launch {
                delay(wait)
                synchronized(this@UploadTable) {
                    if (cleanup !== coroutineContext[Job]) return@launch
                    cleanup = null
                    val now = SystemClock.elapsedRealtime()
                    val iterator = entries.values.iterator()
                    while (iterator.hasNext()) {
                        val remaining = iterator.next().expires - now
                        if (remaining > 0) {
                            scheduleCleanup(remaining)
                            break
                        }
                        iterator.remove()
                    }
                }
            }
        }
    }

    private data class GroupUploadTarget(
        val groupCode: Long,
        val appId: Int,
        val busId: Int,
        val fileName: String,
        val folder: String
    )
}
