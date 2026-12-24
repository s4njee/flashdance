package dev.flashdance.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorSecureConnectionFailed
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted

internal actual fun httpClient(): HttpClient = HttpClient(Darwin) { sync() }

private val untrusted =
    setOf(
        NSURLErrorSecureConnectionFailed,
        NSURLErrorServerCertificateHasBadDate,
        NSURLErrorServerCertificateUntrusted,
        NSURLErrorServerCertificateHasUnknownRoot,
        NSURLErrorServerCertificateNotYetValid,
    )

internal actual fun isAboutTrust(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
        .filterIsInstance<DarwinHttpRequestException>()
        .any { it.origin.code in untrusted }
