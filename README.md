# LAST PAYCHECK

Экономический симулятор жизни для Android. Работай, оплачивай жильё, покупай еду,
учись и находи баланс между доходом, отдыхом и растущими расходами. Все деньги
виртуальные; игра не является банковским сервисом.

## Возможности

- Игровое время, сытость, энергия, настроение и здоровье.
- Складские работы: сортировка, комплектация заказов, управление потоками;
  зарплаты, обучение и карьера.
- Магазин, холодильник, питание, сон и отдых.
- LAST BANK: игровой счёт, пополнение, снятие, кредит и погашение.
- LAST MOTORS: автомобили, гараж, продажа, тюнинг, оформление и гонки.
- Кастомизация квартиры и персонажа, коллекции, задания, подарки и достижения.
- Промокоды и мини-игра «три в ряд».
- Русский и английский языки, светлая и тёмная темы, адаптивная компоновка.
- Камера для игровых QR-кодов, управление наклоном и экранные кнопки.

## Интерфейс

Реальные скриншоты предыдущей версии приложения:

<img src="docs/practice-23/phone-portrait/phone-portrait-home.png" width="230" alt="Квартира">
<img src="docs/practice-23/phone-portrait/phone-portrait-work.png" width="230" alt="Работа">
<img src="docs/practice-23/phone-portrait/phone-portrait-shop.png" width="230" alt="Магазин">

[Дизайн-система Figma](https://www.figma.com/design/2zShVg2gRydz4VIf6Kqm84) ·
[Интерактивный прототип](https://www.figma.com/proto/oOHCUZt978tpolEvQ53YtG/Untitled?node-id=2-25953&starting-point-node-id=2-25953&scaling=scale-down&content-scaling=fixed)

## Установка и запуск

Нужен Android 8.0 (API 26) или новее. Камера и акселерометр необязательны;
разрешения камеры и уведомлений запрашиваются отдельно. Интернет нужен для
аккаунта, облачной копии и обновления внешних справочников.

Разработка версии 1.0.0 завершена. Подписанный APK опубликован в
[релизе v1.0](https://github.com/SbKots/LAST-PAYCHECK/releases/tag/v1.0).
[Скачать официальный APK](https://github.com/SbKots/LAST-PAYCHECK/releases/download/v1.0/LAST-PAYCHECK-v1.0.apk) — 3 181 580 байт.
Скачай LAST-PAYCHECK-v1.0.apk, проверь SHA-256 по приложенному файлу и разреши
установку из выбранного браузера или файлового менеджера. Открой LAST PAYCHECK
и выбери новую игру или продолжение существующей.

Обновление поверх установленной игры требует того же сертификата подписи
и большего versionCode. Не удаляй приложение ради устранения конфликта подписи:
это может удалить прогресс. Переход со старого Debug-сертификата на новый
Release-ключ требует отдельного плана переноса.

## Сохранения и аккаунт

Игра сохраняется локально в Room, настройки — в DataStore. Можно играть без входа.
При сворачивании игровое время останавливается.

Supabase Auth и ручная облачная копия доступны через экран аккаунта. Копия связана
с пользователем; перед восстановлением проверяются формат и состояние.
Деньги и награды из разных сохранений не складываются. Для облачных функций нужна
сеть и настроенный публичный ключ. Изолированные тесты не заменяют проверку
доступности живого Supabase. Удалять приложение или его данные для проверки
сохранений нельзя.

## Архитектура и технологии

Android-проект находится в android/:

| Модуль | Назначение |
|---|---|
| domain | Чистый Kotlin/JVM: модели, GameEngine, интерфейсы и use cases |
| data | Room, DataStore, Retrofit/OkHttp, Auth и аппаратные адаптеры |
| presentation | Compose, ViewModel, StateFlow и навигация |
| app | Точка входа, Hilt и конфигурация сборки |

Используются Kotlin, Jetpack Compose, Coroutines/Flow, Hilt, Room, DataStore,
Navigation Compose, kotlinx.serialization, Camera2 и SensorManager.
Сервер находится в server/supabase/, контракт — openapi.yaml.

## Сборка для разработчика

Нужны JDK 17, Android SDK Platform 35 и Build Tools 35.0.0. Укажи SDK
в локальном android/local.properties или настройках Android Studio.
Секреты и абсолютные пути своего компьютера в Git не добавляй.

Публичный ключ передаётся через SUPABASE_PUBLISHABLE_KEY либо supabasePublishableKey
в пользовательском Gradle properties. Допускается sb_publishable_…;
приватные ключи и service_role в APK запрещены.

Из каталога android/:

~~~bash
./gradlew :app:assembleDebug
./gradlew :domain:test testDebugUnitTest ktlintCheck
./gradlew :domain:koverVerify :presentation:koverVerifyDebug
./gradlew -PallowUnsignedRelease=true :app:lintRelease :data:lintRelease :presentation:lintRelease
~~~

На Windows используй gradlew.bat. Для изолированных UI-тестов из корня репозитория
в Bash на запущенном эмуляторе:

~~~bash
bash android/scripts/run-ui-tests.sh
~~~

Скрипт не предназначен для физического телефона и не очищает данные основного пакета.

Этап v1.0-rc подтверждён 407 unit-тестами и 131 UI-проверкой на API 35.
Это исторические результаты RC. Перед v1.0 подтверждены 409 JVM-тестов.
Финальный локальный аудит подтвердил 563 успешных теста, 0 ошибок, 1 пропуск.
Kover LINE domain — 91,63%, presentation — 66,13%. Это отдельный прогон.

Подпись и безопасная публикация описаны в [инструкции релиза](docs/28-release.md).
История версий — в [CHANGELOG](CHANGELOG.md).

## Итоговые материалы

- [Отчёт PDF](docs/report.pdf) · [DOCX](docs/report.docx), 12 страниц.
- [Презентация PDF](docs/presentation.pdf) · [PPTX](docs/presentation.pptx), 11 слайдов.
- [Демонстрационное видео](https://github.com/SbKots/LAST-PAYCHECK/blob/main/docs/demo.mp4), 119 секунд, Full HD, 30 FPS.
- [Факты, результаты проверок и ограничения](docs/29-project-facts.md).

Для защиты с полным видео устную часть следует ограничить примерно 4 минутами
40 секундами. Практика №30 предполагает фактическую защиту и пока не завершена.
