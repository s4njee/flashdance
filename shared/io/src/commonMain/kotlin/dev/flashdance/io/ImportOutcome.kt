package dev.flashdance.io

import dev.flashdance.data.Problem

/** How reading a file ended. Unless it is [Done], the collection is as it was. */
sealed interface ImportOutcome<out T> {
    data class Done<T>(
        val value: T,
    ) : ImportOutcome<T>

    /** The file was cut short, or is not of the kind it seems to be. */
    data object Unreadable : ImportOutcome<Nothing>

    /** A newer Flashdance made it, and this one might not understand all it says. */
    data object Newer : ImportOutcome<Nothing>

    /** It holds more than a device could take. */
    data object TooLarge : ImportOutcome<Nothing>

    /** The collection's own file or the disk stood in the way. */
    data class Failed(
        val problem: Problem,
    ) : ImportOutcome<Nothing>
}
