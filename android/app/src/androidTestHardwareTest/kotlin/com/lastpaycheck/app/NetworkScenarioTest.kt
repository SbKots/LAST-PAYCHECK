package com.lastpaycheck.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.data.remote.SupabaseNetwork
import com.lastpaycheck.domain.model.AuthForm
import com.lastpaycheck.domain.model.CatalogSnapshot
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.domain.usecase.GetCatalogManifest
import com.lastpaycheck.domain.usecase.ObserveSettingsUseCase
import com.lastpaycheck.domain.usecase.UpdateSettingsUseCase
import com.lastpaycheck.presentation.R as PresentationR
import com.lastpaycheck.presentation.account.AccountViewModel
import com.lastpaycheck.presentation.startup.CatalogSettings
import com.lastpaycheck.presentation.startup.StartupViewModel
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import java.io.File
import kotlinx.coroutines.cancel
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NetworkScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun settings(ui: HardwareScenarioUi) {
        check(ui.context.packageName.endsWith(".hardwaretest"))
        compose.waitUntil(25_000) { ui.exists("start.continue") || ui.exists("start.new") }
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.progress_settings))
            .performScrollTo().performClick()
        ui.waitFor("catalog.panel")
    }
    private fun startup(): StartupViewModel {
        lateinit var result: StartupViewModel
        compose.activityRule.scenario.onActivity {
            result = ViewModelProvider(it)[StartupViewModel::class.java]
        }
        return result
    }
    private fun awaitCatalog(model: StartupViewModel) {
        compose.waitUntil(35_000) { !model.refreshing.value && model.catalog.value != null }
    }

    @Test fun aRealSupabaseCatalogWarmsCache() {
        val ui = HardwareScenarioUi(compose)
        settings(ui)
        val model = startup()
        awaitCatalog(model)
        val value = model.catalog.value as DomainResult.Success<CatalogSnapshot>
        assertFalse(value.value.fromCache)
        assertTrue(value.value.manifest.version.isNotBlank())
        compose.onNodeWithTag("catalog.version").performScrollTo()
        ui.screenshot("network-live-supabase")
    }

    @Test fun bOfflineCacheRetryAndAuthExplainNetworkLossWithoutChangingTheSave() {
        val ui = HardwareScenarioUi(compose)
        val before = ui.saved()
        settings(ui)
        val model = startup()
        awaitCatalog(model)
        val cached = model.catalog.value as DomainResult.Success<CatalogSnapshot>
        assertTrue(cached.value.fromCache)
        assertEquals(
            RemoteFailure.OFFLINE,
            (cached.value.refreshError as GameError.Remote).reason
        )
        compose.onNodeWithTag("failure.message").performScrollTo()
        ui.screenshot("network-offline-cache")
        ui.click("failure.retry")
        awaitCatalog(model)
        assertTrue((model.catalog.value as DomainResult.Success).value.fromCache)
        lateinit var account: AccountViewModel
        compose.activityRule.scenario.onActivity {
            account = ViewModelProvider(it)[AccountViewModel::class.java]
        }
        compose.waitUntil(30_000) { !account.state.value.loading }
        val input = AuthForm("offline-check@example.invalid", "test-password")
        account.edit(input)
        account.send()
        compose.waitUntil(15_000) { !account.state.value.loading }
        assertEquals(input, account.state.value.form)
        assertEquals(
            RemoteFailure.OFFLINE,
            (account.state.value.detail as GameError.Remote).reason
        )
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.progress_account))
            .performScrollTo().performClick()
        ui.waitFor("failure.message")
        compose.onNodeWithTag("failure.message").performScrollTo()
        ui.screenshot("network-offline-auth")
        assertEquals(before.player, ui.saved().player)
        assertEquals(before.vehicles, ui.saved().vehicles)
    }

    @Test fun cHttp500And503RetryReachesSuccessAndMalformedJsonKeepsCachedData() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName.endsWith(".hardwaretest"))
        val before = ui.saved()
        val fixturePath =
            checkNotNull(InstrumentationRegistry.getArguments().getString("catalogFixture"))
        val manifest = File(fixturePath).readText()
        val local = LocalPersistence(ui.context)
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
            server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
            server.enqueue(MockResponse().setBody(manifest))
            server.enqueue(MockResponse().setBody("{"))
            val network = SupabaseNetwork(server.url("/").toString(), null, { null }, { true })
            val model = StartupViewModel(
                GetCatalogManifest(local.catalogRepository(network)),
                ObserveSettingsUseCase(local.settings),
                UpdateSettingsUseCase(local.settings)
            )
            try {
                compose.activityRule.scenario.onActivity { activity ->
                    activity.setContent {
                        LastPaycheckTheme(darkTheme = false) {
                            Column(
                                Modifier.fillMaxSize().safeDrawingPadding()
                                    .verticalScroll(rememberScrollState())
                            ) { CatalogSettings(model) }
                        }
                    }
                }
                awaitCatalog(model)
                compose.onNodeWithTag("failure.message").performScrollTo()
                ui.screenshot("network-http500")
                ui.click("failure.retry")
                awaitCatalog(model)
                assertEquals(2, server.requestCount)
                compose.onNodeWithTag("failure.message").performScrollTo()
                ui.screenshot("network-http503")
                ui.click("failure.retry")
                awaitCatalog(model)
                val fresh = model.catalog.value as DomainResult.Success<CatalogSnapshot>
                assertFalse(fresh.value.fromCache)
                assertEquals(3, server.requestCount)
                compose.onNodeWithTag("catalog.version").performScrollTo()
                ui.screenshot("network-retry-success")
                ui.click("catalog.reload")
                awaitCatalog(model)
                val cached = model.catalog.value as DomainResult.Success<CatalogSnapshot>
                assertTrue(cached.value.fromCache)
                assertEquals(fresh.value.manifest, cached.value.manifest)
                assertEquals(4, server.requestCount)
                repeat(4) { assertEquals("GET", server.takeRequest().method) }
                assertEquals(before.player, ui.saved().player)
            } finally {
                model.viewModelScope.cancel()
            }
        }
    }

    @Test fun dRealSupabaseRecoversAfterNetworkRestoration() = aRealSupabaseCatalogWarmsCache()

    @Test fun eOfflineGarageAndSavedSessionSurviveActivityRecreation() {
        val ui = HardwareScenarioUi(compose)
        ui.openExistingOrFirstGame()
        if (!ui.saved().clock.isPaused) {
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            compose.onNodeWithText(compose.activity.getString(PresentationR.string.game_pause))
                .performClick()
            ui.await { ui.saved().clock.isPaused }
        }
        val before = ui.saved()
        ui.click("home.city")
        ui.waitFor("screen.city")
        ui.click("city.${PresentationR.string.city_garage}")
        ui.waitFor("screen.garage")
        compose.waitUntil(10_000) { ui.exists("garage.races") || ui.exists("garage.dealership") }
        ui.screenshot("network-offline-garage")
        val target = if (ui.exists("garage.races")) {
            ui.click("garage.races")
            ui.waitFor("screen.races")
            ui.screenshot("network-offline-races")
            "screen.races"
        } else {
            "screen.garage"
        }
        compose.activityRule.scenario.recreate()
        ui.waitFor(target)
        assertEquals(before.id, ui.saved().id)
        assertEquals(before.player, ui.saved().player)
        assertEquals(before.vehicles, ui.saved().vehicles)
    }
}
