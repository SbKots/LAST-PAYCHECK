package com.lastpaycheck.app.uitest

import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.CameraResult
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.Course
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameCatalog
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.model.InitialConditions
import com.lastpaycheck.domain.model.Job
import com.lastpaycheck.domain.model.MotionEvent
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.Product
import com.lastpaycheck.domain.model.ThemePreference
import com.lastpaycheck.domain.repository.CatalogRepository
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.MotionSensorSource
import com.lastpaycheck.domain.repository.WorkCameraSource
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

internal object UiFixtures {
    @Volatile var now = 0L
    val scenario = EconomicScenario(
        "ui-qa",
        "demo-1",
        "RUS",
        2026,
        BigDecimal.ZERO,
        CatalogSource.TRAINING
    )
    val gameCatalog = GameCatalog(
        "demo-1",
        CatalogSource.TRAINING,
        InitialConditions(2_000_000, Needs.of(100, 100, 100, 100), "warehouse-helper", 100),
        listOf(
            Job("warehouse-helper", "Helper", 0, 1, 400, 100, 40, 2),
            Job("warehouse-picker", "Picker", 1, 1, 600, 150, 40, 2),
            Job("warehouse-senior", "Senior", 2, 1, 800, 200, 40, 2)
        ),
        listOf(Product("meal", 100, 30, 10)),
        listOf(Course("course", 100, 1, 100)),
        listOf(scenario)
    )
    fun session() = GameSession(
        "ui-qa-session",
        "demo-1",
        PlayerState(2_000_000, Needs.of(100, 100, 100, 100), "warehouse-helper"),
        scenario,
        100
    )
    var sessions = UiSessions(session())
    var catalogError: GameError? = null
    var accountError: AuthError? = null
    var account: Account? = null
    var cloudIssue: CloudBackupIssue? = null
    var uploads = 0
    var restores = 0
    var restoreBackup: (() -> Unit)? = null
    val settings =
        MutableStateFlow<DomainResult<GameSettings>>(DomainResult.Success(defaultSettings()))
    val motion = UiMotion()
    val camera = UiCamera()
    val catalog = object : CatalogRepository {
        override suspend fun getVersion() = "demo-1"
        override suspend fun get(version: String?): DomainResult<GameCatalog> =
            catalogError?.let { DomainResult.Failure(it) } ?: DomainResult.Success(gameCatalog)
        override suspend fun refresh() = get(null)
    }
    fun defaultSettings() = GameSettings(
        ControlMode.TOUCH,
        0.0,
        true,
        true,
        language = AppLanguage.ENGLISH,
        theme = ThemePreference.LIGHT
    )
    fun reset() {
        now = 0
        sessions = UiSessions(session())
        catalogError = null
        accountError = null
        account = null
        cloudIssue = null
        uploads = 0
        restores = 0
        restoreBackup = null
        settings.value = DomainResult.Success(defaultSettings())
        motion.available = true
        camera.available = true
        camera.result = CameraResult.PermissionDenied
    }
}

internal class UiMotion : MotionSensorSource {
    override var available = true

    @Volatile var subscriptions = 0
    val events = MutableSharedFlow<MotionEvent>(extraBufferCapacity = 32)
    override fun observe() = flow {
        if (!available) {
            emit(MotionEvent.Unavailable)
            return@flow
        }
        subscriptions++
        try {
            emit(MotionEvent.Started)
            events.collect { emit(it) }
        } finally {
            subscriptions--
        }
    }
}

internal class UiCamera : WorkCameraSource {
    override var available = true
    var result: CameraResult = CameraResult.PermissionDenied
    override suspend fun capture() = if (available) result else CameraResult.Unavailable
}
