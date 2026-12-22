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

    val VideoFilm: ImageVector by lazy {
        ImageVector.Builder(
            name = "VideoFilm",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                horizontalLineTo(15f)
                arcTo(2f, 2f, 0f, false, true, 17f, 8f)
                verticalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 15f, 18f)
                horizontalLineTo(3f)
                arcTo(2f, 2f, 0f, false, true, 1f, 16f)
                verticalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 3f, 6f)
                close()
                moveTo(17f, 10.5f)
                lineTo(22.5f, 7.5f)
                verticalLineTo(16.5f)
                lineTo(17f, 13.5f)
            }
        }.build()
    }

    val MicStudio: ImageVector by lazy {
        ImageVector.Builder(
            name = "MicStudio",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcTo(3f, 3f, 0f, false, true, 15f, 5f)
                verticalLineTo(11f)
                arcTo(3f, 3f, 0f, false, true, 9f, 11f)
                verticalLineTo(5f)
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
        }.build()
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder(
            name = "Play",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(7f, 5f)
                lineTo(19f, 12f)
                lineTo(7f, 19f)
                close()
            }
        }.build()
    }

    val Pause: ImageVector by lazy {
        ImageVector.Builder(
            name = "Pause",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(6f, 5f)
                horizontalLineTo(10f)
                verticalLineTo(19f)
                horizontalLineTo(6f)
                close()
                moveTo(14f, 5f)
                horizontalLineTo(18f)
                verticalLineTo(19f)
                horizontalLineTo(14f)
                close()
            }
        }.build()
    }

    val BackArrow: ImageVector by lazy {
        ImageVector.Builder(
            name = "BackArrow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }.build()
    }

    val ChevronLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronLeft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 6f)
                lineTo(9f, 12f)
                lineTo(15f, 18f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f)
                lineTo(15f, 12f)
                lineTo(9f, 18f)
            }
        }.build()
    }

    val Undo: ImageVector by lazy {
        ImageVector.Builder(
            name = "Undo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 7f)
                lineTo(4f, 11f)
                lineTo(8f, 15f)
                moveTo(4f, 11f)
                horizontalLineTo(14.5f)
                arcTo(4.5f, 4.5f, 0f, false, true, 14.5f, 20f)
                horizontalLineTo(11f)
            }
        }.build()
    }

    val Redo: ImageVector by lazy {
        ImageVector.Builder(
            name = "Redo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 7f)
                lineTo(20f, 11f)
                lineTo(16f, 15f)
                moveTo(20f, 11f)
                horizontalLineTo(9.5f)
                arcTo(4.5f, 4.5f, 0f, false, false, 9.5f, 20f)
                horizontalLineTo(13f)
            }
        }.build()
    }

    val ExportUpload: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExportUpload",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 15f)
                verticalLineTo(4f)
                moveTo(7.5f, 8.5f)
                lineTo(12f, 4f)
                lineTo(16.5f, 8.5f)
                moveTo(4f, 15f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 6f, 20f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 18f)
                verticalLineTo(15f)
            }
        }.build()
    }

    val Scissors: ImageVector by lazy {
        ImageVector.Builder(
            name = "Scissors",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f)
                arcTo(3f, 3f, 0f, true, true, 6f, 3f)
                arcTo(3f, 3f, 0f, true, true, 6f, 9f)
                moveTo(6f, 21f)
                arcTo(3f, 3f, 0f, true, true, 6f, 15f)
                arcTo(3f, 3f, 0f, true, true, 6f, 21f)
                moveTo(20f, 4f)
                lineTo(8.12f, 15.88f)
                moveTo(14.47f, 14.48f)
                lineTo(20f, 20f)
                moveTo(8.12f, 8.12f)
                lineTo(12f, 12f)
            }
        }.build()
    }

    val Sliders: ImageVector by lazy {
        ImageVector.Builder(
            name = "Sliders",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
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
        }.build()
    }

    val CropFrame: ImageVector by lazy {
        ImageVector.Builder(
            name = "CropFrame",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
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
        }.build()
    }

    val SpeedGauge: ImageVector by lazy {
        ImageVector.Builder(
            name = "SpeedGauge",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 14f)
                lineTo(16f, 10f)
                moveTo(3.34f, 17f)
                arcTo(10f, 10f, 0f, true, true, 20.66f, 17f)
            }
        }.build()
    }

    val RotateIcon: ImageVector by lazy {
        ImageVector.Builder(
            name = "RotateIcon",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 18.36f, 5.64f)
                moveTo(21f, 3f)
                verticalLineTo(8f)
                horizontalLineTo(16f)
            }
        }.build()
    }

    val LayersPip: ImageVector by lazy {
        ImageVector.Builder(
            name = "LayersPip",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 5f)
                horizontalLineTo(21f)
                verticalLineTo(19f)
                horizontalLineTo(3f)
                close()
                moveTo(12f, 11f)
                horizontalLineTo(19f)
                verticalLineTo(17f)
                horizontalLineTo(12f)
                close()
            }
        }.build()
    }

    val Subtitles: ImageVector by lazy {
        ImageVector.Builder(
            name = "Subtitles",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 5f)
                horizontalLineTo(21f)
                verticalLineTo(19f)
                horizontalLineTo(3f)
                close()
                moveTo(7f, 13f)
                horizontalLineTo(11f)
                moveTo(14f, 13f)
                horizontalLineTo(17f)
                moveTo(7f, 16f)
                horizontalLineTo(17f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder(
            name = "Trash",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                horizontalLineTo(21f)
                moveTo(8f, 6f)
                verticalLineTo(4f)
                horizontalLineTo(16f)
                verticalLineTo(6f)
                moveTo(6f, 6f)
                lineTo(7f, 20f)
                horizontalLineTo(17f)
                lineTo(18f, 6f)
            }
        }.build()
    }

    val Waveform: ImageVector by lazy {
        ImageVector.Builder(
            name = "Waveform",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 10f)
                verticalLineTo(14f)
                moveTo(8f, 6f)
                verticalLineTo(18f)
                moveTo(12f, 3f)
                verticalLineTo(21f)
                moveTo(16f, 7f)
                verticalLineTo(17f)
                moveTo(20f, 10f)
                verticalLineTo(14f)
            }
        }.build()
    }

    val VolumeOn: ImageVector by lazy {
        ImageVector.Builder(
            name = "VolumeOn",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 5f)
                lineTo(6f, 9f)
                horizontalLineTo(2f)
                verticalLineTo(15f)
                horizontalLineTo(6f)
                lineTo(11f, 19f)
                close()
                moveTo(15.54f, 8.46f)
                arcTo(5f, 5f, 0f, false, true, 15.54f, 15.54f)
                moveTo(18.5f, 5.5f)
                arcTo(9f, 9f, 0f, false, true, 18.5f, 18.5f)
            }
        }.build()
    }

    val VolumeOff: ImageVector by lazy {
        ImageVector.Builder(
            name = "VolumeOff",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 5f)
                lineTo(6f, 9f)
                horizontalLineTo(2f)
                verticalLineTo(15f)
                horizontalLineTo(6f)
                lineTo(11f, 19f)
                close()
                moveTo(22f, 9f)
                lineTo(16f, 15f)
                moveTo(16f, 9f)
                lineTo(22f, 15f)
            }
        }.build()
    }

    val KeyframeDiamond: ImageVector by lazy {
        ImageVector.Builder(
            name = "KeyframeDiamond",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White)
            ) {
                moveTo(12f, 4f)
                lineTo(20f, 12f)
                lineTo(12f, 20f)
                lineTo(4f, 12f)
                close()
            }
        }.build()
    }

    val CheckMark: ImageVector by lazy {
        ImageVector.Builder(
            name = "CheckMark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.5f, 17f)
                lineTo(19f, 7f)
            }
        }.build()
    }

    val Headphones: ImageVector by lazy {
        ImageVector.Builder(
            name = "Headphones",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 18f)
                verticalLineTo(12f)
                arcTo(9f, 9f, 0f, false, true, 21f, 12f)
                verticalLineTo(18f)
                moveTo(21f, 19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 16f, 19f)
                verticalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 18f, 14f)
                horizontalLineTo(21f)
                close()
                moveTo(3f, 19f)
                arcTo(2f, 2f, 0f, false, false, 5f, 21f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 8f, 19f)
                verticalLineTo(16f)
                arcTo(2f, 2f, 0f, false, false, 6f, 14f)
                horizontalLineTo(3f)
                close()
            }
        }.build()
    }

    val Folder: ImageVector by lazy {
        ImageVector.Builder(
            name = "Folder",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 5f)
                horizontalLineTo(9.5f)
                lineTo(11.5f, 7.5f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 9.5f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 19f, 19f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 17f)
                close()
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder(
            name = "Close",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val Timer: ImageVector by lazy {
        ImageVector.Builder(
            name = "Timer",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 3f)
                horizontalLineTo(15f)
                moveTo(12f, 14f)
                lineTo(15f, 11f)
                moveTo(12f, 6f)
                arcTo(8f, 8f, 0f, true, true, 11.99f, 6f)
            }
        }.build()
    }

    val Copy: ImageVector by lazy {
        ImageVector.Builder(
            name = "Copy",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(9f)
                close()
                moveTo(5f, 15f)
                horizontalLineTo(4f)
                verticalLineTo(4f)
                horizontalLineTo(15f)
                verticalLineTo(5f)
            }
        }.build()
    }

    val Duplicate: ImageVector by lazy {
        ImageVector.Builder(
            name = "Duplicate",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 8f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(8f)
                close()
                moveTo(14f, 11f)
                verticalLineTo(17f)
                moveTo(11f, 14f)
                horizontalLineTo(17f)
                moveTo(4f, 16f)
                verticalLineTo(4f)
                horizontalLineTo(16f)
            }
        }.build()
    }

    val CloseCross: ImageVector by lazy {
        ImageVector.Builder(
            name = "CloseCross",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val ResetArrow: ImageVector by lazy {
        ImageVector.Builder(
            name = "ResetArrow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 12f)
                arcTo(8f, 8f, 0f, true, true, 7f, 18.2f)
                moveTo(4f, 6.5f)
                verticalLineTo(12f)
                horizontalLineTo(9.5f)
            }
        }.build()
    }

    val SpeakerOn: ImageVector by lazy {
        ImageVector.Builder(
            name = "SpeakerOn",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 9f)
                horizontalLineTo(8f)
                lineTo(13f, 5f)
                verticalLineTo(19f)
                lineTo(8f, 15f)
                horizontalLineTo(4f)
                close()
                moveTo(16.5f, 8.5f)
                arcTo(5f, 5f, 0f, false, true, 16.5f, 15.5f)
                moveTo(19f, 6f)
                arcTo(8.5f, 8.5f, 0f, false, true, 19f, 18f)
            }
        }.build()
    }

    val SpeakerMute: ImageVector by lazy {
        ImageVector.Builder(
            name = "SpeakerMute",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 9f)
                horizontalLineTo(8f)
                lineTo(13f, 5f)
                verticalLineTo(19f)
                lineTo(8f, 15f)
                horizontalLineTo(4f)
                close()
                moveTo(16.5f, 9.5f)
                lineTo(21f, 14.5f)
                moveTo(21f, 9.5f)
                lineTo(16.5f, 14.5f)
            }
        }.build()
    }

    val CompareSplit: ImageVector by lazy {
        ImageVector.Builder(
            name = "CompareSplit",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                verticalLineTo(20f)
                moveTo(9f, 7f)
                horizontalLineTo(5f)
                verticalLineTo(17f)
                horizontalLineTo(9f)
                moveTo(15f, 7f)
                horizontalLineTo(19f)
                verticalLineTo(17f)
                horizontalLineTo(15f)
            }
        }.build()
    }

    val AdjustLightness: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustLightness",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, true, true, 11.99f, 7.5f)
                close()
                moveTo(12f, 2.5f); verticalLineTo(5f)
                moveTo(12f, 19f); verticalLineTo(21.5f)
                moveTo(2.5f, 12f); horizontalLineTo(5f)
                moveTo(19f, 12f); horizontalLineTo(21.5f)
                moveTo(5.3f, 5.3f); lineTo(7.1f, 7.1f)
                moveTo(16.9f, 16.9f); lineTo(18.7f, 18.7f)
                moveTo(18.7f, 5.3f); lineTo(16.9f, 7.1f)
                moveTo(7.1f, 16.9f); lineTo(5.3f, 18.7f)
            }
        }.build()
    }

    val AdjustContrast: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustContrast",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, false, true, 12f, 20.5f)
                close()
            }
        }.build()
    }

    val AdjustWarmth: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustWarmth",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 4.5f)
                lineTo(19.5f, 8.5f)
                lineTo(11f, 17f)
                arcTo(4f, 4f, 0f, true, true, 7f, 13f)
                close()
            }
        }.build()
    }

    val AdjustSaturation: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustSaturation",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 3f)
                curveTo(12f, 3f, 6f, 10.2f, 6f, 14.5f)
                arcTo(6f, 6f, 0f, false, false, 18f, 14.5f)
                curveTo(18f, 10.2f, 12f, 3f, 12f, 3f)
                close()
            }
        }.build()
    }

    val AdjustHsl: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustHsl",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f
            ) {
                moveTo(12f, 4f)
                arcTo(4.2f, 4.2f, 0f, true, true, 11.99f, 4f)
                close()
                moveTo(8.2f, 11.2f)
                arcTo(4.2f, 4.2f, 0f, true, true, 8.19f, 11.2f)
                close()
                moveTo(15.8f, 11.2f)
                arcTo(4.2f, 4.2f, 0f, true, true, 15.79f, 11.2f)
                close()
            }
        }.build()
    }

    val AdjustHighlight: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustHighlight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(9.2f, 8.5f); verticalLineTo(15.5f)
                moveTo(14.8f, 8.5f); verticalLineTo(15.5f)
                moveTo(9.2f, 12f); horizontalLineTo(14.8f)
            }
        }.build()
    }

    val AdjustShadow: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustShadow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(14.6f, 9.2f)
                curveTo(14.2f, 8.3f, 13.2f, 8f, 12f, 8f)
                curveTo(10.4f, 8f, 9.5f, 8.8f, 9.5f, 9.8f)
                curveTo(9.5f, 11f, 10.6f, 11.5f, 12f, 11.9f)
                curveTo(13.5f, 12.3f, 14.6f, 12.9f, 14.6f, 14.2f)
                curveTo(14.6f, 15.3f, 13.5f, 16f, 12f, 16f)
                curveTo(10.6f, 16f, 9.6f, 15.4f, 9.2f, 14.6f)
            }
        }.build()
    }

    val AdjustVignette: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustVignette",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f)
                horizontalLineTo(20f)
                verticalLineTo(19f)
                horizontalLineTo(4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, true, true, 11.99f, 7.5f)
                close()
            }
        }.build()
    }

    val AdjustSharpen: ImageVector by lazy {
        ImageVector.Builder(
            name = "AdjustSharpen",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                lineTo(20f, 19f)
                horizontalLineTo(4f)
                close()
            }
        }.build()
    }

    val TimerClock: ImageVector by lazy {
        ImageVector.Builder(
            name = "TimerClock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 2.5f)
                horizontalLineTo(14.5f)
                moveTo(12f, 2.5f)
                verticalLineTo(5.5f)
                moveTo(12f, 5.5f)
                arcTo(8f, 8f, 0f, true, true, 11.99f, 5.5f)
                close()
                moveTo(12f, 13.5f)
                lineTo(15.2f, 10.3f)
            }
        }.build()
    }

    val CompareBeforeAfter: ImageVector by lazy {
        ImageVector.Builder(
            name = "CompareBeforeAfter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                verticalLineTo(21f)
                moveTo(9f, 6.5f)
                horizontalLineTo(5.5f)
                arcTo(1.5f, 1.5f, 0f, false, false, 4f, 8f)
                verticalLineTo(16f)
                arcTo(1.5f, 1.5f, 0f, false, false, 5.5f, 17.5f)
                horizontalLineTo(9f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(15f, 6f)
                horizontalLineTo(18.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20f, 7.5f)
                verticalLineTo(16.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 18f)
                horizontalLineTo(15f)
                close()
            }
        }.build()
    }

    val WatermarkBadge: ImageVector by lazy {
        ImageVector.Builder(
            name = "WatermarkBadge",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
                moveTo(8f, 15.5f)
                lineTo(10f, 9f)
                lineTo(12f, 13.5f)
                lineTo(14f, 9f)
                lineTo(16f, 15.5f)
            }
        }.build()
    }

    val ArrowUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f)
                verticalLineTo(5f)
                moveTo(6.5f, 10.5f)
                lineTo(12f, 5f)
                lineTo(17.5f, 10.5f)
            }
        }.build()
    }

    val ArrowDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowDown",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 5f)
                verticalLineTo(19f)
                moveTo(6.5f, 13.5f)
                lineTo(12f, 19f)
                lineTo(17.5f, 13.5f)
            }
        }.build()
    }

    val ArrowLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowLeft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(10.5f, 6.5f)
                lineTo(5f, 12f)
                lineTo(10.5f, 17.5f)
            }
        }.build()
    }

    val ArrowRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12f)
                horizontalLineTo(19f)
                moveTo(13.5f, 6.5f)
                lineTo(19f, 12f)
                lineTo(13.5f, 17.5f)
            }
        }.build()
    }

    val TextTool: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextTool",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 6.5f)
                verticalLineTo(5f)
                horizontalLineTo(19f)
                verticalLineTo(6.5f)
                moveTo(12f, 5f)
                verticalLineTo(19f)
                moveTo(9f, 19f)
                horizontalLineTo(15f)
            }
        }.build()
    }

    val EditPencil: ImageVector by lazy {
        ImageVector.Builder(
            name = "EditPencil",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 20f)
                lineTo(8.5f, 19f)
                lineTo(19f, 8.5f)
                lineTo(15.5f, 5f)
                lineTo(5f, 15.5f)
                close()
                moveTo(13.5f, 7f)
                lineTo(17f, 10.5f)
            }
        }.build()
    }

    val KeyboardInput: ImageVector by lazy {
        ImageVector.Builder(
            name = "KeyboardInput",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7f)
                horizontalLineTo(21f)
                verticalLineTo(17f)
                horizontalLineTo(3f)
                close()
                moveTo(6.5f, 10.5f); horizontalLineTo(7.5f)
                moveTo(10.5f, 10.5f); horizontalLineTo(11.5f)
                moveTo(14.5f, 10.5f); horizontalLineTo(15.5f)
                moveTo(17.5f, 10.5f); horizontalLineTo(18f)
                moveTo(7.5f, 14f); horizontalLineTo(16.5f)
            }
        }.build()
    }

    val ColorPalette: ImageVector by lazy {
        ImageVector.Builder(
            name = "ColorPalette",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, false, 20.5f, 12f)
                curveTo(20.5f, 10.6f, 19.3f, 9.8f, 18f, 9.8f)
                horizontalLineTo(15.5f)
                arcTo(1.5f, 1.5f, 0f, false, false, 14f, 11.3f)
                curveTo(14f, 12.1f, 14.7f, 12.8f, 14.7f, 13.7f)
                arcTo(2.3f, 2.3f, 0f, false, true, 12.4f, 16f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(8.5f, 9.5f); arcTo(1.2f, 1.2f, 0f, true, true, 8.49f, 9.5f); close()
                moveTo(12f, 7.5f); arcTo(1.2f, 1.2f, 0f, true, true, 11.99f, 7.5f); close()
                moveTo(15.8f, 8.2f); arcTo(1.2f, 1.2f, 0f, true, true, 15.79f, 8.2f); close()
            }
        }.build()
    }

    val FormatLines: ImageVector by lazy {
        ImageVector.Builder(
            name = "FormatLines",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); horizontalLineTo(20f)
                moveTo(7f, 10f); horizontalLineTo(17f)
                moveTo(4f, 14f); horizontalLineTo(20f)
                moveTo(7f, 18f); horizontalLineTo(17f)
            }
        }.build()
    }

    val AnimMotion: ImageVector by lazy {
        ImageVector.Builder(
            name = "AnimMotion",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.5f, 6f)
                arcTo(6f, 6f, 0f, true, true, 14.49f, 6f)
                close()
                moveTo(4f, 9f); horizontalLineTo(7f)
                moveTo(3f, 12f); horizontalLineTo(6.5f)
                moveTo(4f, 15f); horizontalLineTo(7f)
            }
        }.build()
    }

    val AlignLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "AlignLeft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); horizontalLineTo(20f)
                moveTo(4f, 10f); horizontalLineTo(14f)
                moveTo(4f, 14f); horizontalLineTo(18f)
                moveTo(4f, 18f); horizontalLineTo(12f)
            }
        }.build()
    }

    val AlignCenter: ImageVector by lazy {
        ImageVector.Builder(
            name = "AlignCenter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); horizontalLineTo(20f)
                moveTo(7f, 10f); horizontalLineTo(17f)
                moveTo(5f, 14f); horizontalLineTo(19f)
                moveTo(8f, 18f); horizontalLineTo(16f)
            }
        }.build()
    }

    val AlignRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "AlignRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); horizontalLineTo(20f)
                moveTo(10f, 10f); horizontalLineTo(20f)
                moveTo(6f, 14f); horizontalLineTo(20f)
                moveTo(12f, 18f); horizontalLineTo(20f)
            }
        }.build()
    }

    val ResizeRotate: ImageVector by lazy {
        ImageVector.Builder(
            name = "ResizeRotate",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 7f)
                lineTo(17f, 17f)
                moveTo(7f, 12f)
                verticalLineTo(7f)
                horizontalLineTo(12f)
                moveTo(17f, 12f)
                verticalLineTo(17f)
                horizontalLineTo(12f)
            }
        }.build()
    }

    val SparklesMagic: ImageVector by lazy {
        ImageVector.Builder(
            name = "SparklesMagic",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 3f)
                lineTo(12.8f, 8.2f)
                lineTo(18f, 10f)
                lineTo(12.8f, 11.8f)
                lineTo(11f, 17f)
                lineTo(9.2f, 11.8f)
                lineTo(4f, 10f)
                lineTo(9.2f, 8.2f)
                close()
                moveTo(18.5f, 14.5f)
                lineTo(19.3f, 16.7f)
                lineTo(21.5f, 17.5f)
                lineTo(19.3f, 18.3f)
                lineTo(18.5f, 20.5f)
                lineTo(17.7f, 18.3f)
                lineTo(15.5f, 17.5f)
                lineTo(17.7f, 16.7f)
                close()
            }
        }.build()
    }

    val CopyClipboard: ImageVector by lazy {
        ImageVector.Builder(
            name = "CopyClipboard",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f)
                horizontalLineTo(19f)
                verticalLineTo(20f)
                horizontalLineTo(9f)
                close()
                moveTo(15f, 9f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                verticalLineTo(15f)
                horizontalLineTo(9f)
            }
        }.build()
    }

    val PasteClipboard: ImageVector by lazy {
        ImageVector.Builder(
            name = "PasteClipboard",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4f)
                horizontalLineTo(15f)
                verticalLineTo(7f)
                horizontalLineTo(9f)
                close()
                moveTo(15f, 5.5f)
                horizontalLineTo(18.5f)
                verticalLineTo(20f)
                horizontalLineTo(5.5f)
                verticalLineTo(5.5f)
                horizontalLineTo(9f)
                moveTo(9f, 12f)
                horizontalLineTo(15f)
                moveTo(9f, 15.5f)
                horizontalLineTo(13.5f)
            }
        }.build()
    }

    val BookmarkSave: ImageVector by lazy {
        ImageVector.Builder(
            name = "BookmarkSave",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                lineTo(12f, 15.8f)
                lineTo(6f, 20f)
                close()
            }
        }.build()
    }

    val InfoGuide: ImageVector by lazy {
        ImageVector.Builder(
            name = "InfoGuide",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
                moveTo(12f, 11f)
                verticalLineTo(16.5f)
                moveTo(12f, 7.8f)
                verticalLineTo(8.2f)
            }
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronDown",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }.build()
    }

    val ChevronUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 15f)
                lineTo(12f, 9f)
                lineTo(18f, 15f)
            }
        }.build()
    }

    val PersonCutout: ImageVector by lazy {
        ImageVector.Builder(
            name = "PersonCutout",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Person head
                moveTo(12f, 5f)
                arcTo(3.2f, 3.2f, 0f, true, true, 11.99f, 5f)
                close()
                // Person shoulders
                moveTo(6.2f, 19.2f)
                curveTo(6.6f, 15.6f, 9f, 14f, 12f, 14f)
                curveTo(15f, 14f, 17.4f, 15.6f, 17.8f, 19.2f)
                // Subtle cutout corner brackets
                moveTo(3f, 6.5f)
                verticalLineTo(3.8f)
                horizontalLineTo(5.7f)
                moveTo(21f, 6.5f)
                verticalLineTo(3.8f)
                horizontalLineTo(18.3f)
            }
        }.build()
    }

    val MotionBlurAnim: ImageVector by lazy {
        ImageVector.Builder(
            name = "MotionBlurAnim",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Lead motion sphere
                moveTo(16.5f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, true, true, 16.49f, 7.5f)
                close()
                // Blurry trailing echoes / speed streaks
                moveTo(9.5f, 8f)
                horizontalLineTo(4.5f)
                moveTo(8.5f, 12f)
                horizontalLineTo(2.5f)
                moveTo(9.5f, 16f)
                horizontalLineTo(4.5f)
            }
        }.build()
    }

    val MaskSquareCircle: ImageVector by lazy {
        ImageVector.Builder(
            name = "MaskSquareCircle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Outer rounded square
                moveTo(5.5f, 3.5f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 5.5f)
                verticalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 20.5f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 18.5f)
                verticalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 3.5f)
                close()
                // Inner circle
                moveTo(12f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, true, true, 11.99f, 7.5f)
                close()
            }
        }.build()
    }

    val AiEditChip: ImageVector by lazy {
        ImageVector.Builder(
            name = "AiEditChip",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // AI Core rounded box
                moveTo(8f, 6f)
                horizontalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 18f, 8f)
                verticalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 16f, 18f)
                horizontalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 16f)
                verticalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 8f, 6f)
                close()
                // Chip pins
                moveTo(9.5f, 3f); verticalLineTo(6f)
                moveTo(14.5f, 3f); verticalLineTo(6f)
                moveTo(9.5f, 18f); verticalLineTo(21f)
                moveTo(14.5f, 18f); verticalLineTo(21f)
                moveTo(3f, 9.5f); horizontalLineTo(6f)
                moveTo(3f, 14.5f); horizontalLineTo(6f)
                moveTo(18f, 9.5f); horizontalLineTo(21f)
                moveTo(18f, 14.5f); horizontalLineTo(21f)
                // Inner AI spark diamond
                moveTo(12f, 9f)
                lineTo(13.2f, 11f)
                lineTo(15f, 12f)
                lineTo(13.2f, 13f)
                lineTo(12f, 15f)
                lineTo(10.8f, 13f)
                lineTo(9f, 12f)
                lineTo(10.8f, 11f)
                close()
            }
        }.build()
    }

    val BackgroundImage: ImageVector by lazy {
        ImageVector.Builder(
            name = "BackgroundImage",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5f)
                horizontalLineTo(20f)
                verticalLineTo(19f)
                horizontalLineTo(4f)
                close()
                moveTo(4f, 15.5f)
                lineTo(9.2f, 11.2f)
                lineTo(13.5f, 14.8f)
                lineTo(16.5f, 12.4f)
                lineTo(20f, 15.5f)
                moveTo(15.2f, 8.8f)
                arcTo(1.2f, 1.2f, 0f, true, true, 15.19f, 8.8f)
                close()
            }
        }.build()
    }

    val StabilizeGimbal: ImageVector by lazy {
        ImageVector.Builder(
            name = "StabilizeGimbal",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Inner steady frame
                moveTo(7f, 7f)
                horizontalLineTo(17f)
                verticalLineTo(17f)
                horizontalLineTo(7f)
                close()
                // Corner gimbal brackets
                moveTo(3f, 8f)
                verticalLineTo(4f)
                horizontalLineTo(8f)
                moveTo(16f, 4f)
                horizontalLineTo(21f)
                verticalLineTo(8f)
                moveTo(21f, 16f)
                verticalLineTo(20f)
                horizontalLineTo(16f)
                moveTo(8f, 20f)
                horizontalLineTo(3f)
                verticalLineTo(16f)
                // Center horizon line
                moveTo(9.5f, 12f)
                horizontalLineTo(14.5f)
            }
        }.build()
    }

    val CameraLens: ImageVector by lazy {
        ImageVector.Builder(
            name = "CameraLens",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                fill = null, stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 8.5f)
                curveTo(3f, 7.4f, 3.9f, 6.5f, 5f, 6.5f)
                horizontalLineTo(7.4f); lineTo(9f, 4.5f); horizontalLineTo(15f)
                lineTo(16.6f, 6.5f); horizontalLineTo(19f)
                curveTo(20.1f, 6.5f, 21f, 7.4f, 21f, 8.5f)
                verticalLineTo(17.5f)
                curveTo(21f, 18.6f, 20.1f, 19.5f, 19f, 19.5f)
                horizontalLineTo(5f)
                curveTo(3.9f, 19.5f, 3f, 18.6f, 3f, 17.5f)
                close()
                moveTo(15.5f, 13f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 13f)
                arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 13f)
            }
        }.build()
    }
}
