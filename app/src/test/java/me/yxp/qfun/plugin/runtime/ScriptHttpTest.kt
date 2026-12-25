package me.yxp.qfun.plugin.runtime

import bsh.Interpreter
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ScriptHttpTest {
    @get:Rule val temp = TemporaryFolder()

    private fun withServer(test: (HttpServer, Interpreter, ScriptRuntime, LinkedBlockingQueue<Any>) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val replies = LinkedBlockingQueue<Any>()
        val i = Interpreter()
        val api = ScriptRuntime(i, temp.root, { replies.add(it) }, Dispatchers.Unconfined)
        try {
            i.set("qfun", api)
            i.set("replies", replies)
            i.set("base", "http://127.0.0.1:${server.address.port}")
            i.eval("void done(Object response,String id) { replies.add(response); }")
            server.start()
            test(server, i, api, replies)
        } finally {
            api.close()
            server.stop(0)
        }
    }

    private fun LinkedBlockingQueue<Any>.reply(): ScriptHttp.Response {
        val value = poll(5, TimeUnit.SECONDS)
        if (value is Throwable) throw value
        return requireNotNull(value as? ScriptHttp.Response)
    }

    @Test
    fun beanShellPostsJsonAndFormWithSnapshotsAndReceivesStatus() = withServer { server, i, api, replies ->
        server.createContext("/echo") { request ->
            val content = request.requestBody.readBytes()
            request.responseHeaders.add("Retry-After", "3")
            val status = if (request.requestHeaders.getFirst("X-Test") == "before") 201 else 429
            request.sendResponseHeaders(status, content.size.toLong())
            request.responseBody.use { it.write(content) }
        }
        i.eval("""
            Map values = new LinkedHashMap();
            values.put("msg","半角 & 空格");
            Map headers = new LinkedHashMap();
            headers.put("X-Test","before");
            qfun.http.postJson("save",base + "/echo",values,"done",headers);
            values.put("msg","changed");
            headers.put("X-Test","after");
        """.trimIndent())
        assertTrue(replies.isEmpty())
        api.start()
        val response = replies.reply()
        assertEquals(201, response.code)
        assertTrue(response.ok())
        assertEquals(mapOf("msg" to "半角 & 空格"), response.json())
        assertNull(response.error)
        i.eval("""values.put("msg","a & b"); qfun.http.postForm("post",base + "/echo",values,"done");""")
        val error = replies.reply()
        assertFalse(error.ok())
        assertEquals(429, error.code)
        assertEquals(3, error.retryAfterSeconds)
        assertEquals("msg=a+%26+b", error.body)
    }

    @Test
    fun replacementsAndCancelledTasksNeverDeliverOldResponses() = withServer { server, i, api, replies ->
        val requests = AtomicInteger()
        server.createContext("/redirect") { request ->
            requests.incrementAndGet()
            request.responseHeaders.add("Location", "/again")
            request.sendResponseHeaders(302, -1)
            request.close()
        }
        server.createContext("/again") { request ->
            requests.incrementAndGet()
            request.sendResponseHeaders(204, -1)
            request.close()
        }
        i.eval("""
            qfun.http.get("same",base + "/again","done");
            qfun.http.get("same",base + "/redirect","done");
            qfun.http.get("other",base + "/again","done");
            qfun.tasks.cancel("other");
        """.trimIndent())
        api.start()
        assertEquals(302, replies.reply().code)
        assertEquals(1, requests.get())
        assertTrue(replies.isEmpty())
    }

    @Test
    fun unloadDuringRequestDropsCompletionAndDoesNotBlockOtherTasks() = withServer { server, i, api, replies ->
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        server.createContext("/slow") { request ->
            try {
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                request.sendResponseHeaders(204, -1)
                request.close()
            } finally {
                finished.countDown()
            }
        }
        i.eval("""void tick(){replies.add("tick");} qfun.http.get("slow",base+"/slow","done");""")
        api.start()
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            api.tasks.run("tick", "tick")
            assertEquals("tick", replies.poll(3, TimeUnit.SECONDS))
            api.close()
        } finally {
            release.countDown()
        }
        assertTrue(finished.await(5, TimeUnit.SECONDS))
        assertNull(replies.poll(150, TimeUnit.MILLISECONDS))
        assertTrue(api.tasks.names().isEmpty())
    }

    @Test
    fun rejectsMalformedRequestsAndLimitsChunkedBodies() = withServer { server, i, api, replies ->
        val url = i.get("base").toString()
        assertThrows(IllegalArgumentException::class.java) { api.http.get("x", "file:///notes", "done") }
        assertThrows(IllegalArgumentException::class.java) {
            api.http.get("x", url, "done", mapOf("X-Test" to "test\r\nnext"))
        }
        server.createContext("/large") { request ->
            request.sendResponseHeaders(200, 0)
            request.responseBody.use { it.write(ByteArray(2 * 1024 * 1024 + 1)) }
        }
        api.start()
        api.http.get("bounded", "$url/large", "done")
        val response = replies.reply()
        assertEquals(0, response.code)
        assertEquals("", response.body)
        assertNotNull(response.error)
    }

    @Test
    fun jsonCodecHandlesNullsArraysAndScalars() {
        val values = mapOf("list" to listOf(7, null, true, "反斜杠\\", 3.25), "other" to null)
        assertEquals(values, ScriptJson.parse(ScriptJson.stringify(values)))
        assertNull(ScriptJson.parse(ScriptJson.stringify(null)))
        assertEquals("行\n二", ScriptJson.parse(ScriptJson.stringify("行\n二")))
        assertThrows(IllegalArgumentException::class.java) { ScriptJson.parse("{} trailing") }
    }
}
