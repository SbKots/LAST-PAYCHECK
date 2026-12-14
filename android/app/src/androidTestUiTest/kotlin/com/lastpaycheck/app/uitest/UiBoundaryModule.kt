package com.lastpaycheck.app.uitest

import androidx.work.WorkerFactory
import com.lastpaycheck.app.di.CatalogModule
import com.lastpaycheck.app.di.HardwareModule
import com.lastpaycheck.app.di.ReminderModule
import com.lastpaycheck.domain.catalog.GetCatalogVersion
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.CatalogManifest
import com.lastpaycheck.domain.model.CatalogSnapshot
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.model.PromoCampaign
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import com.lastpaycheck.domain.model.ReferenceData
import com.lastpaycheck.domain.repository.AccountRepository
import com.lastpaycheck.domain.repository.CatalogManifestRepository
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.domain.repository.CloudBackupRepository
import com.lastpaycheck.domain.repository.CloudBackupResult
import com.lastpaycheck.domain.repository.GameSessionRepository
import com.lastpaycheck.domain.repository.MotionSensorSource
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.PromoRedemption
import com.lastpaycheck.domain.repository.PromoRepository
import com.lastpaycheck.domain.repository.QrImageDecoder
import com.lastpaycheck.domain.repository.ReferenceDataRepository
import com.lastpaycheck.domain.repository.ReminderRepository
import com.lastpaycheck.domain.repository.SettingsRepository
import com.lastpaycheck.domain.repository.WorkCameraSource
import com.lastpaycheck.domain.usecase.GetAccountUseCase
import com.lastpaycheck.domain.usecase.GetCatalogManifest
import com.lastpaycheck.domain.usecase.ObserveSettingsUseCase
import com.lastpaycheck.domain.usecase.SignOutUseCase
import com.lastpaycheck.domain.usecase.SubmitAuthFormUseCase
import com.lastpaycheck.domain.usecase.UpdateSettingsUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CatalogModule::class, ReminderModule::class]
)
object UiBoundaryModule {
    @Provides fun workerFactory(): WorkerFactory = object : WorkerFactory() {
        override fun createWorker(
            appContext: android.content.Context,
            workerClassName: String,
            workerParameters: androidx.work.WorkerParameters
        ): androidx.work.ListenableWorker? = null
    }

    @Provides fun sessions(): GameSessionRepository = UiFixtures.sessions

    @Provides fun settings(): SettingsRepository = object : SettingsRepository {
        override fun observe() = UiFixtures.settings
        override suspend fun update(settings: GameSettings): DomainResult<GameSettings> {
            val result = DomainResult.Success(settings)
            UiFixtures.settings.value = result
            return result
        }
    }

    @Provides fun manifest(): CatalogManifestRepository = object : CatalogManifestRepository {
        override suspend fun getVersion() = "demo-1"
        override suspend fun loadCatalog(): DomainResult<CatalogSnapshot> =
            UiFixtures.catalogError?.let { DomainResult.Failure(it) } ?: DomainResult.Success(
                CatalogSnapshot(
                    CatalogManifest("demo-1", Instant.EPOCH, "0".repeat(64), emptyList()),
                    true, Instant.EPOCH
                )
            )
    }

    @Provides fun references(): ReferenceDataRepository = object : ReferenceDataRepository {
        override suspend fun get(): DomainResult<ReferenceData> =
            DomainResult.Failure(GameError.CatalogUnavailable)
        override suspend fun refresh() = get()
    }

    @Provides fun account(): AccountRepository = object : AccountRepository {
        override suspend fun current(): AuthResult<Account?> = AuthResult.Success(
            UiFixtures.account
        )
        override suspend fun signIn(email: String, password: String): AuthResult<AuthOutcome> {
            UiFixtures.accountError?.let { return AuthResult.Failure(it) }
            UiFixtures.account = Account("ui-qa-owner", email)
            return AuthResult.Success(AuthOutcome.SIGNED_IN)
        }
        override suspend fun signUp(email: String, password: String): AuthResult<AuthOutcome> =
            UiFixtures.accountError?.let { AuthResult.Failure(it) }
                ?: AuthResult.Success(AuthOutcome.CONFIRM_EMAIL)
        override suspend fun recover(email: String) = AuthResult.Success(AuthOutcome.RECOVERY_SENT)
        override suspend fun signOut(): AuthResult<Unit> {
            UiFixtures.account = null
            return AuthResult.Success(Unit)
        }
    }

    @Provides fun cloud(): CloudBackupRepository = object : CloudBackupRepository {
        override suspend fun preview(): CloudBackupResult<CloudBackupPreview> {
            UiFixtures.cloudIssue?.let { return CloudBackupResult.Failure(it) }
            return CloudBackupResult.Success(
                CloudBackupPreview(
                    "ui-qa-owner", 1, "ui-qa-session", 1, null,
                    UiFixtures.sessions.persisted?.identity, null, null, true,
                    UiFixtures.restoreBackup != null
                )
            )
        }
        override suspend fun upload(review: CloudBackupPreview): CloudBackupResult<Unit> {
            UiFixtures.cloudIssue?.let { return CloudBackupResult.Failure(it) }
            UiFixtures.restoreBackup = UiFixtures.sessions.backupRestorer()
            UiFixtures.uploads++
            return CloudBackupResult.Success(Unit)
        }
        override suspend fun restore(review: CloudBackupPreview): CloudBackupResult<Unit> {
            UiFixtures.cloudIssue?.let { return CloudBackupResult.Failure(it) }
            val restore = UiFixtures.restoreBackup
                ?: return CloudBackupResult.Failure(CloudBackupIssue.INVALID)
            restore()
            UiFixtures.restores++
            return CloudBackupResult.Success(Unit)
        }
    }

    @Provides fun promos(): PromoRepository = object : PromoRepository {
        override suspend fun verify(raw: String): PromoCheck = if (raw == "QA-GIFT") {
            PromoCheck.Verified(PromoCampaign("ui-qa-gift", raw, 1000, 0, Long.MAX_VALUE))
        } else {
            PromoCheck.Rejected(PromoFailure.MALFORMED)
        }
        override suspend fun history() = DomainResult.Success(emptyList<PromoRedemption>())
    }

    @Provides fun qr(): QrImageDecoder = object : QrImageDecoder {
        override suspend fun decode(jpeg: ByteArray): String? = null
    }

    @Provides fun reminders(): ReminderRepository = object : ReminderRepository {
        private val enabled = MutableStateFlow<DomainResult<Boolean>>(DomainResult.Success(false))
        override fun observeEnabled() = enabled
        override fun access() = NotificationAccess(false, false)
        override suspend fun setEnabled(enabled: Boolean): DomainResult<Unit> {
            this.enabled.value = DomainResult.Success(enabled)
            return DomainResult.Success(Unit)
        }
        override suspend fun reconcile() = DomainResult.Success(Unit)
        override suspend fun deliver() = DomainResult.Success(Unit)
    }

    @Provides fun getAccount(repository: AccountRepository) = GetAccountUseCase(repository)

    @Provides fun auth(repository: AccountRepository) = SubmitAuthFormUseCase(repository)

    @Provides fun signOut(repository: AccountRepository) = SignOutUseCase(repository)

    @Provides fun observe(repository: SettingsRepository) = ObserveSettingsUseCase(repository)

    @Provides fun update(repository: SettingsRepository) = UpdateSettingsUseCase(repository)

    @Provides fun version(repository: CatalogManifestRepository) = GetCatalogVersion(repository)

    @Provides fun manifestUseCase(repository: CatalogManifestRepository) = GetCatalogManifest(
        repository
    )
}

@Module
@TestInstallIn(components = [ViewModelComponent::class], replaces = [HardwareModule::class])
object UiHardwareModule {
    @Provides fun motion(): MotionSensorSource = UiFixtures.motion

    @Provides fun camera(): WorkCameraSource = UiFixtures.camera
}
