package com.shabeki.player.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.smoothStep
import com.shabeki.player.ui.components.walnutPanel
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography

/** The listening bar's settle: quick off the mark, long soft landing. */
internal val DeckEase = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)

/** One key in the drawer's tray. A toggle has a [lamp]; a key that opens a page has none. */
internal class DeckDrawerKey(
    val legend: String,
    val icon: ImageVector,
    val contentDescription: String,
    val lamp: Boolean?,
    val onClick: () -> Unit
)

/**
 * The drawer front under the transport: one walnut strip that opens the tray of sound, timer and queue
 * keys. Its lamp is lit while one of the toggles inside is on, and [status] says which.
 */
@Composable
internal fun DeckDrawerFront(
    open: Boolean,
    anyLit: Boolean,
    status: String?,
    openness: () -> Float,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .height(44.dp)
            .walnutPanel(parts, cornerRadius = 8.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClickLabel = if (open) "Hide sound, sleep, speed and queue" else "Show sound, sleep, speed and queue",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onToggle()
                }
            )
            .semantics { stateDescription = if (open) "Open" else "Closed" }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LampDot(on = anyLit, size = 7.dp)
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = status ?: "More controls",
            style = typo.uiLabel.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = ShabekiIcons.ExpandLess,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = 180f * openness() }
        )
    }
}

/**
 * The drawer's tray: a second bank of keys that takes the transport's place while the drawer is open,
 * laid out like the transport (names printed above, keys in a bed) so the two read as one deck. It rises
 * out of the drawer front, and its keys come up one after another.
 */
@Composable
internal fun DeckDrawerTray(
    keys: List<DeckDrawerKey>,
    openness: () -> Float,
    modifier: Modifier = Modifier
) {
    val parts = currentPartColors()
    Column(
        modifier = modifier
            .graphicsLayer {
                val o = openness()
                // The tray arrives once the keys have mostly faded, and leaves first on the way back.
                // Each draw fades by itself: during the short overlap that looks the same as fading
                // the tray as one picture, without the GPU painting it offscreen on every frame.
                alpha = smoothStep(0.2f, 0.6f, o)
                translationY = (1f - o) * 22.dp.toPx()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            // The tray covers the transport while it is out: touches on it go no further.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 7.dp, end = 7.dp, bottom = 6.dp)
                .clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            keys.forEach { key -> TransportLegend(key.legend, Modifier.weight(1f)) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .walnutPanel(parts, cornerRadius = 8.dp)
                .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            keys.forEachIndexed { index, key ->
                ShabekiKey(
                    onClick = key.onClick,
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            // Each key comes up a beat after the one before it.
                            val t = ((openness() - index * 0.07f) / 0.62f).coerceIn(0f, 1f)
                            translationY = (1f - DeckEase.transform(t)) * 12.dp.toPx()
                        },
                    finish = KeyFinish.Cap,
                    lamp = key.lamp,
                    depth = TransportKeyDepth,
                    minFaceHeight = TransportKeyFace,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    onClickLabel = key.contentDescription
                ) {
                    Icon(
                        imageVector = key.icon,
                        contentDescription = key.contentDescription,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

/**
 * For the transport while the drawer is out: it sinks a little and fades under the tray, and is
 * hidden from accessibility services while covered.
 */
internal fun Modifier.deckDrawerRecede(covered: Boolean, openness: () -> Float): Modifier =
    this
        .graphicsLayer {
            val o = openness()
            alpha = 1f - smoothStep(0f, 0.35f, o)
            translationY = o * 10.dp.toPx()
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)

/**
 * For everything above the drawer while it is out: it dims toward [dimColor], and a touch anywhere on
 * it closes the drawer instead of reaching what is underneath.
 */
internal fun Modifier.deckDrawerScrim(
    active: Boolean,
    openness: () -> Float,
    dimColor: Color,
    onDismiss: () -> Unit
): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            val o = openness()
            if (o > 0.002f) drawRect(dimColor, alpha = 0.6f * o)
        }
        .then(
            if (active) {
                Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        onDismiss()
                    }
                }
            } else {
                Modifier
            }
        )
