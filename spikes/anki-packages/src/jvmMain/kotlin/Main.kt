package dev.flashdance.spike.anki

import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.time.measureTimedValue

fun main(args: Array<String>) =
    args.forEach { name ->
        val scratch = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "flashdance-anki"
        val (found, time) = measureTimedValue { readAnkiPackage(FileSystem.SYSTEM, name.toPath(), scratch) }
        println(
            "$name: ${found.format}, ${found.notes} notes, ${found.cards} cards, ${found.reviews} reviews, $time",
        )
        println("  decks ${found.decks.values}; fields ${found.fieldNames.values}")
        found.sample.forEach { println("  $it") }
    }
