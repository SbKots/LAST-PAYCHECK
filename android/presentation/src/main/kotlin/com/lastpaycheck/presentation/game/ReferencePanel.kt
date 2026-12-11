package com.lastpaycheck.presentation.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceProvider
import com.lastpaycheck.domain.model.ReferenceState
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption

@Composable
internal fun ReferencePanel(game: MainViewModel, provider: ReferenceProvider? = null) {
    val result by game.referenceData.collectAsStateWithLifecycle()
    val busy by game.referencesBusy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { game.loadReferences() }
    val data = (result as? DomainResult.Success)?.value
    if (data != null) {
        SectionCard(stringResource(R.string.reference_title)) {
            data.statuses.filter { provider == null || it.provider == provider }.forEach { status ->
                LpCaption(
                    status.provider.name.replace('_', ' ') + " · " + stringResource(
                        when (status.state) {
                            ReferenceState.LIVE -> R.string.reference_live
                            ReferenceState.DEMO -> R.string.reference_demo
                            ReferenceState.CACHED -> R.string.reference_cached
                            ReferenceState.FALLBACK -> R.string.reference_fallback
                            ReferenceState.AUTH_REQUIRED -> R.string.reference_auth
                            ReferenceState.UNAVAILABLE -> R.string.reference_unavailable
                        }
                    )
                )
                if (status.failure == "PUBLIC_DEMO") {
                    LpCaption(stringResource(R.string.reference_demo))
                } else if (status.failure == "AUTH_REQUIRED") {
                    LpCaption(stringResource(R.string.reference_auth))
                } else if (status.failure != null && status.failure != "NOT_REFRESHED") {
                    LpCaption(stringResource(R.string.reference_retained))
                }
            }
            when (provider) {
                ReferenceProvider.CARS_BASE -> {
                    LpCaption(stringResource(R.string.reference_car_hint))
                    data.cars.take(
                        3
                    ).forEach { LpCaption(it.name + (it.year?.let { " · $it" } ?: "")) }
                }
                ReferenceProvider.ONET -> {
                    LpCaption(stringResource(R.string.reference_job_hint))
                    data.occupations.take(3).forEach { LpCaption(it.title) }
                }
                else -> LpCaption(
                    stringResource(
                        R.string.reference_cpi,
                        data.inflation.annualPercent.toPlainString(),
                        data.inflation.year
                    )
                )
            }
            LpButton(
                stringResource(R.string.reference_refresh),
                { game.loadReferences(true) },
                enabled = !busy
            )
        }
    }
}
