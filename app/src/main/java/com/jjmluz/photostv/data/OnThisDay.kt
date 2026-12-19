package com.jjmluz.photostv.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The photos taken on today's date [yearsAgo] years back, newest first. */
data class DayMemory(val yearsAgo: Int, val date: LocalDate, val items: List<MediaItem>)

/**
 * Today's date in each of the last [maxYears] years that could have photos: those whose month is
 * among [months], the months the library has photos in. Newest first. The 29th of February has no
 * counterpart in other years than leap ones.
 */
fun memoryDates(today: LocalDate, months: List<YearMonth>, maxYears: Int = 10): List<LocalDate> {
    val withPhotos = months.toSet()
    return (1..maxYears)
        .map { today.minusYears(it.toLong()) }
        .filter { it.dayOfMonth == today.dayOfMonth && YearMonth.from(it) in withPhotos }
}

/** Those of [items] taken on [date], by the clock of the place they were taken in. */
fun itemsOn(date: LocalDate, items: List<MediaItem>): List<MediaItem> =
    items.filter { it.localDateTime.toLocalDate() == date }

/**
 * "On this day": what the library has from today's date in earlier years. Each year takes one
 * request, so they go one at a time with a pause between them, and only for years that can have
 * something. What was found is kept until the date changes.
 */
class OnThisDay(private val api: PhotosApi, private val scope: CoroutineScope) {

    private val _memories = MutableStateFlow(emptyList<DayMemory>())
    val memories: StateFlow<List<DayMemory>> = _memories.asStateFlow()

    private var day: LocalDate? = null
    private var months: List<YearMonth> = emptyList()
    private val asked = HashSet<LocalDate>()
    private var job: Job? = null

    /** Looks up the years of [today] that [months] allow and that haven't been asked for yet. */
    fun load(today: LocalDate, months: List<YearMonth>) {
        if (day != today) {
            clear()
            day = today
        }
        // The month index grows while it scans: a running lookup picks up the years it adds.
        this.months = months
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                val date = memoryDates(today, this@OnThisDay.months).firstOrNull { it !in asked } ?: break
                asked += date
                try {
                    val endOfDay = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1
                    val found = itemsOn(date, api.timelineAt(endOfDay, pageSize = PAGE).items)
                    Log.i("PhotosTV", "On this day: ${found.size} from $date")
                    if (found.isNotEmpty()) {
                        _memories.update { list -> (list + DayMemory(today.year - date.year, date, found)).sortedBy { it.yearsAgo } }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RateLimitedException) {
                    // Google wants a rest: stop asking, and leave this year for the next time.
                    asked -= date
                    Log.w("PhotosTV", "On this day: stopped at $date: ${e.message}")
                    break
                } catch (e: Exception) {
                    // A year that can't be had is a year without a card.
                    Log.w("PhotosTV", "On this day: $date failed: ${e.message}")
                }
                delay(GAP_MS)
            }
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        day = null
        months = emptyList()
        asked.clear()
        _memories.value = emptyList()
    }

    private companion object {
        const val PAGE = 30
        // Requests back to back get refused (RESOURCE_EXHAUSTED).
        const val GAP_MS = 700L
    }
}
