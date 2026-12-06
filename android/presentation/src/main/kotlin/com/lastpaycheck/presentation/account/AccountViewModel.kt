package com.lastpaycheck.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthForm
import com.lastpaycheck.domain.model.AuthMode
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.FormField
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.ValidationIssue
import com.lastpaycheck.domain.usecase.GetAccountUseCase
import com.lastpaycheck.domain.usecase.SignOutUseCase
import com.lastpaycheck.domain.usecase.SubmitAuthFormUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccountUiState(
    val form: AuthForm = AuthForm(""),
    val mode: AuthMode = AuthMode.SIGN_IN,
    val account: Account? = null,
    val loading: Boolean = false,
    val errors: Map<FormField, ValidationIssue> = emptyMap(),
    val error: AuthError? = null,
    val outcome: AuthOutcome? = null,
    val detail: GameError? = null,
    val canRetry: Boolean = true
)

/**
 * Exposes account state and validated form actions. Credentials remain input to the repository,
 * not navigation arguments or log output; cancellation follows the ViewModel lifetime.
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val getAccount: GetAccountUseCase,
    private val submit: SubmitAuthFormUseCase,
    private val signOut: SignOutUseCase
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountUiState())
    val state = mutableState.asStateFlow()
    private var retryAction: (() -> Unit)? = ::reload

    init {
        reload()
    }

    fun edit(form: AuthForm) {
        if (!state.value.loading) {
            mutableState.value = state.value.copy(
                form = form, errors = emptyMap(),
                outcome = null, error = null, detail = null, canRetry = false
            )
        }
    }

    fun mode(mode: AuthMode) {
        if (!state.value.loading) {
            mutableState.value = state.value.copy(
                mode = mode, errors = emptyMap(), error = null, detail = null,
                outcome = null, canRetry = false
            )
        }
    }

    fun send() = runRequest {
        retryAction = if (state.value.mode == AuthMode.SIGN_IN) ::send else null
        mutableState.value = state.value.copy(canRetry = retryAction != null)
        when (val result = submit(state.value.form, state.value.mode)) {
            is AuthResult.Invalid -> mutableState.value = state.value.copy(errors = result.errors)
            is AuthResult.Failure -> mutableState.value = state.value.copy(
                error = result.reason, detail = result.detail
            )
            is AuthResult.Success -> {
                mutableState.value = state.value.copy(
                    form = state.value.form.copy(password = "", confirmation = ""),
                    outcome = result.value
                )
                if (result.value == AuthOutcome.SIGNED_IN) {
                    retryAction = ::reload
                    loadAccount()
                }
            }
        }
    }

    fun reload() = runRequest {
        retryAction = ::reload
        mutableState.value = state.value.copy(canRetry = true)
        loadAccount()
    }

    fun retry() {
        if (state.value.canRetry) retryAction?.invoke()
    }

    fun signInAgain() {
        if (!state.value.loading) {
            mutableState.value = state.value.copy(
                account = null, mode = AuthMode.SIGN_IN, error = null, detail = null,
                canRetry = false
            )
        }
    }

    fun logout() = runRequest {
        retryAction = null
        mutableState.value = state.value.copy(canRetry = false)
        when (val result = signOut()) {
            is AuthResult.Success -> mutableState.value = AccountUiState(loading = true)
            is AuthResult.Failure -> mutableState.value = state.value.copy(
                error = result.reason, detail = result.detail
            )
            is AuthResult.Invalid -> Unit
        }
    }

    private suspend fun loadAccount() {
        when (val result = getAccount()) {
            is AuthResult.Success -> mutableState.value = state.value.copy(account = result.value)
            is AuthResult.Failure -> mutableState.value = state.value.copy(
                error = result.reason, detail = result.detail
            )
            is AuthResult.Invalid -> Unit
        }
    }

    private fun runRequest(block: suspend () -> Unit) {
        if (state.value.loading) return
        mutableState.value = state.value.copy(
            loading = true, error = null, detail = null, errors = emptyMap(), outcome = null
        )
        viewModelScope.launch {
            try {
                block()
            } finally {
                mutableState.value = state.value.copy(loading = false)
            }
        }
    }
}
