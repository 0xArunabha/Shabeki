package com.kissa.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.kissa.player.ui.KissaApp

data class IncomingBookImport(
    val token: Long,
    val uris: List<Uri>,
    val openSingleImmediately: Boolean
)

class MainActivity : ComponentActivity() {
    var onVolumeKeyPageTurn: ((Int) -> Boolean)? = null
    private var incomingBookImport by mutableStateOf<IncomingBookImport?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingBookIntent(intent)
        }
        setContent {
            KissaApp(
                incomingBookImport = incomingBookImport,
                onConsumeIncomingBookImport = { incomingBookImport = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingBookIntent(intent)
    }

    private fun handleIncomingBookIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val uris = extractIncomingBookUris(intent)
        if (uris.isEmpty()) return
        val openSingle = action == Intent.ACTION_VIEW || (action == Intent.ACTION_SEND && uris.size == 1)
        incomingBookImport = IncomingBookImport(
            token = System.nanoTime(),
            uris = uris,
            openSingleImmediately = openSingle
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = onVolumeKeyPageTurn
        if (handler != null && (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val step = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1
                if (handler(step)) return true
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (handler(0)) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

private fun extractIncomingBookUris(intent: Intent): List<Uri> {
    val result = LinkedHashSet<Uri>()
    when (intent.action) {
        Intent.ACTION_VIEW -> {
            intent.data?.let { result += it }
        }
        Intent.ACTION_SEND -> {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { result += it }
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.forEach { result += it }
        }
        else -> return emptyList()
    }
    intent.clipData?.let { clip ->
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i).uri?.let { result += it }
        }
    }
    return result.toList()
}
