package com.shabeki.player.data.source

/**
 * Shared policy for the unified offline/stream cache ceiling (in MiB).
 *
 * `0` represents **Unlimited** (no automatic LRU eviction), allowing offline audio,
 * stream cache, and cached books to grow without hitting an artificial ceiling.
 */
object CacheLimitPolicy {
    const val UNLIMITED_MB: Int = 0
    const val DEFAULT_LIMIT_MB: Int = 2048 // 2 GB
    const val MIN_CAP_MB: Int = 64
    const val MAX_CAP_MB: Int = 32768 // 32 GB
    const val UNLIMITED_SENTINEL_BYTES: Long = Long.MAX_VALUE / 4L

    val PRESETS_MB: List<Int> = listOf(1024, 2048, 4096, 8192, 16384, UNLIMITED_MB)

    fun normalizeLimitMb(limitMb: Int): Int {
        if (limitMb <= UNLIMITED_MB) return UNLIMITED_MB
        return limitMb.coerceIn(MIN_CAP_MB, MAX_CAP_MB)
    }

    fun isUnlimited(limitMb: Int): Boolean = normalizeLimitMb(limitMb) == UNLIMITED_MB

    fun toLimitBytes(limitMb: Int): Long {
        val normalized = normalizeLimitMb(limitMb)
        return if (normalized == UNLIMITED_MB) UNLIMITED_SENTINEL_BYTES
        else normalized.toLong() * 1024L * 1024L
    }

    fun formatCapLabel(limitMb: Int): String {
        val normalized = normalizeLimitMb(limitMb)
        return when {
            normalized == UNLIMITED_MB -> "Unlimited"
            normalized >= 1024 -> "${normalized / 1024} GB"
            else -> "$normalized MB"
        }
    }
}
