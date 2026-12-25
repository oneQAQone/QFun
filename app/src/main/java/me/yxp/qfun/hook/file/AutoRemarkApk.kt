package me.yxp.qfun.hook.file

import android.content.Intent
import android.content.pm.PackageManager
import com.tencent.qphone.base.remote.FromServiceMsg
import com.tencent.qphone.base.remote.ToServiceMsg
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.json.ProtoData
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.callOriginal
import me.yxp.qfun.utils.reflect.setObject
import mqq.app.MSFServlet
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CMD_C2C_FILE_FINISH = "OidbSvcTrpcTcp.0xe37_800"
private const val CMD_GROUP_FILE_UPLOAD_INIT = "OidbSvcTrpcTcp.0x6d6_0"
private const val CMD_GROUP_FILE_UPLOAD_FINISH = "OidbSvcTrpcTcp.0x6d9_4"
private const val CMD_GROUP_FILE_INFO = "OidbSvcTrpcTcp.0x6d8_0"
private const val CMD_GROUP_FILE_RENAME = "OidbSvcTrpcTcp.0x9681_0"
private const val REQUEST_ID = "qfun.groupFile.requestId"
private val maxConfirmationTimeout = 5.seconds

private val apkCounterSuffixRegex = Regex("(?i)(\\.apk)(?:\\.\\d+|\\u200B)+$")
private val apkNameInvalidCharsRegex = Regex("[\\\\/:*?\"<>|]")

private fun isApkName(name: String): Boolean =
    name.endsWith(".apk", true) || apkCounterSuffixRegex.containsMatchIn(name)

private fun normalizeApkName(name: String): String =
    apkCounterSuffixRegex.replace(name) { it.groupValues[1] }

@HookItemAnnotation(
    "上传apk重命名",
    "上传apk时自动重命名为应用名称_版本号.APK",
    HookCategory.FILE
)
object AutoRemarkApk : BaseSwitchHookItem(), SendMsgListener {

    private val responseSequence by lazy { FromServiceMsg::class.java.getMethod("getAppSeq") }
    private val pendingInitTargets = ConcurrentHashMap<Int, GroupUploadTarget>()
    private val tasks = ConcurrentHashMap<String, GroupFileTask>()
    private val nextRequestId = AtomicLong()
    private val replies = ConcurrentHashMap<Long, CompletableDeferred<ByteArray?>>()

    override fun onSend(elements: ArrayList<MsgElement>) {
        elements.forEach { element ->
            val fileElement = element.fileElement ?: return@forEach
            val fileName = fileElement.fileName ?: return@forEach
            if (!isApkName(fileName)) return@forEach
            val displayName = resolveApkFileName(fileName, fileElement.filePath) ?: return@forEach
            fileElement.fileName = displayName
        }
    }

    override fun onHook() {
        val sendToMsf = MSFServlet::class.java.getDeclaredMethod(
            "sendToMSF",
            Intent::class.java,
            ToServiceMsg::class.java
        )
        sendToMsf.hookBefore(this) { param ->
            val msg = param.args[1] as? ToServiceMsg ?: return@hookBefore
            when (msg.serviceCmd) {
                CMD_GROUP_FILE_RENAME -> patchRenameRequest(msg)
                CMD_GROUP_FILE_UPLOAD_FINISH -> {
                    if (tasks.isEmpty()) return@hookBefore
                    val pending = pendingUploads(msg.wupBuffer ?: return@hookBefore)
                    if (pending.isEmpty()) return@hookBefore
                    val servlet = param.thisObject
                    val intent = param.args[0]
                    val timeout = msg.timeout.takeIf { it > 0 }?.milliseconds ?: maxConfirmationTimeout
                    ModuleScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            withTimeoutOrNull(timeout.coerceAtMost(maxConfirmationTimeout)) {
                                pending.forEach { it.ready.await() }
                            }
                        } finally {
                            sendToMsf.callOriginal(servlet, intent, msg)
                        }
                    }
                    param.result = null
                }
            }
        }
        sendToMsf.hookAfter(this) { param ->
            val msg = param.args[1] as? ToServiceMsg ?: return@hookAfter
            if (msg.serviceCmd == CMD_GROUP_FILE_UPLOAD_INIT && param.throwable == null) {
                handleGroupUploadInitRequest(msg.appSeq, msg.wupBuffer ?: return@hookAfter)
            }
        }

        val receive = MSFServlet::class.java.getDeclaredMethod("onReceive", FromServiceMsg::class.java)
        receive.hookBefore(this) { param ->
            val msg = param.args[0] as? FromServiceMsg ?: return@hookBefore
            when (msg.serviceCmd) {
                CMD_C2C_FILE_FINISH -> handleC2cFileFinish(msg, msg.wupBuffer ?: return@hookBefore)
                CMD_GROUP_FILE_UPLOAD_INIT -> handleGroupUploadInitResponse(responseSequence.invoke(msg) as Int, msg.wupBuffer)
                CMD_GROUP_FILE_UPLOAD_FINISH -> onUploadFinishResponse(msg.wupBuffer ?: return@hookBefore)
            }
        }
        receive.hookAfter(this) { param ->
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

    private fun patchRenameRequest(msg: ToServiceMsg) {
        val buf = msg.wupBuffer ?: return
        val start = lengthPrefixSize(buf)
        val patched = WireProto.patchStringAtPath(buf.copyOfRange(start, buf.size), listOf(4, 6)) ?: return
        msg.setObject("wupBuffer", withLengthPrefix(start, patched))
    }

    private fun handleC2cFileFinish(msg: FromServiceMsg, buf: ByteArray) {
        val bodyStart = lengthPrefixSize(buf)
        val body = buf.copyOfRange(bodyStart, buf.size)
        val patched = WireProto.patchC2cFileNames(body) ?: return
        msg.setObject("wupBuffer", withLengthPrefix(bodyStart, patched))
    }

    private fun handleGroupUploadInitRequest(sequence: Int, buf: ByteArray) {
        val wrapper = WireProto.body(buf) ?: return
        val reqNode = WireProto.child(buf, wrapper, 1) ?: return
        val name = WireProto.text(buf, reqNode, 6) ?: return
        if (!isApkName(name)) return
        val cleanName = normalizeApkName(name)
        val groupCode = WireProto.readFieldVarint(buf, reqNode, 1)?.takeIf { it > 0 } ?: return
        val appId = WireProto.readFieldVarint(buf, reqNode, 2)?.toInt() ?: 3
        val busId = WireProto.readFieldVarint(buf, reqNode, 3)?.toInt() ?: 104
        val folder = WireProto.text(buf, reqNode, 5)?.ifBlank { "/" } ?: "/"
        val target = GroupUploadTarget(groupCode, appId, busId, cleanName, folder, QQCurrentEnv.currentUin)
        pendingInitTargets[sequence] = target
        ModuleScope.launchDelayed(2.minutes.inWholeMilliseconds) { pendingInitTargets.remove(sequence, target) }
    }

    private fun handleGroupUploadInitResponse(sequence: Int, buf: ByteArray?) {
        val target = pendingInitTargets.remove(sequence) ?: return
        val rspNode = WireProto.response(buf ?: return) ?: return
        val fileId = WireProto.text(buf, rspNode, 7)?.trimStart('/') ?: return
        if (fileId.isEmpty()) return
        val busId = WireProto.readFieldVarint(buf, rspNode, 6)?.toInt() ?: target.busId
        val task = GroupFileTask(fileId, target.copy(busId = busId))
        if (!task.enabled() || tasks.putIfAbsent(fileId, task) != null) return
        ModuleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                task.prepare()
                withTimeoutOrNull(2.hours) { task.finished.await() } ?: return@launch
                task.verifyAfterFinish()
            } finally {
                tasks.remove(fileId, task)
            }
        }
    }

    private fun pendingUploads(buf: ByteArray): List<GroupFileTask> {
        val feeds = WireProto.feeds(buf) ?: return emptyList()
        val groupCode = WireProto.readFieldVarint(buf, feeds, 1) ?: return emptyList()
        val appId = WireProto.readFieldVarint(buf, feeds, 2)?.toInt() ?: 3
        return WireProto.children(buf, feeds, 3).mapNotNull { item ->
            val id = WireProto.text(buf, item, 2)?.trimStart('/') ?: return@mapNotNull null
            val task = tasks[id] ?: return@mapNotNull null
            val busId = WireProto.readFieldVarint(buf, item, 1)?.toInt() ?: 104
            val target = task.target
            task.takeIf {
                target.groupCode == groupCode && target.appId == appId && target.busId == busId &&
                    !task.ready.isCompleted && task.enabled()
            }
        }
    }

    private fun onUploadFinishResponse(buf: ByteArray) {
        if (tasks.isEmpty()) return
        val feeds = WireProto.feeds(buf) ?: return
        if (!WireProto.success(buf, feeds)) return
        for (item in WireProto.children(buf, feeds, 4)) {
            if (!WireProto.success(buf, item)) continue
            val id = WireProto.text(buf, item, 3)?.trimStart('/') ?: continue
            tasks[id]?.finished?.complete(Unit)
        }
    }

    private fun resolveApkFileName(fallbackName: String, filePath: String?): String? {
        var parsedName: String? = null
        if (!filePath.isNullOrEmpty() && File(filePath).exists()) {
            val pm = HostInfo.hostContext.packageManager
            val packageInfo = pm.getPackageArchiveInfo(filePath, PackageManager.GET_META_DATA)
            packageInfo?.applicationInfo?.let { appInfo ->
                appInfo.sourceDir = filePath
                appInfo.publicSourceDir = filePath
                val appName = appInfo.loadLabel(pm).toString()
                val versionName = packageInfo.versionName ?: "未知版本"
                val safeAppName = appName.replace(apkNameInvalidCharsRegex, "").trim()
                if (safeAppName.isNotEmpty()) parsedName = "${safeAppName}_${versionName}.APK"
            }
        }
        return normalizeApkName(parsedName ?: fallbackName)
    }

    private fun lengthPrefixSize(packet: ByteArray): Int {
        if (packet.size < 4 || packet[0] != 0.toByte()) return 0
        return if (ByteBuffer.wrap(packet, 0, 4).int == packet.size) 4 else 0
    }

    private fun withLengthPrefix(bodyStart: Int, body: ByteArray): ByteArray {
        if (bodyStart == 0) return body
        val total = body.size + 4
        val out = ByteArray(total)
        out[0] = (total ushr 24).toByte()
        out[1] = (total ushr 16).toByte()
        out[2] = (total ushr 8).toByte()
        out[3] = total.toByte()
        System.arraycopy(body, 0, out, 4, body.size)
        return out
    }

    private data class GroupUploadTarget(
        val groupCode: Long,
        val appId: Int,
        val busId: Int,
        val fileName: String,
        val folder: String,
        val account: String
    )

    private class GroupFileTask(val fileId: String, val target: GroupUploadTarget) {
        val ready = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()

        fun enabled() = AutoRemarkApk.isEnable && target.account == QQCurrentEnv.currentUin

        suspend fun prepare() {
            try {
                withTimeoutOrNull(maxConfirmationTimeout) { renameAndVerify() }
            } finally {
                ready.complete(Unit)
            }
        }

        suspend fun verifyAfterFinish() {
            withTimeoutOrNull(maxConfirmationTimeout) {
                if (needsRename()) renameAndVerify()
            }
        }

        private suspend fun renameAndVerify() {
            repeat(2) {
                val args = groupFileArgs().put("4", fileId).put("5", target.folder).put("6", target.fileName)
                val reply = request(CMD_GROUP_FILE_RENAME, 38529, args) ?: return
                val body = WireProto.body(reply)
                if (body == null || !WireProto.success(reply, body)) return@repeat
                if (!needsRename()) return
            }
        }

        private suspend fun needsRename(): Boolean {
            val name = queryName() ?: queryName() ?: return false
            return name != target.fileName && normalizeApkName(name) == target.fileName
        }

        private suspend fun queryName(): String? {
            val args = groupFileArgs().put("4", "/$fileId").put("5", 16777215)
            val reply = request(CMD_GROUP_FILE_INFO, 1752, JSONObject().put("1", args)) ?: return null
            val body = WireProto.response(reply) ?: return null
            val info = WireProto.child(reply, body, 4) ?: return null
            if (WireProto.text(reply, info, 1)?.trimStart('/') != fileId) return null
            return WireProto.text(reply, info, 2)?.takeIf { it.isNotBlank() }
        }

        private fun groupFileArgs() = JSONObject()
            .put("1", target.groupCode).put("2", target.appId).put("3", target.busId)

        private suspend fun request(cmd: String, commandId: Int, args: JSONObject): ByteArray? {
            if (!enabled()) return null
            val id = nextRequestId.incrementAndGet()
            val json = JSONObject().put("1", commandId).put("2", 0).put("3", 0)
                .put("4", args).put("6", "android ${HostInfo.versionName}")
            val msg = ToServiceMsg("mobileqq.service", target.account, cmd).apply {
                putWupBuffer(ProtoData().apply { fromJSON(json) }.toBytes())
                addAttribute("req_pb_protocol_flag", true)
                extraData.putLong(REQUEST_ID, id)
            }
            val reply = CompletableDeferred<ByteArray?>()
            replies[id] = reply
            try {
                QQCurrentEnv.qQAppInterface.sendToService(msg)
                return reply.await()
            } finally {
                replies.remove(id)
            }
        }
    }

    private object WireProto {

        data class Node(val fields: List<Field>)

        data class Field(
            val number: Int,
            val wire: Int,
            val start: Int,
            val end: Int,
            val valueStart: Int,
            val valueEnd: Int
        )

        fun parseNode(buf: ByteArray, start: Int, end: Int, depth: Int): Node? {
            if (depth > 8 || start < 0 || end > buf.size || start > end) return null
            val fields = mutableListOf<Field>()
            var pos = start
            while (pos < end) {
                val (tag, afterTag) = readVarint(buf, pos, end) ?: return null
                val number = (tag ushr 3).toInt()
                val wire = (tag and 7L).toInt()
                if (number <= 0) return null
                var valueStart = afterTag
                val valueEnd = when (wire) {
                    0 -> readVarint(buf, valueStart, end)?.second ?: return null
                    1 -> valueStart + 8
                    2 -> {
                        val (len, afterLen) = readVarint(buf, valueStart, end) ?: return null
                        if (len < 0 || len > end - afterLen) return null
                        valueStart = afterLen
                        afterLen + len.toInt()
                    }
                    5 -> valueStart + 4
                    else -> return null
                }
                if (valueEnd > end) return null
                fields.add(Field(number, wire, pos, valueEnd, valueStart, valueEnd))
                pos = valueEnd
            }
            return Node(fields)
        }

        fun findField(node: Node, number: Int, wire: Int): Field? =
            node.fields.firstOrNull { it.number == number && it.wire == wire }

        fun readFieldVarint(buf: ByteArray, node: Node, number: Int): Long? {
            val field = findField(node, number, 0) ?: return null
            return readVarint(buf, field.valueStart, field.valueEnd)?.first
        }

        fun decodeText(buf: ByteArray, field: Field): String =
            String(buf, field.valueStart, field.valueEnd - field.valueStart, Charsets.UTF_8)

        fun text(buf: ByteArray, node: Node, number: Int): String? =
            findField(node, number, 2)?.let { decodeText(buf, it) }

        fun child(buf: ByteArray, node: Node, number: Int): Node? =
            findField(node, number, 2)?.let { parseNode(buf, it.valueStart, it.valueEnd, 0) }

        fun children(buf: ByteArray, node: Node, number: Int): List<Node> =
            node.fields.mapNotNull {
                if (it.number == number && it.wire == 2) parseNode(buf, it.valueStart, it.valueEnd, 0) else null
            }

        fun body(buf: ByteArray): Node? {
            val root = parseNode(buf, lengthPrefixSize(buf), buf.size, 0) ?: return null
            if ((readFieldVarint(buf, root, 3) ?: 0L) != 0L) return null
            return child(buf, root, 4)
        }

        fun response(buf: ByteArray): Node? {
            val wrapper = body(buf) ?: return null
            return child(buf, wrapper, 1)?.takeIf { success(buf, it) }
        }

        fun feeds(buf: ByteArray): Node? {
            val wrapper = body(buf) ?: return null
            return child(buf, wrapper, 5) ?: child(buf, wrapper, 4)
        }

        fun success(buf: ByteArray, node: Node) = (readFieldVarint(buf, node, 1) ?: 0L) == 0L

        fun encodeLengthDelimited(number: Int, bytes: ByteArray): ByteArray {
            val tag = encodeVarint((number shl 3) or 2)
            val len = encodeVarint(bytes.size)
            val out = ByteArray(tag.size + len.size + bytes.size)
            System.arraycopy(tag, 0, out, 0, tag.size)
            System.arraycopy(len, 0, out, tag.size, len.size)
            System.arraycopy(bytes, 0, out, tag.size + len.size, bytes.size)
            return out
        }

        fun patchC2cFileNames(body: ByteArray): ByteArray? {
            var current = patchStringAtPath(body, listOf(4, 10, 40, 1, 5)) ?: body
            val second = patchStringAtPath(current, listOf(4, 10, 30, 7))
            if (second != null) current = second
            return if (current === body) null else current
        }

        fun patchStringAtPath(
            buf: ByteArray,
            path: List<Int>,
            depth: Int = 0
        ): ByteArray? {
            val node = parseNode(buf, 0, buf.size, depth) ?: return null
            val targetNum = path[depth]
            val matches = node.fields.filter { it.number == targetNum && it.wire == 2 }
            if (matches.isEmpty()) return null
            val out = ByteArrayOutputStream()
            var cursor = 0
            var changed = false
            for (field in matches) {
                val replacement: ByteArray = if (depth == path.lastIndex) {
                    val old = decodeText(buf, field)
                    val fixed = normalizeApkName(old)
                    if (fixed != old) {
                        encodeLengthDelimited(targetNum, fixed.toByteArray(Charsets.UTF_8))
                    } else fieldBytes(buf, field)
                } else {
                    val inner = patchStringAtPath(
                        buf.copyOfRange(field.valueStart, field.valueEnd),
                        path,
                        depth + 1
                    )
                    if (inner != null) {
                        changed = true
                        encodeLengthDelimited(targetNum, inner)
                    } else {
                        fieldBytes(buf, field)
                    }
                }
                out.write(buf, cursor, field.start - cursor)
                out.write(replacement)
                cursor = field.end
            }
            out.write(buf, cursor, buf.size - cursor)
            val result = out.toByteArray()
            return if (changed || !java.util.Arrays.equals(result, buf)) result else null
        }

        private fun fieldBytes(buf: ByteArray, field: Field): ByteArray =
            buf.copyOfRange(field.start, field.end)

        private fun encodeVarint(value: Int): ByteArray {
            var v = value
            val out = mutableListOf<Byte>()
            while (true) {
                val b = v and 0x7f
                v = v ushr 7
                if (v == 0) {
                    out.add(b.toByte())
                    break
                }
                out.add((b or 0x80).toByte())
            }
            return out.toByteArray()
        }

        private fun readVarint(buf: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
            var result = 0L
            var shift = 0
            var pos = start
            while (pos < end && shift < 64) {
                val b = buf[pos++].toInt() and 0xff
                result = result or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return result to pos
                shift += 7
            }
            return null
        }
    }
}
