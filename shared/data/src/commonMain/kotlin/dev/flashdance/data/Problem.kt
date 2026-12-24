package dev.flashdance.data

import androidx.sqlite.SQLiteException
import dev.flashdance.core.Refusal
import dev.flashdance.core.Refused
import kotlinx.coroutines.CancellationException

/** What can go wrong with the collection's file, and what to tell the person. */
enum class Problem(
    val title: String,
    /** What to do about it. */
    val advice: String,
) {
    UNREADABLE(
        "Flashdance can't read your collection",
        "The file is damaged. Restore the latest backup; the damaged file is kept beside it.",
    ),
    NEWER(
        "Your collection is from a newer Flashdance",
        "This version can't open it without risking your cards. Update Flashdance on this device.",
    ),
    DISK_FULL(
        "There is no room left on this device",
        "Free some space and try again.",
    ),
    READ_ONLY(
        "Flashdance can't write to your collection",
        "Check that Flashdance may write to its folder.",
    ),
    IN_USE(
        "Another program is using your collection",
        "Close the other program and try again.",
    ),
    FORMER_OPEN(
        "Recto is still open",
        "It is called Flashdance now. Close Recto and try again, and your cards come along.",
    ),
    OTHER(
        "Something went wrong with your collection",
        "Close Flashdance and open it again.",
    ),
    ;

    /** For when it came up in the middle of a change. Whatever was done before that is safe. */
    val afterChange: String get() = "$title. The last change was not saved. $advice"
}

/** How something asked of the collection ended. Nothing in this module throws at its caller. */
sealed interface Outcome<out T> {
    data class Success<T>(
        val value: T,
    ) : Outcome<T>

    /** It could not be done as asked; nothing changed. */
    data class No(
        val reason: Refusal,
    ) : Outcome<Nothing>

    /** The file or the disk stood in the way; nothing changed. */
    data class Failure(
        val problem: Problem,
    ) : Outcome<Nothing>
}

fun <T> Outcome<T>.getOrNull(): T? = (this as? Outcome.Success)?.value

internal suspend fun <T> attempt(block: suspend () -> T): Outcome<T> =
    try {
        Outcome.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Refused) {
        Outcome.No(e.reason)
    } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
    ) {
        Outcome.Failure(problemOf(e))
    }

fun problemOf(error: Throwable): Problem =
    when (error) {
        is NewerCollection -> Problem.NEWER
        is FormerIsOpen -> Problem.FORMER_OPEN
        is UnreadableRow -> Problem.UNREADABLE
        is okio.IOException -> fileProblem(error)
        else -> sqliteCode(error)?.let(::sqliteProblem) ?: Problem.OTHER
    }

private fun fileProblem(error: okio.IOException): Problem {
    val message = error.message.orEmpty().lowercase()
    return when {
        "no space" in message || "not enough space" in message -> Problem.DISK_FULL
        "denied" in message || "read-only" in message -> Problem.READ_ONLY
        else -> Problem.OTHER
    }
}

/** The driver gives SQLite's result code only inside its message. */
private fun sqliteCode(error: Throwable): Int? =
    generateSequence(error) { it.cause }
        .filterIsInstance<SQLiteException>()
        .firstNotNullOfOrNull {
            CODE
                .find(it.message.orEmpty())
                ?.groupValues
                ?.get(1)
                ?.toInt()
        }

private val CODE = Regex("Error code: (\\d+)")

/** The low byte is the kind of error; https://sqlite.org/rescode.html. */
@Suppress("MagicNumber")
private fun sqliteProblem(code: Int): Problem =
    when (code and 0xff) {
        5, 6 -> Problem.IN_USE
        3, 8, 14 -> Problem.READ_ONLY
        11, 26 -> Problem.UNREADABLE
        13 -> Problem.DISK_FULL
        else -> Problem.OTHER
    }
