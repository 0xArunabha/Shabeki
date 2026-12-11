package com.shabeki.player.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography

/*
 * Paper surfaces: sheets, dialogs and menus are cut from the same paper as the room, with square
 * corners and grain, instead of Material's rounded tonal containers.
 */

private val SheetTabStripHeight = 18.dp
private val SheetTabWidth = 76.dp
private val SheetTabHeight = 13.dp
private val SheetTabSlant = 9.dp

/**
 * The top inset (the status bar's height, in px) that [PaperSheet] hands to Material's sheet, read the same way.
 * A sheet's content sits below it, and its padding shrinks from this to nothing as the sheet moves down
 * from the top of the screen, so it is needed to tell where something on a rising sheet will come to rest.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun paperSheetTopInsetPx(): Int =
    BottomSheetDefaults.windowInsets.only(WindowInsetsSides.Top).getTop(LocalDensity.current)

/**
 * A bottom sheet as a sheet of paper pulled up from below, with an index tab at the top for a
 * grip. Keeps Material's sheet behaviour (drag, fling, scrim, back) and its parameter names, so
 * it drops in for ModalBottomSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = LocalShabekiColors.current.surfaceContainerLow,
    contentColor: Color = LocalShabekiColors.current.onSurface,
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    grain: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val parts = currentPartColors()
    val paperParts = partColorsFor(dark = containerColor.luminance() < 0.4f)
    // Material's own sheet insets, split: the top side stays outside the paper (so a tall sheet's
    // tab sits below the status bar) and the rest pads the paper's content, with paper behind it.
    val sheetInsets = BottomSheetDefaults.windowInsets
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = RectangleShape,
        // The paper is painted below (tab and body) so the tab can stand above the sheet's edge.
        containerColor = Color.Transparent,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        scrimColor = parts.scrim,
        dragHandle = { PaperSheetTab(paper = containerColor, shadow = parts.shadow) },
        contentWindowInsets = { sheetInsets.only(WindowInsetsSides.Top) },
        properties = properties
    ) {
        CompositionLocalProvider(LocalPartColors provides paperParts) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(containerColor)
                    .then(if (grain) Modifier.paperGrainBackground() else Modifier)
                    .windowInsetsPadding(
                        sheetInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun PaperSheetTab(paper: Color, shadow: Color) {
    val colors = LocalShabekiColors.current
    val grip = colors.outline.copy(alpha = 0.6f)
    val path = remember { Path() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SheetTabStripHeight)
            .semantics { contentDescription = "Drag handle" }
            .drawBehind {
                val hairline = 1.dp.toPx()
                // The paper's own shadow along its top edge, cast onto the dimmed room.
                val shadowDepth = 6.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, shadow.copy(alpha = shadow.alpha * 0.55f)),
                        startY = size.height - shadowDepth,
                        endY = size.height
                    ),
                    topLeft = Offset(0f, size.height - shadowDepth),
                    size = Size(size.width, shadowDepth)
                )
                val tabWidth = SheetTabWidth.toPx()
                val tabTop = size.height - SheetTabHeight.toPx()
                val slant = SheetTabSlant.toPx()
                val left = (size.width - tabWidth) / 2f
                path.reset()
                path.moveTo(left + slant, tabTop)
                path.lineTo(left + tabWidth - slant, tabTop)
                path.lineTo(left + tabWidth, size.height + hairline)
                path.lineTo(left, size.height + hairline)
                path.close()
                drawPath(path, paper)
                val centerX = size.width / 2f
                for (i in -2..2) {
                    val x = centerX + i * 4.dp.toPx()
                    drawLine(
                        color = grip,
                        start = Offset(x, tabTop + 4.dp.toPx()),
                        end = Offset(x, size.height - 2.5.dp.toPx()),
                        strokeWidth = hairline,
                        cap = StrokeCap.Round
                    )
                }
            }
    )
}

/**
 * A dialog printed on a slip of paper. The confirm action becomes an ivory key and the dismiss
 * action stays printed. Same parameter names as Material's AlertDialog, so it drops in.
 */
@Composable
fun PaperDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = PaperDialogDefaults.containerColor(),
    titleContentColor: Color = LocalShabekiColors.current.onSurface,
    textContentColor: Color = LocalShabekiColors.current.onSurfaceVariant,
    properties: DialogProperties = DialogProperties()
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val paperParts = partColorsFor(dark = containerColor.luminance() < 0.4f)
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(LocalPartColors provides paperParts) {
            Column(
                modifier = modifier
                    .widthIn(min = 280.dp, max = 560.dp)
                    .shadow(elevation = 16.dp, shape = RectangleShape)
                    .background(containerColor)
                    .paperGrainBackground()
                    .padding(start = 24.dp, end = 16.dp, top = 22.dp, bottom = 12.dp)
            ) {
                if (title != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides titleContentColor,
                        LocalTextStyle provides typo.trackHeadline.copy(color = titleContentColor)
                    ) {
                        Box(modifier = Modifier.padding(end = 8.dp)) { title() }
                    }
                    // A short brass rule under the title, like a letterpress card.
                    Spacer(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .width(28.dp)
                            .height(1.5.dp)
                            .background(colors.tertiary)
                    )
                }
                if (text != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides textContentColor,
                        LocalTextStyle provides typo.body.copy(color = textContentColor)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(top = 14.dp, end = 8.dp)
                        ) {
                            text()
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissButton != null) {
                        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                            dismissButton()
                        }
                    }
                    CompositionLocalProvider(
                        LocalContentColor provides colors.onSurface,
                        LocalPrintedButtonAsKey provides true
                    ) {
                        confirmButton()
                    }
                }
            }
        }
    }
}

object PaperDialogDefaults {
    /** A lighter slip than the room at night; the freshest paper by day. */
    @Composable
    fun containerColor(): Color {
        val colors = LocalShabekiColors.current
        return if (colors.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLowest
    }
}

/** A menu printed on a paper slip. Drop-in for Material's DropdownMenu. */
@Composable
fun PaperMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    containerColor: Color = PaperDialogDefaults.containerColor(),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalShabekiColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.paperGrainBackground(),
        offset = offset,
        shape = RectangleShape,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colors.outlineVariant),
        content = content
    )
}
