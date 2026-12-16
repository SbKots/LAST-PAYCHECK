package com.lastpaycheck.data.promo

import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignedPromoVerifierTest {
    private val root = File("src/main/assets/promos")
    private val verifier = SignedPromoVerifier(File(root, "issuer-public.pem").readText())
    private val token = File(root, "WELCOME100.token.txt").readText().trim()
    private val now = 1_800_000_000_000L

    @Test fun bundledCampaignHasARealSignatureAndBoundedGameCurrencyReward() {
        val result = verifier.verify(token, now) as PromoCheck.Verified
        assertEquals("WELCOME100", result.campaign.code)
        assertEquals(10_000L, result.campaign.amountMinor)
        assertEquals(PromoCheck.Rejected(PromoFailure.NOT_STARTED), verifier.verify(token, 0))
        assertEquals(
            PromoCheck.Rejected(PromoFailure.EXPIRED),
            verifier.verify(token, 1_900_000_000_000)
        )
    }

    @Test fun changedRewardOrSignatureIsRejectedAndRandomQrIsNotAPromotion() {
        val parts = token.split('.').toMutableList()
        val json = String(java.util.Base64.getUrlDecoder().decode(parts[2]))
        parts[2] = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(json.replace("10000", "99999").toByteArray())
        assertEquals(
            PromoCheck.Rejected(PromoFailure.INVALID_SIGNATURE),
            verifier.verify(parts.joinToString("."), now)
        )
        assertTrue(verifier.verify("https://example.com/100", now) is PromoCheck.Rejected)
        assertTrue(verifier.verify("LPC1.local-2026.!!!.???", now) is PromoCheck.Rejected)
        assertEquals(
            PromoCheck.Rejected(PromoFailure.MALFORMED),
            verifier.verify("x".repeat(5000), now)
        )
    }
}
