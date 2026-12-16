package com.lastpaycheck.presentation.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpTextField
import java.util.UUID

@Composable internal fun PromoPanel(
    session: GameSession,
    game: MainViewModel,
    hardware: com.lastpaycheck.presentation.hardware.HardwareViewModel
) {
    var code by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    val operation = rememberSaveable(code) { UUID.randomUUID().toString() }
    val scanned by game.scannedPromo.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(scanned) {
        scanned?.takeIf { it.isNotBlank() }?.let {
            code = it
            manual = true
        }
    }
    val history by game.promoHistory.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(session.id) { game.loadPromos() }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    val result by game.promoFeedback.collectAsStateWithLifecycle()
    SectionCard(stringResource(R.string.promo_title)) {
        LpCaption(stringResource(R.string.promo_developer_hint))
        LpCaption(stringResource(R.string.promo_scope))
        PromoCamera(game, hardware)
        if (scanned == "") LpCaption(stringResource(R.string.promo_no_qr))
        LpButton(
            stringResource(R.string.promo_manual),
            { manual = true },
            Modifier.testTag("promo.manual")
        )
        if (manual) {
            LpTextField(
                code,
                { code = it.take(4096) },
                stringResource(R.string.promo_code),
                Modifier.testTag("promo.code")
            )
            LpButton(
                stringResource(R.string.promo_activate),
                { game.redeemPromo(code, operation) },
                Modifier.testTag("promo.activate"),
                enabled = !busy && code.isNotBlank() && !session.clock.isPaused
            )
        }
        when (result) {
            is DomainResult.Success -> LpCaption(stringResource(R.string.promo_success))
            is DomainResult.Failure -> LpCaption(stringResource(R.string.promo_failure))
            null -> Unit
        }
        (history as? DomainResult.Success)?.value?.takeIf { it.isNotEmpty() }?.let { rows ->
            LpCaption(stringResource(R.string.promo_history))
            rows.forEach { row ->
                val label = if (row.campaignId == "welcome100-v1") "WELCOME100" else row.campaignId
                LpCaption(label + " · " + gameMoney(row.amountMinor))
            }
        }
    }
}
