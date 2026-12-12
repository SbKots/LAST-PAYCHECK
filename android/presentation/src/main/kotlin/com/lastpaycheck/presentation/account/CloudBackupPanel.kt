package com.lastpaycheck.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.game.SectionCard
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption

data class CloudUiState(
    val busy: Boolean = false,
    val review: CloudBackupPreview? = null,
    val issue: CloudBackupIssue? = null,
    val completed: Boolean = false,
    val restored: Boolean = false
)

@Composable
internal fun CloudBackupPanel(model: AccountViewModel, state: CloudUiState, restored: () -> Unit) {
    var confirmation by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.restored) {
        if (state.restored) {
            model.acknowledgeRestore()
            restored()
        }
    }
    SectionCard(stringResource(R.string.cloud_title)) {
        LpCaption(stringResource(R.string.cloud_explanation))
        LpButton(
            stringResource(R.string.cloud_preview),
            model::refreshCloud,
            Modifier.testTag("cloud.preview"),
            enabled = !state.busy
        )
        if (state.busy) LpCaption(stringResource(R.string.cloud_busy))
        if (state.completed) {
            LpBody(
                stringResource(R.string.cloud_success),
                Modifier.testTag("cloud.success")
            )
        }
        state.issue?.let {
            LpCaption(
                stringResource(
                    when (it) {
                        CloudBackupIssue.AUTH -> R.string.cloud_auth
                        CloudBackupIssue.NETWORK -> R.string.cloud_network
                        CloudBackupIssue.SERVER -> R.string.cloud_server
                        CloudBackupIssue.CONFLICT -> R.string.cloud_conflict
                        CloudBackupIssue.INVALID -> R.string.cloud_invalid
                        CloudBackupIssue.TOO_LARGE -> R.string.cloud_large
                        CloudBackupIssue.STORAGE -> R.string.cloud_storage
                    }
                ),
                Modifier.testTag("cloud.error")
            )
        }
        state.review?.let { review ->
            if (review.legacyDataPresent) LpCaption(stringResource(R.string.cloud_legacy_retained))
            LpBody(
                if (review.cloudDay == null) {
                    stringResource(R.string.cloud_empty)
                } else {
                    stringResource(
                        R.string.cloud_summary,
                        review.cloudDay ?: 0L,
                        review.cloudRevision
                    )
                }
            )
            LpCaption(stringResource(R.string.cloud_updated, review.updatedAt ?: "—"))
            LpCaption(
                review.createdAt?.let { stringResource(R.string.cloud_created, it) }
                    ?: stringResource(R.string.cloud_created_unknown)
            )
            review.cloudGame?.let { CloudSummary(it, R.string.cloud_remote_label) }
            review.localGame?.let { CloudSummary(it, R.string.cloud_local_label) }
            if (review.localRevision != null && !review.canUpload) {
                LpCaption(stringResource(R.string.cloud_conflict))
            }
            LpButton(
                stringResource(R.string.cloud_upload),
                { confirmation = "upload" },
                Modifier.testTag("cloud.upload"),
                enabled = !state.busy && review.canUpload
            )
            LpButton(
                stringResource(R.string.cloud_restore),
                { confirmation = "restore" },
                Modifier.testTag("cloud.restore"),
                enabled = !state.busy && review.canRestore
            )
        }
    }
    confirmation?.let { action ->
        val config = LocalConfiguration.current
        val context = LocalContext.current
        val density = LocalDensity.current
        val title =
            stringResource(
                if (action == "upload") R.string.cloud_upload else R.string.cloud_restore
            )
        val message = stringResource(
            if (action == "upload") {
                R.string.cloud_confirm_upload
            } else {
                R.string.cloud_confirm_restore
            }
        )
        val confirm = stringResource(R.string.cloud_confirm)
        val cancel = stringResource(R.string.cloud_cancel)
        Dialog(
            onDismissRequest = { confirmation = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides context,
                LocalDensity provides density
            ) {
                Surface(
                    modifier = Modifier.padding(16.dp).widthIn(max = 640.dp).fillMaxWidth()
                        .heightIn(max = (config.screenHeightDp.dp - 48.dp).coerceAtLeast(120.dp)),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        LpBody(title)
                        LpCaption(message, Modifier.testTag("cloud.warning"))
                        LpButton(confirm, {
                            confirmation = null
                            if (action == "upload") model.uploadCloud() else model.restoreCloud()
                        }, Modifier.fillMaxWidth().testTag("cloud.confirm"))
                        LpButton(
                            cancel,
                            { confirmation = null },
                            Modifier.fillMaxWidth().testTag("cloud.cancel")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudSummary(summary: com.lastpaycheck.domain.repository.CloudGameSummary, title: Int) {
    LpBody(stringResource(title))
    LpCaption(
        stringResource(
            R.string.cloud_character,
            summary.characterName,
            summary.day,
            summary.level,
            summary.moneyMinor / 100.0,
            summary.revision,
            summary.formatVersion
        )
    )
}
