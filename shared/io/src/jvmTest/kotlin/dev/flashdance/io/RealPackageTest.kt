package dev.flashdance.io

import dev.flashdance.data.BrowseQuery
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.time.measureTimedValue

/**
 * Imports a package from anywhere on this computer and prints what came of it, for a look at a real deck:
 * `./gradlew :shared:io:jvmTest --tests "*RealPackageTest*" -Papkg=/path/to/deck.apkg`. It does nothing
 * without one.
 */
class RealPackageTest {
    @Test
    fun looksAtAPackage() {
        val file = System.getProperty("flashdance.apkg")?.ifEmpty { null }?.toPath() ?: return
        devicesTest {
            val collection = device(1)
            val import = AnkiImport(system, root / "scratch", files(1).media, clock)
            val first = assertIs<ImportOutcome.Done<AnkiReport>>(import.look(file, collection)).value
            val sides =
                first.sameSides.mapNotNull { same -> same.suggested?.let { same.kind to it } }.toMap()
            val (outcome, time) = measureTimedValue { import.import(file, collection, sides = sides) }
            println("$outcome in $time")
            val (_, lookTime) = measureTimedValue { import.look(file, collection) }
            println("Looked again in $lookTime")
            val used = collection.synced.look { media() }
            println(
                "${used.size} files, ${used.sumOf { it.bytes.toLong() }} bytes, ${used.count {
                    !files(
                        1,
                    ).media.has(it)
                }} missing",
            )
            assertIs<ImportOutcome.Done<AnkiReport>>(outcome)
            val rows = collection.browse(BrowseQuery()).value()
            rows.page(0, rows.size).value().groupBy { it.deckName }.forEach { (deck, cards) ->
                println("== $deck: ${cards.size}")
                listOf(0, cards.size / 2, cards.size - 1).distinct().map { cards[it].note }.forEach(::println)
            }
        }
    }
}
