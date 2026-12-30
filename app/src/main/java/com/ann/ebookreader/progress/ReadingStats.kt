package com.ann.ebookreader.progress

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How a day of this week went. */
enum class DayMark {
    /** As much was read as wanted. */
    MET,

    /** Over, with less than that. */
    MISSED,

    /** Today, with time left. */
    OPEN,

    /** Still to come, or before the first reading of all. */
    NONE,
}

/** The numbers of the reading dashboard. */
data class ReadingStats(
    val todaySeconds: Int,
    /** Since Monday. */
    val weekSeconds: Int,
    val totalSeconds: Int,
    /** Seconds of the seven days of this week, Monday first. */
    val week: List<Int>,
    /** One for each of [week]. */
    val marks: List<DayMark>,
    /** Which of [week] is today. */
    val weekday: Int,
    /** Minutes wanted today. */
    val goal: Int,
    /** Days in a row on which the goal of that day was met. */
    val streak: Int,
    val longestStreak: Int,
    val finishedBooks: Int,
) {
    companion object {
        fun of(log: ReadingLog, today: LocalDate): ReadingStats {
            val days = HashMap<Long, Int>()
            for ((key, time) in log.seconds) days.merge(key.day, time, Int::plus)
            val now = today.toEpochDay()
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
            val met = days.filter { (day, time) -> time >= log.goalOn(day) * 60 }.keys
            val first = days.keys.minOrNull() ?: now

            var longest = 0
            var run = 0
            var before = Long.MIN_VALUE
            var streak = 0
            for (day in met.sorted()) {
                run = if (day == before + 1) run + 1 else 1
                longest = maxOf(longest, run)
                before = day
                // Until midnight there is still time to read, so yesterday keeps the streak alive.
                if (day == now || day == now - 1) streak = run
            }
            return ReadingStats(
                todaySeconds = days[now] ?: 0,
                weekSeconds = (monday..now).sumOf { days[it] ?: 0 },
                totalSeconds = days.values.sum(),
                week = (monday..monday + 6).map { days[it] ?: 0 },
                marks = (monday..monday + 6).map { day ->
                    when {
                        day in met -> DayMark.MET
                        day == now -> DayMark.OPEN
                        day > now || day < first -> DayMark.NONE
                        else -> DayMark.MISSED
                    }
                },
                weekday = (now - monday).toInt(),
                goal = log.goalOn(now),
                streak = streak,
                longestStreak = longest,
                finishedBooks = log.finished.size,
            )
        }
    }
}
