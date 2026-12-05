package com.shabeki.player.data.source

import com.shabeki.player.ui.reader.containsBengaliScript
import com.shabeki.player.ui.reader.normalizeWordForLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class DictionaryDefinition(
    val definition: String,
    val example: String? = null
)

data class DictionaryMeaning(
    val partOfSpeech: String,
    val definitions: List<DictionaryDefinition>
)

data class DictionaryEntry(
    val word: String,
    val phonetic: String? = null,
    val meanings: List<DictionaryMeaning>
)

sealed interface DictionaryResult {
    data class Success(val entry: DictionaryEntry) : DictionaryResult
    data class NotFound(val word: String, val message: String) : DictionaryResult
    data class Offline(val word: String, val message: String) : DictionaryResult
    data class UnsupportedScript(val word: String, val message: String) : DictionaryResult
    data class Error(val message: String) : DictionaryResult
}

/**
 * Free online English dictionary client backed by dictionaryapi.dev.
 * Parses JSON with org.json so all response logic is unit-testable offline.
 */
class DictionaryProvider(
    private val httpClient: OkHttpClient
) {
    private val memoryCache = ConcurrentHashMap<String, DictionaryEntry>()

    suspend fun lookupWord(rawSelected: String): DictionaryResult = withContext(Dispatchers.IO) {
        val word = normalizeWordForLookup(rawSelected)
        if (word.isBlank()) {
            return@withContext DictionaryResult.Error("Select a word first to look up its definition.")
        }
        if (containsBengaliScript(word)) {
            return@withContext DictionaryResult.UnsupportedScript(
                word = word,
                message = "Bengali dictionary lookup is not included yet. Online definitions currently support English words."
            )
        }
        val key = word.lowercase()
        memoryCache[key]?.let { return@withContext DictionaryResult.Success(it) }

        val encoded = URLEncoder.encode(key, "UTF-8")
        val req = Request.Builder()
            .url("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded")
            .header("User-Agent", USER_AGENT)
            .build()

        return@withContext try {
            httpClient.newCall(req).execute().use { resp ->
                when {
                    resp.code == 404 -> DictionaryResult.NotFound(
                        word = word,
                        message = "No English definition found for \"$word\"."
                    )
                    !resp.isSuccessful -> DictionaryResult.Error(
                        "Dictionary lookup failed (HTTP ${resp.code}). Please try again later."
                    )
                    else -> {
                        val body = resp.body?.string().orEmpty()
                        val entry = parseDictionaryJson(body, fallbackWord = word)
                        if (entry != null) {
                            memoryCache[key] = entry
                            DictionaryResult.Success(entry)
                        } else {
                            DictionaryResult.NotFound(
                                word = word,
                                message = "No English definition found for \"$word\"."
                            )
                        }
                    }
                }
            }
        } catch (_: IOException) {
            DictionaryResult.Offline(
                word = word,
                message = "No internet connection. Connect to Wi-Fi or mobile data to look up \"$word\"."
            )
        } catch (_: Throwable) {
            DictionaryResult.Error("Could not look up \"$word\" right now.")
        }
    }

    companion object {
        private const val USER_AGENT = "ShabekiPlayer/1.0.0"

        fun parseDictionaryJson(rawJson: String, fallbackWord: String = ""): DictionaryEntry? {
            if (rawJson.isBlank()) return null
            val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return null
            val first = arr.optJSONObject(0) ?: return null
            val word = first.optString("word", fallbackWord).ifBlank { fallbackWord }

            var phonetic = first.optString("phonetic", "").takeIf { it.isNotBlank() }
            if (phonetic == null) {
                val phonetics = first.optJSONArray("phonetics")
                if (phonetics != null) {
                    for (i in 0 until phonetics.length()) {
                        val p = phonetics.optJSONObject(i)?.optString("text", "")?.takeIf { it.isNotBlank() }
                        if (p != null) {
                            phonetic = p
                            break
                        }
                    }
                }
            }

            val meaningsList = mutableListOf<DictionaryMeaning>()
            val meaningsArr = first.optJSONArray("meanings") ?: JSONArray()
            for (i in 0 until meaningsArr.length()) {
                val mObj = meaningsArr.optJSONObject(i) ?: continue
                val pos = mObj.optString("partOfSpeech", "").trim()
                val defsArr = mObj.optJSONArray("definitions") ?: JSONArray()
                val defs = mutableListOf<DictionaryDefinition>()
                for (j in 0 until minOf(defsArr.length(), 4)) {
                    val dObj = defsArr.optJSONObject(j) ?: continue
                    val defText = dObj.optString("definition", "").trim()
                    if (defText.isNotEmpty()) {
                        val ex = dObj.optString("example", "").trim().takeIf { it.isNotEmpty() }
                        defs += DictionaryDefinition(definition = defText, example = ex)
                    }
                }
                if (defs.isNotEmpty()) {
                    meaningsList += DictionaryMeaning(partOfSpeech = pos, definitions = defs)
                }
            }

            if (meaningsList.isEmpty()) return null
            return DictionaryEntry(word = word, phonetic = phonetic, meanings = meaningsList)
        }
    }
}
