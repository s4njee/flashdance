package dev.flashdance.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

internal actual fun httpClient(): HttpClient = HttpClient(OkHttp) { sync() }

internal actual fun isAboutTrust(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.any {
        it is SSLPeerUnverifiedException || it is CertificateException || it is SSLHandshakeException
    }
