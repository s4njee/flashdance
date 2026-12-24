package dev.flashdance.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import okio.Path

/** A copy of the collection as it once was. */
data class Backup(
    val path: Path,
    val day: LocalDate,
    val reason: Reason,
    val bytes: Long,
) {
    enum class Reason(
        internal val tag: String,
    ) {
        DAILY("daily"),
        BEFORE_IMPORT("before-import"),
        BEFORE_SYNC("before-sync"),
        BEFORE_UPDATE("before-update"),
        ASKED_FOR("by-hand"),

        /** What a restored backup took the place of. It may be damaged: it is kept as it was. */
        REPLACED("replaced"),
    }

    internal val isPacked: Boolean get() = path.name.endsWith(PACKED)

    companion object {
        /**
         * "flashdance-2026-12-21-daily.db", with a number before the ending when that name is taken. A packed
         * one has [PACKED] after it.
         */
        internal fun name(
            day: LocalDate,
            reason: Reason,
            nth: Int,
        ) = "flashdance-$day-${reason.tag}${if (nth == 1) "" else "-$nth"}.db"

        /** Those that were made when the app was called Recto have that name. */
        private val NAME =
            Regex("(?:flashdance|recto)-(\\d{4}-\\d{2}-\\d{2})-([a-z-]+?)(-\\d+)?\\.db(\\.zst)?")

        internal fun parse(
            path: Path,
            bytes: Long,
        ): Backup? {
            val (day, tag) = NAME.matchEntire(path.name)?.destructured ?: return null
            val reason = Reason.entries.find { it.tag == tag } ?: return null
            val date = LocalDate.parseOrNull(day) ?: return null
            return Backup(path, date, reason, bytes)
        }

        private fun LocalDate.Companion.parseOrNull(text: String): LocalDate? =
            try {
                parse(text)
            } catch (_: IllegalArgumentException) {
                null
            }

        /**
         * Compressed with zstd: a third of the size. Those from before there was that are plain, as is
         * [Reason.REPLACED].
         */
        internal const val PACKED = ".zst"

        /**
         * After a packed one's name: which pictures and sounds it uses, not to have to unpack it for that.
         */
        internal const val USES = ".media"

        private const val DAILY_KEPT = 7
        private const val WEEKLY_KEPT = 4
        private const val OTHERS_KEPT = 5

        /**
         * Which of [backups] are no longer needed: beyond the newest seven daily ones, the newest of each
         * of the four weeks before them, and the newest five made for another reason.
         */
        fun outdated(backups: List<Backup>): List<Backup> {
            val newestFirst =
                backups.sortedWith(
                    compareByDescending<Backup> { it.day }.thenByDescending { it.path },
                )
            val (daily, others) = newestFirst.partition { it.reason == Reason.DAILY }
            val weekly = daily.drop(DAILY_KEPT).distinctBy { monday(it.day) }.take(WEEKLY_KEPT)
            return daily.drop(DAILY_KEPT) - weekly.toSet() + others.drop(OTHERS_KEPT)
        }

        private fun monday(day: LocalDate) = day.minus(day.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    }
}
