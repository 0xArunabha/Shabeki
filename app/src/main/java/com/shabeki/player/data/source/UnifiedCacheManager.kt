package com.shabeki.player.data.source

import java.io.File

enum class CacheCategory {
    STREAM,
    TRACK,
    BOOK
}

data class CacheEntryRecord(
    val key: String,
    val category: CacheCategory,
    val sizeBytes: Long,
    val lastUsedMs: Long
)

data class CacheEvictionPlan(
    val evictEntries: List<CacheEntryRecord>,
    val totalBeforeBytes: Long,
    val totalAfterBytes: Long,
    val freedBytes: Long
)

/**
 * Pure oldest-first (LRU) cache budget planner covering streamed buffers,
 * downloaded offline tracks, and downloaded offline books/audiobooks together.
 */
object UnifiedCacheManager {

    fun planOldestFirstEviction(
        entries: List<CacheEntryRecord>,
        maxTotalBytes: Long,
        protectedKeys: Set<String> = emptySet()
    ): CacheEvictionPlan {
        val safeMax = maxTotalBytes.coerceAtLeast(0L)
        val totalBefore = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (totalBefore <= safeMax) {
            return CacheEvictionPlan(
                evictEntries = emptyList(),
                totalBeforeBytes = totalBefore,
                totalAfterBytes = totalBefore,
                freedBytes = 0L
            )
        }

        val sortedOldestFirst = entries.sortedWith(
            compareBy<CacheEntryRecord> { it.lastUsedMs }.thenBy { it.key }
        )
        var runningTotal = totalBefore
        val toEvict = mutableListOf<CacheEntryRecord>()
        for (entry in sortedOldestFirst) {
            if (runningTotal <= safeMax) break
            if (entry.key in protectedKeys) continue
            val size = entry.sizeBytes.coerceAtLeast(0L)
            if (size <= 0L) continue
            toEvict += entry
            runningTotal = (runningTotal - size).coerceAtLeast(0L)
        }

        val freed = totalBefore - runningTotal
        return CacheEvictionPlan(
            evictEntries = toEvict,
            totalBeforeBytes = totalBefore,
            totalAfterBytes = runningTotal,
            freedBytes = freed
        )
    }

    /**
     * Collects cached book units (`.epub`, `.txt`, and audiobook directories) inside [booksDir]
     * so they participate fairly in oldest-first pruning. Images folders follow their parent book ID.
     */
    fun collectBookCacheRecords(
        booksDir: File,
        protectedBookIds: Set<String> = emptySet()
    ): List<CacheEntryRecord> {
        if (!booksDir.exists() || !booksDir.isDirectory) return emptyList()
        val children = booksDir.listFiles() ?: return emptyList()
        val grouped = LinkedHashMap<String, MutableList<File>>()

        children.forEach { entry ->
            val rawName = entry.name
            val bookKey = when {
                rawName.endsWith("_imgs") -> rawName.removeSuffix("_imgs")
                entry.isDirectory -> rawName
                else -> rawName.substringBeforeLast('.')
            }
            if (bookKey.isNotBlank()) {
                grouped.getOrPut(bookKey) { mutableListOf() }.add(entry)
            }
        }

        return grouped.mapNotNull { (bookKey, nodes) ->
            if (bookKey in protectedBookIds) return@mapNotNull null
            var bytes = 0L
            var newestTouch = 0L
            nodes.forEach { n ->
                n.walkTopDown().filter { it.isFile }.forEach { f ->
                    bytes += f.length().coerceAtLeast(0L)
                    if (f.lastModified() > newestTouch) newestTouch = f.lastModified()
                }
            }
            if (bytes <= 0L) null
            else CacheEntryRecord(
                key = bookKey,
                category = CacheCategory.BOOK,
                sizeBytes = bytes,
                lastUsedMs = newestTouch
            )
        }
    }
}
