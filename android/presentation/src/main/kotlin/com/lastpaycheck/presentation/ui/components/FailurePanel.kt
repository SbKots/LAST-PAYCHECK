package com.lastpaycheck.presentation.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.presentation.R

@Composable
fun FailurePanel(error: GameError, busy: Boolean = false, onRetry: (() -> Unit)? = null) {
    val reason = (error as? GameError.Remote)?.reason
    val title = when (reason) {
        RemoteFailure.OFFLINE, RemoteFailure.DNS, RemoteFailure.CONNECTION,
        RemoteFailure.TLS -> R.string.failure_network_title
        RemoteFailure.TIMEOUT -> R.string.failure_timeout_title
        RemoteFailure.AUTH_REQUIRED -> R.string.failure_auth_title
        RemoteFailure.FORBIDDEN -> R.string.failure_access_title
        RemoteFailure.RATE_LIMITED -> R.string.failure_rate_title
        RemoteFailure.NOT_FOUND -> R.string.failure_missing_title
        RemoteFailure.INVALID_RESPONSE -> R.string.failure_response_title
        RemoteFailure.SERVER -> R.string.failure_server_title
        else -> if (error == GameError.StorageFailure ||
            error is GameError.InvalidSnapshot
        ) {
            R.string.failure_storage_title
        } else {
            R.string.failure_unknown_title
        }
    }
    val message = when (reason) {
        RemoteFailure.OFFLINE -> R.string.failure_offline
        RemoteFailure.DNS, RemoteFailure.CONNECTION,
        RemoteFailure.TLS -> R.string.failure_connection
        RemoteFailure.TIMEOUT -> R.string.failure_timeout
        RemoteFailure.SERVER -> R.string.failure_server
        RemoteFailure.AUTH_REQUIRED -> R.string.failure_auth
        RemoteFailure.FORBIDDEN -> R.string.failure_access
        RemoteFailure.RATE_LIMITED -> R.string.failure_rate
        RemoteFailure.NOT_FOUND -> R.string.failure_missing
        RemoteFailure.INVALID_RESPONSE -> R.string.failure_response
        RemoteFailure.BAD_REQUEST, RemoteFailure.CONFLICT,
        RemoteFailure.STALE_REVISION -> R.string.failure_request
        RemoteFailure.MISSING_CONFIGURATION -> R.string.progress_auth_configuration
        else -> if (error == GameError.StorageFailure ||
            error is GameError.InvalidSnapshot
        ) {
            R.string.failure_storage
        } else {
            R.string.failure_unknown
        }
    }
    LpCard(stringResource(title), Modifier.fillMaxWidth().testTag("failure.panel")) {
        LpBody(stringResource(message), Modifier.testTag("failure.message"))
        onRetry?.let {
            LpButton(
                stringResource(if (busy) R.string.progress_loading else R.string.catalog_retry),
                it,
                Modifier.fillMaxWidth().testTag("failure.retry"),
                enabled = !busy
            )
        }
    }
}
