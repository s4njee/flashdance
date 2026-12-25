package dev.flashdance.sync

import dev.flashdance.core.Change
import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.Grade
import dev.flashdance.core.Media
import dev.flashdance.core.MediaSide
import dev.flashdance.core.MediaType
import dev.flashdance.core.NoteContent
import dev.flashdance.core.NoteKind
import dev.flashdance.core.StudyScope
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.desktop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZoneContext
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

/**
 * Two weeks on three devices that share a real server (S11.13): real files and databases, each sitting in a
 * process of its own, days without a network, clocks that are wrong or jump, and processes killed at any
 * moment. In the end every device has the same, and every answer that a device had confirmed.
 *
 * `./gradlew :shared:sync:jvmTest --tests "*SoakTest*" -Pwebdav=<address>,<user>,<password> -Psoak=<seed>`,
 * with an empty folder as the address.
 */
class SoakTest {
    private val server = System.getProperty("flashdance.webdav")
    private val seed = System.getProperty("flashdance.soak").toLongOrNull()
    private val root = createTempDirectory("flashdance-soak").toFile()
    private val start = Instant.parse("2027-03-08T06:00:00Z")

    private inner class Device(
        val name: String,
    ) {
        val folder = root.resolve(name).apply { mkdirs() }
        val out = root.resolve("$name.txt")

        /** How wrong its clock is. */
        var error = Duration.ZERO

        fun process(
            now: Instant,
            seed: Long,
            what: String,
        ): Process =
            ProcessBuilder(
                File(System.getProperty("java.home"), "bin/java").path,
                "-XX:TieredStopAtLevel=1",
                "-cp",
                System.getProperty("java.class.path"),
                "dev.flashdance.sync.SoakTestKt",
                folder.path,
                name,
                (now + error).toString(),
                "$seed",
                what,
            ).apply { environment()["FLASHDANCE_SOAK_SERVER"] = server }
                .redirectOutput(ProcessBuilder.Redirect.appendTo(out))
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start()
    }

    @Test
    fun twoWeeksLoseNothing() {
        assumeTrue("no server or seed given", server.split(',').size == 3 && seed != null)
        val random = Random(seed!!)
        val devices = listOf("Phone", "Tablet", "Desktop").map { Device(it) }
        var kills = 0
        var offline = 0

        fun sit(
            device: Device,
            at: Instant,
            what: String,
            kill: Boolean = false,
        ) {
            val process = device.process(at, random.nextLong(), what)
            if (kill) {
                Thread.sleep(random.nextLong(600, 2_600))
                if (process.isAlive) kills++
                process.destroyForcibly().waitFor(10, TimeUnit.SECONDS)
            } else {
                assertTrue(process.waitFor(5, TimeUnit.MINUTES), "${device.name} at $at hangs")
                assertEquals(0, process.exitValue(), "${device.name} at $at")
            }
        }
        devices.forEach { sit(it, start, "join") }
        repeat(DAYS) { day ->
            devices.shuffled(random).forEach { device ->
                if (random.nextInt(4) == 0) {
                    device.error = random.nextLong(-26 * 60, 26 * 60).minutes
                } else if (random.nextInt(2) == 0) {
                    device.error = random.nextLong(-90, 90).seconds
                }
                repeat(random.nextInt(0, 3)) { sitting ->
                    val at = start + day.days + (sitting * 5 + random.nextInt(4)).hours
                    val isOffline = random.nextInt(4) == 0
                    if (isOffline) offline++
                    sit(device, at, if (isOffline) "offline" else "online", kill = random.nextInt(3) == 0)
                }
            }
            println("Day ${day + 1}: $kills killed, $offline without a network")
        }
        // Two at the same moment, and then all in turn, with the right time.
        val end = start + (DAYS + 2).days
        devices.forEach { it.error = Duration.ZERO }
        val both = devices.take(2).map { it.process(end, random.nextLong(), "online") }
        both.forEach { assertTrue(it.waitFor(5, TimeUnit.MINUTES) && it.exitValue() == 0) }
        repeat(2) { round -> devices.forEach { sit(it, end + (round + 1).hours, "sync") } }

        val seen = runBlocking { devices.map { device -> async { look(device.folder) } }.awaitAll() }
        val (first) = seen
        seen.zip(devices).forEach { (it, device) ->
            assertEquals(first.changes, it.changes, "${device.name} has other rows")
            assertEquals(first.cards, it.cards, "${device.name} shows other cards")
            assertEquals(0, it.missingFiles, "${device.name} misses sounds")
        }
        // A review that sync brings in at that very moment is written down by the device that gets it too.
        val lines = devices.flatMap { it.out.readLines() }.filter { it.startsWith("A ") }
        val confirmed = lines.toSet()
        val kept = first.changes.filterIsInstance<Change.OfReview>().filter { it.review.grade != null }
        val tooMany = kept.size - confirmed.size
        println(
            "${first.cards.size} cards, ${kept.size} answers, ${confirmed.size} of them confirmed " +
                "(${lines.size} lines), ${first.files} sounds, $kills killed, $offline without a network",
        )
        assertTrue(
            kept
                .map {
                    it.review.id.toString()
                }.containsAll(confirmed.map { it.drop(2) }),
            "an answer is lost",
        )
        // One that was saved just before its process was killed, and not said.
        assertTrue(tooMany <= kills, "$tooMany answers that nobody gave")
        root.deleteRecursively()
    }

    private class Seen(
        val changes: Set<Change>,
        val cards: Set<Any>,
        val files: Int,
        val missingFiles: Int,
    )

    private suspend fun look(folder: File): Seen {
        val files = CollectionFiles(DataPlatform.desktop(), DataFolder(folder.toOkioPath()))
        val collection = files.open().value()
        val changes = HashSet<Change>()
        collection.reading { everything { changes += it } }.value()
        val found = collection.browse(BrowseQuery()).value()
        val cards = found.page(0, found.size).value().toSet()
        val media = collection.synced.look { media() }
        collection.close()
        return Seen(changes, cards, media.size, media.count { !files.media.has(it) })
    }

    private companion object {
        const val DAYS = 14
    }
}

private fun <T> Outcome<T>.value(): T = (this as? Outcome.Success ?: error("Not a success: $this")).value

/** One sitting of a person with one device. */
fun main(args: Array<String>): Unit =
    runBlocking {
        val (folder, name, now, seed, what) = args
        val (address, user, password) = System.getenv("FLASHDANCE_SOAK_SERVER").split(',')
        val random = Random(seed.toLong())
        val clock =
            object : Clock {
                val began = TimeSource.Monotonic.markNow()

                // Its minutes go by quickly, so that learning cards come back.
                override fun now() = Instant.parse(now) + began.elapsedNow() * 60

                override fun zone() =
                    TimeZoneContext.System.get(
                        if (random.nextInt(8) ==
                            0
                        ) {
                            "Asia/Tokyo"
                        } else {
                            "Europe/Berlin"
                        },
                    )
            }
        val data = DataFolder(folder.toPath())
        val files = CollectionFiles(DataPlatform.desktop(), data, clock)
        val collection = files.open().value()
        val secrets =
            object : Secrets {
                override suspend fun get() = password

                override suspend fun put(secret: String) = Unit

                override suspend fun remove() = Unit
            }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val quick = Syncing.Timing(afterChange = 1.seconds, firstRetry = 1.seconds, lastRetry = 2.seconds)
        val syncing =
            Syncing(
                collection,
                files,
                DeviceSettings(data),
                secrets,
                "Test",
                scope,
                clock,
                quick,
            ) { at, who, word ->
                WebDavStorage(if (what == "offline") NOWHERE else at, who, word)
            }
        if (what == "join") {
            studyAndChange(collection, files, clock, random, answers = 0)
            val connected = syncing.connect(address, user, password)
            check(connected is Connecting.Done) { "$connected" }
            check(syncing.begin(connected.connection, name, Joining.MERGE) == null)
        } else {
            syncing.place.first { it != null }
        }
        when (what) {
            "sync" -> repeat(2) { check(syncing.pass()) { "${syncing.problem.value}" } }
            else -> {
                syncing.soon()
                repeat(3) {
                    studyAndChange(collection, files, clock, random, answers = random.nextInt(8))
                    delay(random.nextLong(400))
                }
                if (random.nextInt(3) > 0) syncing.pass()
            }
        }
        Runtime.getRuntime().halt(0)
    }

private const val NOWHERE = "http://localhost:9/"

private suspend fun studyAndChange(
    collection: FlashdanceCollection,
    files: CollectionFiles,
    clock: Clock,
    random: Random,
    answers: Int,
) {
    repeat(answers) {
        val card =
            collection
                .session(StudyScope.All, clock.now())
                .value()
                .queue
                .run { learning + reviews + new }
                .firstOrNull()
                ?: return@repeat
        val grade = if (random.nextInt(6) == 0) Grade.AGAIN else Grade.entries.random(random)
        val before = reviews(collection)
        collection.run(Command.Answer(card.id, grade, random.nextInt(20_000))).value()
        (reviews(collection) - before).forEach { println("A $it") }
        System.out.flush()
    }
    val cards = collection.browse(BrowseQuery()).value().let { it.page(0, it.size).value() }
    val decks =
        collection
            .decks()
            .first()
            .decks
            .map { it.deck.id }
    val deck = decks.randomOrNull(random) ?: collection.run(Command.CreateDeck("Deck")).value().deck!!
    val word = "w${random.nextInt(1_000_000)}"
    val one = cards.randomOrNull(random)
    when (random.nextInt(8)) {
        0 ->
            if (one !=
                null
            ) {
                collection.run(Command.EditNote(one.card.id.note, one.note.copy(hint = word))).value()
            }
        1 ->
            if (one !=
                null
            ) {
                collection.run(Command.SetSuspended(listOf(one.card.id), !one.card.suspended)).value()
            }
        2 -> if (cards.size > 20) collection.run(Command.DeleteCards(listOf(one!!.card.id))).value()
        3 -> if (decks.size < 6) collection.run(Command.CreateDeck("Deck $word")).value()
        else -> {
            val sound = "ID3 $word".encodeToByteArray().copyOf(random.nextInt(50, 90_000))
            val media = Media(MediaSide.BACK, MediaType.MP3, files.media.put(sound), sound.size)
            val kind = if (random.nextBoolean()) NoteKind.BASIC else NoteKind.REVERSED
            collection
                .run(
                    Command.AddNote(NoteContent(deck, kind, word, "back", media = listOf(media))),
                ).value()
        }
    }
}

private suspend fun reviews(collection: FlashdanceCollection): Set<String> {
    val ids = HashSet<String>()
    collection
        .reading {
            everything { all ->
                all.forEach {
                    if (it is Change.OfReview &&
                        it.review.grade != null
                    ) {
                        ids += it.review.id.toString()
                    }
                }
            }
        }.value()
    return ids
}
