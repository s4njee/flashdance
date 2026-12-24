package dev.flashdance.core

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals

class StatisticsTest {
    @Test
    fun figuresAreThePrototypes() =
        runTest {
            val sample = SampleCollection().load()
            val today = sample.at().day
            val due =
                sample.rows
                    .liveCards()
                    .mapNotNull { it.state.dueDate }
                    .groupingBy { it }
                    .eachCount()
            assertEquals(Prototype.forecast, Statistics.forecast(due, today, 14).map { it.reviews })
            assertEquals(Prototype.forecast.take(7), Statistics.forecast(due, today, 7).map { it.reviews })
            val late = due + (today.minus(9, DateTimeUnit.DAY) to 2)
            assertEquals(Prototype.forecast[0] + 2, Statistics.forecast(late, today, 7).first().reviews)

            val reviews = sample.rows.liveCards().filter { it.status == CardStatus.REVIEW }
            val ease = Statistics.averageEase(reviews.sumOf { it.state.ease.toLong() }, reviews.size)
            assertEquals("240%", Wording.averageEase(ease))
            assertEquals(null, Statistics.averageEase(0, 0))
        }

    private val today = LocalDate(2026, 12, 21)

    @Test
    fun monthsAreWrittenWhereThePrototypesWriteThem() {
        fun months(weeks: Int) =
            Heatmap.of(emptyMap(), today, weeks).mapIndexedNotNull { index, week ->
                week.month?.let { "$index ${Wording.month(it)}" }
            }
        assertEquals(Prototype.months36, months(36))
        assertEquals(Prototype.months18, months(18))
    }

    @Test
    fun heatmapEndsToday() {
        val weeks = Heatmap.of(mapOf(today to 12), today, 18)
        assertEquals(18, weeks.size)
        // The 21st is a Monday, so the last week has Sunday and Monday.
        assertEquals(List(17) { 7 } + 2, weeks.map { it.days.size })
        assertEquals(HeatDay(today, 12, 2, isToday = true), weeks.last().days.last())
        assertEquals(
            Heatmap.firstDay(today, 18),
            weeks
                .first()
                .days
                .first()
                .day,
        )
        assertEquals(1, weeks.flatMap { it.days }.count { it.isToday })
    }

    @Test
    fun heatHasFourLevels() =
        assertEquals(
            listOf(0, 1, 1, 2, 2, 3, 3, 4, 4),
            listOf(0, 1, 10, 11, 21, 22, 32, 33, 500).map(Heatmap::level),
        )
}
