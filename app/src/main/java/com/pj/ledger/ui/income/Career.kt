package com.pj.ledger.ui.income

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pj.ledger.LedgerApplication
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch
import kotlin.math.pow

internal fun parseTargets(text: String): List<Long>? = try {
    text.split(',').map {
        val number = it.trim()
        if (!number.matches(Regex("[0-9]{1,17}(?:[.][0-9]{1,2})?"))) throw NumberFormatException()
        number.toBigDecimal().toNzdCents()
    }
        .takeIf { rows -> rows.all { it > 0 } }?.distinct()?.sorted()
} catch (_: NumberFormatException) {
    null
} catch (_: ArithmeticException) {
    null
}

// Annualised change between recorded effective months. Only ratios enter the exponent.
internal fun annualGrowth(first: Long, last: Long, months: Long): String? {
    if (months < 12 || first <= 0 || last <= 0) return null
    val ratio = last.toBigDecimal().divide(first.toBigDecimal(), 20, RoundingMode.HALF_EVEN)
    return BigDecimal.valueOf(ratio.toDouble().pow(12.0 / months) - 1)
        .movePointRight(2).setScale(1, RoundingMode.HALF_EVEN).toPlainString() + "%"
}

@Composable
internal fun CareerStats(state: IncomeState) {
    if (LocalAmountsHidden.current) return
    val current = state.current
    if (current == null) {
        Milestones(null)
        return
    }
    val jobs = state.employment.jobs.filter { it.start <= current.start }.sortedBy { it.start }
    val totals = jobs.map { it.totalCompensation(state.employment.grants, state.today).yearlyCents() }
    val now = totals.last()
    val raises = totals.zipWithNext { a,b -> b-a }.withIndex().filter { it.value > 0 }
    val since = growth(now, totals.first())
    DetailCard("Annual compensation growth", since?.let { "$it since ${jobs.first().start.displayMonth()} · includes estimates where marked" }) {
        Text("Compared at role start dates", style = MaterialTheme.typography.bodySmall)
        val months = ChronoUnit.MONTHS.between(YearMonth.parse(jobs.first().start), YearMonth.parse(current.start))
        annualGrowth(totals.first(), now, months)?.let { Text("$it per year · compound rate") }
        raises.lastOrNull()?.let { LedgerMetric("Latest rise · ${jobs[it.index+1].start.displayMonth()}", it.value) }
        raises.maxByOrNull { it.value }?.let { LedgerMetric("Largest rise · ${jobs[it.index+1].start.displayMonth()}", it.value) }
        if (jobs.size > 1) {
            var milestone by rememberSaveable { mutableStateOf("") }
            var choosing by remember { mutableStateOf(false) }
            val index = jobs.indexOfFirst { it.id == milestone }.takeIf { it in 0 until jobs.lastIndex } ?: jobs.lastIndex-1
            Box {
                TextButton({ choosing = true }) { Text("Compare from ${jobs[index].start.displayMonth()}  ▾") }
                DropdownMenu(choosing, { choosing = false }) {
                    jobs.dropLast(1).forEach { job ->
                        DropdownMenuItem({ Text("${job.start.displayMonth()} · ${job.title}") }, { milestone = job.id; choosing = false })
                    }
                }
            }
            LedgerMetric((growth(now, totals[index]) ?: "Change") + " vs " + jobs[index].employer, now - totals[index])
        }
    }
    Milestones(now.takeUnless { current.estimated })
}

@Composable
private fun Milestones(current: Long?) {
    val prefs = (LocalContext.current.applicationContext as LedgerApplication).displayPreferences
    val targets by prefs.milestones.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val next = targets.firstOrNull { current != null && it > current }
    DetailCard("Compensation milestones", when {
        targets.isEmpty() -> "Disabled"
        current == null -> "Confirmed rate needed"
        next == null -> "All targets reached"
        else -> "Next · " + formatNzd(next) + " · " + formatNzd(next - current) + " left"
    }) {
        if (targets.isNotEmpty()) {
            if (current == null) Text("A confirmed annual rate is required to measure progress.")
            else if (next == null) Text("All targets reached")
            else {
                LedgerMetric("Next target", next)
                LinearProgressIndicator(progress = { current.toFloat() / next }, drawStopIndicator = {}, modifier = Modifier.fillMaxWidth())
                val share = current.toBigDecimal().movePointRight(2).divide(next.toBigDecimal(), 1, RoundingMode.HALF_EVEN)
                Text("$share% of next target")
                LedgerMetric("Remaining", next-current)
            }
            TextButton({ expanded = !expanded }) { Text(if (expanded) "Collapse" else "All targets ›") }
            if (expanded) for (target in targets) {
                LedgerMetric(when {
                    current == null -> "Target"
                    target <= current -> "✓  Achieved"
                    target == next -> "Next"
                    else -> "Future"
                }, target)
            }
        }
        TextButton({ editing = true }) { Text(if (targets.isEmpty()) "Enable milestones" else "Edit milestones") }
    }
    if (editing) {
        var input by remember { mutableStateOf(targets.joinToString { BigDecimal.valueOf(it,2).toPlainString() }) }
        val parsed = parseTargets(input)
        var failed by remember { mutableStateOf(false) }
        fun save(rows: List<Long>) {
            scope.launch {
                try {
                    prefs.saveMilestones(rows)
                    editing = false
                } catch (_: java.io.IOException) { failed = true }
            }
        }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("Annual targets") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(input, { input = it }, label = { Text("NZD · separate with commas") },
                    isError = parsed == null, supportingText = { Text("Positive dollars and cents, e.g. 50000, 75000") })
                TextButton({ save(emptyList()) }) { Text("Disable milestones") }
                if (failed) Text("Could not save. Check storage.")
            }
        }, confirmButton = { Button({ parsed?.let(::save) }, enabled = parsed != null) { Text("Save") } },
            dismissButton = { TextButton({ editing = false }) { Text("Cancel") } })
    }
}
