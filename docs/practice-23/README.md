# Практика №23 — адаптивность и доступность

Проверено 4 декабря 2026 года. Ветка `feature/practice-23`, исходный HEAD `2757004` (практика №22 уже в develop). Изменения оставлены локальными.

## Реализация

| Требование | Реализация и компонент | Проверка |
| --- | --- | --- |
| WindowSizeClass | `AdaptiveLayout.kt`: Material 3 `currentWindowAdaptiveInfo`, Compact / Medium / Expanded по текущему окну | Unit-тесты и реальные изменения конфигурации |
| Телефон | Compact: одна колонка, прежние цвета, изображения и нижняя навигация | Portrait, 1080 × 2400 |
| Планшет | Medium/Expanded: боковая навигация; Expanded: две области с распределением карточек по измеренной высоте, ограничение ширины 1360 dp | Tablet Landscape, 2560 × 1600 |
| Landscape | Общая адаптивная раскладка; прокрутка контента и ограниченный прокручиваемый footer в `SectionLayout.kt` | Телефон и планшет |
| Формы | Одноколоночный Account, ограничение ширины 720 dp, IME padding, прокрутка | Account с настоящей клавиатурой, восстановление email после recreate |
| Canvas | `VehicleArtwork.kt`: фиксированные пропорции машины 100:60 и трассы 100:170, одинаковый масштаб обеих осей, высота по доступной области | Измерение bounds трассы и снимки реальной гонки |
| Крупный текст | Индикаторы потребностей вертикально; навигация Compact в два ряда при fontScale ≥ 1.5; ширина боковой панели учитывает шрифт | Реальные 150% и 200%, fontScale не уменьшается |
| Семантика | Потребности: название и значение из 100; выбранная вкладка/зона/язык/тема; описание и положение на трассе; локализованные кнопки количества; подпись и состояние Switch | ATF, assertions семантики, базовая проверка TalkBack |
| Touch targets | Существующие LpButton ≥ 48 dp, LpTextField ≥ 56 dp; элементы навигации ≥ 72 dp высотой | ATF на отображённых экранах |
| Контраст | `LpContrastTest`: текст ≥ 4.5:1, границы/индикаторы/состояния контролов ≥ 3:1 в обеих палитрах | Два теста прошли; полная палитра не менялась |
| RU/EN | `values/accessibility.xml`, `values-ru/accessibility.xml`, восстановлен RU `startup_title`, brand вынесен из Kotlin | Полнота ключей, дубликаты, форматные аргументы, plural resources, денежные значения |
| Состояние | Сохранены существующие ViewModel/StateFlow/Room/DataStore; одна композиция NavHost без дублирующих ViewModel | Повороты, recreate, изменение размеров, режим TILT, гонка и смена |

`AdaptiveColumn` сохраняет порядок композиции и переносит те же дочерние элементы между областями. При недостатке места для крупного текста возвращается одна колонка. Магазин использует существующий `SectionScene` с иллюстрацией и каталогом рядом на широком окне. Стартовый экран и формы остаются ограниченными по ширине; планшетная компоновка игровых разделов отличается от растянутого телефона.

## Обнаружено и исправлено

- Игровой интерфейс был рассчитан преимущественно на вертикальную колонку: добавлены две области и боковая навигация.
- В Landscape высокие игровые иллюстрации и footer занимали лишнее место: сохранены пропорции Canvas, ограничена высота трассы по viewport, footer допускает прокрутку.
- При 200% ATF не выявлял переносы названий вкладок посреди слов. Они обнаружены визуально и исправлены двумя рядами навигации.
- У кнопок «+»/«−» не было достаточных accessible names; добавлены локализованные описания. Количество получило доступную ширину для длинной строки.
- Индикаторы потребностей объединены в отдельные смысловые области с численным значением; декоративные изображения не озвучиваются повторно.
- Переключатель уведомлений получил название и локализованное состояние; зоны сортировки и выбор настроек — признак selected.
- ATF на активной сортировке в Landscape обнаружил, что прокручиваемое содержимое частично перекрывало доступную область кнопки «Назад» (32 dp вместо 48). В `SectionPage` шапка поднята через zIndex, область контента явно отсечена через clipToBounds. Повторный ATF прошёл; assertion геометрии кнопки ≥ 48 dp сохранён в тесте.
- В RU отсутствовал `startup_title`; исправлено. Формат денег сохранён через NumberFormat и BigDecimal, включая отрицательные копейки.
- В Google Maven-фильтрах проекта отсутствовали группы ATF и Material, необходимые для accessibility instrumentation. Добавлены только эти группы; wrapper и прежние версии зависимостей не менялись.

Бизнес-логика, domain/data, Room schema/migrations, backend, экономика, зарплаты, аренда, цены, награды и физика гонки не изменялись. Новых игровых механик и модулей нет.

## Конфигурации и настоящие снимки

Использованы новые отдельные AVD с API 36 / Android 16, Google Play x86_64. Снимки получены `UiAutomation.takeScreenshot()` установленного приложения, не Compose Preview и не Figma. Игровые проверки выполнялись в существующем изолированном debuggable-варианте `hardwareTest` с той же production Compose-разметкой. Фикстура сессии создаётся только при NoSession на новых Practice23 AVD и не заменяет существующее сохранение.

| Каталог | AVD | Размер снимка / размер дисплея в dp | Ориентация | Шрифт | Локаль / тема | Класс окна |
| --- | --- | --- | --- | --- | --- | --- |
| [phone-portrait](phone-portrait/configuration.json) | Practice23_Phone | 1080 × 2400 / 411 × 914 | Portrait | 100% | ru-RU / светлая | Compact |
| [phone-landscape](phone-landscape/configuration.json) | Practice23_Phone | 2400 × 1080 / 914 × 411 | Landscape | 100% | ru-RU / светлая | Expanded |
| [tablet-landscape](tablet-landscape/configuration.json) | Practice23_Tablet | 2560 × 1600 / 1707 × 1067 | Landscape | 100% | ru-RU / светлая | Expanded |
| [medium](medium/configuration.json) | Practice23_Phone | 1800 × 2400 / 686 × 914 | Portrait | 100% | ru-RU / светлая | Medium |
| [font150](font150/configuration.json) | Practice23_Phone | 1080 × 2400 / 411 × 914 | Portrait | 150% | ru-RU / светлая | Compact |
| [font200](font200/configuration.json) | Practice23_Phone | 1080 × 2400 / 411 × 914 | Portrait | 200% | ru-RU / светлая | Compact |
| [english-dark](english-dark/configuration.json) | Practice23_Phone | 1080 × 2400 / 411 × 914 | Portrait | 100% | en-US / тёмная | Compact |

Размеры dp округлены, включают системные панели; контент использует safe drawing insets. Класс берётся из реального окна, не из диагонали. `wm size` возвращает естественные размеры дисплея, поэтому фактическая ориентация дополнительно подтверждается размерами PNG и assertions Configuration в тесте. Для каждого PNG в configuration.json указаны экран, реальные размеры, ориентация, шрифт и локализация соответствующей конфигурации.

В трёх основных конфигурациях сняты старт, форма новой игры (без запуска новой сессии), квартира, финансы/журнал, герой, настройки/уведомления, Account с клавиатурой и после recreate, холодильник, магазин, автосалон/автомобиль, работа/оборудование, гараж, выбор гонки и подготовка.

| Экран | Телефон Portrait | Телефон Landscape | Планшет Landscape |
| --- | --- | --- | --- |
| Квартира | [PNG](phone-portrait/phone-portrait-home.png) | [PNG](phone-landscape/phone-landscape-home.png) | [PNG](tablet-landscape/tablet-landscape-home.png) |
| Финансы | [PNG](phone-portrait/phone-portrait-finances.png) | [PNG](phone-landscape/phone-landscape-finances.png) | [PNG](tablet-landscape/tablet-landscape-finances.png) |
| Магазин | [PNG](phone-portrait/phone-portrait-shop.png) | [PNG](phone-landscape/phone-landscape-shop.png) | [PNG](tablet-landscape/tablet-landscape-shop.png) |
| Работа | [PNG](phone-portrait/phone-portrait-work.png) | [PNG](phone-landscape/phone-landscape-work.png) | [PNG](tablet-landscape/tablet-landscape-work.png) |
| Настройки | [PNG](phone-portrait/phone-portrait-settings.png) | [PNG](phone-landscape/phone-landscape-settings.png) | [PNG](tablet-landscape/tablet-landscape-settings.png) |
| Подготовка к гонке | [PNG](phone-portrait/phone-portrait-race-preparation.png) | [PNG](phone-landscape/phone-landscape-race-preparation.png) | [PNG](tablet-landscape/tablet-landscape-race-preparation.png) |

Отдельные снимки крупного текста: [150%](font150/font150-home.png), [200%](font200/font200-home.png). Вторая локализация и тема: [English / Dark](english-dark/english-dark-home.png).

## Доступность: фактический способ проверки

**Google Accessibility Scanner не выполнен.** На новых AVD он не установлен; официальная страница Google Play требует входа в Google-аккаунт. Вход и обход ограничений не выполнялись. Доказательство: [scanner-signin.png](accessibility/scanner-signin.png).

Применён предусмотренный заданием fallback: Compose `enableAccessibilityChecks()` / `tryPerformAccessibilityChecks()` и Google Accessibility Test Framework. Проверки реально запущены на отображённых ключевых экранах, включая открытый IME, во всех семи конфигурациях; отчёты `*-accessibility.txt` находятся рядом со снимками. Ошибки не подавляются: сценарий завершается assertion failure при любом найденном нарушении. Это проверка ATF, а не утверждение о выполнении Scanner.

TalkBack действительно включался только на QA-телефоне. Проверены открытие продолжения, фокус и базовый обход квартиры; [снимок фокуса](accessibility/talkback-focus.png). Подключение сервиса и touch exploration подтверждены dumpsys accessibility. Полный ручной речевой обход всех игровых экранов не заявляется. После проверки TalkBack отключён только на этом QA AVD.

Автоматическая проверка не доказывает удобство всех возможных комбинаций экрана и шрифта. Гонки в реальном времени по-прежнему требуют реакции игрока; текстовые описания и отдельные кнопки помогают ориентироваться, но не являются альтернативной озвученной игровой механикой.

## Безопасность и границы проверки

Пользовательские AVD не запускались. Для шести существующих файлов userdata/qcow2 проверены размер и LastWriteTimeUtc до/после — без изменений. Физических устройств ADB не обнаружено. Uninstall, pm clear, удаление AVD, сброс игры/Auth и destructive migration не выполнялись.

В тестах используется только `com.lastpaycheck.hardwaretest` на Practice23_Phone/Practice23_Tablet. Инициализатор проверяет package и AVD; при наличии сохранения проверяет его QA-префикс и продолжает его. Реальные покупки/размещение коробки/сход с гонки выполняются обычными игровыми действиями только в этих QA-сессиях. Исходные пользовательские сессии и учётные записи не копировались.

Успешный вход в облачный аккаунт после поворота не проверялся заново: учётные данные пользователя не использовались. Проверены форма/клавиатура/recreate, существующие unit-тесты Auth и instrumentation ProtectedAuthStore. Обработка сетевых ошибок/Retry/offline использует прежние компоненты и покрыта существующими тестами; искусственный сбой реального Supabase не создавался.

Официальные источники: [Material 3 Adaptive](https://developer.android.com/jetpack/androidx/releases/compose-material3-adaptive), [Compose accessibility testing](https://developer.android.com/develop/ui/compose/accessibility/testing).

## Файлы изменений

Production, Gradle, тесты и воспроизводимый harness:

- `android/app/src/androidTestHardwareTest/kotlin/com/lastpaycheck/app/AdaptiveScenarioTest.kt`
- `android/app/src/androidTestHardwareTest/kotlin/com/lastpaycheck/app/GameplayResizeTest.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/ui/components/AdaptiveLayout.kt`
- `android/presentation/src/main/res/values-ru/accessibility.xml`
- `android/presentation/src/main/res/values/accessibility.xml`
- `android/presentation/src/test/kotlin/com/lastpaycheck/presentation/AdaptiveLayoutTest.kt`
- `android/presentation/src/test/kotlin/com/lastpaycheck/presentation/LocalizationTest.kt`
- `android/scripts/check-adaptive.cjs`
- `android/app/build.gradle.kts`
- `android/gradle/libs.versions.toml`
- `android/presentation/build.gradle.kts`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/account/AccountScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameHomeScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameNavigation.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameStartScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/SectionLayout.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/SettingsScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/ShopScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/VehicleArtwork.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/WorkScreen.kt`
- `android/presentation/src/main/kotlin/com/lastpaycheck/presentation/reminders/ReminderSettings.kt`
- `android/presentation/src/main/res/values-ru/strings.xml`
- `android/settings.gradle.kts`

Также добавлен этот каталог документации: README, реальные PNG, configuration.json с перечислением каждого снимка, отчёты ATF. Основная документация и README репозитория не переписывались.

## Игровые проверки и результаты сборки

| Проверка | Результат |
| --- | --- |
| Gradle Sync в Android Studio | Успешно, финальная конфигурация синхронизирована за 19.867 s |
| `:app:assembleDebug` | BUILD SUCCESSFUL |
| `:domain:test` | 118 тестов, 0 failures/errors/skipped |
| `:data:testDebugUnitTest` | 32 теста, 0 failures/errors/skipped |
| `:presentation:testDebugUnitTest` | 57 тестов, 0 failures/errors/skipped |
| `ktlintCheck` | Успешно |
| GameplayResizeTest на телефоне | 4/4; [вывод runner](gameplay-phone/instrumentation.txt) |
| GameplayResizeTest на планшете | 4/4; [вывод runner](gameplay-tablet/instrumentation.txt) |
| HardwareRegressionTest и безопасный сценарий GameNavigationTest | 2/2; [вывод runner](accessibility/regression-results.txt) |
| Data instrumentation: Room, DataStore, Auth storage, WorkManager, hardware adapters | 16/16, включая supplied snapshot fixture; [вывод runner](accessibility/data-results.txt) |

Итого unit: **207**, включая 6 новых тестов адаптивности/локализации. Бизнес-тесты domain/data не менялись. Финальный полный Gradle-набор успешен за 47 s; неизменённые domain/data отмечены Gradle UP-TO-DATE, их успешные результаты сохранены. После последней правки только тестового сценария повторно успешно собраны instrumentation APK и ktlint.

Сценарии GameplayResizeTest реально проверяют:

- Одно размещение коробки, затем полное равенство сохранённого WorkShift после поворотов; текущая коробка, результат размещения и selected-зона не сбрасываются. Режим TILT остаётся выбранным после поворота обратно. Смена завершается через штатное подтверждение.
- Заезд начинается через UI, действительно собираются жетоны и положительная серия. При паузе полное состояние vehicles/race (в том числе время, жетоны, серия, повреждения, выбранный автомобиль) совпадает после Landscape, Portrait, recreate и смены размера окна на Medium. Соотношение сторон Canvas проверяется по bounds. После фактического Home/возврата восстановлена та же гонка. Завершение — штатный сход без приза, без изменения правил награды.
- Live resize до Medium без пересоздания сессии, переход Финансы → Дом, сохранение id/player/vehicles.
- Выбор английского, recreate, проверка сохранённых настроек и английских строк; аналогично русский; возврат выбора System.

Для точного сравнения состояния часы игры ставятся на штатную ручную паузу. В первоначальных диагностических прогонах были исправлены ожидания тестов: unpause/busy должны завершиться до нажатия Start; возврат из Home должен дождаться Launcher и фактического окна приложения; активная смена открывает экран сортировки, а не список профессий. Естественное уменьшение потребностей при идущем игровом времени не является потерей сохранения — сценарий визуального сравнения теперь явно ставит игру на паузу. Проверки состояния не ослаблены и не удалены.

| Активная сцена | Телефон Portrait | Телефон Landscape | Планшет Landscape |
| --- | --- | --- | --- |
| Гонка с жетонами и серией | [PNG](gameplay-phone/race-portrait.png) | [PNG](gameplay-phone/race-landscape.png) | [PNG](gameplay-tablet/race-landscape.png) |
| Сортировка | [Режим наклонов](gameplay-phone/tilt-portrait.png) | [PNG](gameplay-phone/sorting-landscape.png) | [PNG](gameplay-tablet/sorting-landscape.png) |

Также: [Medium во время гонки](gameplay-phone/race-medium.png), [результат смены](gameplay-phone/sorting-result.png), [результат гонки](gameplay-phone/race-result.png), [сохранённый EN](gameplay-phone/language-english-persisted.png), [сохранённый RU](gameplay-phone/language-russian-persisted.png). Метаданные каждого снимка находятся в configuration.json его каталога.

Обычный `app-debug.apk` дополнительно установлен без удаления данных в новом тестовом AVD и действительно запущен: [Debug startup](accessibility/debug-startup.png). Проверены RESUMED и работающий процесс, crash buffer пуст. У этой новой установки нет пользовательского сохранения — это не сброс основной игры.

Воспроизведение из `android/` с JDK 17:

```text
./gradlew :app:assembleDebug :domain:test :data:testDebugUnitTest :presentation:testDebugUnitTest ktlintCheck
./gradlew :app:assembleHardwareTest :app:assembleHardwareTestAndroidTest -PhardwareTestBuild
node scripts/check-adaptive.cjs emulator-5556 phone-portrait
node scripts/check-adaptive.cjs emulator-5556 phone-landscape
node scripts/check-adaptive.cjs emulator-5558 tablet-landscape
```

Сначала установить APK/test APK без удаления данных на соответствующие отдельные Practice23 AVD. Harness отказывается работать на других AVD и использует ADB из PATH либо переменной ADB. Дополнительные параметры конфигурации: medium, font150, font200, english-dark. Старые тесты, заменяющие игровую фикстуру или предполагающие пустой холодильник, бездумно всем набором на пользовательском устройстве не запускались.

## Итог адаптивных проверок

Все семь финальных запусков AdaptiveScenarioTest прошли: phone-portrait, phone-landscape, tablet-landscape, medium, font150, font200, english-dark. В каждом проверены реальные размеры/ориентация/fontScale, достижимость экранов и ATF; отчёты PASS сохранены в соответствующих каталогах. Всего финальный проверочный набор instrumentation — **33 успешных выполнения, 23 уникальных метода**: 7 конфигураций одного адаптивного теста + 4 игровых теста на двух AVD + 2 существующих UI-теста + 16 data-тестов. Диагностические неуспешные попытки и повторные проверки не включены в этот итог.

Сохранены **123 настоящих PNG** (около 17.5 MB), без видео, APK, баз данных, секретов и файлов локального окружения в Git. Проверены ключи строк и новые текстовые файлы на распространённые шаблоны секретов; совпадений нет. `git diff --check` успешен. Git status: 15 modified tracked файлов, 8 новых файлов кода/ресурсов/тестов/harness и новый `docs/practice-23/`. Коммиты, push, PR, merge, rebase и теги не выполнялись; HEAD остался `2757004`.

| Итоговый вопрос | Ответ |
| --- | --- |
| Телефон Portrait работает | Да |
| Телефон Landscape работает | Да |
| Планшет Landscape работает | Да |
| Отдельная планшетная раскладка | Да |
| WindowSizeClass используется | Да |
| Крупный шрифт 150%/200% | Да, проверенные конфигурации |
| contentDescription и семантика | Да |
| Accessibility Scanner выполнен | **Нет**, Google Play требует входа; ATF fallback выполнен |
| Вторая локализация проверена | Да, EN и RU; сохранение выбора после recreate |
| Скриншоты трёх основных конфигураций сохранены | Да |
| Пользовательские сохранения не повреждены | Да, исходные AVD не запускались, metadata userdata без изменений |
| Финальный выбранный безопасный набор тестов прошёл | Да |
| Технически готово к коммиту | Да |

Оставшееся внешнее ограничение: отсутствует отдельный прогон Google Accessibility Scanner; если преподаватель требует именно его приложение для формальной оценки «5», проверку нужно будет повторить после доступной установки. ATF не выдаётся за Scanner. Повторный live-login в Supabase с пользовательскими credentials не проводился. Эти ограничения не скрыты и не требуют изменения backend или данных пользователя.

## Git status после проверки

```text
 M android/app/build.gradle.kts
 M android/gradle/libs.versions.toml
 M android/presentation/build.gradle.kts
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/account/AccountScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameHomeScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameNavigation.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/GameStartScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/SectionLayout.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/SettingsScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/ShopScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/VehicleArtwork.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/game/WorkScreen.kt
 M android/presentation/src/main/kotlin/com/lastpaycheck/presentation/reminders/ReminderSettings.kt
 M android/presentation/src/main/res/values-ru/strings.xml
 M android/settings.gradle.kts
?? android/app/src/androidTestHardwareTest/kotlin/com/lastpaycheck/app/AdaptiveScenarioTest.kt
?? android/app/src/androidTestHardwareTest/kotlin/com/lastpaycheck/app/GameplayResizeTest.kt
?? android/presentation/src/main/kotlin/com/lastpaycheck/presentation/ui/components/AdaptiveLayout.kt
?? android/presentation/src/main/res/values-ru/accessibility.xml
?? android/presentation/src/main/res/values/accessibility.xml
?? android/presentation/src/test/kotlin/com/lastpaycheck/presentation/AdaptiveLayoutTest.kt
?? android/presentation/src/test/kotlin/com/lastpaycheck/presentation/LocalizationTest.kt
?? android/scripts/check-adaptive.cjs
?? docs/practice-23/
```

Приложение оставлено в состоянии RESUMED на обоих новых QA AVD, на квартире, RU/светлая тема. Окна эмуляторов найдены на рабочем столе. Их финальный захват через Windows Computer Use дважды завершился `window crop is outside captured monitor`; это ограничение захвата окна. Android-скриншоты выше получены непосредственно с эмуляторов через UiAutomation, процесс приложения и отсутствие записей crash подтверждены ADB. Gradle Sync выполнялся через настоящее окно Android Studio.
