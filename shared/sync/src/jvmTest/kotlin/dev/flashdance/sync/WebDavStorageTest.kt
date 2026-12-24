package dev.flashdance.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Against a small server that does what the standard asks, and what servers do wrong. */
class WebDavStorageTest {
    private val files = ConcurrentHashMap<String, ByteArray>()
    private val folders = ConcurrentHashMap.newKeySet<String>().apply { add("/dav") }

    /** Answers every request with this status instead. */
    private var status: Int? = null
    private var replacesFiles = false

    /** How the server writes the way to a file. */
    private var href: (String) -> String = { it }

    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { it.use(::answer) }
            start()
        }
    private val address = "http://127.0.0.1:${server.address.port}/dav"
    private val storage = WebDavStorage(address, "me", "käse")

    @AfterTest
    fun stop() = server.stop(0)

    private fun answer(exchange: HttpExchange) {
        val content = exchange.requestBody.readBytes()
        val path = exchange.requestURI.path.trimEnd('/')
        val signIn = "Basic " + Base64.getEncoder().encodeToString("me:käse".encodeToByteArray())
        val isKnown = exchange.requestHeaders.getFirst("Authorization") == signIn
        val answer =
            when {
                !isKnown -> 401 to null
                // As Apache does.
                path in folders && !exchange.requestURI.path.endsWith('/') -> 301 to null
                status != null -> status!! to null
                else ->
                    answer(
                        exchange.requestMethod,
                        path,
                        content,
                        exchange.requestHeaders.getFirst("If-None-Match"),
                    )
            }
        val body = answer.second
        exchange.sendResponseHeaders(answer.first, body?.size?.toLong() ?: -1)
        body?.let { exchange.responseBody.write(it) }
    }

    private fun answer(
        method: String,
        path: String,
        content: ByteArray,
        ifNoneMatch: String?,
    ): Pair<Int, ByteArray?> =
        when (method) {
            "GET" -> files[path]?.let { 200 to it } ?: (404 to null)
            "PUT" ->
                when {
                    path.substringBeforeLast('/') !in folders -> 409 to null
                    ifNoneMatch == "*" && files.containsKey(path) && !replacesFiles -> 412 to null
                    else -> 201.also { files[path] = content } to null
                }
            "MKCOL" ->
                when {
                    path in folders -> 405 to null
                    path.substringBeforeLast('/') !in folders -> 409 to null
                    else -> 201.also { folders += path } to null
                }
            "DELETE" -> (if (files.remove(path) != null) 204 else 404) to null
            "PROPFIND" -> if (path in folders) 207 to listing(path).encodeToByteArray() else 404 to null
            else -> 501 to null
        }

    private fun listing(folder: String): String {
        fun entry(
            path: String,
            type: String,
        ) = "<D:response>\n<D:href>${href(path)}</D:href><D:propstat><D:prop>" +
            "<lp1:resourcetype>$type</lp1:resourcetype></D:prop></D:propstat></D:response>"

        fun isIn(path: String) = path.substringBeforeLast('/') == folder
        return "<?xml version=\"1.0\"?><D:multistatus xmlns:D=\"DAV:\">" +
            entry("$folder/", "<D:collection/>") +
            files.keys.filter(::isIn).joinToString("") { entry(it, "") } +
            folders.filter(::isIn).joinToString("") { entry("$it/", "<D:collection/>") } +
            "</D:multistatus>"
    }

    private fun trouble(block: suspend () -> Unit): Trouble =
        assertFailsWith<StorageTrouble> { runBlocking { block() } }.trouble

    @Test
    fun theFourCalls() =
        runBlocking {
            storage.check()
            assertEquals(emptyList(), storage.list("recto/"))
            assertTrue(storage.put("recto/a/changes/1/00000001.rcz", byteArrayOf(1)))
            assertFalse(storage.put("recto/a/changes/1/00000001.rcz", byteArrayOf(2)))
            assertTrue(storage.put("recto/a/format.json", byteArrayOf(3)))
            assertContentEquals(byteArrayOf(1), storage.get("recto/a/changes/1/00000001.rcz"))
            assertNull(storage.get("recto/a/none"))
            val all = listOf("recto/a/changes/1/00000001.rcz", "recto/a/format.json")
            assertEquals(all, storage.list("recto/").sorted())
            assertEquals(all.take(1), storage.list("recto/a/changes/"))
            storage.delete("recto/a/format.json")
            storage.delete("recto/a/format.json")
            assertEquals(all.take(1), storage.list("recto/a/"))
        }

    @Test
    fun serversWriteTheWayToAFileInManyWays() =
        runBlocking {
            assertTrue(storage.put("recto/a/x.json", byteArrayOf(1)))
            val ways =
                listOf<(String) -> String>(
                    { "https://cloud.example$it" },
                    { it.replace("x.json", "%78.json") },
                    { "/behind/a/proxy$it" },
                )
            ways.forEach {
                href = it
                assertEquals(listOf("recto/a/x.json"), storage.list("recto/"))
            }
        }

    @Test
    fun whatGoesWrongIsNamed() {
        val statuses =
            mapOf(
                401 to Trouble.SIGNED_OUT,
                403 to Trouble.FORBIDDEN,
                507 to Trouble.FULL,
                503 to Trouble.OFFLINE,
                429 to Trouble.OFFLINE,
                301 to Trouble.NOT_STORAGE,
                501 to Trouble.NOT_STORAGE,
            )
        statuses.forEach { (code, trouble) ->
            status = code
            assertEquals(trouble, trouble { storage.list("recto/") }, "list, $code")
            assertEquals(trouble, trouble { storage.put("recto/x", byteArrayOf()) }, "put, $code")
            assertEquals(trouble, trouble { storage.get("recto/x") }, "get, $code")
            assertEquals(trouble, trouble { storage.delete("recto/x") }, "delete, $code")
        }
        status = null
        assertEquals(Trouble.SIGNED_OUT, trouble { WebDavStorage(address, "me", "wrong").check() })
        val nobody = ServerSocket(0).use { it.localPort }
        val away = WebDavStorage("http://127.0.0.1:$nobody", "me", "käse")
        assertEquals(Trouble.OFFLINE, trouble { away.list("recto/") })
        // A page for people, as of a wrong address.
        status = 200
        assertEquals(Trouble.NOT_STORAGE, trouble { storage.check() })
    }

    @Test
    fun aServerThatReplacesFilesWillNotDo() {
        replacesFiles = true
        assertEquals(Trouble.NOT_STORAGE, trouble { storage.check() })
        assertEquals(emptyMap(), files.toMap(), "the trial is cleared away")
    }

    @Test
    fun addressesThatCanBeUsed() {
        assertEquals("https://a.example/dav", WebDavStorage.address(" a.example/dav/ "))
        assertEquals("https://a.example:8443", WebDavStorage.address("https://a.example:8443"))
        assertEquals("http://localhost:8080/x", WebDavStorage.address("http://localhost:8080/x"))
        val refused =
            listOf(
                "",
                "http://a.example",
                "http://localhost.example",
                "ftp://a.example",
                "https://me:pw@a.example",
                "a b",
            )
        refused.forEach { assertNull(WebDavStorage.address(it), it) }
    }
}
