package com.ezfinance.app.ui.feature.shared

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp stroke-based icons matching the Shared hub screenshots with zero extra icon-pack deps.
 */
object SharedIcons {

    val Add: ImageVector by lazy {
        ImageVector.Builder("SharedAdd", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }.build()
    }

    val FolderPlus: ImageVector by lazy {
        ImageVector.Builder("SharedFolderPlus", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 5f)
                lineTo(9.2f, 5f)
                lineTo(11.2f, 7.5f)
                lineTo(19f, 7.5f)
                arcTo(2f, 2f, 0f, false, true, 21f, 9.5f)
                lineTo(21f, 17.5f)
                arcTo(2f, 2f, 0f, false, true, 19f, 19.5f)
                lineTo(5f, 19.5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 17.5f)
                close()
                moveTo(12f, 11.2f)
                lineTo(12f, 16.2f)
                moveTo(9.5f, 13.7f)
                lineTo(14.5f, 13.7f)
            }
        }.build()
    }

    val PersonPlus: ImageVector by lazy {
        ImageVector.Builder("SharedPersonPlus", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Head
                moveTo(13f, 8.2f)
                arcTo(3.4f, 3.4f, 0f, true, true, 6.2f, 8.2f)
                arcTo(3.4f, 3.4f, 0f, true, true, 13f, 8.2f)
                // Shoulders
                moveTo(3.2f, 19.2f)
                curveTo(3.2f, 15.8f, 6.1f, 14f, 9.6f, 14f)
                curveTo(12.2f, 14f, 14.3f, 14.9f, 15.4f, 16.4f)
                // Plus
                moveTo(18.5f, 9.2f)
                lineTo(18.5f, 14.8f)
                moveTo(15.7f, 12f)
                lineTo(21.3f, 12f)
            }
        }.build()
    }

    val Link: ImageVector by lazy {
        ImageVector.Builder("SharedLink", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 15.5f)
                lineTo(7.5f, 15.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 7.5f, 8.5f)
                lineTo(9.5f, 8.5f)
                moveTo(14.5f, 8.5f)
                lineTo(16.5f, 8.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 16.5f, 15.5f)
                lineTo(14.5f, 15.5f)
                moveTo(8.5f, 12f)
                lineTo(15.5f, 12f)
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        ImageVector.Builder("SharedBell", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18f, 9.5f)
                arcTo(6f, 6f, 0f, false, false, 6f, 9.5f)
                curveTo(6f, 15f, 4f, 16.5f, 4f, 16.5f)
                lineTo(20f, 16.5f)
                curveTo(20f, 16.5f, 18f, 15f, 18f, 9.5f)
                moveTo(10f, 19.5f)
                arcTo(2.2f, 2.2f, 0f, false, false, 14f, 19.5f)
            }
        }.build()
    }

    val InboxLetter: ImageVector by lazy {
        ImageVector.Builder("SharedInboxLetter", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 5.5f)
                lineTo(20f, 5.5f)
                lineTo(20f, 18.5f)
                lineTo(4f, 18.5f)
                close()
                moveTo(4.5f, 6.8f)
                lineTo(12f, 12.8f)
                lineTo(19.5f, 6.8f)
            }
        }.build()
    }

    val BarChart: ImageVector by lazy {
        ImageVector.Builder("SharedBarChart", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6.5f, 18f)
                lineTo(6.5f, 13f)
                moveTo(12f, 18f)
                lineTo(12f, 7f)
                moveTo(17.5f, 18f)
                lineTo(17.5f, 11f)
            }
        }.build()
    }

    val Receipt: ImageVector by lazy {
        ImageVector.Builder("SharedReceipt", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 4f)
                lineTo(18.5f, 4f)
                lineTo(18.5f, 20f)
                lineTo(15.5f, 18.2f)
                lineTo(12f, 20f)
                lineTo(8.5f, 18.2f)
                lineTo(5.5f, 20f)
                close()
                moveTo(9f, 9f)
                lineTo(15f, 9f)
                moveTo(9f, 12.8f)
                lineTo(15f, 12.8f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder("SharedChevronRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder("SharedChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder("SharedCheck", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.2f)
                lineTo(19f, 7.2f)
            }
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder("SharedSearch", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.5f, 10.5f)
                arcTo(6f, 6f, 0f, true, true, 4.5f, 10.5f)
                arcTo(6f, 6f, 0f, true, true, 16.5f, 10.5f)
                moveTo(15f, 15f)
                lineTo(20f, 20f)
            }
        }.build()
    }

    val MoreVert: ImageVector by lazy {
        ImageVector.Builder("SharedMoreVert", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.5f, 6f); arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 6f); arcTo(1.5f, 1.5f, 0f, true, true, 13.5f, 6f)
                moveTo(13.5f, 12f); arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 12f); arcTo(1.5f, 1.5f, 0f, true, true, 13.5f, 12f)
                moveTo(13.5f, 18f); arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 18f); arcTo(1.5f, 1.5f, 0f, true, true, 13.5f, 18f)
            }
        }.build()
    }

    val Handshake: ImageVector by lazy {
        ImageVector.Builder("SharedHandshake", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 12f); lineTo(8f, 7f); lineTo(12f, 9f); lineTo(16f, 7f); lineTo(21f, 12f)
                moveTo(6.5f, 12.5f); lineTo(10.5f, 16.5f); arcTo(1.5f, 1.5f, 0f, false, false, 12.6f, 16.5f)
                lineTo(17.5f, 12.5f)
                moveTo(10f, 11f); lineTo(12.5f, 13.5f)
            }
        }.build()
    }

    val Banknote: ImageVector by lazy {
        ImageVector.Builder("SharedBanknote", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 7f); lineTo(21f, 7f); lineTo(21f, 17f); lineTo(3f, 17f); close()
                moveTo(14.5f, 12f); arcTo(2.5f, 2.5f, 0f, true, true, 9.5f, 12f); arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 12f)
                moveTo(6.5f, 12f); lineTo(6.6f, 12f)
                moveTo(17.4f, 12f); lineTo(17.5f, 12f)
            }
        }.build()
    }

    val Copy: ImageVector by lazy {
        ImageVector.Builder("SharedCopy", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 20f); lineTo(9f, 20f); close()
                moveTo(5f, 15f); lineTo(5f, 4f); lineTo(15f, 4f)
            }
        }.build()
    }

    val HelpCircle: ImageVector by lazy {
        ImageVector.Builder("SharedHelpCircle", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 3f, 12f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(9.4f, 9.4f); curveTo(9.4f, 7.8f, 10.6f, 7f, 12f, 7f); curveTo(13.5f, 7f, 14.5f, 7.9f, 14.5f, 9.2f)
                curveTo(14.5f, 10.5f, 13.5f, 11.1f, 12f, 12f); lineTo(12f, 13.3f)
                moveTo(12f, 16.5f); lineTo(12.05f, 16.5f)
            }
        }.build()
    }

    val Clock: ImageVector by lazy {
        ImageVector.Builder("SharedClock", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 3f, 12f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(12f, 7.2f); lineTo(12f, 12.2f); lineTo(15.5f, 14f)
            }
        }.build()
    }

    val ChatBubble: ImageVector by lazy {
        ImageVector.Builder("SharedChatBubble", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20f, 11.5f); arcTo(7.5f, 7.5f, 0f, true, true, 6.2f, 15.8f)
                lineTo(4f, 20f); lineTo(8.5f, 18.4f)
                arcTo(7.5f, 7.5f, 0f, false, false, 20f, 11.5f)
                close()
            }
        }.build()
    }

    val Sms: ImageVector by lazy {
        ImageVector.Builder("SharedSms", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 16f); lineTo(9f, 16f); lineTo(4f, 20f); close()
                moveTo(8.5f, 11f); lineTo(8.6f, 11f)
                moveTo(12f, 11f); lineTo(12.1f, 11f)
                moveTo(15.5f, 11f); lineTo(15.6f, 11f)
            }
        }.build()
    }

    val Sliders: ImageVector by lazy {
        ImageVector.Builder("SharedSliders", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4f, 7f); lineTo(10f, 7f)
                moveTo(14f, 7f); lineTo(20f, 7f)
                moveTo(4f, 12f); lineTo(14f, 12f)
                moveTo(18f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17f); lineTo(7f, 17f)
                moveTo(11f, 17f); lineTo(20f, 17f)
                moveTo(12f, 5.2f); lineTo(12f, 8.8f)
                moveTo(16f, 10.2f); lineTo(16f, 13.8f)
                moveTo(9f, 15.2f); lineTo(9f, 18.8f)
            }
        }.build()
    }

    val Edit: ImageVector by lazy {
        ImageVector.Builder("SharedEdit", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19.2f, 8.3f)
                arcTo(2.1f, 2.1f, 0f, false, false, 16.2f, 5.3f)
                lineTo(5.5f, 16f); close()
                moveTo(14.5f, 7f); lineTo(17.5f, 10f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder("SharedTrash", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 19.5f); lineTo(16.5f, 19.5f); lineTo(17.5f, 7f)
                moveTo(10f, 11f); lineTo(10f, 16f)
                moveTo(14f, 11f); lineTo(14f, 16f)
            }
        }.build()
    }

    val Share: ImageVector by lazy {
        ImageVector.Builder("SharedShare", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.5f, 6f); arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 6f); arcTo(2.5f, 2.5f, 0f, true, true, 19.5f, 6f)
                moveTo(9.5f, 12f); arcTo(2.5f, 2.5f, 0f, true, true, 4.5f, 12f); arcTo(2.5f, 2.5f, 0f, true, true, 9.5f, 12f)
                moveTo(19.5f, 18f); arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 18f); arcTo(2.5f, 2.5f, 0f, true, true, 19.5f, 18f)
                moveTo(9.2f, 10.7f); lineTo(14.8f, 7.3f)
                moveTo(9.2f, 13.3f); lineTo(14.8f, 16.7f)
            }
        }.build()
    }

    val Calendar: ImageVector by lazy {
        ImageVector.Builder("SharedCalendar", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close()
                moveTo(4f, 10.5f); lineTo(20f, 10.5f)
                moveTo(8f, 3.8f); lineTo(8f, 6.2f)
                moveTo(16f, 3.8f); lineTo(16f, 6.2f)
            }
        }.build()
    }

    val PlusCircle: ImageVector by lazy {
        ImageVector.Builder("SharedPlusCircle", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 3f, 12f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(12f, 8f); lineTo(12f, 16f)
                moveTo(8f, 12f); lineTo(16f, 12f)
            }
        }.build()
    }

    val Users: ImageVector by lazy {
        ImageVector.Builder("SharedUsers", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.2f, 8.2f); arcTo(3.2f, 3.2f, 0f, true, true, 5.8f, 8.2f); arcTo(3.2f, 3.2f, 0f, true, true, 12.2f, 8.2f)
                moveTo(3f, 19f); curveTo(3f, 15.8f, 5.6f, 14f, 9f, 14f); curveTo(12.4f, 14f, 15f, 15.8f, 15f, 19f)
                moveTo(15.6f, 5.5f); arcTo(2.7f, 2.7f, 0f, false, true, 15.6f, 10.9f)
                moveTo(17.2f, 14.3f); curveTo(19.3f, 14.9f, 21f, 16.5f, 21f, 19f)
            }
        }.build()
    }

    val Wallet: ImageVector by lazy {
        ImageVector.Builder("SharedWallet", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 6.5f); lineTo(18.5f, 6.5f); arcTo(1.5f, 1.5f, 0f, false, true, 20f, 8f)
                lineTo(20f, 18f); arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 19.5f)
                lineTo(4.5f, 19.5f); arcTo(1.5f, 1.5f, 0f, false, true, 3f, 18f); lineTo(3f, 8f); arcTo(1.5f, 1.5f, 0f, false, true, 4f, 6.5f)
                moveTo(15f, 13f); lineTo(20f, 13f)
                moveTo(16.5f, 13f); lineTo(16.6f, 13f)
            }
        }.build()
    }

    /** Crisp top-right outgoing arrow (↗) used for "I gave". */
    val ArrowOutRight: ImageVector by lazy {
        ImageVector.Builder("SharedArrowOutRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 17f)
                lineTo(17f, 7f)
                moveTo(9f, 7f)
                lineTo(17f, 7f)
                lineTo(17f, 15f)
            }
        }.build()
    }

    /** Crisp bottom-left incoming arrow (↙) used for "I got". */
    val ArrowInLeft: ImageVector by lazy {
        ImageVector.Builder("SharedArrowInLeft", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(17f, 7f)
                lineTo(7f, 17f)
                moveTo(15f, 17f)
                lineTo(7f, 17f)
                lineTo(7f, 9f)
            }
        }.build()
    }
}
