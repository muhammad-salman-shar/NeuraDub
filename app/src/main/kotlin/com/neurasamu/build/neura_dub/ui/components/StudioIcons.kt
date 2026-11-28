package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object StudioIcons {

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    val VideoFilm: ImageVector by lazy {
        icon("VideoFilm") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                lineTo(15f, 6f)
                arcTo(2f, 2f, 0f, false, true, 17f, 8f)
                lineTo(17f, 16f)
                arcTo(2f, 2f, 0f, false, true, 15f, 18f)
                lineTo(3f, 18f)
                arcTo(2f, 2f, 0f, false, true, 1f, 16f)
                lineTo(1f, 8f)
                arcTo(2f, 2f, 0f, false, true, 3f, 6f)
                close()
                moveTo(17f, 10f)
                lineTo(23f, 7f)
                lineTo(23f, 17f)
                lineTo(17f, 14f)
            }
        }
    }

    val MicStudio: ImageVector by lazy {
        icon("MicStudio") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcTo(3f, 3f, 0f, false, true, 15f, 5f)
                lineTo(15f, 11f)
                arcTo(3f, 3f, 0f, false, true, 9f, 11f)
                lineTo(9f, 5f)
                arcTo(3f, 3f, 0f, false, true, 12f, 2f)
                close()
                moveTo(19f, 10f)
                verticalLineTo(11f)
                arcTo(7f, 7f, 0f, false, true, 5f, 11f)
                verticalLineTo(10f)
                moveTo(12f, 18f)
                verticalLineTo(22f)
                moveTo(8f, 22f)
                horizontalLineTo(16f)
            }
        }
    }

    val BackArrow: ImageVector by lazy {
        icon("BackArrow") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(12f, 19f)
                lineTo(5f, 12f)
                lineTo(12f, 5f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 18f)
                lineTo(9f, 12f)
                lineTo(15f, 6f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        icon("Undo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 14f)
                lineTo(4f, 9f)
                lineTo(9f, 4f)
                moveTo(4f, 9f)
                horizontalLineTo(14.5f)
                arcTo(5.5f, 5.5f, 0f, true, true, 14.5f, 20f)
                horizontalLineTo(11f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        icon("Redo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 14f)
                lineTo(20f, 9f)
                lineTo(15f, 4f)
                moveTo(20f, 9f)
                horizontalLineTo(9.5f)
                arcTo(5.5f, 5.5f, 0f, true, false, 9.5f, 20f)
                horizontalLineTo(13f)
            }
        }
    }

    val ExportUpload: ImageVector by lazy {
        icon("ExportUpload") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 16f)
                verticalLineTo(4f)
                moveTo(7f, 9f)
                lineTo(12f, 4f)
                lineTo(17f, 9f)
                moveTo(4f, 15f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, false, 6f, 21f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 19f)
                verticalLineTo(15f)
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
                moveTo(6f, 4f)
                lineTo(20f, 12f)
                lineTo(6f, 20f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            path(fill = SolidColor(Color.White)) {
                moveTo(6f, 4f)
                horizontalLineTo(10f)
                verticalLineTo(20f)
                horizontalLineTo(6f)
                close()
                moveTo(14f, 4f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val Scissors: ImageVector by lazy {
        icon("Scissors") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 6f)
                moveTo(8.5f, 6f)
                arcTo(2.5f, 2.5f, 0f, true, true, 3.5f, 6f)
                arcTo(2.5f, 2.5f, 0f, true, true, 8.5f, 6f)
                moveTo(8.5f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 3.5f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 8.5f, 18f)
                moveTo(20f, 4f)
                lineTo(8.12f, 15.88f)
                moveTo(14.47f, 14.48f)
                lineTo(20f, 20f)
                moveTo(8.12f, 8.12f)
                lineTo(12f, 12f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 21f)
                verticalLineTo(14f)
                moveTo(4f, 10f)
                verticalLineTo(3f)
                moveTo(12f, 21f)
                verticalLineTo(12f)
                moveTo(12f, 8f)
                verticalLineTo(3f)
                moveTo(20f, 21f)
                verticalLineTo(16f)
                moveTo(20f, 12f)
                verticalLineTo(3f)
                moveTo(1f, 14f)
                horizontalLineTo(7f)
                moveTo(9f, 8f)
                horizontalLineTo(15f)
                moveTo(17f, 16f)
                horizontalLineTo(23f)
            }
        }
    }

    val CropFrame: ImageVector by lazy {
        icon("CropFrame") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 2f)
                verticalLineTo(16f)
                arcTo(2f, 2f, 0f, false, false, 8f, 18f)
                horizontalLineTo(22f)
                moveTo(18f, 22f)
                verticalLineTo(8f)
                arcTo(2f, 2f, 0f, false, false, 16f, 6f)
                horizontalLineTo(2f)
            }
        }
    }

    val RotateIcon: ImageVector by lazy {
        icon("RotateIcon") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 18.36f, 5.64f)
                lineTo(21f, 8f)
                moveTo(21f, 3f)
                verticalLineTo(8f)
                horizontalLineTo(16f)
            }
        }
    }

    val Waveform: ImageVector by lazy {
        icon("Waveform") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3f, 10f)
                verticalLineTo(14f)
                moveTo(7f, 6f)
                verticalLineTo(18f)
                moveTo(11f, 3f)
                verticalLineTo(21f)
                moveTo(15f, 7f)
                verticalLineTo(17f)
                moveTo(19f, 5f)
                verticalLineTo(19f)
                moveTo(22f, 10f)
                verticalLineTo(14f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                horizontalLineTo(21f)
                moveTo(8f, 6f)
                verticalLineTo(4f)
                arcTo(1f, 1f, 0f, false, true, 9f, 3f)
                horizontalLineTo(15f)
                arcTo(1f, 1f, 0f, false, true, 16f, 4f)
                verticalLineTo(6f)
                moveTo(19f, 6f)
                lineTo(18f, 20f)
                arcTo(2f, 2f, 0f, false, true, 16f, 22f)
                horizontalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 20f)
                lineTo(5f, 6f)
            }
        }
    }

    val LayersPip: ImageVector by lazy {
        icon("LayersPip") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                lineTo(2f, 7f)
                lineTo(12f, 12f)
                lineTo(22f, 7f)
                close()
                moveTo(2f, 12f)
                lineTo(12f, 17f)
                lineTo(22f, 12f)
                moveTo(2f, 17f)
                lineTo(12f, 22f)
                lineTo(22f, 17f)
            }
        }
    }

    val Subtitles: ImageVector by lazy {
        icon("Subtitles") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f)
                horizontalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 22f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 20f, 19f)
                horizontalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 2f, 17f)
                verticalLineTo(7f)
                arcTo(2f, 2f, 0f, false, true, 4f, 5f)
                close()
                moveTo(6f, 13f)
                horizontalLineTo(11f)
                moveTo(14f, 13f)
                horizontalLineTo(18f)
                moveTo(6f, 16f)
                horizontalLineTo(15f)
            }
        }
    }

    val SpeedGauge: ImageVector by lazy {
        icon("SpeedGauge") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                arcTo(9f, 9f, 0f, false, true, 21f, 13f)
                arcTo(9f, 9f, 0f, false, true, 18.36f, 19.36f)
                moveTo(5.64f, 19.36f)
                arcTo(9f, 9f, 0f, false, true, 12f, 4f)
                moveTo(12f, 13f)
                lineTo(16f, 9f)
            }
        }
    }
}
