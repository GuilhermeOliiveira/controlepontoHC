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
}
