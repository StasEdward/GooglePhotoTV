package com.jjmluz.photostv.data

import android.content.Context

/** How many searches are remembered. */
private const val MAX_RECENT = 8

/**
 * [recent] with [query] put first: trimmed, on one line, and taking the place of the same words
 * searched for before, whatever their case. Only the newest [max] are kept; a query of nothing
 * but spaces changes nothing.
 */
fun addRecent(recent: List<String>, query: String, max: Int = MAX_RECENT): List<String> {
    val clean = query.replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return recent
    return (listOf(clean) + recent.filterNot { it.equals(clean, ignoreCase = true) }).take(max)
}

/** [recent] without [query], whatever its case: the search on screen is not offered again right under itself. */
fun otherSearches(recent: List<String>, query: String): List<String> = recent.filterNot { it.equals(query.trim(), ignoreCase = true) }

/**
 * The searches of the account whose library is on screen: [recent] as read when it was opened, and
 * every new one handed to [save] — which writes where they were read from, whoever is signed in
 * by then.
 */
class SearchHistory(recent: List<String>, private val save: (List<String>) -> Unit) {
    var recent: List<String> = recent
        private set

    /** Puts [query] first and saves the list; a blank one changes and saves nothing. */
    fun add(query: String): List<String> {
        val added = addRecent(recent, query)
        if (added != recent) {
            recent = added
            save(added)
        }
        return recent
    }

    /** Forgets them all, here and where they are kept. */
    fun clear() {
        recent = emptyList()
        save(recent)
    }
}

/** The searches made on this TV for [account], newest first. They stay on the TV. */
class RecentSearches(context: Context, account: String?) {
    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)
    private val key = "recent:${account.orEmpty()}"

    var list: List<String>
        get() = prefs.getString(key, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
        set(value) = prefs.edit().putString(key, value.joinToString("\n")).apply()

    /** Forgets them, when the account is signed out. */
    fun clear() = prefs.edit().remove(key).apply()
}
