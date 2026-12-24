package com.pj.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.domain.calculator.AnnualRate
import com.pj.ledger.domain.calculator.regularRate
import com.pj.ledger.domain.model.Frequency
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun EmploymentChart(jobs: List<Employment>, gross: Boolean, month: String, monthly: Boolean = false) {
    if (jobs.isEmpty() || LocalAmountsHidden.current) return
    val rows = remember(jobs) { jobs.sortedBy { it.start } }
    val amounts = remember(rows, gross, monthly) {
        rows.map { job ->
            val rate = if (gross) job.regularRate() else AnnualRate.of(job.salary, Frequency.YEARLY)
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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(job.employer, style = MaterialTheme.typography.titleMedium)
        if (job.title != "Role unspecified") Text(job.title, style = MaterialTheme.typography.bodyMedium)
        Text(label(job.start) + " – " + (job.end?.let(::label) ?: "Present") +
            if (job.estimated) " · Estimated" else " · Recorded")
        Amount(amounts[active], MaterialTheme.typography.headlineSmall)
        Text((if (monthly) "Monthly average" else "Annual rate") +
            if (gross) " · including on-call" else " · base salary")
        if (active > 0) {
            val delta = amounts[active] - amounts[active - 1]
            Text((if (delta > 0) "+" else "") + formatNzd(delta) + " from previous role",
                style = MaterialTheme.typography.labelLarge,
                color = if (delta < 0) MaterialTheme.colorScheme.error else accent)
        }
        Canvas(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { contentDescription = "Employment history. Use Previous or Next to inspect each pay change." }
            .pointerInput(rows, amounts, month) {
                fun select(x: Float) {
                    val nearest = rows.indices.minBy { i ->
                        kotlin.math.abs(point(i, size.width.toFloat(), size.height.toFloat()).x - x)
                    }
                    selected = rows[nearest].id
                }
                detectHorizontalDragGestures(onDragStart = { select(it.x) }) { change, _ ->
                    change.consume()
                    select(change.position.x)
                }
            }
            .pointerInput(rows, amounts) {
                detectTapGestures { tap ->
                    val nearest = rows.indices.minBy { i ->
                        (point(i, size.width.toFloat(), size.height.toFloat()) - tap).getDistanceSquared()
                    }
                    selected = rows[nearest].id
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
            if (selected == job.id) {
                val marker = point(active, size.width, size.height)
                drawLine(accent, marker, Offset(marker.x, size.height), 1.dp.toPx())
                drawCircle(accent.copy(alpha = 0.22f), 10.dp.toPx(), marker)
                drawCircle(surface, 7.dp.toPx(), marker)
                drawCircle(accent, 5.dp.toPx(), marker)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label(rows.first().start))
            if (rows.size > 1) Text(label(end))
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
