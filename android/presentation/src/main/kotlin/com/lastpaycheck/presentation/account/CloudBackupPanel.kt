package com.lastpaycheck.presentation.account

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
            review.updatedAt?.let { LpCaption(it) }
            if (review.localRevision != null && !review.canUpload && !review.canRestore) {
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
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = {
                LpBody(
                    stringResource(
                        if (action == "upload") R.string.cloud_upload else R.string.cloud_restore
                    )
                )
            },
            text = {
                LpCaption(
                    stringResource(
                        if (action == "upload") {
                            R.string.cloud_confirm_upload
                        } else {
                            R.string.cloud_confirm_restore
                        }
                    )
                )
            },
            confirmButton = {
                LpButton(stringResource(R.string.cloud_confirm), {
                    confirmation = null
                    if (action == "upload") model.uploadCloud() else model.restoreCloud()
                }, Modifier.testTag("cloud.confirm"))
            },
            dismissButton = {
                LpButton(stringResource(R.string.cloud_cancel), { confirmation = null })
            }
        )
    }
}
