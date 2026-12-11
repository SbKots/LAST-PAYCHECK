package com.lastpaycheck.presentation.game

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.CameraResult
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.hardware.CameraPermission
import com.lastpaycheck.presentation.hardware.HardwareViewModel
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption

@Composable internal fun PromoCamera(game: MainViewModel, model: HardwareViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val state by model.state.collectAsStateWithLifecycle()
    fun refresh() {
        model.updatePermission(
            context.checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
        )
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            model.permissionResult(
                context.checkSelfPermission(Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED,
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
            )
        }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, model) {
        refresh()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
            if (event == Lifecycle.Event.ON_PAUSE) model.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            model.stop()
        }
    }
    LaunchedEffect(state.cameraResult) {
        (state.cameraResult as? CameraResult.Frame)?.let { game.decodePromo(it.jpeg) }
    }
    (state.cameraResult as? CameraResult.Frame)?.let {
        com.lastpaycheck.presentation.hardware.CameraImage(it)
    }
    if (state.cameraResult == CameraResult.Failure) {
        LpCaption(stringResource(R.string.hardware_camera_error))
    }
    if (!state.cameraAvailable) {
        LpCaption(stringResource(R.string.hardware_no_camera))
    } else if (state.permission == CameraPermission.DENIED) {
        LpButton(stringResource(R.string.camera_open_settings), {
            activity?.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        })
    } else {
        LpButton(stringResource(R.string.promo_scan), {
            if (state.permission == CameraPermission.GRANTED) {
                model.capture()
            } else {
                model.requestPermission { permission.launch(Manifest.permission.CAMERA) }
            }
        }, Modifier.testTag("promo.scan"), enabled = !state.cameraBusy && !state.permissionLoading)
    }
}
