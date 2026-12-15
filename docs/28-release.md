# Подготовка LAST PAYCHECK 1.0.0

## Конфигурация

applicationId — com.lastpaycheck, versionName — 1.0.0, versionCode — 16.
Минимальный Android — 8.0 / API 26; target/compile SDK — 35.
Release использует R8 и сжатие ресурсов. Библиотеки Room, Retrofit,
kotlinx.serialization и Hilt поставляют consumer rules; приложение дополнительно
сохраняет метаданные сигнатур и аннотаций. Форматы Room/DataStore и сервер не меняются.
Для protobuf DataStore сохранены поля GeneratedMessageLite: схема обращается к ним
по исходным именам. Без этого правила R8-сборка падала при смене темы.

Camera2 и акселерометр необязательны. INTERNET и ACCESS_NETWORK_STATE нужны сети;
CAMERA запрашивается для камеры, POST_NOTIFICATIONS — для уведомлений на Android 13+.
Открытый HTTP запрещён. Конфигурация hardwareTest в Release не включается.
Собственного NDK-кода и abiFilters нет; ABI проверяются в готовом APK.

## Ключ подписи

Подмена релизного ключа debug-keystore запрещена. Без ключа можно подготовить
неподписанный APK для аудита; устанавливать и распространять его как финальный нельзя.
Новый постоянный ключ создаётся только после согласования владельцем проекта.

Если ключ уже существует, используй его. После согласования нового ключа выполни
команду JDK 17, заменив путь на каталог вне репозитория:

```text
keytool -genkeypair -keystore <абсолютный-путь>/lastpaycheck-release.p12 -storetype PKCS12 -alias lastpaycheck -keyalg RSA -keysize 4096 -validity 10000
```

Пароль и данные владельца вводятся интерактивно. Сделай защищённую резервную копию
ключа и сохрани пароль в менеджере паролей. Новый ключ не обеспечит обновление APK,
подписанного прежним Debug-сертификатом.

Gradle читает переменные окружения:

```text
RELEASE_STORE_FILE
RELEASE_STORE_PASSWORD
RELEASE_KEY_ALIAS
RELEASE_KEY_PASSWORD
SUPABASE_PUBLISHABLE_KEY
```

Альтернатива для подписи — игнорируемый android/keystore.properties с полями
storeFile, storePassword, keyAlias, keyPassword. Все четыре значения нужны вместе.
storeFile — абсолютный путь или путь относительно android/. Публичный ключ Supabase
задаётся отдельно. Заполненные файлы и Base64 ключа в Git не добавляются.

## Сборка и проверка

Из android/, с JDK 17 и SDK 35:

```bash
./gradlew :domain:test testDebugUnitTest ktlintCheck
./gradlew :domain:koverVerify :presentation:koverVerifyDebug
./gradlew :app:lintRelease :data:lintRelease :presentation:lintRelease
./gradlew --no-daemon --no-configuration-cache :app:assembleRelease
python scripts/verify-release.py app/build/outputs/apk/release/app-release.apk --sdk "$ANDROID_HOME" --expect-cert-sha256 <SHA-256-сертификата>
```

На Windows используй gradlew.bat и путь к SDK в --sdk. Отпечаток получают командой
keytool -list -v -keystore <путь> с интерактивным вводом пароля.
verify-release.py вызывает apksigner, проверяет версию, SDK, Manifest и известные
признаки приватных секретов. Это эвристика, а не доказательство отсутствия любого
пароля. Debug-сертификат проверку финального релиза не проходит.
Проверка читает mapping.txt той же сборки и проверяет исходные имена полей в DEX:
DataStore value_/valueCase_, preferences_ и strings_. При другом расположении
файла укажи --mapping <путь>.

Без параметров подписи Release по умолчанию завершается ошибкой. Для намеренной
неподписанной сборки-аудита используй ./gradlew -PallowUnsignedRelease=true :app:assembleRelease.
Файл называется app-release-unsigned.apk; для его проверки добавь --allow-unsigned.
Это не делает APK пригодным для установки или публикации. Такой же явный флаг нужен
для lintRelease без ключа; workflow использует его только на этапе проверок до подписи.
Имя LAST-PAYCHECK-v1.0.apk назначается только после проверки подписи.
Сохрани app/build/outputs/mapping/release/mapping.txt вместе с APK для расшифровки
стеков R8. Workflow сохраняет его в артефакте проверок на 14 дней; постоянную копию
после публикации нужно сохранить отдельно.

## Honor JSN-L21: обновление без удаления данных

До установки авторизуй телефон в ADB и выполни:

```text
adb devices -l
adb -s <serial> shell dumpsys package com.lastpaycheck
adb -s <serial> shell pm path com.lastpaycheck
```

Скачай указанный системой base.apk через adb pull и сравни сертификаты старого
и нового APK командой apksigner verify --print-certs. У нового APK versionCode
должен быть выше установленного. Не извлекай Auth или пользовательскую базу.

Только при совпадении сертификата и подходящем versionCode выполняй:

```text
adb -s <serial> install -r LAST-PAYCHECK-v1.0.apk
adb -s <serial> shell am start -n com.lastpaycheck/com.lastpaycheck.app.MainActivity
```

Проверь продолжение игры, деньги, инвентарь, банк, автомобиль, настройки и аккаунт.
Не запускай новую игру вместо существующей. При конфликте подписи остановись:
не используй uninstall, pm clear, downgrade или обход проверки Android.
Другой сертификат испытывай на отдельном эмуляторе без пользовательских данных.

Для безопасной проверки оптимизированного кода на уже работающем эмуляторе доступен
отдельный вариант `:app:assembleReleaseSmoke`: R8 включён, DEBUG=false, пакет
`com.lastpaycheck.releasesmoke`, версия с суффиксом `-qa`, подпись существующим
Debug-сертификатом. Он хранит собственные данные и не обновляет основную игру.
Это QA-вариант, а не финальный Release; проверка публикации его отклоняет.

## Будущая публикация

Workflow .github/workflows/android-release.yml реагирует только на будущие теги
v1.0 и v1.0.0. Выполняет unit-тесты, Kover, ktlint, Android Lint, изолированные
UI- и Room-тесты на API 35, собирает подписанный
APK, проверяет сертификат, прикладывает SHA-256 и создаёт GitHub Release.
Существующий Release не перезаписывается; отсутствующий тег автоматически не создаётся.

Владелец должен настроить Actions Secrets:

| Secret | Значение |
|---|---|
| RELEASE_KEYSTORE_BASE64 | Base64 согласованного постоянного keystore |
| RELEASE_STORE_PASSWORD | Пароль хранилища |
| RELEASE_KEY_ALIAS | Псевдоним ключа |
| RELEASE_KEY_PASSWORD | Пароль ключа |
| RELEASE_CERT_SHA256 | Ожидаемый SHA-256 сертификата |
| SUPABASE_PUBLISHABLE_KEY | Публичный ключ sb_publishable_… |

Не загружай debug-keystore как Release-ключ. UI-проверки также остаются в отдельном
workflow для PR; перед финальным тегом нужно проверить результаты после изменений кода.
Сейчас финальный тег и Release создавать нельзя: сначала нужны согласованный ключ,
проверенная подписанная сборка, проверка обновления и разрешение на публикацию.
Текущие v0.9-mvp и v1.0-rc сохраняются.

## QR-код

После публикации, из корня репозитория:

```bash
python -m pip install -r android/scripts/requirements-release.txt
python android/scripts/generate-release-qr.py <прямая-HTTPS-ссылка-на-APK> <каталог-результатов>/LAST-PAYCHECK-v1.0-qr.svg
```

Скрипт принимает прямую ссылку вида releases/download/<тег>/<файл>.apk и проверяет
её доступность до создания SVG. Ссылка на страницу релиза отклоняется. Workflow выполняет это
после публикации и прикрепляет QR-код к Release. До появления релиза рабочий QR-код
для финальной версии не заявляется.
