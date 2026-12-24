package dev.flashdance.sync

import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

/** The simulation, on all processors: a few thousand runs in `check`, or as many as -Psimulations says. */
class ManyRunsTest {
    @Test
    fun devicesAgreeAndNothingIsLost() {
        val runs = System.getProperty("flashdance.simulations").toLong()
        val next = AtomicLong(1)
        val problems = java.util.concurrent.ConcurrentSkipListMap<Long, String>()
        val lostOld = AtomicLong()
        val started = System.nanoTime()
        List(Runtime.getRuntime().availableProcessors() * 3 / 4) {
            thread {
                while (problems.size < ENOUGH) {
                    val seed = next.getAndIncrement()
                    if (seed > runs) break
                    val problem =
                        try {
                            Simulation(seed).let {
                                val found = runBlocking { it.run() }
                                if (it.hasLostOld) lostOld.incrementAndGet()
                                found
                            }
                        } catch (
                            @Suppress("TooGenericExceptionCaught") e: Exception,
                        ) {
                            e.stackTraceToString()
                        }
                    problem?.let { problems[seed] = it.take(LONG) }
                }
            }
        }.forEach { it.join() }
        println(
            "${minOf(
                next.get() - 1,
                runs,
            )} runs in ${(System.nanoTime() - started) / 1_000_000_000} s, $lostOld lost an old file",
        )
        assertEquals("", problems.entries.joinToString("\n") { "seed ${it.key}: ${it.value}" })
    }

    private companion object {
        const val ENOUGH = 10
        const val LONG = 900
    }
}
