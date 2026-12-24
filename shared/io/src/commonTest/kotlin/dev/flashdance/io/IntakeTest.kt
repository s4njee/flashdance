package dev.flashdance.io

import dev.flashdance.core.Command
import dev.flashdance.data.Backup
import dev.flashdance.data.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class IntakeTest {
    @Test
    fun aFileIsWhatIsInIt() {
        fun kind(vararg start: Int) = Intake.kindOf(ByteArray(start.size) { start[it].toByte() })
        assertEquals(FileKind.ARCHIVE, kind(0x1f, 0x8b, 8, 0))
        assertEquals(FileKind.ANKI, kind('P'.code, 'K'.code, 3, 4))
        assertEquals(FileKind.TABLE, kind('a'.code, ','.code, 'b'.code))
        assertEquals(FileKind.TABLE, kind(0xff, 0xfe, 'a'.code, 0))
        assertEquals(null, kind())
        assertEquals(null, kind('a'.code, 0, 1))
    }

    /** A backup as an archive, which any device can import. */
    @Test
    fun aBackupIsReadWithoutTouchingIt() =
        devicesTest {
            val collection = device(1)
            val files = files(1)
            val intake = Intake(files, clock)
            collection.run(Command.CreateDeck("Then")).value()
            val backup = files.backUp(Backup.Reason.ASKED_FOR).value()
            val before = system.read(backup.path) { readByteString() }
            collection.run(Command.CreateDeck("Since")).value()

            val file = root / "backup.flashdance"
            files.reading(backup, intake.scratch / "backup") { intake.archive.export(it, file) }.value()
            assertEquals(before, system.read(backup.path) { readByteString() })
            assertEquals(emptyList(), system.list(intake.scratch))
            assertEquals(FileKind.ARCHIVE, intake.kind(file))
            assertEquals(
                Contents(decks = 1),
                assertIs<ImportOutcome.Done<Contents>>(intake.archive.look(file)).value,
            )
            intake.clear()
            assertTrue(!system.exists(intake.scratch))
            assertEquals(2, collection.synced.look { decks() }.size)

            system.write(backup.path) { writeUtf8("nothing of the kind") }
            assertIs<Outcome.Failure>(
                files.reading(backup, intake.scratch / "backup") { intake.archive.export(it, file) },
            )
            assertEquals(emptyList(), system.listOrNull(intake.scratch).orEmpty())
        }
}
