package com.example.meuprojeto.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Conjunto consistente de ícones vetoriais estilo Lucide (grid 24x24, traço 2f, bordas arredondadas).
 * Sem dependência de emojis ou caracteres Unicode para controles estruturais.
 */
object PontoIcons {
    private val strokeBrush = SolidColor(Color.Black)

    private fun lucideIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private fun ImageVector.Builder.strokePath(block: PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = strokeBrush,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    val Clock: ImageVector by lazy {
        lucideIcon("Clock") {
            strokePath {
                moveTo(12f, 2f)
                arcTo(10f, 10f, 0f, true, true, 11.99f, 2f)
                close()
            }
            strokePath {
                moveTo(12f, 6f)
                verticalLineTo(12f)
                lineTo(16f, 14f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        lucideIcon("ChevronLeft") {
            strokePath {
                moveTo(15f, 18f)
                lineTo(9f, 12f)
                lineTo(15f, 6f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lucideIcon("ChevronRight") {
            strokePath {
                moveTo(9f, 18f)
                lineTo(15f, 12f)
                lineTo(9f, 6f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        lucideIcon("Sliders") {
            strokePath {
                moveTo(4f, 6f); lineTo(10f, 6f)
                moveTo(14f, 6f); lineTo(20f, 6f)
                moveTo(10f, 3f); lineTo(10f, 9f)
                moveTo(4f, 12f); lineTo(14f, 12f)
                moveTo(18f, 12f); lineTo(20f, 12f)
                moveTo(14f, 9f); lineTo(14f, 15f)
                moveTo(4f, 18f); lineTo(8f, 18f)
                moveTo(12f, 18f); lineTo(20f, 18f)
                moveTo(8f, 15f); lineTo(8f, 21f)
            }
        }
    }

    val FileSpreadsheet: ImageVector by lazy {
        lucideIcon("FileSpreadsheet") {
            strokePath {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f)
                close()
            }
            strokePath {
                moveTo(14f, 2f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
            }
            strokePath {
                moveTo(8f, 13f); horizontalLineTo(16f)
                moveTo(8f, 17f); horizontalLineTo(16f)
                moveTo(12f, 11f); verticalLineTo(19f)
            }
        }
    }

    val Download: ImageVector by lazy {
        lucideIcon("Download") {
            strokePath {
                moveTo(21f, 15f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(15f)
            }
            strokePath {
                moveTo(7f, 10f)
                lineTo(12f, 15f)
                lineTo(17f, 10f)
                moveTo(12f, 15f)
                verticalLineTo(3f)
            }
        }
    }

    val Share: ImageVector by lazy {
        lucideIcon("Share") {
            strokePath {
                moveTo(18f, 3f)
                arcTo(3f, 3f, 0f, true, true, 17.99f, 3f)
                close()
                moveTo(6f, 9f)
                arcTo(3f, 3f, 0f, true, true, 5.99f, 9f)
                close()
                moveTo(18f, 15f)
                arcTo(3f, 3f, 0f, true, true, 17.99f, 15f)
                close()
            }
            strokePath {
                moveTo(8.59f, 13.51f); lineTo(15.42f, 17.49f)
                moveTo(15.41f, 6.51f); lineTo(8.59f, 10.49f)
            }
        }
    }

    val LogIn: ImageVector by lazy {
        lucideIcon("LogIn") {
            strokePath {
                moveTo(15f, 3f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 5f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(15f)
            }
            strokePath {
                moveTo(10f, 17f); lineTo(15f, 12f); lineTo(10f, 7f)
                moveTo(15f, 12f); horizontalLineTo(3f)
            }
        }
    }

    val LogOut: ImageVector by lazy {
        lucideIcon("LogOut") {
            strokePath {
                moveTo(9f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f)
                horizontalLineTo(9f)
            }
            strokePath {
                moveTo(16f, 17f); lineTo(21f, 12f); lineTo(16f, 7f)
                moveTo(21f, 12f); horizontalLineTo(9f)
            }
        }
    }

    val Coffee: ImageVector by lazy {
        lucideIcon("Coffee") {
            strokePath {
                moveTo(17f, 8f)
                horizontalLineTo(18f)
                arcTo(4f, 4f, 0f, false, true, 18f, 16f)
                horizontalLineTo(17f)
            }
            strokePath {
                moveTo(3f, 8f)
                horizontalLineTo(17f)
                verticalLineTo(17f)
                arcTo(4f, 4f, 0f, false, true, 13f, 21f)
                horizontalLineTo(7f)
                arcTo(4f, 4f, 0f, false, true, 3f, 17f)
                close()
            }
            strokePath {
                moveTo(6f, 2f); verticalLineTo(4f)
                moveTo(10f, 2f); verticalLineTo(4f)
                moveTo(14f, 2f); verticalLineTo(4f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        lucideIcon("CheckCircle") {
            strokePath {
                moveTo(22f, 11.08f)
                verticalLineTo(12f)
                arcTo(10f, 10f, 0f, true, true, 16.07f, 2.86f)
            }
            strokePath {
                moveTo(9f, 11f)
                lineTo(12f, 14f)
                lineTo(22f, 4f)
            }
        }
    }

    val Check: ImageVector by lazy {
        lucideIcon("Check") {
            strokePath {
                moveTo(20f, 6f)
                lineTo(9f, 17f)
                lineTo(4f, 12f)
            }
        }
    }

    val CalendarCheck: ImageVector by lazy {
        lucideIcon("CalendarCheck") {
            strokePath {
                moveTo(8f, 2f); verticalLineTo(6f)
                moveTo(16f, 2f); verticalLineTo(6f)
                moveTo(3f, 10f); horizontalLineTo(21f)
            }
            strokePath {
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 6f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 20f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 5f, 4f)
                close()
            }
            strokePath {
                moveTo(9f, 16f); lineTo(11f, 18f); lineTo(15f, 14f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        lucideIcon("Calendar") {
            strokePath {
                moveTo(8f, 2f); verticalLineTo(6f)
                moveTo(16f, 2f); verticalLineTo(6f)
                moveTo(3f, 10f); horizontalLineTo(21f)
            }
            strokePath {
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 6f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 20f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 5f, 4f)
                close()
            }
        }
    }

    val Edit: ImageVector by lazy {
        lucideIcon("Edit") {
            strokePath {
                moveTo(11f, 4f)
                horizontalLineTo(4f)
                arcTo(2f, 2f, 0f, false, false, 2f, 6f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 4f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(13f)
            }
            strokePath {
                moveTo(18.5f, 2.5f)
                arcTo(2.12f, 2.12f, 0f, false, true, 21.5f, 5.5f)
                lineTo(12f, 15f)
                lineTo(8f, 16f)
                lineTo(9f, 12f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        lucideIcon("Trash") {
            strokePath {
                moveTo(3f, 6f); horizontalLineTo(21f)
                moveTo(19f, 6f); verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 17f, 22f)
                horizontalLineTo(7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 20f)
                verticalLineTo(6f)
                moveTo(8f, 6f); verticalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 10f, 2f)
                horizontalLineTo(14f)
                arcTo(2f, 2f, 0f, false, true, 16f, 4f)
                verticalLineTo(6f)
            }
        }
    }

    val NoteText: ImageVector by lazy {
        lucideIcon("NoteText") {
            strokePath {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f)
                close()
            }
            strokePath {
                moveTo(14f, 2f); verticalLineTo(8f); horizontalLineTo(20f)
                moveTo(8f, 13f); horizontalLineTo(16f)
                moveTo(8f, 17f); horizontalLineTo(13f)
            }
        }
    }

    val Close: ImageVector by lazy {
        lucideIcon("Close") {
            strokePath {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    val TrendingUp: ImageVector by lazy {
        lucideIcon("TrendingUp") {
            strokePath {
                moveTo(22f, 7f)
                lineTo(13.5f, 15.5f)
                lineTo(8.5f, 10.5f)
                lineTo(2f, 17f)
            }
            strokePath {
                moveTo(16f, 7f)
                horizontalLineTo(22f)
                verticalLineTo(13f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        lucideIcon("Sun") {
            strokePath {
                moveTo(12f, 8f)
                arcTo(4f, 4f, 0f, true, true, 11.99f, 8f)
                close()
            }
            strokePath {
                moveTo(12f, 2f); verticalLineTo(4f)
                moveTo(12f, 20f); verticalLineTo(22f)
                moveTo(4.93f, 4.93f); lineTo(6.34f, 6.34f)
                moveTo(17.66f, 17.66f); lineTo(19.07f, 19.07f)
                moveTo(2f, 12f); horizontalLineTo(4f)
                moveTo(20f, 12f); horizontalLineTo(22f)
                moveTo(6.34f, 17.66f); lineTo(4.93f, 19.07f)
                moveTo(19.07f, 4.93f); lineTo(17.66f, 6.34f)
            }
        }
    }

    val User: ImageVector by lazy {
        lucideIcon("User") {
            strokePath {
                moveTo(19f, 21f)
                verticalLineTo(19f)
                arcTo(4f, 4f, 0f, false, false, 15f, 15f)
                horizontalLineTo(9f)
                arcTo(4f, 4f, 0f, false, false, 5f, 19f)
                verticalLineTo(21f)
            }
            strokePath {
                moveTo(12f, 3f)
                arcTo(4f, 4f, 0f, true, true, 11.99f, 3f)
                close()
            }
        }
    }

    val Mail: ImageVector by lazy {
        lucideIcon("Mail") {
            strokePath {
                moveTo(4f, 4f)
                horizontalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 22f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 20f)
                horizontalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 2f, 18f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 4f)
                close()
            }
            strokePath {
                moveTo(22f, 7f)
                lineTo(13.03f, 12.7f)
                arcTo(1.94f, 1.94f, 0f, false, true, 10.97f, 12.7f)
                lineTo(2f, 7f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        lucideIcon("Lock") {
            strokePath {
                moveTo(5f, 11f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 13f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 20f)
                verticalLineTo(13f)
                arcTo(2f, 2f, 0f, false, true, 5f, 11f)
                close()
            }
            strokePath {
                moveTo(7f, 11f)
                verticalLineTo(7f)
                arcTo(5f, 5f, 0f, false, true, 17f, 7f)
                verticalLineTo(11f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        lucideIcon("Eye") {
            strokePath {
                moveTo(2f, 12f)
                curveTo(4.5f, 7f, 8f, 5f, 12f, 5f)
                curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
                curveTo(19.5f, 17f, 16f, 19f, 12f, 19f)
                curveTo(8f, 19f, 4.5f, 17f, 2f, 12f)
                close()
            }
            strokePath {
                moveTo(12f, 9f)
                arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
                close()
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        lucideIcon("EyeOff") {
            strokePath {
                moveTo(9.88f, 9.88f)
                arcTo(3f, 3f, 0f, true, false, 14.12f, 14.12f)
            }
            strokePath {
                moveTo(10.73f, 5.08f)
                curveTo(11.15f, 5.03f, 11.57f, 5f, 12f, 5f)
                curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
                curveTo(21.2f, 13.6f, 20.1f, 14.95f, 18.8f, 16f)
                moveTo(6.61f, 6.61f)
                curveTo(4.8f, 7.8f, 3.2f, 9.6f, 2f, 12f)
                curveTo(4.5f, 17f, 8f, 19f, 12f, 19f)
                curveTo(13.6f, 19f, 15.1f, 18.6f, 16.5f, 17.9f)
            }
            strokePath {
                moveTo(2f, 2f); lineTo(22f, 22f)
            }
        }
    }

    val IdCard: ImageVector by lazy {
        lucideIcon("IdCard") {
            strokePath {
                moveTo(3f, 5f)
                horizontalLineTo(21f)
                arcTo(2f, 2f, 0f, false, true, 23f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 21f, 19f)
                horizontalLineTo(3f)
                arcTo(2f, 2f, 0f, false, true, 1f, 17f)
                verticalLineTo(7f)
                arcTo(2f, 2f, 0f, false, true, 3f, 5f)
                close()
            }
            strokePath {
                moveTo(8f, 9.5f)
                arcTo(1.5f, 1.5f, 0f, true, true, 7.99f, 9.5f)
                close()
                moveTo(5.5f, 15.5f)
                curveTo(5.8f, 13.8f, 6.8f, 13f, 8f, 13f)
                curveTo(9.2f, 13f, 10.2f, 13.8f, 10.5f, 15.5f)
                moveTo(14f, 10f); horizontalLineTo(19f)
                moveTo(14f, 14f); horizontalLineTo(18f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        lucideIcon("Plus") {
            strokePath {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    val AlertTriangle: ImageVector by lazy {
        lucideIcon("AlertTriangle") {
            strokePath {
                moveTo(10.29f, 3.86f)
                lineTo(1.82f, 18f)
                arcTo(2f, 2f, 0f, false, false, 3.53f, 21f)
                horizontalLineTo(20.47f)
                arcTo(2f, 2f, 0f, false, false, 22.18f, 18f)
                lineTo(13.71f, 3.86f)
                arcTo(2f, 2f, 0f, false, false, 10.29f, 3.86f)
                close()
            }
            strokePath {
                moveTo(12f, 9f); verticalLineTo(13f)
                moveTo(12f, 17f); horizontalLineTo(12.01f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        lucideIcon("Refresh") {
            strokePath {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, false, false, 6f, 5.3f)
                lineTo(3f, 8f)
                moveTo(3f, 3f); verticalLineTo(8f); horizontalLineTo(8f)
            }
            strokePath {
                moveTo(3f, 12f)
                arcTo(9f, 9f, 0f, false, false, 18f, 18.7f)
                lineTo(21f, 16f)
                moveTo(16f, 16f); horizontalLineTo(21f); verticalLineTo(21f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        lucideIcon("Upload") {
            strokePath {
                moveTo(21f, 15f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(15f)
            }
            strokePath {
                moveTo(17f, 8f)
                lineTo(12f, 3f)
                lineTo(7f, 8f)
                moveTo(12f, 3f)
                verticalLineTo(15f)
            }
        }
    }

    val GoogleG: ImageVector by lazy {
        ImageVector.Builder(
            name = "GoogleG",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color(0xFF4285F4))) {
                moveTo(22.56f, 12.25f)
                curveTo(22.56f, 11.47f, 22.49f, 10.72f, 22.36f, 10f)
                horizontalLineTo(12f)
                verticalLineTo(14.26f)
                horizontalLineTo(17.92f)
                curveTo(17.66f, 15.63f, 16.88f, 16.79f, 15.71f, 17.57f)
                verticalLineTo(20.34f)
                horizontalLineTo(19.28f)
                curveTo(21.36f, 18.42f, 22.56f, 15.6f, 22.56f, 12.25f)
                close()
            }
            path(fill = SolidColor(Color(0xFF34A853))) {
                moveTo(12f, 23f)
                curveTo(14.97f, 23f, 17.46f, 22.02f, 19.28f, 20.34f)
                lineTo(15.71f, 17.57f)
                curveTo(14.73f, 18.23f, 13.48f, 18.63f, 12f, 18.63f)
                curveTo(9.14f, 18.63f, 6.71f, 16.7f, 5.84f, 14.1f)
                horizontalLineTo(2.18f)
                verticalLineTo(16.94f)
                curveTo(3.99f, 20.53f, 7.7f, 23f, 12f, 23f)
                close()
            }
            path(fill = SolidColor(Color(0xFFFBBC05))) {
                moveTo(5.84f, 14.09f)
                curveTo(5.62f, 13.43f, 5.49f, 12.73f, 5.49f, 12f)
                curveTo(5.49f, 11.27f, 5.62f, 10.57f, 5.84f, 9.91f)
                verticalLineTo(7.07f)
                horizontalLineTo(2.18f)
                curveTo(1.43f, 8.55f, 1f, 10.22f, 1f, 12f)
                curveTo(1f, 13.78f, 1.43f, 15.45f, 2.18f, 16.93f)
                lineTo(5.84f, 14.09f)
                close()
            }
            path(fill = SolidColor(Color(0xFFEA4335))) {
                moveTo(12f, 5.38f)
                curveTo(13.62f, 5.38f, 15.06f, 5.94f, 16.21f, 7.02f)
                lineTo(19.36f, 3.87f)
                curveTo(17.45f, 2.09f, 14.97f, 1f, 12f, 1f)
                curveTo(7.7f, 1f, 3.99f, 3.47f, 2.18f, 7.07f)
                lineTo(5.84f, 9.91f)
                curveTo(6.71f, 7.31f, 9.14f, 5.38f, 12f, 5.38f)
                close()
            }
        }.build()
    }
}
