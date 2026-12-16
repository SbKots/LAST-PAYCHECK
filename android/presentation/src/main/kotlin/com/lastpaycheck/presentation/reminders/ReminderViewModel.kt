package com.lastpaycheck.presentation.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReminderUiState(
    val enabled: Boolean? = null,
    val access: NotificationAccess = NotificationAccess(false, false),
    val busy: Boolean = false,
    val error: GameError? = null
)

/**
 * Coordinates opt-in preferences with the current platform notification permission. Rechecking access
 * on lifecycle resume does not imply consent to enable reminders.
 */
@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val repository: ReminderRepository
) : ViewModel() {
    private val mutable = MutableStateFlow(ReminderUiState())
    val state = mutable.asStateFlow()
    private var observation: Job? = null
    private var observationFailed = false
    private var requested: Boolean? = null

    init {
        observe()
        refreshAccess()
    }

    private fun observe() {
        observation?.cancel()
        observation = viewModelScope.launch {
            repository.observeEnabled().collect {
                mutable.value = when (it) {
                    is DomainResult.Success -> state.value.copy(
                        enabled = it.value,
                        error = if (observationFailed) null else state.value.error
                    ).also { observationFailed = false }
                    is DomainResult.Failure -> state.value.copy(error = it.error)
                        .also { observationFailed = true }
                }
            }
        }
    }

    fun refreshAccess() {
        mutable.value = state.value.copy(access = repository.access())
    }

    fun setEnabled(enabled: Boolean, requestPermission: () -> Unit = {}) {
        if (state.value.busy || state.value.enabled == null) return
        requested = enabled
        run({ repository.setEnabled(enabled) }) {
            if (enabled && !state.value.access.permissionGranted) requestPermission()
        }
    }

    fun retry(requestPermission: () -> Unit = {}) {
        if (state.value.busy) return
        if (state.value.enabled == null || observationFailed) {
            observationFailed = false
            observe()
            run(repository::reconcile)
            return
        }
        val intent = requested
        if (intent != null) setEnabled(intent, requestPermission) else run(repository::reconcile)
    }

    private fun run(operation: suspend () -> DomainResult<Unit>, after: () -> Unit = {}) {
        if (state.value.busy) return
        mutable.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                when (val result = operation()) {
                    is DomainResult.Success -> {
                        refreshAccess()
                        after()
                    }
                    is DomainResult.Failure -> mutable.value = state.value.copy(
                        error = result.error
                    )
                }
            } finally {
                mutable.value = state.value.copy(busy = false)
            }
        }
    }
}
