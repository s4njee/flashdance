package dev.flashdance.io

import dev.flashdance.core.Sm2
import dev.flashdance.core.TestClock
import dev.flashdance.core.countingIds
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.FileSystem
import kotlin.random.Random

/** Files and database of the platform the tests run on. */
expect fun testPlatform(): DataPlatform

/** Several devices, each with a collection of its own, and a folder to pass files through. */
class TestDevices {
    val clock = TestClock()
    val system = FileSystem.SYSTEM
    val root = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "flashdance-io-${Random.nextLong().toULong()}"
    private val open = mutableListOf<FlashdanceCollection>()

    /** The first device's, for all of them. */
    val media get() = files(1).media

    fun files(number: Int) =
        CollectionFiles(
            testPlatform(),
            DataFolder(root / "device-$number"),
            clock,
            countingIds(number * 1_000_000L),
            { number.toLong() },
        ) { Sm2(it, fuzz = false) }

    suspend fun device(number: Int): FlashdanceCollection = files(number).open().value().also { open += it }

    suspend fun clean() {
        open.forEach { it.close() }
        system.deleteRecursively(root)
    }
}

/** In real time: the database works on threads of its own. */
fun devicesTest(block: suspend TestDevices.() -> Unit) =
    runTest {
        withContext(Dispatchers.Default) {
            val devices = TestDevices()
            devices.system.createDirectories(devices.root)
            try {
                devices.block()
            } finally {
                devices.clean()
            }
        }
    }

fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("Not a success: $this")).value
