# Self-review

Автоматическое техническое self-review. Человеческий review/approval не имитируется. Проверены app, domain, data, presentation, ресурсы, Gradle, CI и существующие проверки. Уровни: Critical — потеря данных/компрометация; High — серьёзный runtime-дефект; Medium — функциональный/инфраструктурный дефект; Low — сопровождаемость/малый риск.

| Уровень | Файл | Проблема и последствия | Реальное исправление | Подтверждение |
| --- | --- | --- | --- | --- |
| Medium | MainViewModel.kt | Ticker выполнялся через perform, занятый checkpoint приводил к молчаливому пропуску следующей пользовательской команды | Clock job отделён от слота пользовательских операций; coordinator по-прежнему сериализует записи mutex. Запущенная запись остаётся в viewModelScope при остановке ticker | Новый vehicleCommandWaitsForClockCheckpointInsteadOfBeingDropped воспроизводит потерю покупки при задержке checkpoint: до исправления expected 1, actual 0; финальный результат в QUALITY_REPORT |
| Medium | data/src/main/AndroidManifest.xml | Lint библиотеки находил два MissingPermission у сетевых API, поскольку библиотека не декларировала свои normal permissions | INTERNET и ACCESS_NETWORK_STATE объявлены в data; оба уже были в app, итоговые разрешения приложения не расширены | Lint всех Android-модулей |
| Medium | .github/workflows/android.yml | Android Lint отсутствовал в CI | Добавлены lintDebug app/data/presentation и upload только отчётов; правила не отключены | Локальные результаты в QUALITY_REPORT; новый удалённый run ещё не запускался |
| Medium | app/build.gradle.kts | При language splits в AAB офлайн-переключение RU/EN могло зависеть от наличия языкового split | enableSplit=false только для language; системная/App Languages локаль сохранена | В собранном BundleConfig.pb LANGUAGE negate=true |
| Medium | presentation/build.gradle.kts | LocalizationTest читает исходные XML напрямую, но они не были объявлены входами JVM Test; при изменении только XML задача могла остаться UP-TO-DATE | Добавлены относительные inputs values/values-ru XML, без изменения самих тестов | Финальный полный запуск presentation unit tests, включая паритет ресурсов |
| Medium | GameplayResizeTest.kt | Тест гонки использовал накопленное состояние отдельной QA-игры без проверки износа машины; после неудачного прогона последующие старты могли блокироваться | Ремонт через настоящий UI с подтверждением и реальным списанием до начала теста, без подмены DB; ожидание enabled для управления | Повторный запуск на той же QA-игре, без очистки данных |
| Low | app/build.gradle.kts | Версия 0.1.0/code 1 не отражала подготовку кандидата | 0.9.0-mvp/code 9, applicationId и schema сохранены | APK metadata, update -r на отдельном QA AVD |
| Low | app Manifest, backup_rules.xml | Запрет backup был задан только allowBackup=false, без явной политики transfer Android 12+ | Явно исключены все хранилища cloud/device transfer; noBackup Auth остаётся | Resource linking и Lint; реальное OEM transfer — следующий этап QA |
| Low | app/res launcher resources | Не было собственной launcher icon | Добавлена временная adaptive/monochrome LP-монограмма | Debug/Release/AAB ресурсы собираются; требуется утверждение artwork |
| Low | FridgeScreen, ProgressScreens, VehicleScreens | Шесть boxed Compose state для Int/Long | mutableIntStateOf/mutableLongStateOf с теми же saveable keys/значениями | Lint и компиляция, игровые регрессии |
| Low | values/game_strings.xml, polish_strings.xml | Четыре английские числовые подписи не учитывали единственное число | Нейтральная формулировка Box target / Wins needed / Collision limit; ключи и format args сохранены | LocalizationTest, повторный Lint |
| Low | Публичные контракты 50 файлов | Недостаточно описаны деньги/время, атомарность, cancellation, replay и lifecycle | 70 KDoc блоков контрактов; без комментариев к каждой приватной переменной | Компиляция, ktlint, индекс в README |

Подтверждённых Critical/High дефектов при просмотре указанных механизмов не найдено. Это ограниченное техническое self-review, а не доказательство отсутствия всех дефектов. Изменения ticker не меняют денежные формулы и не обходят coordinator.

## Проверенные механизмы

- GameSessionCoordinator: один mutex, durable operation key, receipt lookup до применения команды, publish после записи, pause/rollback к confirmed при StorageFailure, обработка RevisionConflict.
- RoomGameSessionRepository: withTransaction объединяет snapshot, receipt и journal; CAS по SessionRevision, receipt replay; проверка checksum/формата, явный выбор предыдущего checkpoint, нет автоматического сброса повреждённой игры. Schema v2 и migration 1→2 сохранены.
- GameEngine / Ledger / WagePolicy / PricePolicy / RentPolicy / VehicleRules: деньги в Long minor units, checked arithmetic, отдельные записи расходов/доходов. Зарплата погашает долг, остаток идёт в баланс. Race finish очищает active race и формирует один RACE_PRIZE; экран результата не производит начисление. Цены и формулы не изменены.
- MainViewModel: StateFlow/viewModelScope, lifecycle pause и снятие observer в onDispose. Sensor callbackFlow unregister в awaitClose, WorkTiltViewModel отменяет job/lease. Camera2 закрывает session/device/ImageReader и обрабатывает PermissionDenied.
- ProtectedAuthStore: AES-GCM, Android Keystore, AtomicFile, noBackupFilesDir. RemoteCalls ограничивает тело ошибки и сохраняет cancellation. Нет HTTP body/token logging.
- Manifest: экспортирована launcher Activity; provider не exported, камера optional; cleartext выключен. Notification PendingIntent immutable; WorkManager unique periodic KEEP и ограниченный retry. Пароли не передаются в typed navigation.
- Domain JVM не импортирует Android/Compose/Hilt/Room/Retrofit или реализации data/presentation. Version Catalog и направление зависимостей сохранены.

Финансовые регрессии: BuyProductUseCaseTest, FinishShiftUseCaseTest, FinancialOverviewRegressionTest, RaceBonusTest, VehicleUseCasesTest и Room/FinanceSnapshot instrumentation. Дополнительный тест подтверждает, что покупка не теряется во время clock checkpoint. Изменения данных и денежные действия instrumentation ограничены отдельными QA AVD/пакетами.

## Настоящему ревьюеру

Проверить clock/user-command concurrency, атомарный commit/replay, финансовые регрессии, отчёты Lint, совместимость обновления APK с тем же signing key и сохранениями. Независимое человеческое одобрение и CI нового PR остаются отдельными действиями после разрешения публикации.

Исправлена синхронизация GameplayResizeTest: ожидание подтверждённого снятия паузы и выбор confirm только внутри dialog. Финальный app-набор 7/7, assertions сохранены.
