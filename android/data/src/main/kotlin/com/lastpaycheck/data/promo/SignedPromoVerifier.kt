package com.lastpaycheck.data.promo

import com.lastpaycheck.domain.model.PromoCampaign
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class SignedPromoVerifier(publicKeyPem: String) {
    private val key = KeyFactory.getInstance("RSA").generatePublic(
        X509EncodedKeySpec(
            Base64.getMimeDecoder().decode(
                publicKeyPem.replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
            )
        )
    )

    fun verify(raw: String, nowMillis: Long): PromoCheck {
        val token = raw.trim()
        if (token.length !in 20..4096) return rejected(PromoFailure.MALFORMED)
        val parts = token.split('.')
        if (parts.size != 4 || parts[0] != "LPC1") return rejected(PromoFailure.MALFORMED)
        if (parts[1] != "local-2026") return rejected(PromoFailure.UNKNOWN_ISSUER)
        return try {
            if (!parts[2].matches(Regex("[A-Za-z0-9_-]+")) ||
                !parts[3].matches(Regex("[A-Za-z0-9_-]+"))
            ) {
                return rejected(PromoFailure.MALFORMED)
            }
            val payload = Base64.getUrlDecoder().decode(parts[2])
            val signature = Base64.getUrlDecoder().decode(parts[3])
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(key)
            verifier.update(payload)
            if (!verifier.verify(signature)) return rejected(PromoFailure.INVALID_SIGNATURE)
            val data = Json.decodeFromString<Payload>(
                payload.decodeToString(throwOnInvalidSequence = true)
            )
            if (data.currency != "GAME_CREDITS" || data.scope != "installation") {
                return rejected(PromoFailure.MALFORMED)
            }
            val campaign = PromoCampaign(
                data.id,
                data.code,
                data.amountMinor,
                data.validFromMillis,
                data.expiresAtMillis
            )
            campaign.validationFailure(nowMillis)?.let { rejected(it) }
                ?: PromoCheck.Verified(campaign)
        } catch (_: IllegalArgumentException) {
            rejected(PromoFailure.MALFORMED)
        } catch (_: java.security.SignatureException) {
            rejected(PromoFailure.INVALID_SIGNATURE)
        }
    }

    private fun rejected(reason: PromoFailure) = PromoCheck.Rejected(reason)

    @Serializable private data class Payload(
        val id: String,
        val code: String,
        val amountMinor: Long,
        val currency: String,
        val validFromMillis: Long,
        val expiresAtMillis: Long,
        val scope: String
    )
}
