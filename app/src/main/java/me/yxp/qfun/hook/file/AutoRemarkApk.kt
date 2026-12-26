package me.yxp.qfun.hook.file

import android.content.Intent
import android.content.pm.PackageManager
import com.google.protobuf.UnknownFieldSet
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
import me.yxp.qfun.utils.json.ProtoData.readLong
import me.yxp.qfun.utils.json.ProtoData.readMessage
import me.yxp.qfun.utils.json.ProtoData.readMessages
import me.yxp.qfun.utils.json.ProtoData.readString
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.callOriginal
import me.yxp.qfun.utils.reflect.setObject
import mqq.app.MSFServlet
import org.json.JSONObject
import java.io.File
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
        for (element in elements) {
            val file = element.fileElement ?: continue
            val name = normalizeApkName(file.fileName ?: continue)
            if (!name.endsWith(".apk", true)) continue
            file.fileName = resolveApkFileName(name, file.filePath)
        }
    }

    private fun resolveApkFileName(fallback: String, path: String?): String {
        if (path.isNullOrEmpty()) return fallback
        return try {
            if (!File(path).exists()) return fallback
            val pm = HostInfo.hostContext.packageManager
            val info = pm.getPackageArchiveInfo(path, PackageManager.GET_META_DATA) ?: return fallback
            val app = info.applicationInfo ?: return fallback
            app.sourceDir = path
            app.publicSourceDir = path
            val name = app.loadLabel(pm).toString().replace(apkNameInvalidCharsRegex, "").trim()
            if (name.isEmpty()) fallback else "${name}_${info.versionName ?: "未知版本"}.APK"
        } catch (_: RuntimeException) {
            fallback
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
                CMD_GROUP_FILE_RENAME -> {
                    val buf = msg.wupBuffer ?: return@hookBefore
                    val patched = ProtoData.rewriteStrings(buf, ::normalizeApkName, intArrayOf(4, 6))
                    if (patched != null) msg.setObject("wupBuffer", patched)
                }
                CMD_GROUP_FILE_UPLOAD_FINISH -> {
                    if (tasks.isEmpty()) return@hookBefore
                    val pending = findPendingUploads(msg.wupBuffer ?: return@hookBefore)
                    if (pending.isEmpty()) return@hookBefore
                    val servlet = param.thisObject
                    val intent = param.args[0]
                    val timeout = msg.timeout.takeIf { it > 0 }?.milliseconds ?: maxConfirmationTimeout
                    ModuleScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            withTimeoutOrNull(timeout.coerceAtMost(maxConfirmationTimeout)) {
                                pending.forEach { it.preparationDone.await() }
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
                onUploadInitRequest(msg.appSeq, msg.wupBuffer ?: return@hookAfter)
            }
        }

        val receive = MSFServlet::class.java.getDeclaredMethod("onReceive", FromServiceMsg::class.java)
        receive.hookBefore(this) { param ->
            val msg = param.args[0] as? FromServiceMsg ?: return@hookBefore
            when (msg.serviceCmd) {
                CMD_C2C_FILE_FINISH -> {
                    val patched = ProtoData.rewriteStrings(
                        msg.wupBuffer ?: return@hookBefore, ::normalizeApkName,
                        intArrayOf(4, 10, 40, 1, 5), intArrayOf(4, 10, 30, 7)
                    )
                    if (patched != null) msg.setObject("wupBuffer", patched)
                }
                CMD_GROUP_FILE_UPLOAD_INIT -> onUploadInitResponse(responseSequence.invoke(msg) as Int, msg.wupBuffer)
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

    private fun oidbBody(packet: ByteArray): UnknownFieldSet? {
        val root = ProtoData.readPacket(packet) ?: return null
        if (!isSuccess(root, 3)) return null
        return readMessage(root, 4)
    }

    private fun uploadFeeds(packet: ByteArray): UnknownFieldSet? {
        val body = oidbBody(packet) ?: return null
        return readMessage(body, 5) ?: readMessage(body, 4)
    }

    private fun isSuccess(response: UnknownFieldSet, resultField: Int = 1) =
        (readLong(response, resultField) ?: 0L) == 0L

    private fun onUploadInitRequest(sequence: Int, packet: ByteArray) {
        val body = oidbBody(packet) ?: return
        val request = readMessage(body, 1) ?: return
        val name = normalizeApkName(readString(request, 6) ?: return)
        if (!name.endsWith(".apk", true)) return
        val target = GroupUploadTarget(
            groupCode = readLong(request, 1)?.takeIf { it > 0 } ?: return,
            appId = readLong(request, 2)?.toInt() ?: 3,
            busId = readLong(request, 3)?.toInt() ?: 104,
            fileName = name,
            folder = readString(request, 5).orEmpty().ifBlank { "/" },
            account = QQCurrentEnv.currentUin
        )
        pendingInitTargets[sequence] = target
        ModuleScope.launchDelayed(2.minutes.inWholeMilliseconds) { pendingInitTargets.remove(sequence, target) }
    }

    private fun onUploadInitResponse(sequence: Int, packet: ByteArray?) {
        val target = pendingInitTargets.remove(sequence) ?: return
        val body = oidbBody(packet ?: return) ?: return
        val response = readMessage(body, 1) ?: return
        if (!isSuccess(response)) return
        val fileId = readString(response, 7)?.trimStart('/') ?: return
        if (fileId.isEmpty()) return
        val busId = readLong(response, 6)?.toInt() ?: target.busId
        val task = GroupFileTask(fileId, target.copy(busId = busId))
        if (!task.isActive() || tasks.putIfAbsent(fileId, task) != null) return
        ModuleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                task.renameBeforeSubmit()
                if (withTimeoutOrNull(2.hours) { task.uploadFinished.await() } == true) {
                    withTimeoutOrNull(maxConfirmationTimeout) { task.verifyAndRepair() }
                }
            } finally {
                tasks.remove(fileId, task)
            }
        }
    }

    private fun findPendingUploads(packet: ByteArray): List<GroupFileTask> {
        val feeds = uploadFeeds(packet) ?: return emptyList()
        val groupCode = readLong(feeds, 1) ?: return emptyList()
        val appId = readLong(feeds, 2)?.toInt() ?: 3
        return readMessages(feeds, 3).mapNotNull { item ->
            val id = readString(item, 2)?.trimStart('/') ?: return@mapNotNull null
            val task = tasks[id] ?: return@mapNotNull null
            val busId = readLong(item, 1)?.toInt() ?: 104
            val target = task.target
            task.takeIf {
                target.groupCode == groupCode && target.appId == appId && target.busId == busId &&
                    !task.preparationDone.isCompleted && task.isActive()
            }
        }
    }

    private fun onUploadFinishResponse(packet: ByteArray) {
        if (tasks.isEmpty()) return
        val feeds = uploadFeeds(packet) ?: return
        val batchSucceeded = isSuccess(feeds)
        for (item in readMessages(feeds, 4)) {
            val id = readString(item, 3)?.trimStart('/') ?: continue
            val task = tasks[id] ?: continue
            if (!isSuccess(item)) {
                if (task.uploadFinished.complete(false)) tasks.remove(id, task)
            } else if (batchSucceeded) {
                task.uploadFinished.complete(true)
            }
        }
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
        val preparationDone = CompletableDeferred<Unit>()
        val uploadFinished = CompletableDeferred<Boolean>()

        fun isActive() = AutoRemarkApk.isEnable && target.account == QQCurrentEnv.currentUin

        suspend fun renameBeforeSubmit() {
            try {
                withTimeoutOrNull(maxConfirmationTimeout) {
                    if (renameFile()) verifyAndRepair()
                }
            } finally {
                preparationDone.complete(Unit)
            }
        }

        suspend fun verifyAndRepair() {
            val name = queryFileName() ?: return
            if (name != target.fileName && normalizeApkName(name) == target.fileName) renameFile()
        }

        private suspend fun renameFile(): Boolean {
            val args = groupFileArgs().put("4", fileId).put("5", target.folder).put("6", target.fileName)
            val reply = sendRequest(CMD_GROUP_FILE_RENAME, 38529, args) ?: return false
            val body = oidbBody(reply) ?: return false
            return isSuccess(body)
        }

        private suspend fun queryFileName(): String? {
            val args = groupFileArgs().put("4", "/$fileId").put("5", 16777215)
            val request = JSONObject().put("1", args)
            for (attempt in 1..2) {
                val reply = sendRequest(CMD_GROUP_FILE_INFO, 1752, request) ?: continue
                val root = ProtoData.readPacket(reply) ?: continue
                if (!isSuccess(root, 3)) return null
                val body = readMessage(root, 4) ?: continue
                val response = readMessage(body, 1) ?: continue
                if (!isSuccess(response)) return null
                val info = readMessage(response, 4) ?: continue
                if (readString(info, 1)?.trimStart('/') != fileId) continue
                val name = readString(info, 2)
                if (!name.isNullOrBlank()) return name
            }
            return null
        }

        private fun groupFileArgs() = JSONObject()
            .put("1", target.groupCode).put("2", target.appId).put("3", target.busId)

        private suspend fun sendRequest(cmd: String, commandId: Int, args: JSONObject): ByteArray? {
            if (tasks[fileId] !== this || !isActive()) return null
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
}
