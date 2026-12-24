package dev.flashdance.spike.sync

import kotlin.random.Random

class StorageFailure : Exception()

/**
 * The four-call storage of the plan's section 3.7, misbehaving the way real ones do: listings that
 * miss recent files, calls that fail, and uploads that arrive although the caller was told they failed.
 */
class Storage(
    private val random: Random,
) {
    private class Stored(
        val content: List<Change>,
        val at: Int,
    )

    private val files = sortedMapOf<String, Stored>()
    private var step = 0
    var reliable = false

    fun list(prefix: String): List<String> {
        step()
        val visibleBefore = if (reliable) step else step - random.nextInt(STALE_STEPS)
        return files.filter { it.key.startsWith(prefix) && it.value.at <= visibleBefore }.keys.toList()
    }

    fun get(name: String): List<Change>? {
        step()
        return files[name]?.content
    }

    /** Returns false when the name is taken; nothing is ever overwritten. */
    fun put(
        name: String,
        content: List<Change>,
    ): Boolean {
        step()
        if (name in files) return false
        files[name] = Stored(content, step)
        if (!reliable && random.nextInt(8) == 0) throw StorageFailure()
        return true
    }

    fun delete(name: String) {
        step()
        files -= name
    }

    private fun step() {
        step++
        if (!reliable && random.nextInt(8) == 0) throw StorageFailure()
    }

    private companion object {
        const val STALE_STEPS = 40
    }
}
