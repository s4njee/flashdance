package dev.flashdance.sync

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.basicAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.URLParserException
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.CancellationException
import kotlin.random.Random

internal fun HttpClientConfig<*>.sync() {
    expectSuccess = false
    // An address that moved is one the person should know of; a password is not sent after it.
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_MS
        socketTimeoutMillis = SILENCE_MS
    }
}

private const val CONNECT_MS = 15_000L
private const val SILENCE_MS = 60_000L

/** The four calls over WebDAV, which file servers and most private clouds speak. */
class WebDavStorage internal constructor(
    private val http: HttpClient,
    address: String,
    private val user: String,
    private val password: String,
) : SyncStorage {
    constructor(address: String, user: String, password: String) :
        this(httpClient(), address, user, password)

    private val base = address.trimEnd('/') + "/"

    /**
     * Sees whether the address will do, before anything is kept there. Sync relies on a server not
     * replacing a file that is there, so that is tried too.
     */
    suspend fun check() {
        val probe = "${Names.ROOT}check-${Random.nextLong().toULong()}"
        list(Names.ROOT)
        val isFirst = put(probe, byteArrayOf(1))
        val isSecond = put(probe, byteArrayOf(2))
        val content = get(probe)
        delete(probe)
        if (!isFirst || isSecond || content?.contentEquals(byteArrayOf(1)) != true) {
            throw StorageTrouble(Trouble.NOT_STORAGE)
        }
    }

    /** Servers refuse to list folders within folders at once, so each is asked for. */
    override suspend fun list(folder: String): List<String> {
        val answer =
            call("PROPFIND", folder) {
                header("Depth", "1")
                header("Content-Type", "application/xml; charset=utf-8")
                setBody(ASKED)
            }
        if (answer.status.value == NOT_FOUND) return emptyList()
        if (answer.status.value != MULTI_STATUS) throw trouble(answer)
        val entries = entries(answer.bodyAsText())
        // The folder itself is among them. How a server writes the way to it may differ from ours.
        val own = entries.minOfOrNull { it.path.size } ?: throw StorageTrouble(Trouble.NOT_STORAGE)
        return entries.filter { it.path.size == own + 1 }.flatMap {
            val name = folder + it.path.last()
            if (it.isFolder) list("$name/") else listOf(name)
        }
    }

    private class Entry(
        val path: List<String>,
        val isFolder: Boolean,
    )

    /** Each server has its own prefixes for the names, so only what follows them is looked at. */
    private fun entries(answer: String): List<Entry> =
        RESPONSE
            .findAll(answer)
            .mapNotNull { response ->
                val href = HREF.find(response.value)?.groupValues?.get(1) ?: return@mapNotNull null
                val path =
                    href.trim().substringAfter("://").let {
                        if (it ==
                            href.trim()
                        ) {
                            it
                        } else {
                            it.dropHost()
                        }
                    }
                val names = path.split('/').filter { it.isNotEmpty() }.map { it.decodeURLPart() }
                Entry(names, isFolder = path.endsWith('/') || COLLECTION.containsMatchIn(response.value))
            }.toList()

    private fun String.dropHost() = "/" + substringAfter('/', "")

    override suspend fun get(name: String): ByteArray? {
        val answer = call("GET", name)
        return when (answer.status.value) {
            OK -> answer.bodyAsBytes()
            NOT_FOUND -> null
            else -> throw trouble(answer)
        }
    }

    override suspend fun put(
        name: String,
        content: ByteArray,
    ): Boolean {
        var answer = putOnce(name, content)
        if (answer.status.value == CONFLICT || answer.status.value == NOT_FOUND) {
            makeFolder(name.substringBeforeLast('/'))
            answer = putOnce(name, content)
        }
        return when (answer.status.value) {
            in SUCCESS -> true
            TAKEN -> false
            else -> throw trouble(answer)
        }
    }

    private suspend fun putOnce(
        name: String,
        content: ByteArray,
    ) = call("PUT", name) {
        header("If-None-Match", "*")
        setBody(content)
    }

    /** Makes [path], and the folders it is in where they are missing too. */
    private suspend fun makeFolder(path: String) {
        // Without the slash some servers answer with where the folder is, and not that it is there.
        var answer = call("MKCOL", "$path/")
        if (answer.status.value == CONFLICT && '/' in path) {
            makeFolder(path.substringBeforeLast('/'))
            answer = call("MKCOL", "$path/")
        }
        // The second says that it is there already, perhaps since another device made it just now.
        if (answer.status.value !in SUCCESS && answer.status.value != NOT_ALLOWED) throw trouble(answer)
    }

    override suspend fun delete(name: String) {
        val answer = call("DELETE", name)
        if (answer.status.value !in SUCCESS && answer.status.value != NOT_FOUND) throw trouble(answer)
    }

    private suspend fun call(
        method: String,
        name: String,
        more: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse =
        try {
            http.request(base + name) {
                this.method = HttpMethod(method)
                basicAuth(user, password)
                more()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            throw StorageTrouble(if (isAboutTrust(e)) Trouble.UNTRUSTED else Trouble.OFFLINE, e)
        }

    private fun trouble(answer: HttpResponse) =
        StorageTrouble(
            when (answer.status.value) {
                UNAUTHORIZED -> Trouble.SIGNED_OUT
                FORBIDDEN -> Trouble.FORBIDDEN
                TOO_LARGE, NO_ROOM -> Trouble.FULL
                TIMEOUT, LOCKED, TOO_EARLY, TOO_MANY -> Trouble.OFFLINE
                in SERVER_ERRORS ->
                    if (answer.status.value ==
                        NOT_KNOWN
                    ) {
                        Trouble.NOT_STORAGE
                    } else {
                        Trouble.OFFLINE
                    }
                else -> Trouble.NOT_STORAGE
            },
        )

    companion object {
        private const val ASKED =
            """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><resourcetype/></prop></propfind>"""
        private val RESPONSE = Regex("<(?:[\\w-]+:)?response[\\s>][\\s\\S]*?</(?:[\\w-]+:)?response>")
        private val HREF = Regex("<(?:[\\w-]+:)?href[^>]*>([^<]+)</")
        private val COLLECTION = Regex("<(?:[\\w-]+:)?collection[\\s/>]")

        private const val OK = 200
        private const val MULTI_STATUS = 207
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
        private const val NOT_FOUND = 404
        private const val NOT_ALLOWED = 405
        private const val TIMEOUT = 408
        private const val CONFLICT = 409
        private const val TAKEN = 412
        private const val TOO_LARGE = 413
        private const val LOCKED = 423
        private const val TOO_EARLY = 425
        private const val TOO_MANY = 429
        private const val NOT_KNOWN = 501
        private const val NO_ROOM = 507
        private val SUCCESS = 200..299
        private val SERVER_ERRORS = 500..599

        /**
         * The address as it is used: with https unless it says otherwise, and without a slash at the end.
         * Null when it is none, or would send the password for anyone to read; only this very device may be
         * reached without a certificate.
         */
        fun address(typed: String): String? {
            val text = typed.trim().trimEnd('/')
            if (text.isEmpty() || text.any { it.isWhitespace() }) return null
            val whole = if ("://" in text) text else "https://$text"
            val url =
                try {
                    Url(whole)
                } catch (_: URLParserException) {
                    return null
                }
            val isHere = url.host in listOf("localhost", "127.0.0.1")
            val isSafe = url.protocol.name == "https" || (url.protocol.name == "http" && isHere)
            return whole.takeIf {
                isSafe &&
                    url.host.isNotEmpty() &&
                    url.user == null &&
                    '?' !in it &&
                    '#' !in it
            }
        }
    }
}
