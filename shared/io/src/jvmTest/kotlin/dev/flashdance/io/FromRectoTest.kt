package dev.flashdance.io

import dev.flashdance.data.Outcome
import kotlinx.coroutines.flow.first
import okio.source
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * An archive that the last Recto wrote, as the app was called, with the sample cards and a picture. It is a
 * file from then and must never be made again with a newer version.
 */
class FromRectoTest {
    @Test
    fun itsArchiveIsImportedWhole() =
        devicesTest {
            val file = root / "from-recto.recto"
            checkNotNull(javaClass.getResourceAsStream("/from-recto.recto")).source().use { from ->
                system.write(file) { writeAll(from) }
            }
            val collection = device(1)
            val done = assertIs<ImportOutcome.Done<Contents>>(Archive(system, media).import(file, collection))
            assertEquals(1, done.value.media)
            assertEquals(2, done.value.reviews)
            val decks = collection.decks().first().decks
            val names = decks.map { it.deck.name }
            assertTrue("Made after the backup" in names, "$names")
            val used = assertIs<Outcome.Success<*>>(collection.reading { media(deletedSince = null) })
            assertEquals(1, (used.value as List<*>).size)
        }
}
