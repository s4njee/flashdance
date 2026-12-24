package dev.flashdance.sync

/** Where this device keeps a password: apart from the settings, and out of every backup. */
interface Secrets {
    /** Null when there is none, or it cannot be read any more. The person is then asked again. */
    suspend fun get(): String?

    suspend fun put(secret: String)

    suspend fun remove()
}
