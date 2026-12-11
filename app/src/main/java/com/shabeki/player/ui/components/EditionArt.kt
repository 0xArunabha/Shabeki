package com.shabeki.player.ui.components

import android.content.res.Resources
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The printed Country Edition covers, decoded once and kept. A cover is an 800 px picture that takes about 50 ms to
 * decode on this phone, and every place that shows one (the sleeve in the crate, the sleeve in the air, the sheet's own
 * cover) used to decode it again on the main thread, the last two in the very frame of a tap. The system's resource
 * cache holds a decoded picture only until the next collection, so it does not spare that.
 */
internal object EditionArt {
    // There are six editions, about 2.5 MB each once decoded.
    private val kept = LruCache<Int, ImageBitmap>(6)

    fun peek(resId: Int): ImageBitmap? = synchronized(kept) { kept.get(resId) }

    /** The decoded cover; decodes on the calling thread if it is not kept yet. */
    fun get(res: Resources, resId: Int): ImageBitmap {
        peek(resId)?.let { return it }
        val decoded = ImageBitmap.imageResource(res, resId)
        synchronized(kept) { kept.put(resId, decoded) }
        return decoded
    }

    /** Decodes a cover off the main thread, ahead of the first place that shows it. */
    suspend fun preload(res: Resources, resId: Int) {
        if (peek(resId) == null) withContext(Dispatchers.Default) { get(res, resId) }
    }
}

/** The decoded Country Edition cover [resId]: at once when it is kept, otherwise decoded here and kept. */
@Composable
internal fun rememberEditionArt(resId: Int): ImageBitmap {
    val res = LocalContext.current.resources
    return remember(resId) { EditionArt.get(res, resId) }
}
