package dev.takeoff.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Generated Material Symbols Rounded icons:
 * https://fonts.googleapis.com/css2?family=Material+Symbols+Rounded?var=opsz,wght,FILL,GRAD,ROND@40,700,1,0,50
 */
object Symbols {
    private fun symbol(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 40f,
            viewportHeight = 40f,
        ).apply(block).build()
    }

    val Mic: ImageVector by lazy {
        symbol("Mic") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 24.5f)
                quadToRelative(-2.2f, 0f, -3.7f, -1.5f)
                reflectiveQuadToRelative(-1.5f, -3.7f)
                verticalLineTo(9.8f)
                quadToRelative(0f, -2.2f, 1.5f, -3.7f)
                reflectiveQuadToRelative(3.7f, -1.5f)
                quadToRelative(2.2f, 0f, 3.7f, 1.5f)
                reflectiveQuadToRelative(1.5f, 3.7f)
                verticalLineToRelative(9.5f)
                quadToRelative(0f, 2.2f, -1.5f, 3.7f)
                reflectiveQuadToRelative(-3.7f, 1.5f)
                close()
                moveTo(18.5f, 34.5f)
                verticalLineToRelative(-4.5f)
                quadToRelative(-4.1f, -0.6f, -6.8f, -3.6f)
                reflectiveQuadToRelative(-2.7f, -7.1f)
                horizontalLineToRelative(3f)
                quadToRelative(0f, 3.3f, 2.3f, 5.6f)
                reflectiveQuadToRelative(5.7f, 2.3f)
                quadToRelative(3.4f, 0f, 5.7f, -2.3f)
                reflectiveQuadToRelative(2.3f, -5.6f)
                horizontalLineToRelative(3f)
                quadToRelative(0f, 4.1f, -2.7f, 7.1f)
                reflectiveQuadToRelative(-6.8f, 3.6f)
                verticalLineToRelative(4.5f)
                close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        symbol("Stop") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.5f, 28.5f)
                quadToRelative(-1.2f, 0f, -2.1f, -0.9f)
                reflectiveQuadToRelative(-0.9f, -2.1f)
                verticalLineTo(14.5f)
                quadToRelative(0f, -1.2f, 0.9f, -2.1f)
                reflectiveQuadToRelative(2.1f, -0.9f)
                horizontalLineToRelative(17f)
                quadToRelative(1.2f, 0f, 2.1f, 0.9f)
                reflectiveQuadToRelative(0.9f, 2.1f)
                verticalLineToRelative(11f)
                quadToRelative(0f, 1.2f, -0.9f, 2.1f)
                reflectiveQuadToRelative(-2.1f, 0.9f)
                close()
            }
        }
    }

    val PlayArrow: ImageVector by lazy {
        symbol("PlayArrow") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.5f, 31f)
                verticalLineTo(9f)
                lineToRelative(17.5f, 11f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        symbol("Check") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.9f, 29.8f)
                lineToRelative(-8.3f, -8.3f)
                lineToRelative(2.4f, -2.4f)
                lineToRelative(5.9f, 5.9f)
                lineToRelative(14.1f, -14.1f)
                lineToRelative(2.4f, 2.4f)
                close()
            }
        }
    }

    val MoreVert: ImageVector by lazy {
        symbol("MoreVert") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 13f)
                quadToRelative(-1.3f, 0f, -2.2f, -0.9f)
                reflectiveQuadToRelative(-0.9f, -2.2f)
                quadToRelative(0f, -1.3f, 0.9f, -2.2f)
                reflectiveQuadToRelative(2.2f, -0.9f)
                quadToRelative(1.3f, 0f, 2.2f, 0.9f)
                reflectiveQuadToRelative(0.9f, 2.2f)
                quadToRelative(0f, 1.3f, -0.9f, 2.2f)
                reflectiveQuadToRelative(-2.2f, 0.9f)
                close()
                moveTo(20f, 23f)
                quadToRelative(-1.3f, 0f, -2.2f, -0.9f)
                reflectiveQuadToRelative(-0.9f, -2.2f)
                quadToRelative(0f, -1.3f, 0.9f, -2.2f)
                reflectiveQuadToRelative(2.2f, -0.9f)
                quadToRelative(1.3f, 0f, 2.2f, 0.9f)
                reflectiveQuadToRelative(0.9f, 2.2f)
                quadToRelative(0f, 1.3f, -0.9f, 2.2f)
                reflectiveQuadToRelative(-2.2f, 0.9f)
                close()
                moveTo(20f, 33f)
                quadToRelative(-1.3f, 0f, -2.2f, -0.9f)
                reflectiveQuadToRelative(-0.9f, -2.2f)
                quadToRelative(0f, -1.3f, 0.9f, -2.2f)
                reflectiveQuadToRelative(2.2f, -0.9f)
                quadToRelative(1.3f, 0f, 2.2f, 0.9f)
                reflectiveQuadToRelative(0.9f, 2.2f)
                quadToRelative(0f, 1.3f, -0.9f, 2.2f)
                reflectiveQuadToRelative(-2.2f, 0.9f)
                close()
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        symbol("ArrowBack") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.2f, 21.7f)
                lineToRelative(9.1f, 9.1f)
                lineToRelative(-2.4f, 2.4f)
                lineTo(6.7f, 20f)
                lineTo(19.9f, 6.8f)
                lineToRelative(2.4f, 2.4f)
                lineToRelative(-9.1f, 9.1f)
                horizontalLineToRelative(20.1f)
                verticalLineToRelative(3.4f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        symbol("Settings") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.2f, 35.2f)
                lineToRelative(-1.1f, -5.1f)
                quadToRelative(-0.9f, -0.4f, -1.7f, -0.9f)
                reflectiveQuadToRelative(-1.5f, -1.2f)
                lineToRelative(-5f, 1.6f)
                lineToRelative(-3.8f, -6.6f)
                lineToRelative(3.9f, -3.5f)
                quadToRelative(-0.1f, -0.5f, -0.1f, -1f)
                verticalLineToRelative(-1.9f)
                quadToRelative(0f, -0.5f, 0.1f, -1f)
                lineToRelative(-3.9f, -3.5f)
                lineToRelative(3.8f, -6.6f)
                lineToRelative(5f, 1.6f)
                quadToRelative(0.7f, -0.7f, 1.5f, -1.2f)
                reflectiveQuadToRelative(1.7f, -0.9f)
                lineToRelative(1.1f, -5.1f)
                horizontalLineToRelative(7.6f)
                lineToRelative(1.1f, 5.1f)
                quadToRelative(0.9f, 0.4f, 1.7f, 0.9f)
                reflectiveQuadToRelative(1.5f, 1.2f)
                lineToRelative(5f, -1.6f)
                lineToRelative(3.8f, 6.6f)
                lineToRelative(-3.9f, 3.5f)
                quadToRelative(0.1f, 0.5f, 0.1f, 1f)
                verticalLineToRelative(1.9f)
                quadToRelative(0f, 0.5f, -0.1f, 1f)
                lineToRelative(3.9f, 3.5f)
                lineToRelative(-3.8f, 6.6f)
                lineToRelative(-5f, -1.6f)
                quadToRelative(-0.7f, 0.7f, -1.5f, 1.2f)
                reflectiveQuadToRelative(-1.7f, 0.9f)
                lineToRelative(-1.1f, 5.1f)
                close()
                moveTo(20f, 25.5f)
                quadToRelative(2.3f, 0f, 3.9f, -1.6f)
                reflectiveQuadToRelative(1.6f, -3.9f)
                quadToRelative(0f, -2.3f, -1.6f, -3.9f)
                reflectiveQuadToRelative(-3.9f, -1.6f)
                quadToRelative(-2.3f, 0f, -3.9f, 1.6f)
                reflectiveQuadToRelative(-1.6f, 3.9f)
                quadToRelative(0f, 2.3f, 1.6f, 3.9f)
                reflectiveQuadToRelative(3.9f, 1.6f)
                close()
            }
        }
    }

    val Bolt: ImageVector by lazy {
        symbol("Bolt") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.6f, 35.8f)
                lineToRelative(2.1f, -11.3f)
                horizontalLineToRelative(-7.5f)
                lineToRelative(13.2f, -20.3f)
                horizontalLineToRelative(2.3f)
                lineToRelative(-2.1f, 11.3f)
                horizontalLineToRelative(7.5f)
                lineToRelative(-13.2f, 20.3f)
                close()
            }
        }
    }

    val Shield: ImageVector by lazy {
        symbol("Shield") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 35.6f)
                quadToRelative(-6.1f, -1.6f, -9.8f, -6.9f)
                reflectiveQuadToRelative(-3.7f, -11.9f)
                verticalLineTo(8.3f)
                lineTo(20f, 3.4f)
                lineToRelative(13.5f, 4.9f)
                verticalLineToRelative(8.5f)
                quadToRelative(0f, 6.6f, -3.7f, 11.9f)
                reflectiveQuadToRelative(-9.8f, 6.9f)
                close()
            }
        }
    }

    val AccessibilityNew: ImageVector by lazy {
        symbol("AccessibilityNew") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 10.5f)
                quadToRelative(-1.4f, 0f, -2.4f, -1f)
                reflectiveQuadToRelative(-1f, -2.4f)
                quadToRelative(0f, -1.4f, 1f, -2.4f)
                reflectiveQuadToRelative(2.4f, -1f)
                quadToRelative(1.4f, 0f, 2.4f, 1f)
                reflectiveQuadToRelative(1f, 2.4f)
                quadToRelative(0f, 1.4f, -1f, 2.4f)
                reflectiveQuadToRelative(-2.4f, 1f)
                close()
                moveTo(14.5f, 36f)
                verticalLineTo(15.8f)
                horizontalLineToRelative(-9f)
                verticalLineToRelative(-3.3f)
                horizontalLineToRelative(29f)
                verticalLineToRelative(3.3f)
                horizontalLineToRelative(-9f)
                verticalLineTo(36f)
                horizontalLineToRelative(-3.3f)
                verticalLineTo(25.2f)
                horizontalLineToRelative(-4.4f)
                verticalLineTo(36f)
                close()
            }
        }
    }

    val Refresh: ImageVector by lazy {
        symbol("Refresh") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 33.4f)
                quadToRelative(-5.6f, 0f, -9.5f, -3.9f)
                reflectiveQuadToRelative(-3.9f, -9.5f)
                quadToRelative(0f, -5.6f, 3.9f, -9.5f)
                reflectiveQuadToRelative(9.5f, -3.9f)
                quadToRelative(3.1f, 0f, 5.8f, 1.3f)
                reflectiveQuadToRelative(4.5f, 3.5f)
                verticalLineTo(7f)
                horizontalLineToRelative(3.3f)
                verticalLineToRelative(10.8f)
                horizontalLineTo(22.8f)
                verticalLineToRelative(-3.3f)
                horizontalLineToRelative(5.3f)
                quadToRelative(-1.4f, -2.2f, -3.6f, -3.4f)
                reflectiveQuadToRelative(-4.5f, -1.2f)
                quadToRelative(-4.2f, 0f, -7.1f, 2.9f)
                reflectiveQuadToRelative(-2.9f, 7.2f)
                quadToRelative(0f, 4.2f, 2.9f, 7.1f)
                reflectiveQuadToRelative(7.1f, 2.9f)
                quadToRelative(3.3f, 0f, 6f, -1.9f)
                reflectiveQuadToRelative(3.6f, -5.1f)
                horizontalLineToRelative(3.5f)
                quadToRelative(-1.1f, 4.7f, -4.8f, 7.6f)
                reflectiveQuadToRelative(-8.3f, 2.8f)
                close()
            }
        }
    }

    val Send: ImageVector by lazy {
        symbol("Send") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(5.2f, 33.4f)
                verticalLineTo(22.9f)
                lineTo(18.5f, 20f)
                lineTo(5.2f, 17.1f)
                verticalLineTo(6.6f)
                lineTo(35.8f, 20f)
                close()
            }
        }
    }

    val Visibility: ImageVector by lazy {
        symbol("Visibility") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 26.2f)
                quadToRelative(2.6f, 0f, 4.4f, -1.8f)
                reflectiveQuadToRelative(1.8f, -4.4f)
                quadToRelative(0f, -2.6f, -1.8f, -4.4f)
                reflectiveQuadToRelative(-4.4f, -1.8f)
                quadToRelative(-2.6f, 0f, -4.4f, 1.8f)
                reflectiveQuadToRelative(-1.8f, 4.4f)
                quadToRelative(0f, 2.6f, 1.8f, 4.4f)
                reflectiveQuadToRelative(4.4f, 1.8f)
                close()
                moveTo(20f, 32f)
                quadToRelative(-5.9f, 0f, -10.8f, -3.3f)
                reflectiveQuadTo(2f, 20f)
                quadToRelative(2.3f, -5.4f, 7.2f, -8.7f)
                reflectiveQuadTo(20f, 8f)
                quadToRelative(5.9f, 0f, 10.8f, 3.3f)
                reflectiveQuadTo(38f, 20f)
                quadToRelative(-2.3f, 5.4f, -7.2f, 8.7f)
                reflectiveQuadTo(20f, 32f)
                close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        symbol("VisibilityOff") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(25.2f, 21.6f)
                lineToRelative(-6.8f, -6.8f)
                quadToRelative(0.4f, -0.1f, 0.8f, -0.2f)
                reflectiveQuadToRelative(0.8f, -0.1f)
                quadToRelative(2.6f, 0f, 4.4f, 1.8f)
                reflectiveQuadToRelative(1.8f, 4.4f)
                quadToRelative(0f, 0.5f, -0.1f, 0.9f)
                reflectiveQuadToRelative(-0.2f, 0.8f)
                close()
                moveTo(31.8f, 28.2f)
                lineToRelative(-2.6f, -2.6f)
                quadToRelative(2.1f, -1.3f, 3.7f, -3f)
                reflectiveQuadTo(35.3f, 20f)
                quadToRelative(-2.1f, -4.4f, -6.1f, -7f)
                reflectiveQuadTo(20f, 10.4f)
                quadToRelative(-1.6f, 0f, -3.1f, 0.4f)
                reflectiveQuadToRelative(-2.9f, 1f)
                lineToRelative(-2.6f, -2.6f)
                quadToRelative(2f, -1f, 4.1f, -1.5f)
                reflectiveQuadToRelative(4.5f, -0.5f)
                quadToRelative(5.9f, 0f, 10.8f, 3.3f)
                reflectiveQuadTo(38f, 20f)
                quadToRelative(-1.1f, 2.7f, -2.7f, 4.8f)
                reflectiveQuadToRelative(-3.5f, 3.4f)
                close()
                moveTo(33.2f, 36.6f)
                lineTo(26.8f, 30.2f)
                quadToRelative(-1.6f, 0.7f, -3.3f, 1f)
                reflectiveQuadToRelative(-3.5f, 0.3f)
                quadToRelative(-5.9f, 0f, -10.8f, -3.3f)
                reflectiveQuadTo(2f, 20f)
                quadToRelative(1.2f, -2.8f, 3.1f, -5.1f)
                reflectiveQuadToRelative(4.2f, -3.9f)
                lineTo(3.4f, 5.1f)
                lineToRelative(2.4f, -2.4f)
                lineToRelative(29.8f, 29.8f)
                close()
            }
        }
    }

    val Close: ImageVector by lazy {
        symbol("Close") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10.6f, 31.8f)
                lineTo(8.2f, 29.4f)
                lineTo(17.6f, 20f)
                lineTo(8.2f, 10.6f)
                lineTo(10.6f, 8.2f)
                lineTo(20f, 17.6f)
                lineTo(29.4f, 8.2f)
                lineTo(31.8f, 10.6f)
                lineTo(22.4f, 20f)
                lineTo(31.8f, 29.4f)
                lineTo(29.4f, 31.8f)
                lineTo(20f, 22.4f)
                close()
            }
        }
    }

    val Add: ImageVector by lazy {
        symbol("Add") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18.3f, 21.7f)
                horizontalLineTo(8.2f)
                verticalLineTo(18.3f)
                horizontalLineTo(18.3f)
                verticalLineTo(8.2f)
                horizontalLineTo(21.7f)
                verticalLineTo(18.3f)
                horizontalLineTo(31.8f)
                verticalLineTo(21.7f)
                horizontalLineTo(21.7f)
                verticalLineTo(31.8f)
                horizontalLineTo(18.3f)
                close()
            }
        }
    }

    val GraphicEq: ImageVector by lazy {
        symbol("GraphicEq") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.7f, 28.3f)
                verticalLineTo(11.7f)
                horizontalLineTo(15f)
                verticalLineTo(28.3f)
                close()
                moveTo(18.3f, 33.3f)
                verticalLineTo(6.7f)
                horizontalLineTo(21.7f)
                verticalLineTo(33.3f)
                close()
                moveTo(5f, 23.3f)
                verticalLineTo(16.7f)
                horizontalLineTo(8.3f)
                verticalLineTo(23.3f)
                close()
                moveTo(25f, 28.3f)
                verticalLineTo(11.7f)
                horizontalLineTo(28.3f)
                verticalLineTo(28.3f)
                close()
                moveTo(31.7f, 23.3f)
                verticalLineTo(16.7f)
                horizontalLineTo(35f)
                verticalLineTo(23.3f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        symbol("History") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 35f)
                quadToRelative(-5.8f, 0f, -10.1f, -3.9f)
                reflectiveQuadTo(5.1f, 21.5f)
                horizontalLineToRelative(3.4f)
                quadToRelative(0.5f, 4.4f, 3.8f, 7.3f)
                reflectiveQuadTo(20f, 31.7f)
                quadToRelative(4.9f, 0f, 8.3f, -3.4f)
                reflectiveQuadToRelative(3.4f, -8.3f)
                quadToRelative(0f, -4.9f, -3.4f, -8.3f)
                reflectiveQuadTo(20f, 8.3f)
                quadToRelative(-2.9f, 0f, -5.4f, 1.3f)
                reflectiveQuadToRelative(-4.2f, 3.6f)
                horizontalLineToRelative(4.9f)
                verticalLineToRelative(3.3f)
                horizontalLineTo(5.5f)
                verticalLineTo(6.7f)
                horizontalLineToRelative(3.3f)
                verticalLineToRelative(4.5f)
                quadToRelative(2.1f, -2.8f, 5.1f, -4.5f)
                reflectiveQuadTo(20f, 5f)
                quadToRelative(6.3f, 0f, 10.6f, 4.4f)
                reflectiveQuadTo(35f, 20f)
                quadToRelative(0f, 6.3f, -4.4f, 10.6f)
                reflectiveQuadTo(20f, 35f)
                close()
                moveTo(24.9f, 26.8f)
                lineToRelative(-6.5f, -6.5f)
                verticalLineTo(11.8f)
                horizontalLineToRelative(3.3f)
                verticalLineToRelative(7.1f)
                lineToRelative(5.6f, 5.6f)
                close()
            }
        }
    }

    val Delete: ImageVector by lazy {
        symbol("Delete") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.7f, 35f)
                quadToRelative(-1.4f, 0f, -2.4f, -1f)
                reflectiveQuadToRelative(-1f, -2.4f)
                verticalLineTo(10f)
                horizontalLineTo(6.7f)
                verticalLineTo(6.7f)
                horizontalLineToRelative(8.3f)
                verticalLineTo(5f)
                horizontalLineToRelative(10f)
                verticalLineToRelative(1.7f)
                horizontalLineToRelative(8.3f)
                verticalLineTo(10f)
                horizontalLineToRelative(-1.7f)
                verticalLineToRelative(21.6f)
                quadToRelative(0f, 1.4f, -1f, 2.4f)
                reflectiveQuadToRelative(-2.4f, 1f)
                close()
                moveTo(15.2f, 28.3f)
                horizontalLineToRelative(3.3f)
                verticalLineTo(13.3f)
                horizontalLineToRelative(-3.3f)
                close()
                moveTo(21.5f, 28.3f)
                horizontalLineToRelative(3.3f)
                verticalLineTo(13.3f)
                horizontalLineToRelative(-3.3f)
                close()
            }
        }
    }

    val EditNote: ImageVector by lazy {
        symbol("EditNote") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.3f, 35f)
                quadToRelative(-1.4f, 0f, -2.4f, -1f)
                reflectiveQuadToRelative(-1f, -2.4f)
                verticalLineTo(8.3f)
                quadToRelative(0f, -1.4f, 1f, -2.4f)
                reflectiveQuadToRelative(2.4f, -1f)
                horizontalLineToRelative(14.9f)
                lineToRelative(-3.3f, 3.3f)
                horizontalLineTo(8.3f)
                verticalLineToRelative(23.4f)
                horizontalLineToRelative(23.4f)
                verticalLineTo(20.1f)
                lineToRelative(3.3f, -3.3f)
                verticalLineToRelative(14.8f)
                quadToRelative(0f, 1.4f, -1f, 2.4f)
                reflectiveQuadToRelative(-2.4f, 1f)
                close()
                moveTo(16.7f, 23.3f)
                verticalLineToRelative(-5.8f)
                lineTo(31.8f, 2.4f)
                quadToRelative(0.7f, -0.7f, 1.6f, -1f)
                reflectiveQuadToRelative(1.8f, -0.3f)
                quadToRelative(0.9f, 0f, 1.7f, 0.3f)
                reflectiveQuadToRelative(1.5f, 1f)
                lineToRelative(1.7f, 1.7f)
                quadToRelative(0.7f, 0.6f, 1f, 1.5f)
                reflectiveQuadToRelative(0.3f, 1.7f)
                quadToRelative(0f, 0.9f, -0.3f, 1.8f)
                reflectiveQuadToRelative(-1f, 1.6f)
                lineTo(22.5f, 23.3f)
                close()
                moveTo(20f, 20f)
                horizontalLineToRelative(1.1f)
                lineToRelative(11.1f, -11.1f)
                lineToRelative(-1.1f, -1.1f)
                lineTo(20f, 18.9f)
                close()
            }
        }
    }
}
