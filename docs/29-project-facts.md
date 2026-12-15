# LAST PAYCHECK — факты и материалы для практики №29

Срез: 15.12.2026, develop `cda6c37` (PR #23 объединён). Ветка подготовки: docs/practice-29.
Новые сборки, тесты и эмуляторы на этом этапе не запускались. Ниже — сведения из исходников и уже полученных результатов; наличие экрана не означает проверку всех его сценариев.

## Реестр фактов (30)

Пути относительно корня репозитория. Сокращения: **L** = `android/data/src/main/kotlin/com/lastpaycheck/data/local/`; **R** = `android/data/src/main/kotlin/com/lastpaycheck/data/remote/`; **D** = `android/domain/src/main/kotlin/com/lastpaycheck/domain/`.

| № | Факт | Подтверждение |
|---|---|---|
| 1 | LAST PAYCHECK — экономический симулятор жизни: работа, расходы, развитие и отдых. | README.md, раздел «Возможности» |
| 2 | Деньги виртуальные; игра не является банковским сервисом. | README.md |
| 3 | Игровые потребности: сытость, энергия, настроение, здоровье. | D/model; README.md |
| 4 | Доступны складские работы, зарплаты, обучение и карьера. | D/engine/GameEngine.kt; docs/gameplay-expansion-2/WORK-BANK-2.1.md |
| 5 | Есть магазин, холодильник, питание, сон и отдых. | README.md; GameNavigation.kt в presentation/game |
| 6 | LAST BANK: игровой счёт, внесение/снятие средств, кредит и погашение. | D/engine/BankRules.kt; D/model/Banking.kt |
| 7 | LAST MOTORS: автомобили, гараж, тюнинг, продажа и гонки. | README.md; CHANGELOG.md, v0.9-mvp |
| 8 | Реализованы кастомизация, коллекции, задания, подарки, достижения, промокоды и «три в ряд». | README.md; CHANGELOG.md |
| 9 | domain — чистая бизнес-логика Kotlin/JVM, модели, интерфейсы и use cases. | android/domain/build.gradle.kts; D/ |
| 10 | data реализует хранение, сеть, аккаунт и аппаратные адаптеры. | android/data/build.gradle.kts; android/data/src/main/ |
| 11 | presentation содержит Compose, ViewModel, StateFlow и навигацию; app собирает приложение через Hilt. | README.md; Gradle модулей; app/MainActivity.kt |
| 12 | Основные технологии: Kotlin, Coroutines/Flow, Compose, Navigation Compose, Hilt, Room, DataStore, Retrofit/OkHttp, kotlinx.serialization. | android/gradle/libs.versions.toml; Gradle модулей |
| 13 | Room-схема версии 3 содержит пять сущностей. Миграции 1→2 и 2→3 заданы явно, destructive fallback не подключён. | L/LocalDatabase.kt |
| 14 | session_snapshot хранит слот, sessionId, revision, formatVersion, JSON payload и sha256. | L/SessionDao.kt |
| 15 | financial_transaction хранит журнал с ключом sessionId/id; operation_receipt — квитанции с ключом sessionId/operationId. | L/SessionDao.kt |
| 16 | catalog_manifest — локальный манифест каталога; promo_redemption — записи использования промокампаний. | L/CatalogDao.kt; L/RoomPromoRepository.kt |
| 17 | Настройки отделены от игровых снимков и хранятся через DataStore. | README.md; android/data/src/main/ |
| 18 | Аккаунт обслуживает Supabase Auth; игровая сессия может существовать без входа. | android/data/src/main/kotlin/com/lastpaycheck/data/auth/SupabaseAccountRepository.kt; README.md |
| 19 | Облачная копия ручная: предварительный просмотр, загрузка/восстановление с проверками формата и владельца. | R/SupabaseCloudBackupRepository.kt; D/repository/CloudBackupRepository.kt |
| 20 | Клиент читает user_save и вызывает RPC save_game; сервер связывает запись с auth.uid() и expectedRevision. | R/SupabaseApi.kt; docs/supabase/architecture.md; openapi.yaml |
| 21 | Backend — Supabase PostgreSQL, Auth, Data API/RPC и Edge Functions. Схемы lastpay, lastpay_private и lastpay_api разделяют данные и доступ. | docs/supabase/architecture.md; docs/supabase/security.md |
| 22 | Внешние провайдеры: World Bank CPI, O*NET, Cars-base; доступ идёт через серверные адаптеры, есть локальные материалы справочников. Не все провайдеры нужны каждому игровому действию. | server/supabase/functions/_shared/providers.ts; data/providers/; data/assets/providers/ |
| 23 | Основная навигация: Дом, Работа, Магазин, Финансы, Герой; есть маршруты настроек, аккаунта, банка, гаража, гонок и кастомизации. | presentation/game/GameNavigation.kt |
| 24 | Camera2 используется для игровых QR, SensorManager — для наклонов; экранные элементы управления сохраняются. | README.md; presentation/hardware/; data/src/main/ |
| 25 | Камера и акселерометр необязательны. Manifest объявляет INTERNET, ACCESS_NETWORK_STATE, CAMERA и POST_NOTIFICATIONS; последние разрешения запрашиваются по соответствующим сценариям/версии Android. | android/app/src/main/AndroidManifest.xml; presentation/hardware/HardwareScreen.kt |
| 26 | Приложение 1.0.0 (16), com.lastpaycheck, minSdk 26, target/compile 35. Release использует R8 и внешнюю подпись. | android/app/build.gradle.kts; android/gradle/libs.versions.toml |
| 27 | RC: 407 JVM-тестов и 131 UI-проверка app/presentation; отдельный data.local — 22 успешных и 1 пропуск. Это разные наборы, их нельзя смешивать в одно число без пояснения. | docs/27-ui-testing.md, «Результаты локальной проверки» |
| 28 | Для подготовки v1.0 подтверждены 409 JVM-тестов; повторный прогон подписанной сборки использовал UP-TO-DATE. Последний локальный Kover LINE: domain 91,63%, presentation 65,81%; пороги 80%/60%. | ранее полученные XML в android/*/build/test-results и reports/kover; D:/tmp/lp28/signed-release-build.log; сравнить с историческими 65,80% в docs/27-ui-testing.md |
| 29 | CI PR #22 прошёл: Android checks 6м05с, UI workflow 13м32с. Релизный workflow 49514251109 также завершился успешно, включая quality gates, UI/Room, подпись, проверку и публикацию. | https://github.com/SbKots/LAST-PAYCHECK/pull/22 ; https://github.com/SbKots/LAST-PAYCHECK/actions/runs/49514251109 |
| 30 | v1.0 опубликован на 0784b217f7ae22aea997a09f55451123b4d58645; APK 3 181 580 байт, есть SHA-256 и QR прямого скачивания. PR #23 исправляет будущую генерацию QR и объединён на cda6c37. | Git fetch/ls-remote и API PR #23 проверены на этом этапе; ссылки ниже; D:/tmp/lp28/v1.0-release-verification.json |

## Room и облачная копия: данные для объяснения

Снимок GameSession сериализуется в payload, а не раскладывается в отдельные Room-таблицы для каждой машины, потребности и предмета. Пять таблиц выше нельзя выдавать за серверную ER-модель. Точные поля — LocalDatabase.kt, SessionDao.kt, CatalogDao.kt, RoomPromoRepository.kt; структура снимков — L/SnapshotModels.kt.

Облачный путь: локальное сохранение → BackupBundle/BackupCodec → SupabaseCloudBackupRepository → SaveApi → user_save/save_game. На сервере проверяются владелец и ревизия, на клиенте — пригодность копии перед восстановлением. Это ручная резервная копия; не заявлять постоянную двустороннюю синхронизацию или серверную проверку честности экономики. Источники: R/SupabaseCloudBackupRepository.kt, L/, docs/supabase/architecture.md.

Экономические правила и баланс брать из D/engine/GameEngine.kt, D/engine/BankRules.kt, D/model/WorkBankEconomy.kt, D/model/ProgressionEconomy.kt и docs/gameplay-expansion-2/work-bank-economy.csv. Демонстрационные цифры Figma не заменяют реальные правила.

## Схемы: 6 материалов без создания дубликатов

| Материал | Что использовать |
|---|---|
| Архитектура | docs/diagrams/architecture.drawio и docs/04-architecture.docx |
| Направления слоёв и Android-модули | docs/diagrams/layers.drawio; фактические зависимости уточнять по android/{app,presentation,data,domain}/build.gradle.kts: app собирает зависимости, presentation и data используют domain |
| Сущности Room | Таблица фактов 13–16 и исходники L/; отдельная актуальная Room ER-схема в просмотренных материалах не подтверждена — потребуется для этапа оформления |
| Облачное сохранение | docs/supabase/architecture.md, docs/diagrams/backend-er.drawio и путь копии выше; backend-er относится к серверу |
| CI/CD | .github/workflows/android.yml, android-ui.yml, android-release.yml: PR→проверки; финальный тег→quality→UI/Room→подпись→проверка→Release/APK/SHA/QR |
| Пользовательский сценарий | docs/diagrams/usecase_last_paycheck.drawio; последовательность показа: старт→создание героя→квартира→работа→магазин→банк/гараж→настройки→перезапуск и продолжение |

Draw.io-файлы — существующие источники. Их актуальность относительно поздних расширений нужно сверить при подготовке иллюстраций; здесь новые схемы не рисовались. Для Room, облачной последовательности и CI/CD собраны исходные данные, а не готовые графические схемы.

## Реальные скриншоты

Репозиторные изображения ниже относятся к прежним версиям: docs/practice-23/README.md описывает наборы. Основной комплект — docs/practice-23/phone-portrait/, дополнительные ориентации — phone-landscape/, tablet-landscape/, medium/. Наличие PNG подтверждено перечнем файлов; все изображения заново визуально не пересматривались.

| Экран | Доступные файлы |
|---|---|
| Старт | phone-portrait-start.png; локально D:/tmp/lp28/signed-start-menu.png — подписанный 1.0.0 |
| Создание персонажа | phone-portrait-new-game.png — начало новой игры; точный экран персонажа: D:/tmp/lp28/signed-character.png |
| Квартира | phone-portrait-home.png; D:/tmp/lp28/signed-apartment-en-light.png, signed-restored-apartment-ru-dark.png |
| Работа | phone-portrait-work.png; docs/practice-23/gameplay-phone/sorting-landscape.png, sorting-result.png |
| Магазин | phone-portrait-shop.png; D:/tmp/lp28/signed-grocery-en-light.png |
| LAST BANK | D:/tmp/lp28/signed-bank-en-light.png; phone-portrait-finances.png — отдельный экран финансов |
| LAST MOTORS | phone-portrait-dealership.png, phone-portrait-car.png |
| Гараж | phone-portrait-garage.png |
| Гонки | phone-portrait-races.png — раздел; docs/practice-23/gameplay-phone/race-portrait.png, race-landscape.png, race-result.png — игровой процесс |
| Настройки | phone-portrait-settings.png; D:/tmp/lp28/signed-settings-ru-dark.png |
| Облачные сохранения | phone-portrait-account.png, phone-portrait-account-keyboard.png — экран аккаунта; успешную запись и восстановление облачной копии эти имена файлов не доказывают |

Недостаёт актуальных v1.0 кадров работы, LAST MOTORS, гаража, гонок, успешного облачного сохранения/восстановления. Для банка есть стартовый экран, но не полный цикл операций. Локальные D:/tmp материалы ещё не перенесены в долговечный комплект отчёта. Новые снимки на этом этапе не делались.

## Контрольные точки и ссылки

- Разработка №12–24: PR #17, v0.9-mvp → 8206901 (CHANGELOG.md).
- Тестирование №25–27: PR #21, v1.0-rc → 4688d08 (CHANGELOG.md, docs/27-ui-testing.md).
- Подготовка релиза №28: PR #22, v1.0 → 0784b21; правка QR: PR #23 → cda6c37.
- Release: https://github.com/SbKots/LAST-PAYCHECK/releases/tag/v1.0
- APK: https://github.com/SbKots/LAST-PAYCHECK/releases/download/v1.0/LAST-PAYCHECK-v1.0.apk
- SHA-256: тот же адрес APK с окончанием .apk.sha256.
- QR: https://github.com/SbKots/LAST-PAYCHECK/releases/download/v1.0/LAST-PAYCHECK-v1.0-qr.svg

README и CHANGELOG всё ещё содержат историческую формулировку «не опубликовано». Для факта публикации использовать результат релизного workflow и страницу v1.0; документы в этом этапе не переписывались. В старом docs/supabase/architecture.md встречается историческая фраза об отсутствии Android в той копии: она не описывает текущее дерево проекта.

## Ограничения достоверности

Не подтверждены этим этапом: живой цикл Auth/письма/облачной записи и восстановления, обновление пользовательского Honor новым Release-сертификатом, работа всех внешних провайдеров и всех игровых действий на каждом устройстве. Аппаратные UI-тесты используют подмены и не доказывают физическую точность камеры/наклонов (docs/27-ui-testing.md). Проверка подписанного APK ранее выполнена на отдельном чистом API 36; это не проверка обновления старой установки. Серверное RLS не делает локальную экономику защищённой от читов (docs/supabase/architecture.md).

CI v1.0 подтверждает успех набора, но точное актуальное число всех параметризованных UI/Room-проверок не пересчитывалось; 131 — исторический RC app/presentation, не автоматически число финального релиза. Значения Kover и unit выше — ранее полученные результаты, не новый запуск. Внешние URL провайдеров не проверялись повторно. Пароли, ключи подписи и значения Secrets в материалы не включать.

## План следующего этапа №29 (ещё не выполнен)

- docs/report.pdf: ориентир 16–20 страниц — цель/концепция, требования, архитектура, данные и облако, основные сценарии, оборудование, тестирование, релиз, ограничения и вывод. Использовать 6 перечисленных материалов схем и 8–10 отобранных реальных кадров.
- docs/presentation.pdf: 10 слайдов на 7 минут: проблема/цель (40с), механики (45с), архитектура (45с), данные/облако (45с), квартира/работа (50с), банк/автомобили (45с), оборудование/адаптивность (40с), тесты (45с), релиз (35с), вывод/ограничения (30с). Всего 420 секунд.
- Демонстрационное видео: 3–4 минуты, реальная запись экрана; старт и герой → квартира → работа → магазин → банк/гараж/гонка → RU/EN и тема → перезапуск/восстановление. Только отдельное тестовое сохранение; успешное облако показывать после фактической проверки.

PDF, презентация и видео сейчас не создаются. Практика №30 не начата.
