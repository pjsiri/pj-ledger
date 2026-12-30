package com.pj.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

enum class Glyph(val data: String) {
    Grid("M3 3H10V10H3Z M14 3H21V10H14Z M3 14H10V21H3Z M14 14H21V21H14Z"),
    In("M19 5L5 19M5 7V19H17"),
    Out("M5 19L19 5M7 5H19V17"),
    Bars("M4 20V13M12 20V4M20 20V9"),
    More("M4 12H5M11.5 12H12.5M19 12H20"),
    Next("M9 6L15 12L9 18"),
    Back("M20 12H4M11 5L4 12L11 19"),
    Eye("M2 12Q12 -3 22 12Q12 27 2 12Z M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12"),
    Mask("M3 3L21 21M2 12Q4 8 6 8M10 5Q17 4 22 12L19 16M2 12Q8 21 16 18"),
    Flag("M5 21V3L19 6L5 12"),
    Card("M2 5H22V19H2Z M2 10H22M6 15H9"),
    Paths("M12 21V15L4 7M4 12V7H9M12 15L20 7M15 7H20V12"),
    Profile("M8 8A4 4 0 1 0 16 8A4 4 0 1 0 8 8M4 21Q4 15 12 15Q20 15 20 21"),
    Shield("M12 2L21 6V11Q21 18 12 22Q3 18 3 11V6Z M8 12L11 15L16 9"),
    Cloud("M6 19H18A4.5 4.5 0 0 0 18 10A6.5 6.5 0 0 0 5 10A4.6 4.6 0 0 0 6 19Z"),
    Key("M11 14A5 5 0 1 1 9 12L18 3L21 6L18 9L16 7L14 9L16 11L13 14Z"),
    Bell("M4 17H20L18 14V10A6 6 0 0 0 6 10V14Z M10 20Q12 22 14 20"),
    Restore("M3 5V11H9 M3 11A9 9 0 1 1 5 18 M12 8V13L15 15"),
    Archive("M3 4H21V9H3Z M5 9V20H19V9M10 13H14"),
    Settings("M3 7H8M12 7H21M3 17H13M17 17H21M8 5H12V9H8ZM13 15H17V19H13Z")
}

@Composable
fun GlyphIcon(icon: Glyph) {
    val path = remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
