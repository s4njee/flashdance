package dev.flashdance.sync

/**
 * Where devices leave files for each other. Files are never modified, so the simplest storage works.
 * A listing may lag behind, and a call that failed may still have done its work: sync allows for both.
 */
interface SyncStorage {
    /** The names of all files whose name starts with [folder], which ends with a slash. */
    suspend fun list(folder: String): List<String>

    /** Null when there is no such file. */
    suspend fun get(name: String): ByteArray?

    /** False when the name is taken; the file there stays as it is. */
    suspend fun put(
        name: String,
        content: ByteArray,
    ): Boolean

    /** A file that is not there counts as deleted. */
    suspend fun delete(name: String)
}

/** Why the storage did not do as asked. */
enum class Trouble(
    /** Trying again later may help, and nobody has to do anything. */
    val passes: Boolean,
) {
    /** No network, no answer, or an answer that says to come back later. */
    OFFLINE(passes = true),

    /** The user name or the password is wrong, or no longer holds. */
    SIGNED_OUT(passes = false),

    /** Signed in, but not allowed to write there. */
    FORBIDDEN(passes = false),

    FULL(passes = false),

    /** What answers cannot prove that it is the server it says it is. */
    UNTRUSTED(passes = false),

    /** There is something at the address, but no storage. */
    NOT_STORAGE(passes = false),
}

class StorageTrouble(
    val trouble: Trouble,
    cause: Throwable? = null,
) : Exception(trouble.name, cause)
