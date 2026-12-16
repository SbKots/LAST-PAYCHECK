package com.lastpaycheck.presentation.game

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

internal fun formatFinancialDecimal(value: BigDecimal, locale: Locale, digits: Int = 2): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }.format(value)

@Composable internal fun gameDecimal(value: BigDecimal, digits: Int = 2): String =
    formatFinancialDecimal(value, LocalConfiguration.current.locales[0], digits)
