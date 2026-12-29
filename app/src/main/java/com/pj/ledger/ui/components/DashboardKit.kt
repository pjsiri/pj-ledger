package com.pj.ledger.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pj.ledger.ui.theme.LocalLedgerColors
import java.math.RoundingMode
import kotlin.math.*

internal fun growth(value: Long, prior: Long): String? {
    if (prior <= 0) return null
    val delta = value.toBigDecimal() - prior.toBigDecimal()
    val percent = delta.movePointRight(2).divide(prior.toBigDecimal(), 1, RoundingMode.HALF_EVEN)
    if (percent.signum() == 0 && delta.signum() != 0) return if (delta.signum() > 0) "<0.1% gain" else "<0.1% loss"
    return (if (percent.signum() > 0) "+" else "") + percent.toPlainString() + "%"
}

@Composable
internal fun Switcher(options: List<String>, index: Int, weights: List<Float>? = null, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp))
        .background(colors.surfaceVariant.copy(alpha = .55f)).selectableGroup().padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val active = i == index
            Box(Modifier.weight(weights?.get(i) ?: 1f).fillMaxHeight().clip(RoundedCornerShape(11.dp))
                .background(if (active) colors.primaryContainer else Color.Transparent)
                .selectable(active, role = Role.Tab) { select(i) }
                .heightIn(min = 48.dp).padding(2.dp), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun PeriodMenu(monthly: Boolean, monthlyLabel: String = "Monthly", select: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
            Text(if (monthly) monthlyLabel else "Yearly")
            Text("  ▾")
        }
        DropdownMenu(open, { open = false }) {
            listOf("Monthly", "Yearly").forEachIndexed { i, label ->
                DropdownMenuItem({ Text(label) }, { select(i == 0); open = false })
            }
        }
    }
}

@Composable
internal fun Disclosure(
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
    icon: Glyph? = null,
    details: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse" else "Expand") {
                expanded = !expanded
            }.padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { GlyphIcon(icon) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
            Text(if (expanded) "−" else "›", Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (expanded) Column(Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = details)
    }
}

@Composable
internal fun DetailCard(
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
    details: @Composable ColumnScope.() -> Unit
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 3.dp)) {
            Disclosure(title, subtitle, trailing, details = details)
        }
    }
}

@Composable
internal fun spendingPalette() = with(MaterialTheme.colorScheme) {
    listOf(primary, secondary, tertiary) + LocalLedgerColors.current.chartExtras
}

@Composable
internal fun Hero(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalLedgerColors.current
    Surface(shape = RoundedCornerShape(22.dp), color = palette.hero, contentColor = palette.onHero) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp), content = content)
    }
}

/** Stack wide figures on narrow phones and when the system text size is enlarged. */
@Composable
internal fun MetricPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 304.dp * fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun Stat(label: String, cents: Long?, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = .86f))
        Amount(cents, MaterialTheme.typography.titleLarge.copy(color = color))
    }
}

@Composable
internal fun AllocationBar(values: List<Long>, colors: List<Color> = listOf(Color(0xFFD2BDFF), Color(0xFF86DDCA), Color(0xFFFFB38C))) {
    if (LocalAmountsHidden.current || values.any { it < 0 } || values.none { it > 0 }) return
    Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp))) {
        values.forEachIndexed { i, value ->
            if (value > 0) Spacer(Modifier.fillMaxHeight().weight(value.toFloat()).background(colors[i % colors.size]))
        }
    }
}

@Composable
internal fun AllocationRing(items: List<Pair<String, Long>>) {
    if (LocalAmountsHidden.current) return
    val parts = items.filter { it.second > 0 }
    if (parts.isEmpty() || items.any { it.second < 0 }) return
    val colors = with(MaterialTheme.colorScheme) { listOf(primary, secondary, tertiary) + LocalLedgerColors.current.chartExtras }
    val total = parts.sumOf { it.second.toBigDecimal() }
    val shares = parts.map { it.second.toBigDecimal().movePointRight(2).divide(total, 1, RoundingMode.HALF_EVEN) }
    var selected by rememberChartSelection()
    val active = parts.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val angles = parts.map { (360.0 * it.second / total.toDouble()).toFloat() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(144.dp).semantics {
            contentDescription = "Allocation chart"
            stateDescription = "${parts[active].first} · ${shares[active]}%"
        }.pointerInput(parts) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val center = Offset(size.width / 2f, size.height / 2f)
                // Only claim gestures starting on the ring so the page can scroll through its centre.
                if ((down.position - center).getDistance() !in size.width * .32f..size.width * .5f)
                    return@awaitEachGesture
                var change = down
                while (true) {
                    val d = change.position - center
                    if (d.getDistance() >= size.width * .2f) {
                        var angle = (atan2(d.y, d.x) * 180f / PI.toFloat() + 450f) % 360f
                        selected = parts.indices.firstOrNull { angle -= angles[it]; angle <= 0 }?.let { parts[it].first }
                    }
                    change.consume()
                    if (!change.pressed) break
                    change = awaitPointerEvent().changes.firstOrNull { it.id == down.id && !it.isConsumed } ?: break
                }
            }
        }) {
            var start = -90f
            val inset = 11.dp.toPx()
            angles.forEachIndexed { i, angle ->
                val gap = if (parts.size == 1) 0f else min(2f, angle / 5)
                drawArc(colors[i % colors.size], start + gap/2, angle - gap, false,
                    Offset(inset,inset), androidx.compose.ui.geometry.Size(size.width-2*inset,size.height-2*inset),
                    style = Stroke((if (active == i) 21 else 14).dp.toPx()))
                start += angle
            }
        }
        Text("${shares[active]}%", style = MaterialTheme.typography.titleMedium)
    }
    parts.forEachIndexed { i, (name, amount) ->
        Row(Modifier.fillMaxWidth().selectable(active == i) { selected = name }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.size(9.dp).background(colors[i % colors.size], RoundedCornerShape(5.dp)))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyMedium)
                Text("${shares[i]}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Amount(amount, MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun Series(labels: List<String>, values: List<Long>, positions: List<Long> = values.indices.map { it.toLong() },
                    compact: Boolean = false) {
    if (LocalAmountsHidden.current || values.isEmpty()) return
    if (values.size == 1 && !compact) {
        LedgerMetric(labels.single(), values.single())
        return
    }
    var selected by rememberChartSelection()
    val active = labels.indexOf(selected).takeIf { it >= 0 } ?: values.lastIndex
    val colors = MaterialTheme.colorScheme
    val span = (positions.last() - positions.first()).coerceAtLeast(1)
    val low = values.min().toBigInteger()
    val range = values.max().toBigInteger() - low
    fun x(i: Int) = if (values.size == 1) .5f else .03f + .94f * (positions[i] - positions.first()) / span
    fun selectAt(touchX: Float, width: Int) {
        selected = labels[values.indices.minBy { abs(x(it) * width - touchX) }]
    }
    val input = if (compact) Modifier else Modifier
        .pointerInput(labels, positions) {
            detectTapGestures { selectAt(it.x, size.width) }
        }
        .pointerInput(labels, positions) {
            // Leave vertical drags to the scrolling dashboard.
            detectHorizontalDragGestures(onDragStart = { selectAt(it.x, size.width) }) { change, _ ->
                change.consume()
                selectAt(change.position.x, size.width)
            }
        }
    Canvas(Modifier.fillMaxWidth().height(if (compact) 54.dp else 146.dp).then(input)) {
        val points = values.mapIndexed { i, amount ->
            Offset(x(i) * size.width, size.height * if (range.signum() == 0) .5f else
                (.9 - .8 * (amount.toBigInteger() - low).toDouble() / range.toDouble()).toFloat())
        }
        repeat(3) {
            val y = size.height * (.1f + .4f * it)
            drawLine(colors.outlineVariant, Offset(0f,y), Offset(size.width,y),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f,9f)))
        }
        val path = Path().apply { points.forEachIndexed { i,p -> if (i == 0) moveTo(p.x,p.y) else lineTo(p.x,p.y) } }
        drawPath(path, colors.primary, style = Stroke(2.5.dp.toPx()))
        path.lineTo(points.last().x,size.height)
        path.lineTo(points.first().x,size.height)
        path.close()
        drawPath(path, Brush.verticalGradient(listOf(colors.primary.copy(alpha=.18f), Color.Transparent)))
        points.forEachIndexed { i,p -> drawCircle(if (i == active) colors.secondary else colors.primary,
            (if (i == active) 5 else 2).dp.toPx(),p) }
    }
    if (!compact) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(labels.first(), style = MaterialTheme.typography.labelSmall)
            if (labels.size > 1) Text(labels.last(), style = MaterialTheme.typography.labelSmall)
        }
        LedgerMetric(labels[active], values[active])
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ selected = labels[active-1] }, enabled = active > 0) { Text("Previous") }
            TextButton({ selected = labels[active+1] }, enabled = active < values.lastIndex) { Text("Next") }
        }
    }
}
