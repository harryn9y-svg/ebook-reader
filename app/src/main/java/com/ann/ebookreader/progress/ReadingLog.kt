package com.ann.ebookreader.progress

/** Days are counted since 1970, as in LocalDate.toEpochDay. */
data class DayAndBook(val day: Long, val book: String)

/** The lists of books that fill themselves while reading. */
enum class BookList { READING, FINISHED }

data class ReadingLog(
    val seconds: Map<DayAndBook, Int> = emptyMap(),
    /** The day each finished book was first finished. */
    val finished: Map<String, Long> = emptyMap(),
    /** Titles stay here when a book leaves the library. */
    val titles: Map<String, String> = emptyMap(),
    /** Books taken off a list by hand, with the time they had last been read then. Reading on brings them back. */
    val takenOff: Map<BookList, Map<String, Long>> = emptyMap(),
    /** Minutes to read each day, by the day from which on they are wanted. A new goal leaves the days before as they were. */
    val goals: Map<Long, Int> = emptyMap(),
) {
    fun secondsIn(book: String): Int = seconds.entries.sumOf { if (it.key.book == book) it.value else 0 }

    fun read(day: Long, book: String, title: String, time: Int): ReadingLog {
        val key = DayAndBook(day, book)
        return copy(seconds = seconds + (key to (seconds[key] ?: 0) + time), titles = titles + (book to title))
    }

    /** Jumping to the last page for a moment does not finish a book, so some reading must come first. */
    fun reached(day: Long, book: String, progress: Float?): ReadingLog =
        if (book in finished || progress == null || progress < END || secondsIn(book) < MIN_SECONDS) this
        else copy(finished = finished + (book to day))

    fun takenOff(list: BookList): Map<String, Long> = takenOff[list].orEmpty()

    fun takeOff(list: BookList, book: String, readAt: Long) = copy(takenOff = takenOff + (list to takenOff(list) + (book to readAt)))

    /** Finished because the reader says so. The first day of a book finished before stays. */
    fun finish(day: Long, book: String, readAt: Long): ReadingLog = copy(
        finished = mapOf(book to day) + finished,
        takenOff = takenOff + (BookList.FINISHED to takenOff(BookList.FINISHED) - book),
    ).takeOff(BookList.READING, book, readAt)

    /** Puts [book] back on the lists it was on [before]. What was read since then stays. */
    fun withListsOf(before: ReadingLog, book: String) = copy(
        finished = finished - book + before.finished.filterKeys { it == book },
        takenOff = BookList.entries.associateWith { list ->
            takenOff(list) - book + before.takenOff(list).filterKeys { it == book }
        }.filterValues { it.isNotEmpty() },
    )

    /** In minutes. Days before the first goal needed only as much as the versions without one asked for. */
    fun goalOn(day: Long): Int = goals.filterKeys { it <= day }.maxByOrNull { it.key }?.value ?: BEFORE_GOALS

    fun withGoal(day: Long, minutes: Int) = copy(goals = goals.filterKeys { it < day } + (day to minutes))

    /** The app has a goal from the first day on which it knows about them. */
    fun withFirstGoal(today: Long) = if (goals.isEmpty()) withGoal(today, DEFAULT_GOAL) else this

    /** One that nobody chose gives way to those of a backup. */
    private fun mergedGoals(other: Map<Long, Int>) = when {
        other.isNotEmpty() && goals.values.singleOrNull() == DEFAULT_GOAL -> other
        else -> other + goals
    }

    /** Never counts the same reading twice, however often the same backup is restored. */
    fun merge(other: ReadingLog) = ReadingLog(
        seconds = (seconds.keys + other.seconds.keys).associateWith { maxOf(seconds[it] ?: 0, other.seconds[it] ?: 0) },
        finished = (finished.keys + other.finished.keys).associateWith {
            minOf(finished[it] ?: Long.MAX_VALUE, other.finished[it] ?: Long.MAX_VALUE)
        },
        titles = other.titles + titles,
        takenOff = BookList.entries.associateWith { list ->
            val mine = takenOff(list)
            val others = other.takenOff(list)
            (mine.keys + others.keys).associateWith { maxOf(mine[it] ?: 0, others[it] ?: 0) }
        }.filterValues { it.isNotEmpty() },
        goals = mergedGoals(other.goals),
    )

    fun rows(): List<List<String>> =
        seconds.map { (key, time) -> listOf(TIME, key.day.toString(), key.book, time.toString()) } +
            finished.map { (book, day) -> listOf(FINISHED, book, day.toString()) } +
            titles.map { (book, title) -> listOf(TITLE, book, title) } +
            takenOff.flatMap { (list, books) -> books.map { (book, readAt) -> listOf(TAKEN_OFF, list.name, book, readAt.toString()) } } +
            goals.map { (day, minutes) -> listOf(GOAL, day.toString(), minutes.toString()) }

    companion object {
        const val END = 0.99f
        const val MIN_SECONDS = 60
        const val TIME = "time"
        const val FINISHED = "finished"
        const val TITLE = "title"
        const val TAKEN_OFF = "off"
        const val GOAL = "goal"

        val GOALS = listOf(5, 10, 15, 20, 30, 45, 60)
        const val DEFAULT_GOAL = 30
        private const val BEFORE_GOALS = 5

        /** Rows it does not know are skipped. */
        fun of(rows: List<List<String>>): ReadingLog {
            val seconds = LinkedHashMap<DayAndBook, Int>()
            val finished = LinkedHashMap<String, Long>()
            val titles = LinkedHashMap<String, String>()
            val takenOff = HashMap<BookList, MutableMap<String, Long>>()
            val goals = LinkedHashMap<Long, Int>()
            for (row in rows) {
                when {
                    row[0] == TIME && row.size >= 4 -> {
                        seconds[DayAndBook(row[1].toLongOrNull() ?: continue, row[2])] = row[3].toIntOrNull() ?: continue
                    }
                    row[0] == FINISHED && row.size >= 3 -> finished[row[1]] = row[2].toLongOrNull() ?: continue
                    row[0] == TITLE && row.size >= 3 -> titles[row[1]] = row[2]
                    row[0] == GOAL && row.size >= 3 -> {
                        goals[row[1].toLongOrNull() ?: continue] = row[2].toIntOrNull()?.takeIf { it > 0 } ?: continue
                    }
                    row[0] == TAKEN_OFF && row.size >= 4 -> {
                        val list = BookList.entries.find { it.name == row[1] } ?: continue
                        takenOff.getOrPut(list, ::HashMap)[row[2]] = row[3].toLongOrNull() ?: continue
                    }
                }
            }
            return ReadingLog(seconds, finished, titles, takenOff, goals)
        }
    }
}
