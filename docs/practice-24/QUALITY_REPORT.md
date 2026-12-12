# Quality report — практика №24

Дата проверки: 5 декабря 2026. Ветка feature/practice-24, исходный и текущий HEAD efacdbd. Технический кандидат 0.9.0-mvp/code 9, не production-релиз.

## Сборка и статический анализ

Проверены app, domain, data, presentation. Выполнены assembleDebug, assembleRelease (unsigned APK), bundleRelease, lintDebug всех трёх Android-модулей, domain:test, data:testDebugUnitTest, presentation:testDebugUnitTest и ktlintCheck. Domain — Kotlin/JVM без Android SDK, Android/Hilt/Room/Retrofit/data/presentation импортов. Отдельной ранее настроенной архитектурной Gradle-задачи нет: проверены imports, module dependencies и JVM plugin/toolchain.

| Инструмент | Ошибок | Предупреждений | Hint | Результат |
| --- | ---: | ---: | ---: | --- |
| app:lintDebug | 0 | 37 | 0 | Пройден |
| data:lintDebug | 0 | 2 | 0 | Пройден |
| presentation:lintDebug | 0 | 5 | 0 | Пройден |
| ktlintCheck | 0 нарушений | 0 | 0 | Пройден |

Итого Lint: 0 ошибок, 44 предупреждения, 0 hints. Правила глобально не отключались, baseline и новые suppressions не добавлялись.

- 38 рекомендаций о версиях/target: AndroidGradlePluginVersion 2, GradleDependency 18, NewerVersionAvailable 16, OldTargetApi 2. Зависимости не обновлялись без подтверждённой необходимости; targetSdk 35 сохранён, требования магазина нужно проверить перед реальной публикацией.
- 2 AppBundleLocaleChanges — library-only анализ data/presentation не видит app bundle DSL. В конечном AAB проверен BundleConfig.pb: LANGUAGE negate=true, language splits выключены; оба языка доступны офлайн.
- 3 PluralsCandidate: a11y_need (%d out of 100), game_product_effect (+%d fullness), game_job_level_badge (Level %d required). Это показатель/неисчисляемое слово/предикат без склоняемого существительного; точечного подавления не потребовалось.
- 1 UnusedAttribute: localeConfig доступен с API 33, на старых API работает существующий механизм локализации.

При упаковке ранее сообщалось, что две готовые native-библиотеки libandroidx.graphics.path.so и libdatastore_shared_counter.so нельзя strip; они упакованы без изменения. Это не ошибка Lint. Проверка production symbols/16KB и физических устройств остаётся в финальном QA. KDoc-only изменения компилируются без новых Kotlin deprecation warnings.

## Unit-тесты

| Модуль | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| domain | 118 | 0 | 0 | 0 |
| data | 32 | 0 | 0 | 0 |
| presentation | 58 | 0 | 0 | 0 |
| **Всего** | **208** | **0** | **0** | **0** |

Новый MainViewModelTest.vehicleCommandWaitsForClockCheckpointInsteadOfBeingDropped сначала воспроизвёл пропущенную покупку (expected 1 vehicle, actual 0), затем прошёл с исправлением ticker. Сохранены проверки duplicate receipts/покупок, зарплаты, аренды, обучения, ремонта/улучшений, race bonus/reward, ошибок записи/сериализации, offline/retry. LocalizationTest проверил равенство RU/EN keys и format arguments; XML объявлены inputs Test для корректной инкрементальной проверки.

## Эмуляторы и данные

Instrumentation выполняется только на отдельных Practice23_Phone (emulator-5556, API 36, Compact) и Practice23_Tablet (emulator-5558, API 36, Expanded landscape). Пакет приложения com.lastpaycheck.hardwaretest, данные Room/worker-тестов в отдельном com.lastpaycheck.data.test. Основные AVD не запускаются и не очищаются. adb uninstall/pm clear, reset GameSession/Auth, destructive migration и запись тестовой DB поверх пользовательской не выполнялись.

Апгрейд существующей QA-установки выполнен через install -r той же debug-подписью. Прямое сравнение до/после обновления подтвердило равенство snapshot, финансового journal и receipts. Затем UI-тесты меняют только существующую adaptive-qa игру обычными игровыми действиями. Условие ремонта в тесте использует реальный UI и списание, без изменения экономики или SQL-записей.

Финальные результаты: data — 16/16, app — 7/7, tablet AdaptiveScenarioTest — 1/1; всего 24 успешных выполнения (23 уникальных метода), failures/errors/skipped в этих наборах 0. Повторный app-набор после исправления ожидания unpause и выбора confirm только внутри dialog прошёл целиком за 95.97 s. Отдельно повторён sorting — 1/1. Проверены resize, race tokens/combo/physics, rotation/recreation/background, сортировка/TILT, RU/EN, обе темы, финансы/обучение/account forms, shop/fridge/back stack и ATF ключевых экранов. Полные старые app-наборы, подменяющие fixture или предполагающие пустую игру, не запускались.

Дополнительный CameraSettingsScenarioTest завершился неуспешно: системный ANR System UI перекрыл permission dialog на QA-планшете. Успешная проверка камеры/permissions в №24 не заявляется; требуется повтор на исправном AVD/физическом устройстве. Пользовательские данные не очищались.

Финальный полный Gradle run: BUILD SUCCESSFUL, 43 s, 410 tasks (11 executed, 399 up-to-date). XML unit results: 208/208, без пропусков. Git diff --check: exit 0. Все 6 исходных userdata-файлов основных AVD сохранили длины и LastWriteTimeUtc. Проверки проводились 5–6 декабря 2026.

## CI и зависимости

Последний существовавший Android checks практики №23 успешен: [run 47220055842](https://github.com/SbKots/LAST-PAYCHECK/actions/runs/47220055842), head 9bad1a7ec4dd7f69c59be618ee935c67d3b0403c. Workflow №24 локально дополнен Lint всех Android-модулей и выгрузкой только quality reports. Удалённый run №24 не создавался, поскольку commit/push/PR запрещены. Workflow не требует пользовательских токенов, contents permission read.

Gradle 8.13, AGP 8.13.2, Kotlin 2.1.21, Hilt 2.57.1, Room 2.7.2, Retrofit 2.11.0, OkHttp 4.12.0, WorkManager 2.10.2, Navigation 2.9.0 сохранены. Compose BOM 2025.05.01 разрешает UI/runtime 1.8.2, Material3 1.3.2, Adaptive 1.1.0. releaseRuntimeClasspath успешно разрешён offline. Wrapper checksum и validateDistributionUrl включены.

[OSV API](https://google.github.io/osv.dev/api/) querybatch для 12 Maven-координат указанных Android/Kotlin библиотек и Compose не вернул advisory. Это ограниченная проверка точных координат, не полный transitive SBOM/SCA и не гарантия отсутствия уязвимостей. Проверено [Gradle GHSA-465q-w4mf-4f4r](https://github.com/gradle/gradle/security/advisories/GHSA-465q-w4mf-4f4r): affected 8.12, используемый 8.13 не относится к affected версии. Массового обновления не выполнялось.

## Безопасность и финансы

Tracked/new исходники проверены на private key headers, sb_secret и keystore; секреты не добавляются. Публичный publishable key принимается только через локальную property/environment, service role не используется в приложении. ProtectedAuthStore сохраняет AES-GCM ciphertext через Keystore/AtomicFile в noBackupFilesDir. Нет body logging, паролей в SavedStateHandle/navigation и новых exported компонентов. Камера/сенсоры освобождаются, PendingIntent immutable; WorkManager unique KEEP, retry ограничен. Явно запрещён cloud/device transfer хранилищ согласно прежнему allowBackup=false. Новых dangerous permissions нет.

Проверены технические инварианты зарплаты, еды, обучения, автомобиля/ремонта/upgrades, entry fee/prize, аренды и journal: coordinator mutex, durable operation key, receipt replay, Room withTransaction и CAS. Повторный экран результата сам денег не меняет. Ошибка чтения/сериализации не заменяет игру пустой. Величины и формулы экономики не менялись. Автотесты подтверждают указанные сценарии, а не все возможные последовательности игры.

## Локальная среда и ограничения

Java HTTPS download Lint сначала падал на TLS handshake официальных Maven endpoints. Для проверки использован временный relay только на loopback к официальным HTTPS endpoints с проверкой TLS и SHA1 крупных JAR; helper/init-script/cache вне Git. Проверки не отключались, Wrapper/зависимости не менялись. Старый incremental app resource cache потребовал app:clean; удалялись только generated build outputs, не данные приложения. Первые UI-прогоны выявили timeout гонки и каскад sorting; результаты не выдаются за зелёные до повторной проверки после исправления.

Финальный пользовательский QA, балансировка, сверка всей Figma, живой Supabase Auth/refresh с реальным аккаунтом, реальные камера/датчики/OEM notifications, Google Accessibility Scanner, production signing и человеческий review остаются следующему этапу. ATF и отдельные тестовые хранилища не подменяют эти проверки. Иконка LP временная, создана локально; оригинал Figma не заявляется. Commit/push/PR/merge/tag/release не выполнялись.

Gradle Sync в Android Studio успешно выполнялся 5 декабря (1 m 1 s 566 ms). Повтор после финальных правок запущен через UI 6 декабря; IDE столкнулась с SSLHandshakeException при загрузке SDK package manifests. Это отдельная локальная проблема среды; успешный полный Gradle build подтверждён независимо.


Повтор CameraSettingsScenarioTest на QA-телефоне прошёл: 1/1 за 21.316 s. Подтверждены denial/settings/grant, настоящий кадр камеры, rotation/background и сохранение игры. Таким образом, финальные успешные наборы дают 25 выполнений (24 уникальных метода): data 16, app 7, tablet 1, camera phone 1. Предыдущий camera tablet ANR остаётся зафиксирован как проблема того прогона, а не текущий неуспех камеры приложения.


Пользователь подтвердил успешный финальный Gradle Sync в Android Studio (BUILD SUCCESSFUL) перед Gameplay Expansion 2.0. Предыдущий открытый пункт Sync закрыт по этому подтверждению.
