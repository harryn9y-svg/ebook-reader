package com.ann.ebookreader.progress

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReadingStatsTest {

    /** A Thursday. */
    private val today = LocalDate.of(2026, 12, 24)

    private fun log(vararg minutesByDaysAgo: Pair<Int, Int>) = minutesByDaysAgo.fold(ReadingLog()) { log, (ago, minutes) ->
        log.read(today.toEpochDay() - ago, "a", "A", minutes * 60)
    }

    @Test
    fun addsUpTodayAndThisWeek() {
        val stats = ReadingStats.of(log(0 to 2, 0 to 3, 1 to 10, 3 to 20, 4 to 40), today)
        assertEquals(5 * 60, stats.todaySeconds)
        // Sunday, four days ago, belongs to last week.
        assertEquals(35 * 60, stats.weekSeconds)
        assertEquals(75 * 60, stats.totalSeconds)
        assertEquals(listOf(20, 0, 10, 5, 0, 0, 0).map { it * 60 }, stats.week)
        assertEquals(3, stats.weekday)
    }

    @Test
    fun countsStreaksOfDaysWithEnoughReading() {
        val stats = ReadingStats.of(log(0 to 5, 1 to 6, 2 to 4, 3 to 9, 4 to 9, 5 to 9), today)
        assertEquals(2, stats.streak)
        assertEquals(3, stats.longestStreak)
    }

    @Test
    fun aStreakLastsUntilTheEndOfTheNextDay() {
        assertEquals(2, ReadingStats.of(log(1 to 5, 2 to 5), today).streak)
        assertEquals(0, ReadingStats.of(log(2 to 5, 3 to 5), today).streak)
        assertEquals(ReadingStats(0, 0, 0, List(7) { 0 }, List(7) { if (it == 3) DayMark.OPEN else DayMark.NONE }, 3, 5, 0, 0, 0), ReadingStats.of(ReadingLog(), today))
    }

    @Test
    fun daysAreMeasuredByTheGoalTheyHad() {
        val day = today.toEpochDay()
        val log = log(0 to 24, 1 to 31, 2 to 30, 3 to 12).withGoal(day - 2, 30)
        val stats = ReadingStats.of(log, today)
        assertEquals("on Monday five minutes were enough", listOf(DayMark.MET, DayMark.MET, DayMark.MET, DayMark.OPEN, DayMark.NONE, DayMark.NONE, DayMark.NONE), stats.marks)
        assertEquals(3 to 30, stats.streak to stats.goal)
        val more = ReadingStats.of(log.withGoal(day, 60), today)
        assertEquals("a new goal leaves the days before alone", stats.marks to 3, more.marks to more.streak)
        val less = ReadingStats.of(log.withGoal(day, 20), today)
        assertEquals(DayMark.MET to 4, less.marks[3] to less.streak)
        assertEquals("a goal is chosen once a day", mapOf(day - 2 to 30, day to 45), log.withGoal(day, 60).withGoal(day, 45).goals)
    }

    @Test
    fun aDayWithTooLittleIsMissedOnlyOnceReadingHasBegun() {
        val stats = ReadingStats.of(log(0 to 0, 2 to 2), today)
        assertEquals(listOf(DayMark.NONE, DayMark.MISSED, DayMark.MISSED, DayMark.OPEN, DayMark.NONE, DayMark.NONE, DayMark.NONE), stats.marks)
    }

    @Test
    fun goalsAreSavedAndComeBackFromABackup() {
        val here = ReadingLog().withFirstGoal(100)
        assertEquals(mapOf(100L to 30), here.goals)
        assertEquals(here, here.withFirstGoal(200))
        val log = here.withGoal(120, 45)
        assertEquals(log, ReadingLog.of(log.rows()))
        assertEquals("damaged rows are skipped", emptyMap<Long, Int>(), ReadingLog.of(listOf(listOf("goal", "x", "5"), listOf("goal", "5", "0"), listOf("goal", "5"))).goals)
        val fresh = ReadingLog().withFirstGoal(150)
        assertEquals("what nobody chose gives way", log.goals, fresh.merge(log).merge(log).goals)
        assertEquals("what was chosen here stays", 10, fresh.withGoal(150, 10).merge(log).goalOn(150))
        assertEquals("a backup from before goals", fresh.goals, fresh.merge(ReadingLog()).goals)
    }

    @Test
    fun aBookIsFinishedOnceAndOnlyAfterReading() {
        val short = ReadingLog().read(10, "a", "A", 30).reached(10, "a", 1f)
        assertEquals(emptyMap<String, Long>(), short.finished)
        val done = short.read(11, "a", "A", 60).reached(11, "a", 1f)
        assertEquals(mapOf("a" to 11L), done.finished)
        assertEquals(mapOf("a" to 11L), done.reached(12, "a", 1f).finished)
        assertEquals(emptyMap<String, Long>(), done.copy(finished = emptyMap()).reached(12, "a", 0.5f).finished)
    }

    @Test
    fun restoringTwiceCountsOnce() {
        val here = ReadingLog().read(1, "a", "Mới", 100).read(2, "a", "Mới", 10)
        val old = ReadingLog().read(1, "a", "Cũ", 60).read(1, "b", "B", 5)
        val merged = here.merge(old).merge(old)
        assertEquals(mapOf(DayAndBook(1, "a") to 100, DayAndBook(2, "a") to 10, DayAndBook(1, "b") to 5), merged.seconds)
        assertEquals(mapOf("a" to "Mới", "b" to "B"), merged.titles)
    }

    @Test
    fun aBookFinishedByHandChangesListsAndCanBeUndone() {
        val before = ReadingLog().read(1, "a", "A", 5).takeOff(BookList.FINISHED, "a", 3)
        val after = before.finish(day = 7, book = "a", readAt = 9)
        assertEquals(mapOf("a" to 7L), after.finished)
        assertEquals(mapOf(BookList.FINISHED to emptyMap(), BookList.READING to mapOf("a" to 9L)), after.takenOff)
        assertEquals("the first day stays", after.finished, after.finish(8, "a", 10).finished)
        assertEquals(after, after.merge(after).copy(takenOff = after.takenOff))
        assertEquals("reading since then stays", before.read(7, "a", "A", 60), after.read(7, "a", "A", 60).withListsOf(before, "a"))
    }
}
