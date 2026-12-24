package dev.flashdance.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

data class ForecastDay(
    val day: LocalDate,
    val reviews: Int,
)

data class HardCard(
    val id: CardId,
    val label: String,
    val lapses: Int,
    val ease: Int,
)

data class Statistics(
    /** As the Decks view counts it: today's limits apply. */
    val toStudy: Int,
    val reviewedToday: Int,
    val mature: Int,
    /** In thousandths; null when there is no review card. */
    val averageEase: Int?,
    /** The first day holds everything overdue too. */
    val forecast: List<ForecastDay>,
    val byStatus: Map<CardStatus, Int>,
    /** The review cards with the lowest ease. */
    val hardest: List<HardCard>,
) {
    companion object {
        /** An interval of three weeks makes a card mature. */
        const val MATURE_DAYS = 21
        const val HARDEST = 5

        /** The next [days] days from [today], out of how many reviews are due on each date. */
        fun forecast(
            due: Map<LocalDate, Int>,
            today: LocalDate,
            days: Int,
        ): List<ForecastDay> =
            List(days) { ahead ->
                val day = today.plus(ahead, DateTimeUnit.DAY)
                val reviews =
                    if (ahead == 0) {
                        due.filterKeys { it <= today }.values.sum()
                    } else {
                        due[day] ?: 0
                    }
                ForecastDay(day, reviews)
            }

        /** Rounded to a whole percentage, which is all that is shown. */
        fun averageEase(
            sum: Long,
            cards: Int,
        ): Int? = if (cards == 0) null else ((sum + cards / 2) / cards).toInt()
    }
}

data class HeatDay(
    val day: LocalDate,
    val reviews: Int,
    /** 0 for none, then 1 to 4. */
    val level: Int,
    val isToday: Boolean,
)

data class HeatWeek(
    /** Set on the week where the name of a month is written. */
    val month: Month?,
    /** Sunday first; the current week stops at today. */
    val days: List<HeatDay>,
)

/** The reviews-per-day grid: a column a week, the last one this week. */
object Heatmap {
    private const val WEEK = 7
    private const val LEVEL_STEP = 11
    private const val LEVELS = 4

    /** A month's name needs this much of the first column's month to follow it. */
    private const val LABEL_BEFORE = 15

    fun firstDay(
        today: LocalDate,
        weeks: Int,
    ): LocalDate {
        val sunday = today.minus(today.dayOfWeek.isoDayNumber % WEEK, DateTimeUnit.DAY)
        return sunday.minus((weeks - 1) * WEEK, DateTimeUnit.DAY)
    }

    fun of(
        reviews: Map<LocalDate, Int>,
        today: LocalDate,
        weeks: Int,
    ): List<HeatWeek> {
        val start = firstDay(today, weeks)
        return List(weeks) { week ->
            val first = start.plus(week * WEEK, DateTimeUnit.DAY)
            val isNewMonth =
                if (week == 0) {
                    first.day < LABEL_BEFORE
                } else {
                    first.minus(WEEK, DateTimeUnit.DAY).month != first.month && week < weeks - 1
                }
            HeatWeek(
                first.month.takeIf { isNewMonth },
                List(WEEK) { first.plus(it, DateTimeUnit.DAY) }.filter { it <= today }.map {
                    val count = reviews[it] ?: 0
                    HeatDay(it, count, level(count), it == today)
                },
            )
        }
    }

    fun level(reviews: Int): Int = if (reviews <= 0) 0 else minOf(LEVELS, reviews / LEVEL_STEP + 1)
}
