package com.pj.ledger.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun ledgerStyle(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = height.sp, fontWeight = weight, fontFeatureSettings = "tnum")

val Typography = Typography(
    displaySmall = ledgerStyle(32, 38, FontWeight.SemiBold),
    headlineMedium = ledgerStyle(24, 30, FontWeight.SemiBold),
    headlineSmall = ledgerStyle(22, 28, FontWeight.SemiBold),
    titleLarge = ledgerStyle(20, 26, FontWeight.SemiBold),
    titleMedium = ledgerStyle(18, 24, FontWeight.SemiBold),
    titleSmall = ledgerStyle(16, 21, FontWeight.Medium),
    bodyLarge = ledgerStyle(14, 20),
    bodyMedium = ledgerStyle(14, 20),
    bodySmall = ledgerStyle(13, 18),
    labelLarge = ledgerStyle(14, 20, FontWeight.Medium),
    labelMedium = ledgerStyle(12, 16, FontWeight.Medium),
    labelSmall = ledgerStyle(12, 16, FontWeight.Medium)
)
