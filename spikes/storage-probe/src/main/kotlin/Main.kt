package dev.flashdance.spike.storage

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.basicAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.time.measureTime

/** The plan's four storage calls over WebDAV, with Ktor as the app will use it. */
class WebDav(
    private val http: HttpClient,
    private val base: String,
    private val user: String,
    private val password: String,
) {
    suspend fun list(folder: String): List<String> {
        val answer =
            call("PROPFIND", folder) {
                header("Depth", "1")
                header("Content-Type", "application/xml")
                setBody(
                    """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><getcontentlength/></prop></propfind>""",
                )
            }
        if (answer.status.value == 404) return emptyList()
        check(answer.status.value == 207) { "PROPFIND ${answer.status}" }
        // Prefixes differ between servers (D:, d:, ns0:), so match the local name only.
        return Regex("<(?:\\w+:)?href>([^<]+)</")
            .findAll(answer.bodyAsText())
            .map {
                it.groupValues[1]
            }.drop(1)
            .toList()
    }

    suspend fun get(name: String): ByteArray? =
        call("GET", name).let {
            if (it.status.value ==
                404
            ) {
                null
            } else {
                it.bodyAsBytes()
            }
        }

    /** False when the name is taken. */
    suspend fun put(
        name: String,
        bytes: ByteArray,
    ): Boolean {
        val answer =
            call("PUT", name) {
                header("If-None-Match", "*")
                setBody(bytes)
            }
        return when (answer.status.value) {
            in 200..299 -> true
            412 -> false
            else -> error("PUT ${answer.status}")
        }
    }

    suspend fun delete(name: String) = call("DELETE", name).status.value

    suspend fun makeFolder(name: String) = call("MKCOL", name).status.value

    private suspend fun call(
        method: String,
        path: String,
        more: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse =
        http.request("$base/$path") {
            this.method = HttpMethod(method)
            basicAuth(user, password)
            more()
        }
}

fun main(args: Array<String>) =
    runBlocking {
        val dav = WebDav(HttpClient(OkHttp), args[0], args[1], args[2])
        println("make folder: ${dav.makeFolder("changes")}, again: ${dav.makeFolder("changes")}")
        println("list of an empty folder: ${dav.list("changes")}, of a missing one: ${dav.list("nothing")}")
        val batch = Random(1).nextBytes(200_000)
        println(
            "put: ${dav.put(
                "changes/000001.rcz",
                batch,
            )}, same name again: ${dav.put("changes/000001.rcz", Random(2).nextBytes(10))}",
        )
        println(
            "first content kept: ${dav.get(
                "changes/000001.rcz",
            ).contentEquals(batch)}; missing file: ${dav.get("changes/none")}",
        )
        val winners =
            (1..20)
                .map {
                    async { dav.put("changes/race.rcz", byteArrayOf(it.toByte())) }
                }.awaitAll()
                .count { it }
        println("20 at once to one name: $winners accepted")
        val upload =
            measureTime { (2..200).forEach { dav.put("changes/%06d.rcz".format(it), byteArrayOf(1)) } }
        println("199 small uploads one after another: $upload; list then shows ${dav.list("changes").size}")
        println("delete: ${dav.delete("changes/000001.rcz")}, again: ${dav.delete("changes/000001.rcz")}")
    }
