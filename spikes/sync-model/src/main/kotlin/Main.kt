package dev.flashdance.spike.sync

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random

/** Null when all is well, else what went wrong. */
fun simulate(
    seed: Long,
    rules: Rules,
): String? {
    val random = Random(seed)
    val count = random.nextInt(2, 5)
    val world = World(count)
    val storage = Storage(random)
    val devices =
        List(count) { Device(it, random.nextLong(-HOUR, HOUR), rules, storage, random, world) }
    repeat(random.nextInt(20, 160)) {
        world.ms += random.nextLong(0, HOUR / 4)
        val device = devices.random(random)
        when (random.nextInt(40)) {
            in 0..8 -> device.sync()
            9 -> device.backUp()
            10 -> device.restore()
            11 -> device.crash()
            else -> device.act()
        }
    }
    // Everyone gets a good connection for long enough.
    storage.reliable = true
    repeat(2) { devices.forEach(Device::sync) }

    val views = devices.map { it.collection.view() }
    if (views.toSet().size > 1) return "devices disagree"
    val collection = devices.first().collection
    val live =
        collection.reviews.values
            .filter { !it.undone }
            .map { it.id }
            .toSet()
    if (!live.containsAll(world.given)) return "a review is missing"
    collection.reviews.values.groupBy { it.card }.forEach { (card, reviews) ->
        val latest = reviews.filter { !it.undone }.maxByOrNull { it.at }
        if (collection.interval(card) !=
            (latest?.intervalAfter ?: 0)
        ) {
            return "a schedule ignores the latest review"
        }
    }
    val cards = (collection.reviews.values.map { it.card } + collection.flags.keys).toSet()
    if (cards.map { it.substringBefore('@') }.toSet().size != cards.size) return "a card exists twice"
    if (collection.notes.values.any {
            !it.deleted && it.deck !in collection.liveDecks()
        }
    ) {
        return "a note has no deck"
    }
    if (collection.liveDecks().any { d ->
            collection.parentOf(d)?.let(collection::parentOf) != null
        }
    ) {
        return "decks nest too deep"
    }
    return null
}

private const val HOUR = 3_600_000L

fun main(args: Array<String>) {
    val runs = args.firstOrNull()?.toLong() ?: 1_000_000
    val all = Rules()
    val designs =
        listOf(
            "settled rules" to all,
            "schedule merged on its own (plan, first draft)" to all.copy(scheduleFromLog = false),
            "random card ids (plan, first draft)" to all.copy(cardIsNoteAndPlace = false),
            "batch content not fixed before upload" to all.copy(outbox = false),
            "applied kept as \"up to batch n\"" to all.copy(rememberEachBatch = false),
            "same device id after a restore" to all.copy(newIdAfterRestore = false),
            "last to arrive wins" to all.copy(laterStampWins = false),
        )
    val threads = Runtime.getRuntime().availableProcessors() / 2
    val pool = Executors.newFixedThreadPool(threads)
    designs.forEachIndexed { index, (name, rules) ->
        val total = if (index == 0) runs else runs / 50
        val started = System.nanoTime()
        val results =
            (0 until threads)
                .map { t ->
                    pool.submit(
                        Callable {
                            val found = HashMap<String, Pair<Int, Long>>()
                            for (seed in t.toLong() until total step threads.toLong()) {
                                val problem = simulate(seed, rules) ?: continue
                                val (n, first) = found[problem] ?: (0 to seed)
                                found[problem] = n + 1 to minOf(first, seed)
                            }
                            found
                        },
                    )
                }.map { it.get() }
        val problems =
            results
                .flatMap { it.entries }
                .groupBy({ it.key }, { it.value })
                .map { (what, n) -> "$what: ${n.sumOf { it.first }} (first seed ${n.minOf { it.second }})" }
        val seconds = (System.nanoTime() - started) / 1_000_000_000
        println("$name | $total runs, $seconds s | ${problems.joinToString("; ").ifEmpty { "no problem" }}")
    }
    pool.shutdown()
}
