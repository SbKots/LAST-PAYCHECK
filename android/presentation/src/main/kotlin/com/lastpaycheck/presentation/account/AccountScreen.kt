package com.lastpaycheck.presentation.account

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthMode
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.FormField
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.game.GameBackButton
import com.lastpaycheck.presentation.game.SectionCard
import com.lastpaycheck.presentation.game.SectionPage
import com.lastpaycheck.presentation.game.validationMessage
import com.lastpaycheck.presentation.ui.components.FailurePanel
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpTextField
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme

@Composable
fun AccountScreen(viewModel: AccountViewModel, onBack: () -> Unit, onRestored: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backup by viewModel.backupState.collectAsStateWithLifecycle()
    LaunchedEffect(state.account?.id, state.loading) {
        if (state.account != null && !state.loading && backup.review == null && !backup.busy) {
            viewModel.refreshCloud()
        }
    }
    SectionPage(stringResource(R.string.progress_account), "", null, onBack, {
        GameBackButton(onBack)
    }, adaptive = false, maxContentWidth = 720.dp) {
        LpCaption(stringResource(R.string.progress_account_hint))
        val account = state.account
        if (account != null) {
            SectionCard(account.email) {
                LpCaption(stringResource(R.string.cloud_signed_in))
                LpButton(
                    stringResource(R.string.progress_sign_out),
                    viewModel::logout,
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading && !backup.busy
                )
            }
            CloudBackupPanel(viewModel, backup, onRestored)
        } else {
            SectionCard(stringResource(modeLabel(state.mode))) {
                LpTextField(
                    state.form.email,
                    { viewModel.edit(state.form.copy(email = it)) },
                    stringResource(R.string.progress_email),
                    Modifier.fillMaxWidth(),
                    errorMessage = state.errors[FormField.EMAIL]?.let {
                        validationMessage(
                            it,
                            email = true
                        )
                    },
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                if (state.mode != AuthMode.RECOVER) {
                    LpTextField(
                        state.form.password,
                        { viewModel.edit(state.form.copy(password = it)) },
                        stringResource(R.string.progress_password),
                        Modifier.fillMaxWidth(),
                        errorMessage = state.errors[FormField.PASSWORD]?.let {
                            validationMessage(it)
                        },
                        enabled = !state.loading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
                if (state.mode == AuthMode.SIGN_UP) {
                    LpTextField(
                        state.form.confirmation,
                        { viewModel.edit(state.form.copy(confirmation = it)) },
                        stringResource(R.string.progress_confirmation),
                        Modifier.fillMaxWidth(),
                        errorMessage = state.errors[FormField.CONFIRMATION]?.let {
                            validationMessage(it)
                        },
                        enabled = !state.loading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
                LpButton(
                    stringResource(
                        if (state.loading) R.string.progress_loading else modeLabel(state.mode)
                    ),
                    viewModel::send,
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading
                )
            }
            AuthMode.entries.filter { it != state.mode }.forEach { mode ->
                LpButton(
                    stringResource(modeLabel(mode)),
                    { viewModel.mode(mode) },
                    Modifier.fillMaxWidth(),
                    LpButtonStyle.Secondary,
                    enabled = !state.loading
                )
            }
        }
        LpButton(
            stringResource(R.string.cloud_keep_local),
            onBack,
            Modifier.fillMaxWidth(),
            LpButtonStyle.Secondary,
            enabled = !state.loading && !backup.busy
        )
        state.error?.let { error ->
            val detail = state.detail ?: when (error) {
                AuthError.NETWORK -> GameError.Remote(RemoteFailure.CONNECTION)
                AuthError.TIMEOUT -> GameError.Remote(RemoteFailure.TIMEOUT)
                AuthError.SERVER -> GameError.Remote(RemoteFailure.SERVER)
                AuthError.RATE_LIMIT -> GameError.Remote(RemoteFailure.RATE_LIMITED)
                AuthError.STORAGE -> GameError.StorageFailure
                AuthError.AUTH_REQUIRED -> GameError.Remote(RemoteFailure.AUTH_REQUIRED)
                else -> null
            }
            if (detail != null) {
                FailurePanel(
                    detail,
                    state.loading,
                    if (state.canRetry) viewModel::retry else null
                )
            } else {
                LpBody(
                    stringResource(authErrorLabel(error)),
                    color = LastPaycheckTheme.colors.error
                )
                if (state.canRetry) {
                    LpButton(
                        stringResource(R.string.catalog_retry),
                        viewModel::retry,
                        Modifier.fillMaxWidth(),
                        enabled = !state.loading
                    )
                }
            }
            if (error == AuthError.AUTH_REQUIRED) {
                LpButton(
                    stringResource(R.string.progress_sign_in),
                    viewModel::signInAgain,
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading
                )
            }
            if (error == AuthError.STORAGE) {
                LpButton(
                    stringResource(R.string.progress_forget_session),
                    viewModel::logout,
                    Modifier.fillMaxWidth(),
                    LpButtonStyle.Secondary,
                    !state.loading
                )
            }
        }
        state.outcome?.let { outcome ->
            LpBody(
                stringResource(
                    when (outcome) {
                        AuthOutcome.SIGNED_IN -> R.string.progress_signed_in
                        AuthOutcome.CONFIRM_EMAIL -> R.string.progress_email_sent
                        AuthOutcome.RECOVERY_SENT -> R.string.progress_recovery_sent
                    }
                )
            )
        }
    }
}

private fun modeLabel(mode: AuthMode): Int = when (mode) {
    AuthMode.SIGN_IN -> R.string.progress_sign_in
    AuthMode.SIGN_UP -> R.string.progress_sign_up
    AuthMode.RECOVER -> R.string.progress_recover
}

private fun authErrorLabel(error: AuthError): Int = when (error) {
    AuthError.NETWORK -> R.string.progress_auth_network
    AuthError.CREDENTIALS -> R.string.progress_auth_credentials
    AuthError.UNCONFIRMED -> R.string.progress_auth_unconfirmed
    AuthError.RATE_LIMIT -> R.string.progress_auth_rate
    AuthError.CONFIGURATION -> R.string.progress_auth_configuration
    AuthError.STORAGE -> R.string.progress_auth_storage
    AuthError.SERVER -> R.string.progress_auth_server
    AuthError.TIMEOUT -> R.string.failure_timeout
    AuthError.AUTH_REQUIRED -> R.string.failure_auth
    AuthError.FORBIDDEN -> R.string.failure_access
    AuthError.NOT_FOUND -> R.string.failure_missing
    AuthError.INVALID_RESPONSE -> R.string.failure_response
    AuthError.UNKNOWN -> R.string.failure_unknown
}
