package com.jjmluz.photostv.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * The months that have photos, newest first, for the timeline's month picker.
 *
 * The API has no such summary, so it is built by asking for the single newest item at or before
 * a moment, recording that item's month, and continuing from just before the month started:
 * one small request per month with photos. The result is cached between launches, per account.
 */
class MonthIndex(context: Context, private val api: PhotosApi, private val scope: CoroutineScope) {

    private val prefs = context.getSharedPreferences(MONTHS_PREFS, Context.MODE_PRIVATE)
    private val _months = MutableStateFlow(emptyList<YearMonth>())
    val months: StateFlow<List<YearMonth>> = _months.asStateFlow()
    private val _scanning = MutableStateFlow(false)
    /** Whether the library is being gone through right now, a request per month. */
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private var job: Job? = null
    private var key = "months"

    /** Rescans the library of [account] (null when it isn't known), showing its cached months meanwhile. */
    fun refresh(account: String?) {
        job?.cancel()
        key = monthsKey(account)
        _months.value = cached()
        _scanning.value = true
        job = scope.launch {
            val cached = _months.value
            val found = ArrayList<YearMonth>()
            var before = System.currentTimeMillis() + 2 * 24 * 60 * 60 * 1000L
            try {
                while (true) {
                    val item = api.timelineAt(before, pageSize = 1).items.firstOrNull() ?: break
                    val month = YearMonth.from(item.localDateTime)
                    found += month
                    // Until the scan finishes, keep showing cached months it hasn't reached yet.
                    _months.value = found + cached.filter { it < month }
                    val monthStart = month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                    before = monthStart - item.timezoneOffsetMs - 1
                }
                _months.value = found
                prefs.edit().putString(key, found.joinToString(",")).apply()
                Log.i("PhotosTV", "Timeline: ${found.size} months with photos")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PhotosTV", "Timeline month scan failed", e)
            } finally {
                // A scan that a newer one replaced leaves the flag to that one.
                if (job === coroutineContext[Job]) _scanning.value = false
            }
        }
    }

    /** Forgets the months of the account last refreshed. */
    fun clear() {
        job?.cancel()
        _scanning.value = false
        _months.value = emptyList()
        prefs.edit().remove(key).apply()
    }

    private fun cached(): List<YearMonth> = parseMonths(prefs.getString(key, null))
}

private const val MONTHS_PREFS = "timeline"

/** The name the months of [account] are saved under; a common one when the account isn't known. */
fun monthsKey(account: String?): String = account?.let { "months:$it" } ?: "months"

/** The months in [saved], as [MonthIndex] writes them: "2026-12,2026-11,…". What can't be read is left out. */
fun parseMonths(saved: String?): List<YearMonth> =
    saved?.split(",")?.mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }.orEmpty()

/** The months [MonthIndex] last saved for [account], for code that runs without one (the photo frame). */
fun savedMonths(context: Context, account: String?): List<YearMonth> {
    val prefs = context.getSharedPreferences(MONTHS_PREFS, Context.MODE_PRIVATE)
    return parseMonths(prefs.getString(monthsKey(account), null) ?: prefs.getString(monthsKey(null), null))
}
