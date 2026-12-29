package com.pj.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.domain.calculator.AnnualRate
import com.pj.ledger.data.local.entity.LeaveGrant
import com.pj.ledger.data.local.entity.isPlaceholderTitle
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.calculator.paidLeave
import com.pj.ledger.domain.calculator.totalCompensation
import java.time.LocalDate
import com.pj.ledger.domain.model.Frequency
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun EmploymentChart(jobs: List<Employment>, gross: Boolean, month: String, monthly: Boolean = false,
    grants: List<LeaveGrant> = emptyList(), today: LocalDate = aucklandToday()) {
    if (jobs.isEmpty() || LocalAmountsHidden.current) return
    val rows = remember(jobs) { jobs.sortedBy { it.start } }
    val amounts = remember(rows, gross, monthly, grants, today) {
        rows.map { job ->
            val rate = if (gross) job.totalCompensation(grants, today) else AnnualRate.of(job.salary, Frequency.YEARLY)
            if (monthly) rate.monthlyCents() else rate.yearlyCents()
        }
    }
    val format = remember { DateTimeFormatter.ofPattern("MMM uuuu", Locale.forLanguageTag("en-NZ")) }
    fun label(value: String) = YearMonth.parse(value).format(format)
    fun index(value: String) = YearMonth.parse(value).let { it.year * 12 + it.monthValue }
    val first = index(rows.first().start)
    val end = rows.last().start
    val last = index(end)
    val minimum = amounts.min()
    val span = amounts.max() - minimum
    val gaps = rows.indices.filter { i ->
        i > 0 && rows[i - 1].end?.let { index(it) + 1 < index(rows[i].start) } == true
    }
    var selected by rememberChartSelection()
    var cursor by remember(rows, amounts) { mutableStateOf<Offset?>(null) }
    val active = rows.indexOfFirst { it.id == selected }.takeIf { it >= 0 }
        ?: rows.indexOfLast { it.start <= month }.coerceAtLeast(0)
    val job = rows[active]
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    fun x(value: Int) = if (last == first) 0.5f else (value - first).toFloat() / (last - first)
    fun y(i: Int) = if (span == 0L) 0.5f else 0.9f - 0.8f * (amounts[i] - minimum).toFloat() / span
    fun point(i: Int, width: Float, height: Float) =
        Offset(x(index(rows[i].start)) * width, y(i) * height)

    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            val ticks = when {
                span == 0L -> listOf(minimum)
                span < 2L -> listOf(amounts.max(), minimum)
                else -> listOf(amounts.max(), minimum + span / 2, minimum)
            }
            val labels = ticks.map { cents ->
                if (cents >= 100000 && span >= 100000)
                    "$" + java.math.BigDecimal.valueOf(cents, 5).setScale(1, java.math.RoundingMode.HALF_EVEN)
                        .stripTrailingZeros().toPlainString() + "k"
                else formatNzd(cents)
            }
            Column(Modifier.height(190.dp).padding(vertical = 16.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.End,
                verticalArrangement = if (span == 0L) Arrangement.Center else Arrangement.SpaceBetween) {
                labels.forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Column(Modifier.weight(1f)) {
                Canvas(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics { contentDescription = "Employment history. Use Previous or Next to inspect each pay change." }
                    .pointerInput(rows, amounts, month) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val points = rows.indices.map { point(it, size.width.toFloat(), size.height.toFloat()) }
                            fun nearest(p: Offset) = points.indices.minBy { (points[it] - p).getDistanceSquared() }
                            val start = nearest(down.position)
                            val grabbed = (points[start] - down.position).getDistance() <= 26.dp.toPx()
                            var lastHaptic = active
                            var tracking = grabbed
                            if (grabbed) {
                                if (start != lastHaptic) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHaptic = start
                                }
                                selected = rows[start].id
                                down.consume()
                            }
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.singleOrNull() ?: break
                                    if (change.id != down.id || change.isConsumed) break
                                    val delta = change.position - down.position
                                    if (!tracking && delta.getDistance() > viewConfiguration.touchSlop) {
                                        if (kotlin.math.abs(delta.y) > kotlin.math.abs(delta.x)) break
                                        tracking = true
                                    }
                                    if (!change.pressed) {
                                        val hit = if (tracking && cursor != null)
                                            chartPosition(points, change.position, grabbed).second else start
                                        selected = rows[hit].id
                                        change.consume()
                                        break
                                    }
                                    if (tracking) {
                                        change.consume()
                                        val hit = chartPosition(points, change.position, grabbed)
                                        cursor = hit.first
                                        if (hit.second != lastHaptic) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            lastHaptic = hit.second
                                        }
                                        selected = rows[hit.second].id
                                    }
                                }
                            } finally {
                                cursor = null
                            }
                        }
                    }) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val points = rows.indices.map { point(it, size.width, size.height) }
                    for (level in 0..4) {
                        val top = size.height * (0.1f + level * 0.2f)
                        drawLine(grid.copy(alpha = 0.65f), Offset(0f, top), Offset(size.width, top),
                            1.dp.toPx(), pathEffect = dash)
                    }
                    val fill = Brush.verticalGradient(listOf(primary.copy(alpha = 0.18f), primary.copy(alpha = 0f)))
                    for (i in 1..points.lastIndex) {
                        val a = points[i - 1]
                        val b = points[i]
                        if (i in gaps) {
                            drawLine(primary.copy(alpha = 0.45f), a, b, 2.dp.toPx(), pathEffect = dash)
                        } else {
                            drawPath(Path().apply {
                                moveTo(a.x, size.height)
                                lineTo(a.x, a.y)
                                lineTo(b.x, b.y)
                                lineTo(b.x, size.height)
                                close()
                            }, fill)
                            drawLine(primary, a, b, 3.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                    points.forEachIndexed { i, p ->
                        drawCircle(surface, 5.dp.toPx(), p)
                        drawCircle(primary, 4.dp.toPx(), p, style = Stroke(2.dp.toPx(),
                            pathEffect = if (rows[i].estimated) dash else null))
                    }
                    val marker = cursor ?: point(active, size.width, size.height)
                    drawLine(accent, marker, Offset(marker.x, size.height), 1.dp.toPx())
                    drawCircle(accent.copy(alpha = 0.22f), 10.dp.toPx(), marker)
                    drawCircle(surface, 7.dp.toPx(), marker)
                    drawCircle(accent, 5.dp.toPx(), marker)
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label(rows.first().start), style = MaterialTheme.typography.labelMedium)
                    if (rows.size > 1) Text(label(end), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        HorizontalDivider()
        Text(label(job.start) + " – " + (job.end?.let(::label) ?: "Present") +
            if (job.estimated) " · Estimated annualised pay" else " · Recorded",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(job.employer, style = MaterialTheme.typography.titleSmall)
        if (!job.title.isPlaceholderTitle()) Text(job.title, style = MaterialTheme.typography.bodyMedium)
        Amount(amounts[active], MaterialTheme.typography.headlineSmall)
        val other = if (gross) AnnualRate.of(job.salary, Frequency.YEARLY) else job.totalCompensation(grants, today)
        val otherAmount = if (monthly) other.monthlyCents() else other.yearlyCents()
        if (otherAmount != amounts[active]) LedgerMetric(if (gross) "Base salary" else "Total compensation", otherAmount)
        val components = buildList {
            add("Base salary")
            if (gross) {
                if (job.allowance > 0) add("on-call")
                if ((job.overtimeHours?.toBigDecimal()?.signum() ?: 0) > 0) add("overtime")
                if (job.paidLeave(grants, today) != null) add("paid leave cash-out")
                if (job.extras > 0) add("other taxable pay")
            }
        }
        Text((if (monthly) "Monthly average" else "Annual rate") + " · " + components.joinToString(" + "), style = MaterialTheme.typography.bodySmall)
        if (active > 0) {
            val change = growth(amounts[active], amounts[active - 1])?.let { " ($it)" }.orEmpty()
            val delta = amounts[active] - amounts[active - 1]
            Text((if (delta > 0) "+" else "") + formatNzd(delta) + change + " vs previous record" +
                if (job.estimated || rows[active - 1].estimated) " · estimated" else "",
                style = MaterialTheme.typography.labelLarge,
                color = if (delta < 0) MaterialTheme.colorScheme.error else accent)
        }
        Text("Tap or drag across the chart." + if (gaps.isEmpty()) "" else " Dashed lines span employment gaps.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton({ selected = rows[active - 1].id }, enabled = active > 0) { Text("Previous") }
            Text("${active + 1} of ${rows.size}")
            TextButton({ selected = rows[active + 1].id }, enabled = active < rows.lastIndex) { Text("Next") }
        }
    }
}

/** Project a grabbed marker onto the nearest line segment, including steep changes.
 * Horizontal scrubbing away from markers uses the time axis. Labels always use real records.
 */
internal fun chartPosition(points: List<Offset>, touch: Offset, grabbed: Boolean): Pair<Offset, Int> {
    var best = points.first()
    var index = 0
    var distance = Float.POSITIVE_INFINITY
    for (i in 1..points.lastIndex) {
        val a = points[i - 1]
        val v = points[i] - a
        val relative = touch - a
        val fraction = when {
            !grabbed && v.x != 0f -> relative.x / v.x
            v.getDistanceSquared() == 0f -> 0f
            else -> (relative.x * v.x + relative.y * v.y) / v.getDistanceSquared()
        }.coerceIn(0f, 1f)
        val candidate = a + v * fraction
        val d = if (grabbed) (touch - candidate).getDistanceSquared() else kotlin.math.abs(touch.x - candidate.x)
        if (d < distance) {
            distance = d
            best = candidate
            index = if (fraction < 0.5f) i - 1 else i
        }
    }
    return best to index
}
