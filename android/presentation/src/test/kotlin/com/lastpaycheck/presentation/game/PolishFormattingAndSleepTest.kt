package com.lastpaycheck.presentation.game

import com.lastpaycheck.domain.model.CustomizationState
import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolishFormattingAndSleepTest {
    @Test fun percentagesUseLocaleAndKeepTheSourceValueUnchanged() {
        val source = BigDecimal("8.71986939402666")
        assertEquals("8,72", formatFinancialDecimal(source, Locale.forLanguageTag("ru")))
        assertEquals("8.72", formatFinancialDecimal(source, Locale.US))
        assertEquals("-1,24", formatFinancialDecimal(BigDecimal("-1.235"), Locale("ru")))
        assertEquals(BigDecimal("8.71986939402666"), source)
    }

    @Test fun priceIndexAndMoneyDoNotExposeLongFractions() {
        assertEquals("1,0261", formatFinancialDecimal(BigDecimal("1.026058"), Locale("ru"), 4))
        assertEquals("1.0261", formatFinancialDecimal(BigDecimal("1.026058"), Locale.US, 4))
        assertEquals("12.34", formatGameAmount(1234, Locale.US))
        assertEquals("12,34", formatGameAmount(1234, Locale("ru")))
    }

    @Test fun sleepingAvatarFollowsEitherBedSlotAndFitsAlongTheMattress() {
        for (id in listOf("bed_basic", "bed_comfort")) {
            val poses = listOf(0, 2).map { slot ->
                checkNotNull(sleepingBed(CustomizationState(layout = mapOf(slot to id))))
            }
            assertEquals(55, poses[1].x - poses[0].x)
            assertEquals(4, poses[1].y - poses[0].y)
            for (bed in poses) {
                assertTrue(bed.avatarX >= bed.x + 5)
                assertTrue(bed.avatarX + 32 * bed.avatarScale <= bed.x + 34)
                assertTrue(bed.avatarY + 60 * bed.avatarScale <= bed.y + 48)
                assertTrue(bed.avatarY + 10 * bed.avatarScale in (bed.y + 7f)..(bed.y + 20f))
            }
        }
    }

    @Test fun comfortableBedIsPreferredAndStoredBedsAreNotDrawn() {
        assertEquals(
            2,
            sleepingBed(
                CustomizationState(
                    layout = mapOf(0 to "bed_basic", 2 to "bed_comfort")
                )
            )?.slot
        )
        assertNull(sleepingBed(CustomizationState(layout = mapOf(1 to "desk_basic"))))
    }
}
