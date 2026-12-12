package com.lastpaycheck.domain.usecase

import java.math.BigDecimal

class ParseBankAmount {
    operator fun invoke(text: String): Long? = try {
        if (!text.matches(Regex("[0-9]{1,14}([.,][0-9]{1,2})?"))) {
            null
        } else {
            BigDecimal(text.replace(',', '.')).movePointRight(2).longValueExact().takeIf { it > 0 }
        }
    } catch (_: ArithmeticException) {
        null
    } catch (_: NumberFormatException) {
        null
    }
}
