package com.shabeki.player

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.source.ExternalIntentKind
import com.shabeki.player.data.source.SessionResumeEngine
import com.shabeki.player.ui.ShabekiApp
import com.shabeki.player.ui.ShabekiViewModel

data class IncomingBookImport(
    val token: Long,
    val uris: List<Uri>,
    val openSingleImmediately: Boolean
)

data class IncomingAudioPlayback(
    val token: Long,
    val uris: List<Uri>
)

class MainActivity : ComponentActivity() {
    var onVolumeKeyPageTurn: ((Int) -> Boolean)? = null
    private var incomingBookImport by mutableStateOf<IncomingBookImport?>(null)
    private var incomingAudioPlayback by mutableStateOf<IncomingAudioPlayback?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val cachedMode = (application as? ShabekiApplication)
            ?.container
            ?.repository
            ?.peekCachedSurfaceMode()
        val systemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDarkChrome = when (cachedMode) {
            SurfaceMode.KILN_CHARCOAL -> true
            SurfaceMode.DAYLIGHT_STONE -> false
            SurfaceMode.AUTO, null -> systemNight
        }
        val surfaceColorInt = if (initialDarkChrome) {
            ContextCompat.getColor(this, R.color.shabeki_kiln_surface)
        } else {
            ContextCompat.getColor(this, R.color.shabeki_daylight_surface)
        }

        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(surfaceColorInt))
        val systemBarStyle = if (initialDarkChrome) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle
        )
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        val mainViewModel = ViewModelProvider(this)[ShabekiViewModel::class.java]
        val content = findViewById<View>(android.R.id.content)
        val gateDeadlineMs = SystemClock.uptimeMillis() + 220L
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val ready = mainViewModel.uiState.value.isStartupStateReady
                    if (ready || SystemClock.uptimeMillis() >= gateDeadlineMs) {
                        content.viewTreeObserver.removeOnPreDrawListener(this)
                        return true
                    }
                    return false
                }
            }
        )
        setContent {
            ShabekiApp(
                viewModel = mainViewModel,
                incomingBookImport = incomingBookImport,
                onConsumeIncomingBookImport = { incomingBookImport = null },
                incomingAudioPlayback = incomingAudioPlayback,
                onConsumeIncomingAudioPlayback = { incomingAudioPlayback = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val uris = extractIncomingBookUris(intent)
        if (uris.isEmpty()) return

        val audioUris = mutableListOf<Uri>()
        val bookUris = mutableListOf<Uri>()
        val intentMime = intent.type
        uris.forEach { uri ->
            val mime = contentResolver.getType(uri) ?: intentMime
            val displayName = resolveDisplayName(uri)
            when (SessionResumeEngine.classifyExternalMedia(mime, displayName ?: uri.toString())) {
                ExternalIntentKind.AUDIO -> audioUris += uri
                ExternalIntentKind.BOOK -> bookUris += uri
                ExternalIntentKind.UNKNOWN -> Unit
            }
        }

        if (audioUris.isNotEmpty()) {
            incomingAudioPlayback = IncomingAudioPlayback(
                token = System.nanoTime(),
                uris = audioUris
            )
        }
        if (bookUris.isNotEmpty()) {
            val openSingle = action == Intent.ACTION_VIEW || (action == Intent.ACTION_SEND && bookUris.size == 1)
            incomingBookImport = IncomingBookImport(
                token = System.nanoTime(),
                uris = bookUris,
                openSingleImmediately = openSingle
            )
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handler = onVolumeKeyPageTurn
        if (handler != null && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            val step = if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1
            if (handler(step)) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val handler = onVolumeKeyPageTurn
        if (handler != null && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (handler(0)) return true
        }
        return super.onKeyUp(keyCode, event)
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
