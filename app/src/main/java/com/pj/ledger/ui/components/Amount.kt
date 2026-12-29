package com.pj.ledger.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val nz = Locale.forLanguageTag("en-NZ")
private val dayFormat = DateTimeFormatter.ofPattern("d MMM uuuu", nz)
private val monthFormat = DateTimeFormatter.ofPattern("MMM uuuu", nz)

internal fun LocalDate.displayDate(): String = format(dayFormat)
internal fun YearMonth.displayMonth(): String = format(monthFormat)
internal fun String.displayMonth(): String = YearMonth.parse(this).displayMonth()

val LocalAmountsHidden = compositionLocalOf { true }

internal fun formatNzd(cents: Long): String =
    NumberFormat.getCurrencyInstance(nz)
        .format(BigDecimal.valueOf(cents, 2))

@Composable
fun Amount(cents: Long?, style: TextStyle) {
    val hidden = LocalAmountsHidden.current
    val value = when {
        hidden -> "••••"
        cents == null -> "—"
        else -> remember(cents) { formatNzd(cents) }
    }
    val description = when {
        hidden -> "Amount hidden"
        cents == null -> "Amount unavailable"
        else -> "$value NZD"
    }
    Text(value, Modifier.clearAndSetSemantics { contentDescription = description }, style = style)
}
