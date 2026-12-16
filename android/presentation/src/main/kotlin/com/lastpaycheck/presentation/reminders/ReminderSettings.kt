package com.lastpaycheck.presentation.reminders

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.FailurePanel
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpCard

@Composable
fun ReminderSettings(model: ReminderViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val switchLabel = stringResource(R.string.reminder_switch)
    val switchState =
        stringResource(if (state.enabled == true) R.string.a11y_on else R.string.a11y_off)
    val context = LocalContext.current
    val activity = LocalActivity.current
    val owner = LocalLifecycleOwner.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.refreshAccess()
    }
    val request = {
        if (Build.VERSION.SDK_INT >= 33 &&
            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    DisposableEffect(owner, model) {
        model.refreshAccess()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) model.refreshAccess()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LpCard(
        stringResource(R.string.reminder_title),
        Modifier.fillMaxWidth().testTag("reminder.panel")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LpBody(stringResource(R.string.reminder_switch), Modifier.weight(1f))
            Switch(
                checked = state.enabled == true,
                onCheckedChange = { model.setEnabled(it, request) },
                enabled = state.enabled != null && !state.busy,
                modifier = Modifier.testTag("reminder.switch").semantics {
                    contentDescription = switchLabel
                    stateDescription = switchState
                }
            )
        }
        LpCaption(stringResource(R.string.reminder_description))
        LpCaption(
            stringResource(
                when {
                    !state.access.permissionGranted -> R.string.reminder_permission_denied
                    !state.access.deliveryAllowed -> R.string.reminder_blocked
                    else -> R.string.reminder_permission_granted
                }
            ),
            Modifier.testTag("reminder.permission")
        )
        if (state.busy) LpCaption(stringResource(R.string.progress_loading))
        if (state.enabled == true && !state.access.deliveryAllowed) {
            LpButton(stringResource(R.string.reminder_open_settings), {
                activity?.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }, Modifier.fillMaxWidth().testTag("reminder.settings"))
        }
        state.error?.let { FailurePanel(it, state.busy, { model.retry(request) }) }
    }
}
