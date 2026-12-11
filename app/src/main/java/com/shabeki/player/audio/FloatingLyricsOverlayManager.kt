package com.shabeki.player.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.shabeki.player.MainActivity
import com.shabeki.player.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight, draggable system overlay bubble rendering the current & upcoming synced lyric lines
 * on top of other apps when the user enables Floating lyrics and grants overlay permission.
 */
class FloatingLyricsOverlayManager(
    private val context: Context,
    private val onUserClosed: () -> Unit
) {
    private val windowManager: WindowManager? =
        context.getSystemService(WindowManager::class.java)

    private var rootView: LinearLayout? = null
    private var headerTitleView: TextView? = null
    private var currentLineView: TextView? = null
    private var nextLineView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lastRenderedKey: String? = null
    private var savedX: Int? = null
    private var savedY: Int? = null

    fun showOrUpdate(
        snapshot: LiveLyricsSnapshot?,
        trackTitle: String,
        trackArtist: String
    ) {
        if (!canDrawOverlays(context)) {
            hide()
            return
        }
        val wm = windowManager ?: return
        if (snapshot == null || snapshot.currentLine.isBlank()) {
            hide()
            return
        }

        ensureAttached(wm)
        if (rootView == null) return
        val key = "$trackTitle|$trackArtist|${snapshot.currentLine}|${snapshot.nextLine}"
        if (key == lastRenderedKey) return
        val lineChanged = currentLineView?.text?.toString() != snapshot.currentLine
        lastRenderedKey = key

        val headerText = if (trackArtist.isNotBlank()) "$trackTitle, $trackArtist" else trackTitle
        headerTitleView?.text = headerText

        currentLineView?.let { tv ->
            if (lineChanged && tv.text.isNotEmpty()) {
                tv.animate().cancel()
                tv.alpha = 0.35f
                tv.text = snapshot.currentLine
                tv.animate().alpha(1f).setDuration(180L).start()
            } else {
                tv.text = snapshot.currentLine
            }
        }

        nextLineView?.let { tv ->
            if (snapshot.nextLine.isNotBlank() && snapshot.nextLine != snapshot.currentLine) {
                tv.visibility = View.VISIBLE
                tv.text = snapshot.nextLine
            } else {
                tv.visibility = View.GONE
            }
        }
    }

    fun hide() {
        val view = rootView ?: return
        rootView = null
        headerTitleView = null
        currentLineView = null
        nextLineView = null
        layoutParams = null
        lastRenderedKey = null
        runCatching { windowManager?.removeViewImmediate(view) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureAttached(wm: WindowManager) {
        if (rootView != null) return

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels.coerceAtLeast(320)
        val screenH = dm.heightPixels.coerceAtLeast(480)
        val cardW = minOf((screenW * 0.84f).roundToInt(), dpToPx(320))
        val marginPx = dpToPx(12)

        val serifItalic = runCatching { ResourcesCompat.getFont(context, R.font.newsreader_italic) }
            .getOrNull() ?: Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        val sansRegular = runCatching { ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular) }
            .getOrNull() ?: Typeface.SANS_SERIF
        val sansSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.ibm_plex_sans_semibold) }
            .getOrNull() ?: Typeface.DEFAULT_BOLD

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(16).toFloat()
            setColor(0xEB101618.toInt())
            setStroke(dpToPx(1), 0x4D53BFB4)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            elevation = dpToPx(8).toFloat()
            setPadding(dpToPx(14), dpToPx(10), dpToPx(10), dpToPx(12))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(context).apply {
            setTextColor(0xFFFFB761.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = sansSemiBold
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeTv = TextView(context).apply {
            text = "×"
            setTextColor(0xFF9EB0B2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            val size = dpToPx(28)
            layoutParams = LinearLayout.LayoutParams(size, size)
            contentDescription = "Close floating lyrics"
            setOnClickListener {
                hide()
                onUserClosed()
            }
        }

        topRow.addView(titleTv)
        topRow.addView(closeTv)

        val curTv = TextView(context).apply {
            setTextColor(0xFFEDEAE2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = serifItalic
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dpToPx(4), dpToPx(4), 0)
        }

        val nxtTv = TextView(context).apply {
            setTextColor(0xAA9EB0B2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = sansRegular
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dpToPx(3), dpToPx(4), 0)
            visibility = View.GONE
        }

        container.addView(topRow)
        container.addView(curTv)
        container.addView(nxtTv)

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val lp = WindowManager.LayoutParams(
            cardW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (savedX ?: ((screenW - cardW) / 2)).coerceIn(marginPx, (screenW - cardW - marginPx).coerceAtLeast(marginPx))
            y = (savedY ?: dpToPx(88)).coerceIn(marginPx, (screenH - dpToPx(120) - marginPx).coerceAtLeast(marginPx))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setFitInsetsTypes(0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            title = "Shabeki floating lyrics"
        }

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var dragging = false

        container.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startWinX = lp.x
                    startWinY = lp.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).roundToInt()
                    val dy = (event.rawY - downRawY).roundToInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        val curDm = context.resources.displayMetrics
                        val curW = curDm.widthPixels.coerceAtLeast(320)
                        val curH = curDm.heightPixels.coerceAtLeast(480)
                        val maxX = (curW - view.width.coerceAtLeast(cardW) - marginPx).coerceAtLeast(marginPx)
                        val maxY = (curH - view.height.coerceAtLeast(dpToPx(72)) - marginPx).coerceAtLeast(marginPx)
                        lp.x = (startWinX + dx).coerceIn(marginPx, maxX)
                        lp.y = (startWinY + dy).coerceIn(marginPx, maxY)
                        savedX = lp.x
                        savedY = lp.y
                        runCatching { wm.updateViewLayout(container, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        val openApp = Intent(context, MainActivity::class.java).apply {
                            setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        runCatching { context.startActivity(openApp) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, lp)
            rootView = container
            headerTitleView = titleTv
            currentLineView = curTv
            nextLineView = nxtTv
            layoutParams = lp
        }
    }

    private fun dpToPx(dp: Int): Int =
        (dp * context.resources.displayMetrics.density).roundToInt()

    companion object {
        fun canDrawOverlays(context: Context): Boolean =
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

        fun openOverlaySettings(context: Context) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
