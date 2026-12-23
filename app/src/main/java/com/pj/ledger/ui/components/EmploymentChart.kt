package com.pj.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.domain.calculator.regularRate
import java.time.YearMonth

@Composable
internal fun EmploymentChart(jobs: List<Employment>, gross: Boolean, month: String, monthly: Boolean = false) {
    if (jobs.isEmpty() || LocalAmountsHidden.current) return
    fun index(value: String) = YearMonth.parse(value).let { it.year * 12 + it.monthValue }
    val amounts = jobs.map {
        val rate = if (gross) it.regularRate() else com.pj.ledger.domain.calculator.AnnualRate.of(
            it.salary, com.pj.ledger.domain.model.Frequency.YEARLY
        )
        if (monthly) rate.monthlyCents() else rate.yearlyCents()
    }
    val first = index(jobs.first().start)
    val last = index(jobs.last().end ?: maxOf(month, jobs.last().start)) + 1
    val max = amounts.max().coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val description = jobs.mapIndexed { i, job -> job.start + " " + formatNzd(amounts[i]) }.joinToString()
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(6.dp).semantics { contentDescription = description }) {
        fun x(i: Int) = size.width * (i - first) / (last - first)
        fun y(i: Int) = size.height * (1 - amounts[i].toFloat() / max)
        jobs.forEachIndexed { i, job ->
            val start = index(job.start)
            val finish = job.end?.let { index(it) + 1 } ?: last
            val point = Offset(x(start), y(i))
            drawLine(color, point, Offset(x(finish), y(i)), 3.dp.toPx())
            if (i > 0 && jobs[i-1].end?.let { index(it) + 1 } == start)
                drawLine(color, Offset(x(start), y(i-1)), point, 2.dp.toPx())
            drawCircle(color, 4.dp.toPx(), point)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(jobs.first().start)
        Text(jobs.last().end ?: maxOf(month, jobs.last().start))
    }
}
