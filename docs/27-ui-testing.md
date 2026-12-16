# Практика №27 — UI-тесты

## Область проверки

В `GameNavigation.kt` найдены 26 типизированных маршрутов. Банковские страницы,
условия смены, три рабочих сценария, редакторы, вкладки прогресса и режимы аккаунта
проверяются как отдельные состояния интерфейса, хотя не все имеют свой маршрут.

Набор состоит из двух частей:

- `app/src/androidTestUiTest/`: настоящий `MainActivity`, Navigation Compose, Hilt,
  ViewModel, domain и GameEngine. Подменены внешние границы и время.
- `presentation/src/androidTest/`: настоящая Compose-разметка на Android с управляемыми
  состояниями ViewModel и проверкой пользовательских действий. Проверки callback сами
  по себе не доказывают изменение баланса; для этого есть интеграционные тесты `app`.

Существующие 407 JVM-тестов сохранены. До №27 в `app` было 54 инструментальных теста
в 31 классе, в `data` — 28 в 11 классах. В `presentation` инструментального набора
не было. Часть новых проверок экранов повторяет полезные контракты JVM-тестов №26
на настоящем Android; JVM-оригиналы остаются на месте.

## Экраны и сценарии

Имена ниже — имена классов в `src/androidTest*`. В столбцах указаны конкретные
состояния и действия, которые проверяет соответствующий класс.

| Экран / состояние | Успех | Ошибка / ограничение | Классы |
|---|---|---|---|
| Стартовое меню | Новая игра, продолжение | Повреждённое сохранение, retry | GameScreenDeviceTest, AdditionalScreensDeviceTest, NewGameDeviceTest |
| Предпросмотр новой игры | Переход к созданию персонажа | Нет каталога, старт заблокирован | AdditionalScreensDeviceTest, NewGameDeviceTest |
| Создание персонажа | Имя и возраст, сохранение, квартира | Пустое имя, возраст 17, повторное подтверждение | SectionScreenDeviceTest, NewGameDeviceTest |
| Квартира | Город и холодильник, восстановление | Ошибка чтения, отсутствие устаревших действий | GameScreenDeviceTest, AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Город | Работа, возврат домой | Навигация без автомобиля не создаёт автомобиль | GameScreenDeviceTest, AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Выбор магазина | Открытие продуктов | Нет каталога, возврат назад без покупки | AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Продуктовый магазин | Подтверждение, списание, еда в инвентаре | Нет денег; до подтверждения нет списания | SectionScreenDeviceTest, IsolatedNavigationTest |
| Холодильник | Выбор и употребление еды | Ошибка каталога без потребления | SectionScreenDeviceTest, GameScreenDeviceTest |
| Выбор работы | Профессии и условия | Закрытая профессия не запускает смену | SectionScreenDeviceTest, AdditionalScreensDeviceTest |
| Условия смены | Явное подтверждение | Заблокированная профессия | SectionScreenDeviceTest, AdditionalScreensDeviceTest |
| Сортировка | Кнопки и fake-наклон сортируют груз | Пауза; удержание не повторяет сортировку | AdditionalScreensDeviceTest, TiltGameplayDeviceTest |
| Комплектация заказа | Выбор товара на полке | На паузе корзина не меняется | AdditionalScreensDeviceTest |
| Управление потоками | Выбор линии | На паузе линия не меняется | AdditionalScreensDeviceTest |
| Результат смены | Сводка и одна зарплата | Повторный callback не начисляет зарплату | TiltGameplayDeviceTest |
| Обучение | Подтверждение курса | Недостаточно денег | AdditionalScreensDeviceTest |
| Три в ряд | Две соседние клетки отправляют один ход | На паузе ход и завершение заблокированы | SectionScreenDeviceTest |
| Финансы | Данные и переключение фильтров | Ошибка чтения не меняет деньги | FinanceScreenDeviceTest, AdditionalScreensDeviceTest |
| LAST BANK: главная | Открытие счёта только по действию | Просмотр не выполняет финансовых команд | GameScreenDeviceTest, IsolatedNavigationTest |
| Пополнение | Подтверждение и перевод наличных на счёт | Пустая сумма; отмена | BankScreenDeviceTest, IsolatedNavigationTest |
| Снятие | Перевод со счёта в наличные | Недостаточно денег и пустая сумма | BankScreenDeviceTest, IsolatedNavigationTest |
| Кредит | Получение кредита | Без котировки отправка запрещена | BankScreenDeviceTest, IsolatedNavigationTest |
| График платежей | Открытие страницы | Пустой график не создаёт кредит | BankScreenDeviceTest |
| История операций | Просмотр страницы | Открытие не повторяет транзакции | BankScreenDeviceTest |
| Кредитная история | Просмотр рейтинга | Открытие не меняет рейтинг | BankScreenDeviceTest |
| Погашение | Закрытие кредита, корректные балансы | Пустая сумма | BankScreenDeviceTest, IsolatedNavigationTest |
| Герой | Новое имя, переход к промокодам | Пустое имя отклоняется | SectionScreenDeviceTest, IsolatedNavigationTest |
| Кастомизация квартиры | Выбор и подтверждение отделки | Нет денег; preview не покупает | AdditionalScreensDeviceTest, GameScreenDeviceTest |
| Кастомизация персонажа | Применение имеющегося лица | Busy блокирует применение | AdditionalScreensDeviceTest |
| Оформление автомобиля | Применение имеющейся краски | Без автомобиля применение запрещено | AdditionalScreensDeviceTest |
| Коллекции | Имеющиеся предметы | Закрытые предметы не выдаются при просмотре | AdditionalScreensDeviceTest |
| Задания | Явное получение выполненного задания | Невыполненное задание нельзя получить | AdditionalScreensDeviceTest |
| Достижения | Открытое достижение | Закрытое; просмотр не выдаёт награды | AdditionalScreensDeviceTest |
| Подарок | Явное открытие | Уже открытый подарок заблокирован | AdditionalScreensDeviceTest |
| Промокоды | Один бонус по тестовому коду | Неверный и повторный код не добавляют деньги | IsolatedNavigationTest |
| Автосалон | Просмотр, переход к модели | Ошибка каталога и retry без покупки | VehicleScreenDeviceTest, AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Гараж | Имеющаяся машина, продажа | Ошибка API не продаёт автомобиль | VehicleScreenDeviceTest, AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Автомобиль | Покупка после подтверждения | Нет данных; отмена и повторный callback | VehicleScreenDeviceTest, AdditionalScreensDeviceTest, IsolatedNavigationTest |
| Тюнинг | Покупка улучшения и восстановление | Без денег улучшение заблокировано | VehicleScreenDeviceTest, IsolatedNavigationTest, SavedAppearanceDeviceTest |
| Выбор гонки | Просмотр без оплаты | Ошибка каталога без списания | VehicleScreenDeviceTest, AdditionalScreensDeviceTest |
| Подготовка гонки | Явный старт выбранной гонки | Повреждённая машина, нет каталога | VehicleScreenDeviceTest, AdditionalScreensDeviceTest |
| Гонка | Кнопки, плавный fake-наклон | Нет датчика; остановка подписки | VehicleScreenDeviceTest, TiltGameplayDeviceTest, HardwareBoundaryDeviceTest |
| Результат гонки | Сохранённый приз и возврат | Нет результата; повторное открытие не платит | AdditionalScreensDeviceTest, TiltGameplayDeviceTest |
| Итог игры | Статистика, переход к новой игре | Ошибка чтения и retry | AdditionalScreensDeviceTest |
| Вход | Fake-вход и сохранение локальной игры | Сетевая ошибка с явным retry | AccountScreenDeviceTest, IsolatedNavigationTest |
| Регистрация | Сообщение о подтверждении почты | Пароли не совпадают | AccountScreenDeviceTest, IsolatedNavigationTest |
| Восстановление пароля | Сообщение об отправке | Некорректный адрес | AccountScreenDeviceTest, IsolatedNavigationTest |
| Облачная копия | Явные upload/restore, восстановление fake-снимка | Отмена, ошибка сети, запрет автоперезаписи | AccountScreenDeviceTest, IsolatedNavigationTest |
| Настройки | Язык, тема, явное включение напоминаний | Ошибка чтения без записи defaults | SettingsScreenDeviceTest |
| Оборудование | Направления, калибровка, fake-кадр | Отказ, постоянный отказ, отсутствие камеры/датчика | HardwareScreenDeviceTest, HardwareBoundaryDeviceTest |
| Демонстрационные компоненты | Количество, тема, retry | Неверное количество и busy | DemoControlsDeviceTest, FailurePanelDeviceTest |

## Изоляция

`UiTestRunner` использует `HiltTestApplication`. Через `@TestInstallIn` заменены
`CatalogModule`, `GameModule`, `HardwareModule`, `ReminderModule`. Используются
fake-репозитории игры, настроек, аккаунта, облака, промокодов, справочников и каталога,
fake MotionSensorSource/WorkCameraSource и управляемые монотонные часы. Внутренние
игровые команды и проверки выполняет production domain.

Пакет приложения — `com.lastpaycheck.uitest`. В его Manifest удалён INTERNET.
Сессия и журнал живут в отдельном fake-хранилище с проверкой ревизий и receipt.
Все значения входа синтетические; сеть и настоящие аккаунты не используются.
Fake-облако хранит изолированный снимок с журналом. Это проверка клиентского UI,
а не подтверждение доступности Supabase или доставки писем.

Старые `androidTestHardwareTest` и общие тесты основного MainActivity сохранены.
Их нельзя запускать без отбора: среди них есть live-cloud, физические наклоны и
сценарии с заранее подготовленными сохранениями. Новый вариант не включает
hardwareTest-исходники и ограничивает запуск пакетом `com.lastpaycheck.app.uitest`.

## Адаптивность и состояние

`AdaptiveDeviceTest` выполняет 21 конфигурацию. Базовые 18 образованы сочетаниями
трёх классов окна, трёх масштабов шрифта и двух языков. Тема чередуется по индексам,
поэтому покрыты все пары факторов «класс окна / шрифт / язык / тема».
Дополнительно проверяются низкий Compact Landscape, Medium Portrait и Expanded
Portrait. Полное произведение всех факторов на каждом игровом экране не выполняется.

Измеряются реальные TextLayoutResult надписей «Холодильник», «Спать» и фильтров
финансов; проверяются доступность прокрутки редактора и граница его нижней панели.
Размеры эмулятора восстанавливаются после каждого случая. Шрифт и локаль меняются
только в контексте тестовой композиции.

`SavedAppearanceDeviceTest` поворачивает настоящий Activity Portrait → Landscape →
Portrait и пересоздаёт его с нестандартными мебелью, отделкой, внешностью, краской,
тюнингом, банковским состоянием и гоночными рекордами. Другие интеграционные тесты
проверяют восстановление покупки, банковской операции, смены, гонки и результата.
Для физического хранения отдельно запускаются существующие Room/DataStore-тесты
пакета `com.lastpaycheck.data.local` с собственными тестовыми базами.

## Запуск

Нужны JDK 17, Android SDK 35, platform-tools и запущенный эмулятор API 35 или 36.
Локальная проверка выполняется на API 36; workflow настроен на API 35.

Из корня репозитория в Bash / Git Bash:

```bash
export ANDROID_SERIAL=emulator-5554
bash android/scripts/run-ui-tests.sh
```

Скрипт отказывается работать с физическим устройством. Перед запуском он устанавливает
только QA-пакеты и сбрасывает флаги CAMERA только у `com.lastpaycheck.uitest`.
Отзывать выданное разрешение внутри instrumentation нельзя: Android завершает процесс.
В одном UI-сценарии последовательно проверяются отказ, постоянный отказ, настройки,
возврат с разрешением, fake-кадр и отсутствие камеры.

Основные команды Gradle:

```bash
cd android
./gradlew -PuiTestBuild :app:connectedUiTestAndroidTest :presentation:connectedDebugAndroidTest
./gradlew :data:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.lastpaycheck.data.local
./gradlew :app:assembleDebug :domain:test testDebugUnitTest ktlintCheck :app:lintDebug :data:lintDebug :presentation:lintDebug
./gradlew :domain:koverVerify :presentation:koverVerifyDebug
```

При проблеме Gradle Test Executor с кириллицей в домашнем каталоге можно задать
GRADLE_USER_HOME каталогом без кириллицы. Абсолютные локальные пути в Gradle не нужны.

## CI и доказательства

`.github/workflows/android-ui.yml` запускается для PR в `develop` и вручную через
workflow_dispatch. Он поднимает эмулятор, запускает изолированные наборы, сохраняет
JUnit/HTML, Logcat, screenshots и Semantics при ошибке. Удалённый результат появляется
только после запуска workflow на GitHub; локальная проверка YAML его не заменяет.

Отчёты: `*/build/reports/androidTests/connected/` и
`*/build/outputs/androidTest-results/connected/`. Скриншоты получают через
UiAutomation.takeScreenshot, а не Compose Preview; скрипт собирает их в
`android/build/ui-evidence/`. Персональные данные основного приложения не читаются.

Камера и движение в этом наборе подменены. Физическая оптика, точность датчика,
письма, живой Supabase, убийство процесса ОС и удалённый CI требуют отдельных проверок.
Существующее приложение, сохранения и Auth на Honor не очищаются.

## Результаты локальной проверки — 14.12.2026

- Добавлено 111 методов UI-тестирования в 18 классах; с параметрами адаптивности
  выполнена 131 проверка: `app` 23/23, `presentation` 108/108, без ошибок и пропусков.
- Сохранены и проверены 407 JVM-тестов: domain 200, data 79, presentation 128;
  ошибок и пропусков нет.
- Дополнительный инструментальный набор `data.local`: по JUnit XML 22 успешных
  проверки и один пропуск. `FinanceSnapshotTest.suppliedPhoneSnapshotAndCarJournalRemainUnchangedAfterReading`
  требует отдельно предоставленный снимок телефона; пользовательский файл не использовался.
- Debug APK, Android Lint трёх Android-модулей, ktlintCheck и git diff --check прошли.
- Kover LINE: domain 91,63%, presentation Debug 65,80%; пороги 80% и 60% выполнены.
- Проверены YAML, событие pull_request в develop и синтаксис Bash-скрипта.
  GitHub Actions на сервере не запускался: push и PR не выполнялись.
- На низком окне обнаружено обнуление доступной высоты из-за закреплённого заголовка.
  Добавлены прокрутка заголовка, доступные панели редактора и боковая навигация
  для коротких горизонтальных окон. Экономика и domain не изменены.
- В тестах исправлены поиск повторного системного отказа камеры, ожидание возврата
  дерева Compose, прокрутка восстановленного экрана и закрытие клавиатуры перед
  созданием персонажа. Тайм-ауты не увеличивались.
