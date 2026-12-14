package com.lastpaycheck.app.uitest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.lastpaycheck.app.MainActivity
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.presentation.R
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

@HiltAndroidTest
class IsolatedNavigationTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val fixture = object : ExternalResource() {
        override fun before() = UiFixtures.reset()
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val evidence = DeviceEvidenceRule(compose)

    @Test fun restoredGameNavigatesAllMainTabsAndRetainsSnapshotAfterRecreation() {
        assertTrue(compose.activity.packageName.endsWith(".uitest"))
        assertEquals(
            android.content.pm.PackageManager.PERMISSION_DENIED,
            compose.activity.checkSelfPermission(android.Manifest.permission.INTERNET)
        )
        click("start.continue")
        waitFor("screen.home")
        val before = UiFixtures.sessions.persisted!!
        click("home.city")
        waitFor("screen.city")
        tab(R.string.game_work_section, "screen.work")
        tab(R.string.game_shop_section, "screen.stores")
        tab(R.string.game_finance_section, "screen.finances")
        tab(R.string.game_character_section, "hero.promos")
        tab(R.string.game_home_section, "screen.home")
        compose.activityRule.scenario.recreate()
        waitFor("screen.home")
        assertEquals(before.player, UiFixtures.sessions.persisted!!.player)
        assertEquals(before.customization, UiFixtures.sessions.persisted!!.customization)
        assertEquals(before.vehicles, UiFixtures.sessions.persisted!!.vehicles)
        assertEquals(before.bank, UiFixtures.sessions.persisted!!.bank)
        assertTrue(UiFixtures.sessions.transactions.isEmpty())
    }

    @Test fun bankDepositUpdatesBothBalancesAndCancelDoesNotWrite() {
        click("start.continue")
        tab(R.string.game_finance_section, "screen.finances")
        click("finance.bank")
        click("bank.open")
        click("bank.page.1")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("bank.amount")))
            .scrollToIfNeeded().performTextInput("10")
        val before = UiFixtures.sessions.persisted!!
        click("bank.submit")
        compose.onNodeWithTextResource(R.string.game_cancel).performClick()
        assertEquals(before, UiFixtures.sessions.persisted)
        click("bank.submit")
        compose.onNodeWithTextResource(R.string.bank_confirm).performClick()
        compose.waitUntil(5_000) {
            UiFixtures.sessions.persisted!!.bank.balanceMinor == before.bank.balanceMinor + 1000
        }
        assertEquals(
            before.player.moneyMinor - 1000,
            UiFixtures.sessions.persisted!!.player.moneyMinor
        )
        compose.activityRule.scenario.recreate()
        waitFor("screen.bank.0")
        assertEquals(
            before.bank.balanceMinor + 1000,
            UiFixtures.sessions.persisted!!.bank.balanceMinor
        )
        bankAmount(2, "10")
        compose.waitUntil(5_000) {
            UiFixtures.sessions.persisted!!.bank.balanceMinor == before.bank.balanceMinor
        }
        assertEquals(before.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
    }

    @Test fun borrowingAndRepayingUseTheDisplayedBankAndNeverCountAsWages() {
        openBank()
        val before = UiFixtures.sessions.persisted!!
        bankAmount(3, "100")
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.bank.activeLoan != null }
        val loan = UiFixtures.sessions.persisted!!
        assertEquals(before.bank.balanceMinor + 10_000, loan.bank.balanceMinor)
        bankAmount(7, "100")
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.bank.activeLoan == null }
        assertEquals(before.bank.balanceMinor, UiFixtures.sessions.persisted!!.bank.balanceMinor)
        assertEquals(before.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
    }

    @Test fun insufficientWithdrawalDoesNotInventMoney() {
        openBank()
        val before = UiFixtures.sessions.persisted!!
        bankAmount(2, "999999")
        compose.waitForIdle()
        compose.onNodeWithTextResource(R.string.game_insufficient_funds)
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(before.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
        assertEquals(before.bank.balanceMinor, UiFixtures.sessions.persisted!!.bank.balanceMinor)
        assertEquals(before.bank.entries, UiFixtures.sessions.persisted!!.bank.entries)
    }

    @Test fun groceryPurchaseChargesOnceAndSurvivesRecreation() {
        click("start.continue")
        tab(R.string.game_shop_section, "screen.stores")
        click("stores.groceries")
        waitFor("screen.groceries")
        val before = UiFixtures.sessions.persisted!!
        val buy = compose.activity.resources.getQuantityString(R.plurals.game_buy_portions, 1, 1)
        compose.onNodeWithText(buy).scrollToIfNeeded().performClick()
        confirm(R.string.game_buy)
        compose.waitUntil(5_000) {
            UiFixtures.sessions.persisted!!.player.moneyMinor == before.player.moneyMinor - 100
        }
        val bought = UiFixtures.sessions.persisted!!
        assertEquals(before.inventory.quantity("meal") + 1, bought.inventory.quantity("meal"))
        compose.activityRule.scenario.recreate()
        waitFor("screen.groceries")
        assertEquals(bought.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
        assertEquals(bought.inventory, UiFixtures.sessions.persisted!!.inventory)
    }

    @Test fun invalidPromoDoesNotCreditAndValidPromoCannotBeClaimedTwice() {
        click("start.continue")
        tab(R.string.game_character_section, "hero.promos")
        click("hero.promos")
        click("promo.manual")
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("promo.code")))
        val before = UiFixtures.sessions.persisted!!.player.moneyMinor
        field.scrollToIfNeeded().performTextReplacement("INVALID")
        click("promo.activate")
        compose.waitForIdle()
        assertEquals(before, UiFixtures.sessions.persisted!!.player.moneyMinor)
        field.scrollToIfNeeded().performTextReplacement("QA-GIFT")
        click("promo.activate")
        compose.waitUntil(
            5_000
        ) { UiFixtures.sessions.persisted!!.player.moneyMinor == before + 1000 }
        click("promo.activate")
        compose.waitForIdle()
        assertEquals(before + 1000, UiFixtures.sessions.persisted!!.player.moneyMinor)
    }

    @Test fun accountNetworkFailureCanBeRetriedWithoutLosingTheLocalGame() {
        UiFixtures.accountError = AuthError.NETWORK
        openAccount()
        val before = UiFixtures.sessions.persisted!!.player
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.progress_email))
            .scrollToIfNeeded().performTextInput("qa@example.test")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.progress_password))
            .scrollToIfNeeded().performTextInput("ui-test-password")
        compose.onNode(
            hasText(compose.activity.getString(R.string.progress_sign_in)) and hasClickAction()
        )
            .scrollToIfNeeded().performClick()
        compose.waitForIdle()
        assertEquals(null, UiFixtures.account)
        UiFixtures.accountError = null
        compose.onNodeWithTextResource(R.string.catalog_retry).scrollToIfNeeded().performClick()
        compose.waitUntil(5_000) { UiFixtures.account != null }
        compose.onAllNodesWithText(compose.activity.getString(R.string.cloud_signed_in)).onFirst()
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(before, UiFixtures.sessions.persisted!!.player)
        assertEquals(0, UiFixtures.uploads)
        assertEquals(0, UiFixtures.restores)
    }

    @Test fun carPurchaseCancelAndReplayedConfirmationDoNotDoubleChargeOrDoubleSell() {
        click("start.continue")
        tab(R.string.game_shop_section, "screen.stores")
        click("stores.dealership")
        click("vehicle.details.city-hatch")
        val before = UiFixtures.sessions.persisted!!
        click("vehicle.buy.city-hatch")
        compose.onNodeWithTextResource(R.string.game_cancel).performClick()
        assertEquals(before.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
        assertTrue(UiFixtures.sessions.persisted!!.vehicles.garage.isEmpty())
        click("vehicle.buy.city-hatch")
        val confirmation = compose.onNode(
            hasText(compose.activity.getString(R.string.vehicle_confirm)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        )
        val replay =
            checkNotNull(confirmation.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        confirmation.performClick()
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.vehicles.garage.size == 1 }
        compose.runOnIdle { replay() }
        compose.waitForIdle()
        var purchased = UiFixtures.sessions.persisted!!
        assertEquals(before.player.moneyMinor - 150_000, purchased.player.moneyMinor)
        assertEquals(
            1,
            UiFixtures.sessions.transactions.count {
                it.category == TransactionCategory.CAR_PURCHASE
            }
        )
        click("vehicle.upgrade.ENGINE")
        confirm(R.string.vehicle_confirm)
        compose.waitUntil(5_000) {
            val upgrades = UiFixtures.sessions.persisted!!.vehicles.garage.single().upgrades
            upgrades.values.singleOrNull() == 1
        }
        assertEquals(
            purchased.player.moneyMinor - 15_000,
            UiFixtures.sessions.persisted!!.player.moneyMinor
        )
        purchased = UiFixtures.sessions.persisted!!
        compose.activityRule.scenario.recreate()
        waitFor("screen.vehicle.detail")
        assertEquals(purchased.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
        compose.onNodeWithTextResource(R.string.city_garage).scrollToIfNeeded().performClick()
        click("vehicle.sell.city-hatch")
        confirm(R.string.vehicle_sell)
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.vehicles.garage.isEmpty() }
        val sales = UiFixtures.sessions.transactions.filter {
            it.category == TransactionCategory.CAR_SALE
        }
        assertEquals(1, sales.size)
        assertTrue(sales.single().amountMinor > 0)
        assertEquals(
            purchased.player.moneyMinor + sales.single().amountMinor,
            UiFixtures.sessions.persisted!!.player.moneyMinor
        )
        compose.activityRule.scenario.recreate()
        waitFor("screen.garage")
        assertEquals(
            1,
            UiFixtures.sessions.transactions.count {
                it.category == TransactionCategory.CAR_SALE
            }
        )
    }

    private fun openAccount() {
        click("start.continue")
        tab(R.string.game_character_section, "hero.promos")
        compose.onNodeWithTextResource(R.string.progress_account).scrollToIfNeeded().performClick()
    }

    @Test fun heroRejectsEmptyNameThenPersistsAValidRename() {
        click("start.continue")
        tab(R.string.game_character_section, "hero.promos")
        val name = compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.progress_character_name)
        )
        name.scrollToIfNeeded().performTextReplacement("")
        compose.onNodeWithTextResource(R.string.progress_save_name)
            .scrollToIfNeeded().performClick()
        compose.onNodeWithTextResource(R.string.progress_required)
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals("", UiFixtures.sessions.persisted!!.player.name)
        name.scrollToIfNeeded().performTextReplacement("Alex")
        compose.onNodeWithTextResource(R.string.progress_save_name)
            .scrollToIfNeeded().performClick()
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.player.name == "Alex" }
        compose.activityRule.scenario.recreate()
        waitFor("hero.promos")
        assertEquals("Alex", UiFixtures.sessions.persisted!!.player.name)
    }

    @Test fun registrationRejectsMismatchedPasswordsThenShowsConfirmation() {
        openAccount()
        authButton(R.string.progress_sign_up)
        authField(R.string.progress_email, "qa@example.test")
        authField(R.string.progress_password, "ui-test-password")
        authField(R.string.progress_confirmation, "different-password")
        authButton(R.string.progress_sign_up)
        compose.onNodeWithTextResource(R.string.progress_password_mismatch)
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(null, UiFixtures.account)
        authField(R.string.progress_confirmation, "ui-test-password")
        authButton(R.string.progress_sign_up)
        compose.onNodeWithTextResource(R.string.progress_email_sent)
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(null, UiFixtures.account)
    }

    @Test fun recoveryRejectsInvalidEmailThenShowsSentMessage() {
        openAccount()
        authButton(R.string.progress_recover)
        authField(R.string.progress_email, "invalid")
        authButton(R.string.progress_recover)
        compose.onNodeWithTextResource(R.string.progress_email_format)
            .scrollToIfNeeded().assertIsDisplayed()
        authField(R.string.progress_email, "qa@example.test")
        authButton(R.string.progress_recover)
        compose.onNodeWithTextResource(R.string.progress_recovery_sent)
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(null, UiFixtures.account)
    }

    private fun authField(resource: Int, value: String) {
        compose.onNodeWithContentDescription(compose.activity.getString(resource))
            .scrollToIfNeeded().performTextReplacement(value)
    }
    private fun authButton(resource: Int) {
        compose.onNode(hasText(compose.activity.getString(resource)) and hasClickAction())
            .scrollToIfNeeded().performClick()
    }

    @Test fun cloudUploadCancelAndExplicitRestoreRecoverOnlyTheIsolatedSnapshot() {
        openAccount()
        signInFakeAccount()
        waitFor("cloud.upload")
        val saved = UiFixtures.sessions.persisted!!
        click("cloud.upload")
        click("cloud.cancel")
        assertEquals(0, UiFixtures.uploads)
        click("cloud.upload")
        click("cloud.confirm")
        compose.waitUntil(5_000) { UiFixtures.uploads == 1 }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        tab(R.string.game_finance_section, "screen.finances")
        click("finance.bank")
        click("bank.open")
        bankAmount(1, "10")
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.bank.balanceMinor == 1000L }
        tab(R.string.game_character_section, "hero.promos")
        compose.onNodeWithTextResource(R.string.progress_account).scrollToIfNeeded().performClick()
        click("cloud.preview")
        click("cloud.restore")
        click("cloud.confirm")
        compose.waitUntil(5_000) { UiFixtures.restores == 1 }
        waitFor("screen.home")
        val restored = UiFixtures.sessions.persisted!!
        assertEquals(saved.player, restored.player)
        assertEquals(saved.bank, restored.bank)
        assertEquals(saved.customization, restored.customization)
        assertEquals(saved.vehicles, restored.vehicles)
        assertEquals(saved.inventory, restored.inventory)
        compose.activityRule.scenario.recreate()
        waitFor("screen.home")
        assertEquals(1, UiFixtures.restores)
        assertEquals(saved.bank, UiFixtures.sessions.persisted!!.bank)
    }

    @Test fun cloudNetworkErrorDoesNotUploadOrOverwriteTheLocalSnapshot() {
        openAccount()
        signInFakeAccount()
        waitFor("cloud.upload")
        val saved = UiFixtures.sessions.persisted!!
        UiFixtures.cloudIssue = com.lastpaycheck.domain.repository.CloudBackupIssue.NETWORK
        click("cloud.preview")
        compose.onNodeWithTextResource(
            R.string.cloud_network
        ).scrollToIfNeeded().assertIsDisplayed()
        assertEquals(saved.player, UiFixtures.sessions.persisted!!.player)
        assertEquals(saved.bank, UiFixtures.sessions.persisted!!.bank)
        assertEquals(0, UiFixtures.uploads)
        assertEquals(0, UiFixtures.restores)
    }

    private fun signInFakeAccount() {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.progress_email))
            .scrollToIfNeeded().performTextInput("qa@example.test")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.progress_password))
            .scrollToIfNeeded().performTextInput("ui-test-password")
        compose.onNode(
            hasText(compose.activity.getString(R.string.progress_sign_in)) and hasClickAction()
        )
            .scrollToIfNeeded().performClick()
        compose.waitUntil(5_000) { UiFixtures.account != null }
    }
    private fun openBank() {
        click("start.continue")
        tab(R.string.game_finance_section, "screen.finances")
        click("finance.bank")
        click("bank.open")
        waitFor("bank.page.1")
    }
    private fun bankAmount(page: Int, amount: String) {
        click("bank.page.$page")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("bank.amount")))
            .scrollToIfNeeded().performTextInput(amount)
        click("bank.submit")
        confirm(R.string.bank_confirm)
    }
    private fun confirm(resource: Int) {
        compose.onNode(
            hasText(compose.activity.getString(resource)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        ).performClick()
    }

    private fun tab(id: Int, screen: String) {
        click("tab.$id")
        waitFor(screen)
    }
    private fun waitFor(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(tag).scrollToIfNeeded().assertIsDisplayed()
    }
    private fun click(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(tag).scrollToIfNeeded().performClick()
    }
    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onNodeWithTextResource(
        id: Int
    ) = onNodeWithText(compose.activity.getString(id))
}
