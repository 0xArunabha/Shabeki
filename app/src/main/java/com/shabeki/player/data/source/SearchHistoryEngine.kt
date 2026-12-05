package com.shabeki.player.data.source

import com.shabeki.player.data.model.SearchQuerySuggestion
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TastePreferences
import org.json.JSONArray

/**
 * Pure JVM helper for managing bounded recent search history (music & books) and
 * ranking prefix-matched suggestions from recent queries, taste picks, and local hints.
 */
object SearchHistoryEngine {
    const val MAX_HISTORY = 8

    fun addQuery(current: List<String>, rawQuery: String): List<String> {
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) return current
        val filtered = current.filterNot { it.equals(trimmed, ignoreCase = true) }
        return (listOf(trimmed) + filtered).take(MAX_HISTORY)
    }

    fun removeQuery(current: List<String>, rawQuery: String): List<String> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return current
        return current.filterNot { it.equals(trimmed, ignoreCase = true) }
    }

    fun encodeJson(queries: List<String>): String {
        val arr = JSONArray()
        queries.take(MAX_HISTORY).forEach { q ->
            val clean = q.trim()
            if (clean.length >= 2) arr.put(clean)
        }
        return arr.toString()
    }

    fun decodeJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList<String> {
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.length >= 2 && none { it.equals(q, ignoreCase = true) }) {
                        add(q)
                    }
                    if (size >= MAX_HISTORY) break
                }
            }
        }.getOrDefault(emptyList())
    }

    fun buildMusicSuggestions(
        query: String,
        recentQueries: List<String>,
        tastePreferences: TastePreferences,
        localHints: List<Pair<String, String>>,
        defaults: List<SearchQuerySuggestion>,
        limit: Int = 10
    ): List<SearchQuerySuggestion> {
        val seeds = buildList {
            recentQueries.forEach { q ->
                add(SearchQuerySuggestion(query = q, tag = "RECENT", isRecent = true))
            }
            tastePreferences.interestsFor(TasteGroup.MUSIC).forEach { interest ->
                if (interest.musicQuerySeed.isNotBlank()) {
                    add(SearchQuerySuggestion(query = interest.musicQuerySeed, tag = interest.label.uppercase()))
                }
            }
            tastePreferences.interestsFor(TasteGroup.RADIO).forEach { interest ->
                if (interest.radioTag.isNotBlank()) {
                    add(SearchQuerySuggestion(query = "${interest.label} live radio", tag = "RADIO"))
                }
            }
            defaults.forEach { add(it) }
        }
        return rankAndFilterSuggestions(
            query = query,
            primarySeeds = seeds,
            localHints = localHints,
            limit = limit
        )
    }

    fun buildBookSuggestions(
        query: String,
        recentQueries: List<String>,
        tastePreferences: TastePreferences,
        localHints: List<Pair<String, String>>,
        defaults: List<SearchQuerySuggestion>,
        limit: Int = 10
    ): List<SearchQuerySuggestion> {
        val seeds = buildList {
            recentQueries.forEach { q ->
                add(SearchQuerySuggestion(query = q, tag = "RECENT", isRecent = true))
            }
            tastePreferences.interestsFor(TasteGroup.BOOKS).forEach { interest ->
                if (interest.bookQuerySeed.isNotBlank()) {
                    add(SearchQuerySuggestion(query = interest.bookQuerySeed, tag = interest.label.uppercase()))
                }
            }
            defaults.forEach { add(it) }
        }
        return rankAndFilterSuggestions(
            query = query,
            primarySeeds = seeds,
            localHints = localHints,
            limit = limit
        )
    }

    private fun rankAndFilterSuggestions(
        query: String,
        primarySeeds: List<SearchQuerySuggestion>,
        localHints: List<Pair<String, String>>,
        limit: Int
    ): List<SearchQuerySuggestion> {
        val trimmed = query.trim()
        val seen = HashSet<String>()
        val dedupedSeeds = buildList {
            primarySeeds.forEach { item ->
                val clean = item.query.trim()
                val key = clean.lowercase()
                if (clean.isNotEmpty() && seen.add(key)) {
                    add(if (clean == item.query) item else item.copy(query = clean))
                }
            }
        }
        if (trimmed.isEmpty()) {
            return dedupedSeeds.take(limit)
        }

        val combined = buildList {
            addAll(dedupedSeeds)
            localHints.forEach { (hintQuery, hintTag) ->
                val clean = hintQuery.trim()
                val key = clean.lowercase()
                if (clean.length >= 2 && seen.add(key)) {
                    add(SearchQuerySuggestion(query = clean, tag = hintTag))
                }
            }
        }
        val prefixMatches = mutableListOf<SearchQuerySuggestion>()
        val wordMatches = mutableListOf<SearchQuerySuggestion>()
        val containsMatches = mutableListOf<SearchQuerySuggestion>()
        combined.forEach { item ->
            val q = item.query
            when {
                q.startsWith(trimmed, ignoreCase = true) -> prefixMatches += item
                q.contains(" $trimmed", ignoreCase = true) -> wordMatches += item
                q.contains(trimmed, ignoreCase = true) ||
                    item.tag.contains(trimmed, ignoreCase = true) -> containsMatches += item
            }
        }
        return (prefixMatches + wordMatches + containsMatches).take(limit)
    }
}
