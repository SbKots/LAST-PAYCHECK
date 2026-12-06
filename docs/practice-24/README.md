# Практика №24 — техническая подготовка v0.9-mvp

Рабочая ветка: feature/practice-24, исходный HEAD efacdbd (merge практики №23, PR #16). Проверяются app, domain, data, presentation, ресурсы, Gradle и Android CI. Это автоматическое self-review, не одобрение другого разработчика.

Подготовлены версия 0.9.0-mvp / versionCode 9, KDoc ключевых контрактов и Android Lint в CI. Application ID com.lastpaycheck, minSdk 26, targetSdk/compileSdk 35 и JDK 17 сохранены. Schema Room остаётся v2, migration 1→2 без destructive fallback. Экономика, backend и Figma не меняются.

Результаты инструментов и ограничения: [QUALITY_REPORT](QUALITY_REPORT.md). Замечания: [CODE_REVIEW](CODE_REVIEW.md). Перед подписанием и публикацией: [RELEASE_CHECKLIST](RELEASE_CHECKLIST.md).

Сборка из android с JDK 17 и установленным Android SDK 35:

```text
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug :data:lintDebug :presentation:lintDebug :domain:test :data:testDebugUnitTest :presentation:testDebugUnitTest ktlintCheck
```

Publishable key передаётся локальной Gradle property supabasePublishableKey либо переменной SUPABASE_PUBLISHABLE_KEY. Не добавлять реальные секреты, local.properties или keystore в Git. Release APK без production signing не считается готовым к распространению.

Будущий PR: feature/practice-24 → develop, title `chore: finalize code quality and documentation`, description пустое. PR, commit, push, merge и tag не выполняются этой задачей. Настоящий ревьюер должен отдельно проверить замечания и дать собственное одобрение.

## Добавленный KDoc

70 блоков в 50 файлах: назначение, единицы измерения, атомарность/replay, параметры команд, cancellation, lifecycle, границы хранения и сети. Приватные переменные ради количества не документировались.

| Файл | Новых блоков |
| --- | --- |
| `android/app/src/main/kotlin/com/lastpaycheck/app/LastPaycheckApplication.kt` | 1 |
| `android/app/src/main/kotlin/com/lastpaycheck/app/di/GameModule.kt` | 1 |
| `android/app/src/main/kotlin/com/lastpaycheck/app/di/ReminderModule.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/auth/ProtectedAuthStore.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/auth/SupabaseAccountRepository.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/catalog/DefaultCatalogRepository.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/local/DataStoreSettingsRepository.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/local/LocalDatabase.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/local/LocalPersistence.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/local/RoomGameSessionRepository.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/local/SnapshotModels.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/reminders/ReminderWork.kt` | 3 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/remote/SupabaseNetwork.kt` | 1 |
| `android/data/src/main/kotlin/com/lastpaycheck/data/remote/error/RemoteCalls.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/GameEngine.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/GameSessionCoordinator.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/PricePolicy.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/VehicleRules.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/WagePolicy.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/DomainResult.kt` | 2 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/GameSession.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/Vehicles.kt` | 4 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/AccountRepository.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/ActiveGameClock.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/GameSessionRepository.kt` | 8 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/MotionSensorSource.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/ReminderRepository.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/SettingsRepository.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/VehicleCatalogRepository.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/WorkCameraSource.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/BuyProductUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/ContinueGameUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/FinishShiftUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/GetFinancialOverviewUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/PlaceBoxUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/QuoteProductUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/SaveProgressUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/SetPauseUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartActivityUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartNewGameUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartShiftUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/UpdateGameTimeUseCase.kt` | 1 |
| `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/VehicleUseCases.kt` | 6 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/account/AccountViewModel.kt` | 1 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/FinanceViewModel.kt` | 1 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameNavigation.kt` | 1 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/MainViewModel.kt` | 2 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/hardware/WorkTiltViewModel.kt` | 1 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/reminders/ReminderViewModel.kt` | 1 |
| `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/ui/components/AdaptiveLayout.kt` | 2 |

## Файлы практики №24

Изменены 61 tracked файл, добавлены 9 новых. Основная часть — KDoc. Полный список:

- `.github/workflows/android.yml`
- `android/app/build.gradle.kts`
- `android/app/src/androidTestHardwareTest/kotlin/com/lastpaycheck/app/GameplayResizeTest.kt`
- `android/app/src/main/AndroidManifest.xml`
- `android/app/src/main/kotlin/com/lastpaycheck/app/di/GameModule.kt`
- `android/app/src/main/kotlin/com/lastpaycheck/app/di/ReminderModule.kt`
- `android/app/src/main/kotlin/com/lastpaycheck/app/LastPaycheckApplication.kt`
- `android/app/src/main/res/drawable/ic_launcher_foreground.xml`
- `android/app/src/main/res/mipmap-anydpi/ic_launcher.xml`
- `android/app/src/main/res/values/launcher_colors.xml`
- `android/app/src/main/res/xml/backup_rules.xml`
- `android/data/src/main/AndroidManifest.xml`
- `android/data/src/main/kotlin/com/lastpaycheck/data/auth/ProtectedAuthStore.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/auth/SupabaseAccountRepository.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/catalog/DefaultCatalogRepository.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/local/DataStoreSettingsRepository.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/local/LocalDatabase.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/local/LocalPersistence.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/local/RoomGameSessionRepository.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/local/SnapshotModels.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/reminders/ReminderWork.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/remote/error/RemoteCalls.kt`
- `android/data/src/main/kotlin/com/lastpaycheck/data/remote/SupabaseNetwork.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/GameEngine.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/GameSessionCoordinator.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/PricePolicy.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/VehicleRules.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/engine/WagePolicy.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/DomainResult.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/GameSession.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/model/Vehicles.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/AccountRepository.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/ActiveGameClock.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/GameSessionRepository.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/MotionSensorSource.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/ReminderRepository.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/SettingsRepository.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/VehicleCatalogRepository.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/repository/WorkCameraSource.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/BuyProductUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/ContinueGameUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/FinishShiftUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/GetFinancialOverviewUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/PlaceBoxUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/QuoteProductUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/SaveProgressUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/SetPauseUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartActivityUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartNewGameUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/StartShiftUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/UpdateGameTimeUseCase.kt`
- `android/domain/src/main/kotlin/com/lastpaycheck/domain/usecase/VehicleUseCases.kt`
- `android/presentation/build.gradle.kts`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/account/AccountViewModel.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/FinanceViewModel.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/FridgeScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameNavigation.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/MainViewModel.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/ProgressScreens.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/VehicleScreens.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/hardware/WorkTiltViewModel.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/reminders/ReminderViewModel.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/ui/components/AdaptiveLayout.kt`
- `android/presentation/src/main/res/values/game_strings.xml`
- `android/presentation/src/main/res/values/polish_strings.xml`
- `android/presentation/src/test/kotlin/com/lastpaycheck/presentation/game/MainViewModelTest.kt`
- `docs/practice-24/CODE_REVIEW.md`
- `docs/practice-24/QUALITY_REPORT.md`
- `docs/practice-24/README.md`
- `docs/practice-24/RELEASE_CHECKLIST.md`
