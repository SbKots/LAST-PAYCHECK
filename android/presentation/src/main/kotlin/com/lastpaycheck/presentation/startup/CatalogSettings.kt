package com.lastpaycheck.presentation.startup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.FailurePanel
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpCard

@Composable
fun CatalogSettings(model: StartupViewModel) {
    val result by model.catalog.collectAsStateWithLifecycle()
    val loading by model.refreshing.collectAsStateWithLifecycle()
    LpCard(
        stringResource(R.string.failure_catalog_title),
        Modifier.fillMaxWidth().testTag("catalog.panel")
    ) {
        when (val current = result) {
            null -> LpBody(stringResource(R.string.catalog_loading))
            is DomainResult.Failure -> FailurePanel(current.error, loading, model::reloadCatalog)
            is DomainResult.Success -> {
                LpBody(
                    stringResource(
                        R.string.catalog_version,
                        current.value.manifest.version
                    ),
                    Modifier.testTag("catalog.version")
                )
                LpCaption(
                    stringResource(
                        if (current.value.fromCache) {
                            R.string.catalog_cached
                        } else {
                            R.string.catalog_source
                        }
                    ),
                    Modifier.testTag("catalog.source")
                )
                current.value.refreshError?.let { FailurePanel(it, loading, model::reloadCatalog) }
            }
        }
        if (loading) {
            LpCaption(
                stringResource(R.string.catalog_loading),
                Modifier.testTag("catalog.loading")
            )
        }
        if (result !is DomainResult.Failure &&
            (result as? DomainResult.Success)?.value?.refreshError == null
        ) {
            LpButton(
                stringResource(
                    if (loading) R.string.catalog_loading else R.string.failure_catalog_refresh
                ),
                model::reloadCatalog,
                Modifier.fillMaxWidth().testTag("catalog.reload"),
                enabled = !loading
            )
        }
    }
}
