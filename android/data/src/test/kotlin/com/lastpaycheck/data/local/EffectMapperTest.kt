package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.GameEffect
import com.lastpaycheck.domain.model.ShiftResult
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class EffectMapperTest {
    @Test fun receiptsRetainExactMoneyAndSortDirectionsAcrossJsonRoundTrip() {
        val effects = listOf(
            GameEffect.Applied,
            GameEffect.Purchase("meal", 3, 9_007_199_254_740_993L),
            GameEffect.Placement(true, BoxCategory.FRAGILE, BoxCategory.FRAGILE),
            GameEffect.Placement(false, BoxCategory.FRAGILE, BoxCategory.GENERAL),
            GameEffect.ShiftFinished(ShiftResult(25, 2, 3_600_000, 12_345, 345, 27))
        )
        for (effect in effects) {
            val payload = Json.encodeToString<StoredEffect>(effect.toStored())
            val restored = Json.decodeFromString<StoredEffect>(payload).toDomain()
            assertEquals(effect, restored)
            assertEquals(restored, restored.toStored().toDomain())
        }
    }

    @Test fun oldPlacementWithoutDirectionsRemainsReadable() {
        val payload = """{"type":"placement","correct":true}"""
        assertEquals(
            GameEffect.Placement(true),
            Json.decodeFromString<StoredEffect>(payload).toDomain()
        )
    }

    @Test(expected = SerializationException::class)
    fun incompletePurchaseIsRejectedInsteadOfInventingAReceipt() {
        Json.decodeFromString<StoredEffect>("""{"type":"purchase","productId":"meal"}""")
    }
}
