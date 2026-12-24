package dev.flashdance.core

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** How the collection is studied. It belongs to the collection and syncs with it. */
data class StudySettings(
    val newPerDay: Int = 20,
    val reviewsPerDay: Int = 200,
    /** Minutes. */
    val learningSteps: List<Int> = listOf(1, 10),
    /** When a study day begins. */
    val dayStartHour: Int = 4,
    /** How early a learning card may come when nothing else is left. */
    val learnAheadMinutes: Int = 20,
    /** Lapses after which a card is marked as a leech. */
    val leechLapses: Int = 8,
) {
    val days: StudyDays get() = StudyDays(dayStartHour)

    val learnAhead: Duration get() = learnAheadMinutes.minutes

    val stepsText: String get() = learningSteps.joinToString(" ")

    fun isLeech(card: CardState): Boolean = card.lapses >= leechLapses

    /** As rows. Each setting is its own row, so two devices can change two of them. */
    fun toRows(): Map<String, String> =
        mapOf(
            NEW_PER_DAY to newPerDay.toString(),
            REVIEWS_PER_DAY to reviewsPerDay.toString(),
            LEARNING_STEPS to stepsText,
            DAY_START_HOUR to dayStartHour.toString(),
            LEARN_AHEAD to learnAheadMinutes.toString(),
            LEECH_LAPSES to leechLapses.toString(),
        )

    companion object {
        const val MAX_PER_DAY = 9_999
        const val MAX_STEPS = 10
        private const val MAX_STEP_MINUTES = 7 * 24 * 60
        private const val MAX_AHEAD_MINUTES = 24 * 60
        private const val MAX_LEECH_LAPSES = 99

        private const val NEW_PER_DAY = "new_per_day"
        private const val REVIEWS_PER_DAY = "reviews_per_day"
        private const val LEARNING_STEPS = "learning_steps"
        private const val DAY_START_HOUR = "day_start_hour"
        private const val LEARN_AHEAD = "learn_ahead_minutes"
        private const val LEECH_LAPSES = "leech_lapses"

        val LIMITS = 0..MAX_PER_DAY
        val START_HOURS = 0..StudyDays.LAST_START_HOUR
        val AHEAD = 0..MAX_AHEAD_MINUTES
        val LEECHES = 1..MAX_LEECH_LAPSES

        /**
         * Rows may come from another device or a newer Flashdance; one that makes no sense is the default.
         */
        fun fromRows(rows: Map<String, String?>): StudySettings {
            val standard = StudySettings()

            fun number(
                key: String,
                allowed: IntRange,
                default: Int,
            ) = rows[key]?.toIntOrNull()?.takeIf { it in allowed } ?: default
            return StudySettings(
                newPerDay = number(NEW_PER_DAY, LIMITS, standard.newPerDay),
                reviewsPerDay = number(REVIEWS_PER_DAY, LIMITS, standard.reviewsPerDay),
                learningSteps = rows[LEARNING_STEPS]?.let(::steps) ?: standard.learningSteps,
                dayStartHour = number(DAY_START_HOUR, START_HOURS, standard.dayStartHour),
                learnAheadMinutes = number(LEARN_AHEAD, AHEAD, standard.learnAheadMinutes),
                leechLapses = number(LEECH_LAPSES, LEECHES, standard.leechLapses),
            )
        }

        /** Minutes as someone types them, with spaces or commas between; null when they cannot be steps. */
        fun steps(text: String): List<Int>? {
            val words = text.split(' ', ',').filter { it.isNotBlank() }
            val steps = words.map { it.toIntOrNull() ?: return null }
            return steps.takeIf { it.size in 1..MAX_STEPS && it.all { step -> step in 1..MAX_STEP_MINUTES } }
        }
    }
}
