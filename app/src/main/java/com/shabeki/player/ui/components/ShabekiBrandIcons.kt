package com.shabeki.player.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Shared geometric Lagoon vector icons representing Shabeki's core destinations and states.
 */
object ShabekiBrandIcons {

    val Hot: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShabekiHot",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.5f, 2.5f)
                curveTo(13.5f, 2.5f, 19.0f, 7.2f, 19.0f, 13.0f)
                curveTo(19.0f, 17.4f, 15.9f, 21.0f, 12.0f, 21.0f)
                curveTo(8.1f, 21.0f, 5.0f, 17.4f, 5.0f, 13.0f)
                curveTo(5.0f, 10.6f, 6.2f, 8.3f, 7.8f, 6.8f)
                curveTo(7.5f, 8.6f, 8.5f, 10.0f, 9.7f, 10.4f)
                curveTo(9.2f, 7.2f, 11.2f, 4.3f, 13.5f, 2.5f)
                close()
            }
        }.build()
    }

    val ListeningRoom: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShabekiListeningRoom",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 13f)
                verticalLineTo(11f)
                curveTo(4f, 6.6f, 7.6f, 3f, 12f, 3f)
                curveTo(16.4f, 3f, 20f, 6.6f, 20f, 11f)
                verticalLineTo(13f)
                moveTo(4f, 14f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.5f, 11.5f)
                horizontalLineTo(7.5f)
                verticalLineTo(19f)
                horizontalLineTo(6.5f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4f, 16.5f)
                close()
                moveTo(20f, 14f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.5f, 11.5f)
                horizontalLineTo(16.5f)
                verticalLineTo(19f)
                horizontalLineTo(17.5f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20f, 16.5f)
                close()
            }
        }.build()
    }

    val ReadingRoom: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShabekiReadingRoom",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2f, 6f)
                curveTo(5.5f, 4.5f, 9f, 5f, 12f, 7f)
                curveTo(15f, 5f, 18.5f, 4.5f, 22f, 6f)
                verticalLineTo(19f)
                curveTo(18.5f, 17.5f, 15f, 18f, 12f, 20f)
                curveTo(9f, 18f, 5.5f, 17.5f, 2f, 19f)
                close()
                moveTo(12f, 7f)
                verticalLineTo(20f)
            }
        }.build()
    }

    val Saved: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShabekiSaved",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 3f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20f, 5f)
                verticalLineTo(21f)
                lineTo(12f, 16.8f)
                lineTo(4f, 21f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6f, 3f)
                close()
            }
        }.build()
    }

    val NowPlaying: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShabekiNowPlaying",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(5f, 15f)
                verticalLineTo(9f)
                moveTo(10f, 19f)
                verticalLineTo(5f)
                moveTo(15f, 16f)
                verticalLineTo(8f)
                moveTo(20f, 13f)
                verticalLineTo(11f)
            }
        }.build()
    }
}
