package dev.flashdance.sync

import io.ktor.client.HttpClient

/** The system's own way to the network, with its certificates. Nothing is thrown for an answer's status. */
internal expect fun httpClient(): HttpClient

/** The server's certificate, and not the connection, was the reason. */
internal expect fun isAboutTrust(error: Throwable): Boolean
