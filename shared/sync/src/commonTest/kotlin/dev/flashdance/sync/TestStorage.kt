package dev.flashdance.sync

import kotlin.random.Random

/**
 * Files in memory. Unless it is [reliable] it misbehaves the way real storage does: listings that miss
 * recent files, calls that fail, and uploads that arrive although the caller was told they failed.
 */
class TestStorage(
    private val random: Random = Random(0),
    var reliable: Boolean = true,
) : SyncStorage {
    private class Stored(
        val content: ByteArray,
        val at: Int,
    )

    private val files = mutableMapOf<String, Stored>()
    private var step = 0

    /** Fails the call with this number from now, and every one after it, as when the network goes. */
    var failsAfter: Int? = null

    val names: List<String> get() = files.keys.sorted()

    override suspend fun list(folder: String): List<String> {
        step()
        val visibleBefore = if (reliable) step else step - random.nextInt(STALE_STEPS)
        return files
            .filter {
                it.key.startsWith(
                    folder,
                ) &&
                    it.value.at <= visibleBefore
            }.keys
            .shuffled(random)
    }

    override suspend fun get(name: String): ByteArray? {
        step()
        return files[name]?.content
    }

    override suspend fun put(
        name: String,
        content: ByteArray,
    ): Boolean {
        step()
        if (name in files) return false
        files[name] = Stored(content, step)
        if (!reliable && random.nextInt(FAILS) == 0) throw StorageTrouble(Trouble.OFFLINE)
        return true
    }

    override suspend fun delete(name: String) {
        step()
        files -= name
    }

    /** What nobody does through the four calls. */
    fun overwrite(
        name: String,
        content: ByteArray,
    ) {
        files[name] = Stored(content, 0)
    }

    private fun step() {
        step++
        failsAfter = failsAfter?.minus(1)
        val isDown = failsAfter?.let { it < 0 } == true
        if (isDown || (!reliable && random.nextInt(FAILS) == 0)) throw StorageTrouble(Trouble.OFFLINE)
    }

    private companion object {
        const val STALE_STEPS = 60
        const val FAILS = 25
    }
}
