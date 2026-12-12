package com.lastpaycheck.domain.model

enum class PromoFailure {
    UNAVAILABLE,
    MALFORMED,
    UNKNOWN_ISSUER,
    INVALID_SIGNATURE,
    NOT_STARTED,
    EXPIRED,
    ALREADY_USED
}

data class PromoCampaign(
    val id: String,
    val code: String,
    val amountMinor: Long,
    val validFromMillis: Long,
    val expiresAtMillis: Long
) {
    fun validationFailure(nowMillis: Long): PromoFailure? = when {
        !id.matches(Regex("[A-Za-z0-9_-]{1,80}")) ||
            !code.matches(Regex("[A-Z0-9_-]{3,48}")) || amountMinor !in 1..10_000_000 ||
            validFromMillis < 0 || expiresAtMillis <= validFromMillis || nowMillis < 0 ->
            PromoFailure.MALFORMED
        nowMillis < validFromMillis -> PromoFailure.NOT_STARTED
        nowMillis >= expiresAtMillis -> PromoFailure.EXPIRED
        else -> null
    }
}

sealed interface PromoCheck {
    data class Verified(val campaign: PromoCampaign) : PromoCheck
    data class Rejected(val reason: PromoFailure) : PromoCheck
}
