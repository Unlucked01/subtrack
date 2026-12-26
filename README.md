# SubTrack

**SubTrack** — локальное Android-приложение для учёта общих AI- и цифровых подписок (Claude, ChatGPT, Gemini и произвольных сервисов). Работает полностью офлайн, без аккаунтов, серверов и телеметрии.

## Возможности

- **Дашборд подписок:** месячная сводка расходов с раздельным суммированием по валютам (`₽`, `$`, `€`), подсчёт активных подписок, ближайший платёж и сортировка по срочности.
- **Детали подписки:** обратный отсчёт до даты оплаты, прогресс-бар текущего цикла, быстрое продление в один тап с отменой через Snackbar («Отменить»), заметка получателя (например, «Егор · СБП») и история платежей.
- **Редактор подписок:** пресеты `Claude`, `ChatGPT`, `Gemini` и свой сервис, помесячный и годовой периоды с сохранением дня привязки (`billingAnchorDay`), гибкие триггеры напоминаний.
- **Локальные push-напоминания:** планирование через `WorkManager` (за 3 дня, за 1 день, в день оплаты) с проверкой актуальности даты оплаты, исключающей «призрачные» уведомления после продления, и переходом по deep link `subtrack://subscription/{id}`.
- **Календарь:** добавление повторяющегося события оплаты в Google Календарь (`ACTION_INSERT`) с автоматическим fallback на системный календарь.
- **Настройки:** выбор темы (Системная / Светлая / Тёмная), общее время напоминаний и быстрый переход к системным настройкам уведомлений.

## Дизайн-система Forma

Интерфейс построен на дизайн-системе **Forma**:

- Светлая и тёмная монохромные темы на токенах Forma (`bg`, `canvas`, `line`, `line2`, `ink`, `ink2`, `muted`, `faint`) и плоская сетка с разделителями `1 dp` без карточек и теней.
- Семантические акценты для статусов оплаты (`ok`, `warn`, `danger`): оплачено (`PAID`), скоро (`DUE_SOON`), сегодня (`DUE_TODAY`) и просрочено (`OVERDUE`).
- Типографика **Manrope** с поддержкой табличных цифр (`tnum`) для сумм и дат.
- Режим edge-to-edge и системный Splash Screen.

## Архитектура

- **UI:** Jetpack Compose + Material 3, Navigation Compose с type-safe маршрутами (`kotlinx.serialization`).
- **Данные:** Room (`SubTrackDatabase`) как единый источник правды (SSOT) с транзакционным продлением и откатом (`renewInTransaction` / `revertRenewal`), DataStore Preferences для настроек.
- **Фоновые задачи:** `WorkManager` (`WorkManagerReminderScheduler`, `SubscriptionReminderWorker`, `ReminderPlanner`).
- **DI:** ручной контейнер зависимостей `AppContainer` в `SubTrackApplication`.
- **Минимум SDK / Цель:** `minSdk 26`, `targetSdk 36`, `compileSdk 36`, Kotlin + JVM 17.

## Сборка и тестирование

```bash
# Unit-тесты (модели, расчёт дат, Room DAO, WorkManager, ViewModels)
./gradlew :app:testDebugUnitTest

# Android Lint
./gradlew :app:lintDebug

# Debug APK
./gradlew :app:assembleDebug

# Release APK с R8 (минификация и сжатие ресурсов)
./gradlew :app:assembleRelease
```

Артефакты сборки сохраняются в:
- `app/build/outputs/apk/debug/SubTrack-1.0-debug.apk`
- `app/build/outputs/apk/release/SubTrack-1.0.apk`

## Демо-данные (только debug-сборка)

Debug-сборка имеет `applicationId = ru.subtrack.app.debug` и включает `DemoDataReceiver`, защищённый разрешением `android.permission.DUMP` (вызвать может только `adb`, сторонние приложения не имеют доступа).

После установки debug-сборки заполните базу демо-набором командой:

```bash
adb shell am broadcast -a ru.subtrack.app.debug.SEED_DEMO -n ru.subtrack.app.debug/ru.subtrack.app.debug.DemoDataReceiver
```

Приёмник отменит текущие напоминания, очистит таблицы, запишет 3 подписки по `2 200 ₽` (получатель `Егор · СБП`) относительно текущей даты и перепланирует уведомления:
1. **Gemini** (`AI Pro`) — просрочена на 1 день (`today - 1`).
2. **Claude** (`Pro`) — оплата через 2 дня (`today + 2`) + 3 исторических платежа по `2 200 ₽` за последние 3 цикла.
3. **ChatGPT** (`Plus`) — оплата через 16 дней (`today + 16`).

## Сборка подписанного `SubTrack-1.0.apk` для друзей

Для распространения релизной сборки без Play Market нужно один раз создать keystore и указать его параметры в `local.properties` (оба файла уже добавлены в `.gitignore`).

### 1. Создайте keystore (один раз)

```bash
keytool -genkeypair -v \
  -keystore release-keystore.jks \
  -alias subtrack \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Сохраните файл `release-keystore.jks` и пароли в надёжном месте — при потере ключа обновления поверх уже установленного APK не установятся.

### 2. Пропишите параметры подписи в `local.properties`

Добавьте в файл `local.properties` в корне проекта (или передайте те же переменные через окружение):

```properties
RELEASE_STORE_FILE=release-keystore.jks
RELEASE_STORE_PASSWORD=ваш_пароль_хранилища
RELEASE_KEY_ALIAS=subtrack
RELEASE_KEY_PASSWORD=ваш_пароль_ключа
```

### 3. Соберите подписанный APK

```bash
./gradlew :app:assembleRelease
```

Готовый подписанный файл появится по пути:
`app/build/outputs/apk/release/SubTrack-1.1.apk`

## Версия для macOS (SwiftUI)

В каталоге `macos/` лежит нативная macOS-версия (macOS 14+, Swift 6, SwiftUI) в той же дизайн-системе Forma:
- Те же польские пресеты (Claude / ChatGPT / Gemini + «Свой»), валюты `₽ / zł / $ / €`, пересчёт в рубли и редактируемые курсы.
- Окно приложения + компактный поповер в меню-баре macOS.
- Родные уведомления macOS (`UNUserNotificationCenter`) и экспорт повторяющегося события в **Apple Календарь** через `.ics` (без запросов доступа к календарю).

Сборка тестов, `SubTrack.app` и образа `SubTrack-1.1-macOS.dmg`:

```bash
./macos/scripts/build-dmg.sh
```

Артефакты:
- `macos/dist/SubTrack.app`
- `macos/dist/SubTrack-1.1-macOS.dmg`

При первом запуске на другом Mac без сертификата Apple Developer ID откройте приложение через **Правый клик → Открыть** (или `xattr -cr /Applications/SubTrack.app`).

## Версия для iOS / iPhone (SwiftUI)

В каталоге `ios/` лежит нативная iOS-версия (iOS 17+, Swift 6, SwiftUI) с общим ядром `macos/Sources/SubTrackCore` в дизайн-системе Forma:
- Те же польские пресеты (Claude / ChatGPT / Gemini + «Свой»), валюты `₽ / zł / $ / €`, пересчёт в рубли и редактируемые курсы.
- Кастомный монохромный календарь и выбор времени Forma (без громоздких системных колёс).
- Локальные push-уведомления iOS (`UNUserNotificationCenter`) и нативный экран добавления повторяющегося события в **Apple Календарь** (`EKEventEditViewController`, без лишних запросов доступа к календарю на iOS 17+).

Сборка `.xcodeproj` (через XcodeGen) и неподписанного `SubTrack-1.1-iOS.ipa`:

```bash
./ios/scripts/build-ipa.sh
```

Артефакт:
- `ios/dist/SubTrack-1.1-iOS.ipa`

Установка на iPhone без App Store: откройте `SubTrack-1.1-iOS.ipa` через **AltStore**, **SideStore**, **Sideloadly** или **TrollStore** (либо соберите напрямую из `ios/SubTrack.xcodeproj` в Xcode на свой iPhone).
