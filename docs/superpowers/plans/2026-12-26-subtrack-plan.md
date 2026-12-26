# SubTrack Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Создать автономное офлайн Android-приложение **SubTrack** на Kotlin (Jetpack Compose, Room SSOT, WorkManager, Google Calendar Intent) в дизайн-системе Forma для учёта оплаченных подписок друзей.

**Architecture:** Одномодульный Android-проект (`:app`) в `/Users/unlucked/subtrack` с архитектурой MVVM + UDF (MVI-стиль): Room является единственным источником правды (SSOT) для подписок и истории продлений, DataStore хранит тему и расписание пушей, а каждый экран разделён на stateful `XRoute` и stateless `XScreen(state, onEvent)` с каналом одноразовых эффектов `Channel<XEffect>`. Внешние системные действия (WorkManager пуши, `CalendarContract` Intent, системные настройки) спрятаны за интерфейсами в `AppContainer` и проверяются JVM-тестами на Robolectric.

**Tech Stack:** Kotlin 2.1.21, Gradle 8.14.2, AGP 8.10.1, KSP 2.1.21-2.0.1, Jetpack Compose BOM 2025.05.01, Material 3, Navigation Compose 2.9.1 (`@Serializable` routes), Room 2.7.1, DataStore Preferences 1.1.7, WorkManager 2.10.5, kotlinx-serialization 1.8.1, Core Splashscreen 1.0.1; тесты: JUnit 4, `kotlinx-coroutines-test`, Robolectric 4.14.1, `work-testing`.

**Spec:** [2026-12-26-subtrack-design.md](file:///Users/unlucked/.gemini/antigravity-cli/brain/07a9e65c-234f-428f-bf20-761963c70023/2026-12-26-subtrack-design.md) (копируется в `docs/superpowers/specs/2026-12-26-subtrack-design.md` в Задаче 1).

## Global Constraints

- Репозиторий: `/Users/unlucked/subtrack`; package / `applicationId`: `ru.subtrack.app` (`debug` с `applicationIdSuffix = ".debug"`).
- `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, JVM 17; локальный SDK берётся из `/Users/unlucked/Library/Android/sdk`.
- Только Android, полностью офлайн, без платежей/СБП/авторизации/OAuth/разрешений календаря/`SCHEDULE_EXACT_ALARM`.
- Все суммы хранятся в `amountMinor: Long` (`> 0`), без `Float`/`Double` и без выдуманной конвертации валют (`RUB`, `USD`, `EUR`).
- Даты циклов (`paidUntil`, `cycleStartDate`) хранятся как `LocalDate` (ISO `YYYY-MM-DD`) + `billingAnchorDay: Int` (`1..31`), чтобы не было сдвига от таймзоны и дрейфа после февраля.
- Дизайн-система Forma: точные HEX-токены из `forma/cabinet/src/styles/prototype.css`, шрифт `Manrope` (`res/font/manrope_variable.ttf`) с `tnum` для чисел, разделители `1 dp`, точки статуса `7 dp`, без теней, цветных аватаров и эмодзи.
- Touch target не менее `48 dp`, `contentDescription` на всех иконках, статус дублируется текстом.
- `DemoDataReceiver` живёт строго в `src/debug/`; `release` собирается с `isMinifyEnabled = true`, `isShrinkResources = true`, R8-правилами и опциональной подписью из `local.properties` / env.
- Все команды проверки (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`) реально выполняются и проходят без ошибок.

## Review Focus

1. **Дрейф конца месяца и високосный год при многократном продлении** (`31 янв → 28 фев → 31 мар`, `29 фев 2024 → 28 фев 2025 → 29 фев 2028`, пропуск 3+ месяцев просрочки без перекрытия `PaymentEvent.periodStart..periodEnd`) — закреплено тестами в **Task 2**.
2. **Смешанные валюты, годовое деление на 12 и ввод дробных сумм через запятую/точку** (`40 $ + 1 500 ₽ / мес`, `≈` при наличии годовой, парсинг `19,99` и `19.99`, отказ на `0` / отрицательных / переполнении) — закреплено тестами в **Task 2** и **Task 7**.
3. **Идемпотентность Undo и ручное изменение даты `paidUntil`** (повторный клик «Отменить» не ломает БД; ручная смена `paidUntil` обновляет `billingAnchorDay`, но не трогает прошлые `PaymentEvent`) — закреплено тестами в **Task 3**.
4. **Призрачные пуши и отказ `POST_NOTIFICATIONS` на API 33+** (Worker молча завершается `Result.success()`, если подписка удалена, флаг выключен или `paidUntil` уже сдвинулся вперёд; отсутствие разрешения не роняет приложение) — закреплено тестами в **Task 4**.
5. **Отсутствие Google Календаря или любого календаря на устройстве** (`com.google.android.calendar` недоступен → фолбэк на системный `ACTION_INSERT`; нет ни одного календаря → `false` и Snackbar без `ActivityNotFoundException`) — закреплено тестами в **Task 5**.

---

## File Structure

Все пути относительно `/Users/unlucked/subtrack`. Сокращения: `K = app/src/main/java/ru/subtrack/app`, `T = app/src/test/java/ru/subtrack/app`.

| Путь | Ответственность |
|---|---|
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradle/wrapper/*` | Корневая конфигурация Gradle 8.14.2 / AGP 8.10.1 / Kotlin 2.1.21 |
| `app/build.gradle.kts`, `app/proguard-rules.pro` | Сборка debug/release, R8 keep rules, опциональная подпись release APK, Room schema export |
| `app/src/main/AndroidManifest.xml`, `app/src/main/res/*` | Манифест (deep link `subtrack://subscription/{id}`, `POST_NOTIFICATIONS`), Splash-тема, `manrope_variable.ttf`, иконка |
| `K/model/Models.kt` | Доменные модели: `ServicePreset`, `CurrencyCode`, `BillingPeriod`, `PaymentStatus`, `ThemeMode`, `AppSettings`, `Subscription`, `PaymentEvent`, `MonthlySummary`, `RenewalCalculation` |
| `K/model/BillingDateCalculator.kt` | Якорный расчёт дат продления (`stepDate`, `calculateRenewal`, `initialCycleStart`) |
| `K/model/SubscriptionStatusCalculator.kt` | Расчёт `daysLeft`, `PaymentStatus`, `cycleProgress`, многовалютной сводки |
| `K/model/Formatting.kt` | Форматирование сумм, парсинг пользовательского ввода суммы, русские склонения дней и дат |
| `K/model/DeepLinks.kt` | Константы и построитель URI `subtrack://subscription/{id}` |
| `K/data/local/{Entities,Daos,Mappers,SubTrackDatabase}.kt` | Room-таблицы `subscriptions` и `payment_events`, DAO, `@Transaction` продления/отката |
| `K/data/repository/{SubscriptionRepository,SettingsRepository}.kt` | SSOT-репозитории поверх Room и DataStore, координация перепланирования пушей |
| `K/notifications/{ReminderPlanner,ReminderScheduler,SubscriptionNotifications,WorkManagerReminderScheduler,SubscriptionReminderWorker}.kt` | Чистое планирование слотов, WorkManager-очередь, проверка актуальности в Worker, `NotificationCompat` |
| `K/intents/SystemIntents.kt` | `ExternalAppLauncher`, `CalendarContract` Intent с фолбэком, открытие настроек уведомлений |
| `K/di/AppContainer.kt` | Ручной граф зависимостей приложения |
| `K/ui/theme/{FormaColors,FormaTypography,SubTrackTheme}.kt` | Палитра Forma light/dark, `Manrope` variable font weights + `tnum`, `SystemBarsAppearance` |
| `K/ui/components/FormaComponents.kt`, `K/ui/common/ObserveAsEvents.kt` | Переиспользуемые компоненты Forma (кнопки, сегмент, чипы, точка статуса, разделитель, поле, тост) и сборщик эффектов |
| `K/MainViewModel.kt`, `K/ui/{dashboard,details,editor,settings}/*ViewModel.kt` | ViewModel каждого экрана (`StateFlow<UiState>`, `onEvent`, `Channel<Effect>`) |
| `K/ui/{dashboard,details,editor,settings}/*Screen.kt`, `K/ui/navigation/{Routes,SubTrackNavHost}.kt`, `K/ui/SubTrackApp.kt`, `K/ui/preview/PreviewData.kt` | `XRoute` + stateless `XScreen` в стиле Forma, навигация и превью |
| `K/MainActivity.kt`, `K/SubTrackApplication.kt` | Splash screen, точка входа, создание канала уведомлений и `rescheduleAll()` |
| `app/src/debug/*` | Debug-only `DemoDataReceiver` с набором Gemini / Claude / ChatGPT из макета |
| `docs/superpowers/{specs,plans}/*`, `README.md` | Спецификация, план и инструкция по сборке/подписи APK для друзей |

---

### Task 1: Project Scaffold, Gradle Toolchain, Forma Assets & Docs

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`, `.gitignore`
- Create: `gradlew`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties` (скопировать из `/Users/unlucked/skyway`)
- Create: `app/build.gradle.kts`, `app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/font/manrope_variable.ttf` (скопировать из `/Users/unlucked/forma/cabinet/src/fonts/Manrope-Variable.ttf`), `app/src/main/res/font/OFL.txt`
- Create: `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`, `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/drawable/ic_stat_subtrack.xml`, `app/src/main/res/mipmap-anydpi/ic_launcher.xml`
- Create: `docs/superpowers/specs/2026-12-26-subtrack-design.md`, `docs/superpowers/plans/2026-12-26-subtrack-plan.md`

**Interfaces:**
- Consumes: Gradle wrapper из `/Users/unlucked/skyway`, шрифт `Manrope-Variable.ttf` из `/Users/unlucked/forma/cabinet/src/fonts/`.
- Produces: Компилируемый Gradle-модуль `:app` (`ru.subtrack.app`, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`), R8-конфиг, шрифт `R.font.manrope_variable`, иконка уведомлений `R.drawable.ic_stat_subtrack`, тема заставки `Theme.SubTrack.Starting`.

- [ ] **Step 1: Инициализировать git-репозиторий `/Users/unlucked/subtrack` и скопировать Gradle wrapper, шрифт Manrope и SDD-документы**

Создать `/Users/unlucked/subtrack`, выполнить `git init`, скопировать `gradlew` + `gradle/wrapper/*` из `/Users/unlucked/skyway`, `Manrope-Variable.ttf` + `OFL.txt` из `/Users/unlucked/forma/cabinet/src/fonts/`, положить спецификацию и план в `docs/superpowers/`, создать `.gitignore` (исключающий `local.properties`, `*.jks`, `*.keystore`, `.gradle/`, `build/`, `.idea/`).

- [ ] **Step 2: Создать корневые `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties` и `app/build.gradle.kts`**

Зафиксировать версии плагинов и зависимостей точно из Tech Stack (AGP `8.10.1`, Kotlin `2.1.21`, KSP `2.1.21-2.0.1`, Compose BOM `2025.05.01`, Room `2.7.1`, WorkManager `2.10.5`, DataStore `1.1.7`, Navigation Compose `2.9.1`, `kotlinx-serialization-json:1.8.1`, `core-splashscreen:1.0.1`, Robolectric `4.14.1`). В `app/build.gradle.kts` настроить:
- `debug { applicationIdSuffix = ".debug" }`
- `release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }`
- опциональный `signingConfigs.create("release")`, читающий `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` из `local.properties` или env; назначать его `buildTypes.release` только если все 4 значения непустые и файл существует.
- `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` и `testOptions { unitTests.isIncludeAndroidResources = true }`.

- [ ] **Step 3: Написать `app/proguard-rules.pro`, `AndroidManifest.xml` и минимальные ресурсы (`themes.xml`, `strings.xml`, `ic_launcher`, `ic_stat_subtrack`)**

В `proguard-rules.pro` добавить keep-правила для `ru.subtrack.app.notifications.SubscriptionReminderWorker` (конструктор `(Context, WorkerParameters)`), всех `@kotlinx.serialization.Serializable` маршрутов в `ru.subtrack.app.ui.navigation.**` и companion-сериализаторов. В `AndroidManifest.xml` объявить `POST_NOTIFICATIONS`, `android:allowBackup="false"`, `android:enableOnBackInvokedCallback="true"`, `MainActivity` с `intent-filter` для `subtrack://subscription`.

- [ ] **Step 4: Проверить сборку пустого каркаса**

Run: `cd /Users/unlucked/subtrack && ./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: `BUILD SUCCESSFUL` (компиляция ресурсов, шрифта и Gradle-графа проходит без ошибок).

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "chore: scaffold SubTrack Android project with Forma font and SDD docs"
```

---

### Task 2: Domain Models, Presets, Billing Anchor Math, Status Calculator & Formatting

**Files:**
- Create: `K/model/Models.kt`
- Create: `K/model/BillingDateCalculator.kt`
- Create: `K/model/SubscriptionStatusCalculator.kt`
- Create: `K/model/Formatting.kt`
- Create: `K/model/DeepLinks.kt`
- Test: `T/model/BillingDateCalculatorTest.kt`
- Test: `T/model/SubscriptionStatusCalculatorTest.kt`
- Test: `T/model/FormattingTest.kt`

**Interfaces:**
- Consumes: JDK `java.time.LocalDate`, `java.time.YearMonth`, `java.time.temporal.ChronoUnit`.
- Produces:
  - `enum class ServicePreset(val defaultName: String, val defaultPlan: String, val defaultAmountMinor: Long?, val defaultCurrency: CurrencyCode)` (`CLAUDE`, `CHATGPT`, `GEMINI`, `CUSTOM`)
  - `enum class CurrencyCode(val symbol: String, val displayOrder: Int)` (`RUB`, `USD`, `EUR`)
  - `enum class BillingPeriod(val rruleFreq: String)` (`MONTHLY`, `YEARLY`)
  - `enum class PaymentStatus { OVERDUE, DUE_TODAY, DUE_SOON, PAID }`
  - `enum class ThemeMode { SYSTEM, LIGHT, DARK }`
  - `data class AppSettings(val themeMode: ThemeMode = ThemeMode.SYSTEM, val reminderHour: Int = 10, val reminderMinute: Int = 0, val notificationPermissionRequested: Boolean = false)`
  - `data class Subscription(val id: String, val preset: ServicePreset, val name: String, val planName: String, val amountMinor: Long, val currency: CurrencyCode, val billingPeriod: BillingPeriod, val cycleStartDate: LocalDate, val paidUntil: LocalDate, val billingAnchorDay: Int, val recipientNote: String, val remind3Days: Boolean, val remind1Day: Boolean, val remindOnDueDate: Boolean, val createdAtEpochMillis: Long)`
  - `data class PaymentEvent(val id: String, val subscriptionId: String, val paidAtEpochMillis: Long, val amountMinor: Long, val currency: CurrencyCode, val periodStart: LocalDate, val periodEnd: LocalDate)`
  - `data class RenewalCalculation(val newCycleStart: LocalDate, val newPaidUntil: LocalDate, val periodsAdvanced: Int)`
  - `data class SubscriptionSnapshot(val daysLeft: Long, val status: PaymentStatus, val progress: Float)`
  - `data class CurrencyTotal(val currency: CurrencyCode, val monthlyAmountMinor: Long)`
  - `data class MonthlySummary(val totals: List<CurrencyTotal>, val hasApproximateYearly: Boolean)`
  - `object BillingDateCalculator`: `stepDate(base: LocalDate, steps: Int, period: BillingPeriod, anchorDay: Int): LocalDate`, `calculateRenewal(paidUntil: LocalDate, period: BillingPeriod, anchorDay: Int, today: LocalDate): RenewalCalculation`, `initialCycleStart(paidUntil: LocalDate, period: BillingPeriod, today: LocalDate): LocalDate`
  - `object SubscriptionStatusCalculator`: `snapshot(subscription: Subscription, today: LocalDate): SubscriptionSnapshot`, `monthlySummary(subscriptions: List<Subscription>): MonthlySummary`
  - `object Formatting`: `formatMoney(amountMinor: Long, currency: CurrencyCode): String`, `parseAmountToMinor(input: String): Long?`, `formatMonthlySummary(summary: MonthlySummary): String`, `formatDaysPlural(days: Long): String`, `formatShortDate(date: LocalDate, currentYear: Int): String`, `formatFullDate(date: LocalDate): String`, `formatStatusRow(daysLeft: Long, status: PaymentStatus): String`, `formatCountdownHeadline(daysLeft: Long, status: PaymentStatus): String`, `formatReminderSummary(remind3Days: Boolean, remind1Day: Boolean, remindOnDueDate: Boolean): String`, `formatTime(hour: Int, minute: Int): String`
  - `object DeepLinks`: `const val SCHEME = "subtrack"`, `fun subscriptionUri(subscriptionId: String): String`

- [ ] **Step 1: Написать падающие тесты `BillingDateCalculatorTest`, `SubscriptionStatusCalculatorTest`, `FormattingTest`**

В `BillingDateCalculatorTest` (включая **Review Focus #1**):
```kotlin
@Test fun monthlyAnchor31DoesNotDriftAfterFebruary() {
    val feb = BillingDateCalculator.stepDate(LocalDate.of(2026, 1, 31), 1, BillingPeriod.MONTHLY, 31)
    assertEquals(LocalDate.of(2026, 2, 28), feb)
    val mar = BillingDateCalculator.stepDate(feb, 1, BillingPeriod.MONTHLY, 31)
    assertEquals(LocalDate.of(2026, 3, 31), mar)
}

@Test fun yearlyLeapDayReturnsToFeb29InNextLeapYear() {
    val y2025 = BillingDateCalculator.stepDate(LocalDate.of(2024, 2, 29), 1, BillingPeriod.YEARLY, 29)
    assertEquals(LocalDate.of(2025, 2, 28), y2025)
    val y2028 = BillingDateCalculator.stepDate(y2025, 3, BillingPeriod.YEARLY, 29)
    assertEquals(LocalDate.of(2028, 2, 29), y2028)
}

@Test fun overdueByMultipleMonthsJumpsPastTodayWithoutOverlap() {
    val calc = BillingDateCalculator.calculateRenewal(
        paidUntil = LocalDate.of(2026, 9, 30),
        period = BillingPeriod.MONTHLY,
        anchorDay = 31,
        today = LocalDate.of(2026, 12, 26),
    )
    assertEquals(LocalDate.of(2026, 11, 30), calc.newCycleStart)
    assertEquals(LocalDate.of(2026, 12, 31), calc.newPaidUntil)
    assertEquals(3, calc.periodsAdvanced)
}
```
Также тесты на продление в срок (`k == 1`, `newCycleStart == paidUntil`) и `initialCycleStart`.

В `SubscriptionStatusCalculatorTest` и `FormattingTest` (включая **Review Focus #2**):
```kotlin
@Test fun statusBoundariesAndProgress() {
    // daysLeft = -1 -> OVERDUE (1.0f), 0 -> DUE_TODAY (1.0f), 1..3 -> DUE_SOON, 4+ -> PAID
}

@Test fun mixedCurrencyAndYearlyMonthlySummary() {
    // 20$ monthly + 20$ monthly + 12000₽ yearly -> "1 000 ₽ + 40 $ / мес" with "≈"
    val formatted = Formatting.formatMonthlySummary(summary)
    assertEquals("≈ 1\u00A0000 ₽ + 40 $ / мес", formatted)
}

@Test fun parseAmountAcceptsDotAndCommaRejectsInvalid() {
    assertEquals(2000L, Formatting.parseAmountToMinor("20"))
    assertEquals(1999L, Formatting.parseAmountToMinor("19,99"))
    assertEquals(1999L, Formatting.parseAmountToMinor("19.99"))
    assertEquals(150050L, Formatting.parseAmountToMinor("1 500,5"))
    assertNull(Formatting.parseAmountToMinor("0"))
    assertNull(Formatting.parseAmountToMinor("-5"))
    assertNull(Formatting.parseAmountToMinor("19.999"))
    assertNull(Formatting.parseAmountToMinor("99999999999999999"))
}
```
Также проверить склонения: `1 день`, `2 дня`, `5 дней`, `11 дней`, `21 день`.

- [ ] **Step 2: Запустить тесты и убедиться, что они не компилируются / падают**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.model.*"`
Expected: FAIL (классы модели ещё не созданы).

- [ ] **Step 3: Реализовать `Models.kt`, `BillingDateCalculator.kt`, `SubscriptionStatusCalculator.kt`, `Formatting.kt`, `DeepLinks.kt`**

Точно по спецификации §4.1–4.5: целочисленное округление годовых `(amountMinor + 6) / 12`, `Locale("ru")`, неразрывный пробел `\u00A0` в разрядах, парсинг суммы через `BigDecimal` или строковую валидацию без `Double` с лимитом `<= 100_000_000_00L`.

- [ ] **Step 4: Запустить тесты и убедиться, что все проходят**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.model.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/model app/src/test/java/ru/subtrack/app/model
git commit -m "feat: add subscription domain models, anchor billing math, and formatting"
```

---

### Task 3: Room Database (SSOT), Repositories & DataStore Settings

**Files:**
- Create: `K/data/local/Entities.kt`
- Create: `K/data/local/Daos.kt`
- Create: `K/data/local/Mappers.kt`
- Create: `K/data/local/SubTrackDatabase.kt`
- Create: `K/data/repository/SubscriptionRepository.kt`
- Create: `K/data/repository/SettingsRepository.kt`
- Test: `T/data/SubscriptionRepositoryTest.kt`
- Test: `T/data/SettingsRepositoryTest.kt`

**Interfaces:**
- Consumes: модели из Task 2; интерфейс `ReminderScheduler` (объявить минимальный интерфейс `interface ReminderScheduler { fun schedule(subscription: Subscription, hour: Int, minute: Int); fun cancel(subscriptionId: String); suspend fun rescheduleAll(subscriptions: List<Subscription>, hour: Int, minute: Int) }` в `K/notifications/ReminderScheduler.kt` уже в этой задаче, чтобы репозиторий мог вызывать его через DI).
- Produces:
  - `data class RenewalReceipt(val subscriptionId: String, val paymentEventId: String, val previousCycleStart: LocalDate, val previousPaidUntil: LocalDate, val newPaidUntil: LocalDate)`
  - `data class SaveSubscriptionResult(val subscription: Subscription, val isFirstSubscription: Boolean)`
  - `interface SubscriptionRepository`:
    - `fun observeAll(): Flow<List<Subscription>>`
    - `fun observeById(id: String): Flow<Subscription?>`
    - `fun observePayments(subscriptionId: String): Flow<List<PaymentEvent>>`
    - `suspend fun getAll(): List<Subscription>`
    - `suspend fun getById(id: String): Subscription?`
    - `suspend fun save(subscription: Subscription): SaveSubscriptionResult`
    - `suspend fun delete(subscriptionId: String)`
    - `suspend fun renew(subscriptionId: String): RenewalReceipt?`
    - `suspend fun undoRenewal(receipt: RenewalReceipt): Boolean`
  - `interface SettingsRepository`:
    - `val settings: Flow<AppSettings>`
    - `suspend fun getCurrent(): AppSettings`
    - `suspend fun setThemeMode(mode: ThemeMode)`
    - `suspend fun setReminderTime(hour: Int, minute: Int)`
    - `suspend fun markNotificationPermissionRequested()`

- [ ] **Step 1: Написать падающие Robolectric-тесты `SubscriptionRepositoryTest` и `SettingsRepositoryTest`**

Покрыть:
- сортировка `observeAll()` по `paidUntil ASC, name ASC`;
- `save()` возвращает `isFirstSubscription = true` только для первой записи, планирует пуши;
- каскадное удаление `PaymentEvent` при `delete(id)` и отмена пушей;
- `renew(id)` атомарно обновляет `paidUntil`/`cycleStartDate`, сохраняет `billingAnchorDay`, создаёт `PaymentEvent`, перепланирует пуши;
- **Review Focus #3:** `undoRenewal(receipt)` возвращает старые даты, удаляет созданный `PaymentEvent`, перепланирует пуши обратно; повторный вызов `undoRenewal(receipt)` возвращает `false` и ничего не портит; ручное редактирование `paidUntil` через `save()` обновляет `billingAnchorDay`, не затрагивая историю `PaymentEvent`.
- `SettingsRepositoryTest`: дефолты (`SYSTEM`, `10:00`, `false`), запись и чтение всех полей.

- [ ] **Step 2: Запустить тесты и убедиться, что они падают**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.data.*"`
Expected: FAIL.

- [ ] **Step 3: Реализовать Room-слой (`Entities`, `Daos`, `Mappers`, `SubTrackDatabase`), `ReminderScheduler` интерфейс, `RoomSubscriptionRepository` и `DataStoreSettingsRepository`**

Важно:
- В `SubscriptionDao` использовать `@Transaction` для `applyRenewal` и `revertRenewal` (`deletePaymentEventById(id): Int` возвращает число удалённых строк — если `0`, `revertRenewal` ничего не перезаписывает, что делает Undo идемпотентным).
- В `SubscriptionEntity` хранить даты строками ISO `YYYY-MM-DD`, чтобы SQL `ORDER BY paidUntil ASC, name COLLATE NOCASE ASC` работал нативно и точно.
- Экспортировать схему Room в `app/schemas/ru.subtrack.app.data.local.SubTrackDatabase/1.json`.

- [ ] **Step 4: Запустить тесты и убедиться, что все проходят**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.data.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/data app/src/main/java/ru/subtrack/app/notifications/ReminderScheduler.kt app/schemas app/src/test/java/ru/subtrack/app/data
git commit -m "feat: add Room SSOT database, transactional renewal/undo, and DataStore settings"
```

---

### Task 4: Push Reminders Planner, WorkManager Scheduler & Notification Displayer

**Files:**
- Create: `K/notifications/ReminderPlanner.kt`
- Create: `K/notifications/SubscriptionNotifications.kt`
- Create: `K/notifications/WorkManagerReminderScheduler.kt`
- Create: `K/notifications/SubscriptionReminderWorker.kt`
- Test: `T/notifications/ReminderPlannerTest.kt`
- Test: `T/notifications/WorkManagerReminderSchedulerTest.kt`
- Test: `T/notifications/SubscriptionReminderWorkerTest.kt`

**Interfaces:**
- Consumes: `Subscription`, `Formatting`, `DeepLinks` (Task 2), `SubscriptionRepository` (Task 3).
- Produces:
  - `data class PlannedReminder(val offsetDays: Int, val triggerAt: Instant, val expectedPaidUntil: LocalDate)`
  - `object ReminderPlanner`: `plan(subscription: Subscription, hour: Int, minute: Int, zoneId: ZoneId, now: Instant): List<PlannedReminder>`, `shouldRequestNotificationPermission(isFirstSubscription: Boolean, hasAnyReminderEnabled: Boolean, alreadyRequested: Boolean, alreadyGranted: Boolean, sdkInt: Int): Boolean`
  - `interface SubscriptionNotificationDisplayer`: `fun createChannels()`, `fun showReminder(subscription: Subscription, offsetDays: Int): Boolean`, `fun showTestNotification(): Boolean`, `fun cancel(subscriptionId: String)`, `fun hasPermission(): Boolean`
  - `class AndroidSubscriptionNotificationDisplayer(context: Context) : SubscriptionNotificationDisplayer`
  - `class WorkManagerReminderScheduler(context: Context, notifications: SubscriptionNotificationDisplayer, zoneId: () -> ZoneId, now: () -> Instant) : ReminderScheduler`
  - `class SubscriptionReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker` (читает зависимости через `(applicationContext as SubTrackAppProvider).container` или тестовый хук `companion object` / `WorkerFactory` для чистых тестов).

- [ ] **Step 1: Написать падающие тесты `ReminderPlannerTest`, `WorkManagerReminderSchedulerTest`, `SubscriptionReminderWorkerTest`**

Покрыть:
- `ReminderPlannerTest`: все 3 смещения (`3`, `1`, `0`), выборочные флаги, пропуск слотов в прошлом, правило «в день оплаты после `10:00` не планировать мгновенный пуш», переход на летнее/зимнее время, правило `shouldRequestNotificationPermission` для API 32 и API 33+.
- `WorkManagerReminderSchedulerTest` (`WorkManagerTestInitHelper`): `schedule()` ставит уникальные работы с тегом `sub-reminder-<id>` и правильными `inputData`; `cancel(id)` отменяет все работы по тегу и уведомления; `rescheduleAll()` перепланирует всё.
- `SubscriptionReminderWorkerTest` (**Review Focus #4**):
  - подписка актуальна → вызывает `showReminder(sub, offsetDays)` и возвращает `Result.success()`;
  - подписка удалена из Room → НЕ вызывает `showReminder`, возвращает `Result.success()`;
  - `sub.paidUntil != expectedPaidUntil` (уже продлена) → НЕ вызывает `showReminder`;
  - нужный флаг `remind3Days/1Day/OnDueDate` выключен → НЕ вызывает `showReminder`;
  - на API 33+ без `POST_NOTIFICATIONS` `AndroidSubscriptionNotificationDisplayer.showReminder` возвращает `false` и не бросает `SecurityException`.

- [ ] **Step 2: Запустить тесты и убедиться, что они падают**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.notifications.*"`
Expected: FAIL.

- [ ] **Step 3: Реализовать `ReminderPlanner`, `SubscriptionNotifications`, `WorkManagerReminderScheduler`, `SubscriptionReminderWorker`**

Точно по §6.1: канал `subscription_reminders`, тексты «Через 3 дня оплата … / Завтра оплата … / Сегодня оплата …», `PendingIntent` на `DeepLinks.subscriptionUri(subscription.id)` с `FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT`. Использовать `ListenableWorker` + `TestListenableWorkerBuilder` с `WorkerFactory` (или конструктор с дефолтным резолвером из `Application`) для чистых тестов без глобальных синглтонов.

- [ ] **Step 4: Запустить тесты и убедиться, что все проходят**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.notifications.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/notifications app/src/test/java/ru/subtrack/app/notifications
git commit -m "feat: add WorkManager push reminder scheduler and ghost-push-safe worker"
```

---

### Task 5: Google Calendar Intent & System Settings Launcher

**Files:**
- Create: `K/intents/SystemIntents.kt`
- Test: `T/intents/SystemIntentsTest.kt`

**Interfaces:**
- Consumes: `Subscription`, `AppSettings`, `Formatting` (Task 2).
- Produces:
  - `interface ExternalAppLauncher`: `fun addToCalendar(subscription: Subscription, reminderHour: Int, reminderMinute: Int): Boolean`, `fun openNotificationSettings(): Boolean`
  - `class AndroidExternalAppLauncher(context: Context) : ExternalAppLauncher`
  - `object SystemIntents`: `const val GOOGLE_CALENDAR_PACKAGE = "com.google.android.calendar"`, `fun calendarInsertIntent(subscription: Subscription, reminderHour: Int, reminderMinute: Int, zoneId: ZoneId = ZoneId.systemDefault()): Intent`, `fun addToCalendar(context: Context, subscription: Subscription, reminderHour: Int, reminderMinute: Int, zoneId: ZoneId = ZoneId.systemDefault()): Boolean`, `fun openNotificationSettings(context: Context): Boolean`

- [ ] **Step 1: Написать падающие Robolectric-тесты `SystemIntentsTest`**

Покрыть:
- `calendarInsertIntent` заполняет `ACTION_INSERT`, `CalendarContract.Events.CONTENT_URI`, `TITLE` («Оплатить Claude Pro — 2 200 ₽»), `DESCRIPTION` (с `recipientNote` и без него), `EXTRA_EVENT_BEGIN_TIME`, `EXTRA_EVENT_END_TIME == begin + 30 min`, `EVENT_TIMEZONE`, `RRULE` (`FREQ=MONTHLY` / `FREQ=YEARLY`);
- **Review Focus #5:** `addToCalendar` сначала запускает Intent с `package = com.google.android.calendar`; если `ActivityNotFoundException` — повторяет с `package = null` и возвращает `true`; если нет ни одного календаря — возвращает `false` без исключения.

- [ ] **Step 2: Запустить тесты и убедиться, что они падают**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.intents.*"`
Expected: FAIL.

- [ ] **Step 3: Реализовать `SystemIntents.kt`**

В `openNotificationSettings(context)` использовать `Settings.ACTION_APP_NOTIFICATION_SETTINGS` с `EXTRA_APP_PACKAGE` и фолбэком на `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.

- [ ] **Step 4: Запустить тесты и убедиться, что все проходят**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.intents.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/intents app/src/test/java/ru/subtrack/app/intents
git commit -m "feat: add Google Calendar ACTION_INSERT intent with system fallback"
```

---

### Task 6: Forma Design System Theme & Reusable Compose Components

**Files:**
- Create: `K/ui/theme/FormaColors.kt`
- Create: `K/ui/theme/FormaTypography.kt`
- Create: `K/ui/theme/SubTrackTheme.kt`
- Create: `K/ui/components/FormaComponents.kt`
- Create: `K/ui/common/ObserveAsEvents.kt`

**Interfaces:**
- Consumes: `ThemeMode`, `PaymentStatus` (Task 2), `R.font.manrope_variable` (Task 1).
- Produces:
  - `data class FormaColors(val bg: Color, val canvas: Color, val hover: Color, val line: Color, val line2: Color, val ink: Color, val ink2: Color, val muted: Color, val faint: Color, val accent: Color, val ok: Color, val warn: Color, val danger: Color, val inverse: Color, val toastAction: Color)`
  - `val LocalFormaColors: ProvidableCompositionLocal<FormaColors>`
  - `@Composable fun SubTrackTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit)`
  - `val ManropeFontFamily: FontFamily`, `val TabularTextStyle: TextStyle`
  - Компоненты в `FormaComponents.kt`:
    - `FormaPrimaryButton(text, onClick, modifier, enabled, leadingIcon)` — solid `ink`, `inverse` text, `44.dp` (или compact `34.dp`), без тени, touch target ≥ `48.dp`.
    - `FormaSecondaryButton(text, onClick, modifier, enabled, leadingIcon)` — `bg`, `1.dp` border `line2`.
    - `FormaSegmentedControl<T>(options, selected, label, onSelect, modifier)` — `canvas` трек `10.dp`, активный сегмент `bg`.
    - `FormaToggleChip(label, selected, onClick, modifier)` — `canvas` неактивный, `bg` + `1.5.dp` `ink` активный.
    - `FormaStatusDot(status: PaymentStatus, text: String, modifier)` — `7.dp` кружок (`ok`/`warn`/`danger`) + `ink2` текст.
    - `FormaDivider(modifier)` — `1.dp` `line`.
    - `FormaTextField(label, value, onValueChange, placeholder, errorText, keyboardOptions, singleLine, modifier)` — `1.dp` `line2`, фокус `1.5.dp` `accent`, ошибка в стиле Forma (круг `!` + жирный текст).
    - `FormaSnackbarHost(hostState, modifier)` — тёмная плашка `ink` + `inverse` + `toastAction` кнопка.
  - `@Composable fun <T> ObserveAsEvents(flow: Flow<T>, onEvent: (T) -> Unit)` (как в `skyway`: `LaunchedEffect` + `repeatOnLifecycle(STARTED)` + `Dispatchers.Main.immediate`).

- [ ] **Step 1: Реализовать `FormaColors.kt`, `FormaTypography.kt`, `SubTrackTheme.kt`**

Перенести все HEX-цвета дословно из §7 спецификации. В `FormaTypography.kt` подключить `R.font.manrope_variable` с `FontVariation.Settings(FontVariation.weight(400/500/600/700))`. В `SubTrackTheme.kt` добавить `SideEffect` для `WindowCompat.getInsetsController` (светлые/тёмные иконки статус-бара и нав-бара).

- [ ] **Step 2: Реализовать `FormaComponents.kt` и `ObserveAsEvents.kt`**

Обеспечить `minHeight = 48.dp` или достаточный touch target у всех интерактивных элементов и слот-API (`leadingIcon: (@Composable () -> Unit)? = null`, `content: @Composable () -> Unit`).

- [ ] **Step 3: Проверить компиляцию и lint Compose-компонентов**

Run: `./gradlew :app:compileDebugKotlin :app:lintDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/ui/theme app/src/main/java/ru/subtrack/app/ui/components app/src/main/java/ru/subtrack/app/ui/common
git commit -m "feat: add Forma design system theme, Manrope typography, and core components"
```

---

### Task 7: ViewModels for All 4 Screens, MainViewModel & AppContainer

**Files:**
- Create: `K/di/AppContainer.kt`
- Create: `K/MainViewModel.kt`
- Create: `K/ui/dashboard/DashboardViewModel.kt`
- Create: `K/ui/details/SubscriptionDetailsViewModel.kt`
- Create: `K/ui/editor/SubscriptionEditorViewModel.kt`
- Create: `K/ui/settings/SettingsViewModel.kt`
- Test: `T/ui/FakeDependencies.kt`
- Test: `T/ui/DashboardViewModelTest.kt`
- Test: `T/ui/SubscriptionDetailsViewModelTest.kt`
- Test: `T/ui/SubscriptionEditorViewModelTest.kt`
- Test: `T/ui/SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: `SubscriptionRepository`, `SettingsRepository` (Task 3), `ReminderScheduler`, `SubscriptionNotificationDisplayer` (Task 4), `ExternalAppLauncher` (Task 5), доменные калькуляторы (Task 2).
- Produces:
  - `DashboardUiState` (`Loading | Empty | Content(items: List<DashboardItem>, monthlySummaryText: String, activeCountText: String, nearestLabel: String)`), `DashboardEvent`, `DashboardEffect`
  - `SubscriptionDetailsUiState` (`Loading | NotFound | Content(subscription, headline, statusText, status, progress, renewButtonLabel, recipientNote, reminderSummary, paymentsCount, payments)`), `SubscriptionDetailsEvent`, `SubscriptionDetailsEffect` (`NavigateBack`, `NavigateToEdit(id)`, `OpenCalendar(subscription, hour, minute)`, `ShowRenewalUndo(message, receipt)`, `ShowMessage(text)`)
  - `SubscriptionEditorUiState` (поля формы + ошибки валидации + `isEditing`, `showDeleteConfirm`), `SubscriptionEditorEvent`, `SubscriptionEditorEffect` (`NavigateBack`, `Saved(subscription, shouldRequestNotificationPermission)`, `Deleted`)
  - `SettingsUiState` (`themeMode`, `reminderHour`, `reminderMinute`, `notificationsEnabled`, `showTimePicker`), `SettingsEvent`, `SettingsEffect` (`RequestNotificationPermission`, `OpenNotificationSettings`, `ShowMessage(text)`, `NavigateBack`)
  - `MainUiState` (`Loading | Ready(themeMode: ThemeMode)`)
  - `AppContainer` с фабриками ViewModel (`viewModelFactory`).

- [ ] **Step 1: Написать `FakeDependencies.kt` и падающие тесты всех 4 ViewModel**

Покрыть:
- `DashboardViewModelTest`: пустой список → `Empty`; 3 подписки по `2 200 ₽` (Gemini overdue, Claude 2д, ChatGPT 16д) → правильный порядок, `monthlySummaryText = "6\u00A0600 ₽ / мес"`, `nearestLabel = "Gemini · 25 дек"`.
- `SubscriptionDetailsViewModelTest`: тап «Оплатил» → вызывает `renew`, шлёт `ShowRenewalUndo`; `UndoRenewal(receipt)` → откатывает; тап «В Google Календарь» → шлёт `OpenCalendar`; несуществующий `id` → `NotFound`.
- `SubscriptionEditorViewModelTest` (включая **Review Focus #2**):
  - дефолт при создании (`CLAUDE`): сумма `2200`, валюта `RUB`; переключение пресета `CLAUDE → CHATGPT → GEMINI` подставляет дефолты (`2 200 ₽`), если пользователь не правил сумму вручную; если правил — сохраняет введённую сумму;
  - `CUSTOM` с пустым именем или `amount = "0"` / `"-5"` даёт валидационную ошибку и не пишет в репозиторий;
  - `amount = "19,99"` сохраняется как `1999L`;
  - первая подписка с включёнными пушами → `Saved(sub, shouldRequestNotificationPermission = true)`; вторая → `false`;
  - при редактировании изменение `paidUntil` обновляет `billingAnchorDay`, удаление шлёт `Deleted`.
- `SettingsViewModelTest`: смена `reminderTime` сохраняет в `SettingsRepository` и вызывает `reminderScheduler.rescheduleAll(...)`; тап «Тест» с разрешением вызывает `showTestNotification()`, без разрешения шлёт `RequestNotificationPermission` или `OpenNotificationSettings`.

- [ ] **Step 2: Запустить тесты и убедиться, что они падают**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.ui.*"`
Expected: FAIL.

- [ ] **Step 3: Реализовать `AppContainer`, `MainViewModel` и все 4 ViewModel**

Все ViewModel используют `StateFlow` (`stateIn(WhileSubscribed(5_000))` или `MutableStateFlow`), единый вход `onEvent(Event)` и `Channel<Effect>(Channel.BUFFERED)` → `receiveAsFlow()`.

- [ ] **Step 4: Запустить тесты и убедиться, что все проходят**

Run: `./gradlew :app:testDebugUnitTest --tests "ru.subtrack.app.ui.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/di app/src/main/java/ru/subtrack/app/MainViewModel.kt app/src/main/java/ru/subtrack/app/ui/*/*ViewModel.kt app/src/test/java/ru/subtrack/app/ui
git commit -m "feat: implement ViewModels, AppContainer DI, and unit tests"
```

---

### Task 8: Compose Screens, Type-Safe Navigation, Deep Links & MainActivity

**Files:**
- Create: `K/ui/dashboard/DashboardScreen.kt`
- Create: `K/ui/details/SubscriptionDetailsScreen.kt`
- Create: `K/ui/editor/SubscriptionEditorScreen.kt`
- Create: `K/ui/settings/SettingsScreen.kt`
- Create: `K/ui/navigation/Routes.kt`
- Create: `K/ui/navigation/SubTrackNavHost.kt`
- Create: `K/ui/SubTrackApp.kt`
- Create: `K/ui/preview/PreviewData.kt`
- Create: `K/MainActivity.kt`
- Create: `K/SubTrackApplication.kt`

**Interfaces:**
- Consumes: все ViewModel и `AppContainer` (Task 7), Forma theme/components (Task 6), `ExternalAppLauncher` (Task 5).
- Produces:
  - `@Serializable` маршруты в `Routes.kt`: `Dashboard`, `SubscriptionDetails(subscriptionId: String)`, `SubscriptionEditor(subscriptionId: String? = null)`, `Settings` (без конфликта имён с composable-функциями `XRoute`).
  - Полностью собранное приложение, запускающееся через `SubTrackApplication` + `MainActivity`.

- [ ] **Step 1: Реализовать 4 экрана (`XRoute` + stateless `XScreen`) строго по утверждённому макету v3 Forma**

Проверить соответствие макету v3 на каждом экране:
- `DashboardScreen`: заголовок `Подписки` + количество активных, справа иконка настроек + кнопка `+ Новая`; одна полоса сводки между `FormaDivider`; 2-строчные записи (`Сервис Тариф` + `Сумма`, `• Статус` + `до дата`) без кнопок и прогресс-баров внутри строк; пустое состояние.
- `SubscriptionDetailsScreen`: `← Подписки` + `Изменить`; заголовок, крупный отсчёт (`40.sp`, Medium, `tnum`), строка со статусной точкой и одна полоса прогресса `2.dp`; кнопки `Оплатил · продлить до …` и `В Google Календарь`; 3 строки ключ–значение + `ModalBottomSheet` истории оплат; Snackbar с действием «Отменить».
- `SubscriptionEditorScreen`: `Отмена` (и `Удалить` при редактировании с `AlertDialog`), сегмент `Claude / ChatGPT / Gemini / Своя` (поля названия/тарифа раскрыты при `Своя` или редактировании), `Сумма` + сегмент `₽ / $ / €`, сегмент `Месяц / Год` + дата `Оплачено до` (`DatePickerDialog`), `Кому переводить`, чипы `За 3 дня / За 1 день / В день`, одна кнопка `Сохранить`.
- `SettingsScreen`: `← Подписки`, `Настройки`, 3 строки (Тема, Время пушей с `TimePickerDialog`, Уведомления со статусом и кнопкой `Тест`).

- [ ] **Step 2: Реализовать `Routes.kt`, `SubTrackNavHost.kt`, `SubTrackApp.kt`, `PreviewData.kt`, `MainActivity.kt`, `SubTrackApplication.kt`**

В `SubTrackApp.kt`:
- Подключить `rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission())` для `POST_NOTIFICATIONS`.
- Обработать результат сохранения из `SubscriptionEditor`: при создании новой подписки на `Dashboard` показать Forma Snackbar «Подписка сохранена» с кнопкой «В календарь», запускающей `externalAppLauncher.addToCalendar(...)` (если вернуло `false` — показать «Не найдено приложение календаря»).
- В `SubTrackNavHost.kt` подключить `navDeepLink<SubscriptionDetailsRoute> { uriPattern = "subtrack://subscription/{subscriptionId}" }`.
- В `MainActivity.kt` подключить `installSplashScreen().setKeepOnScreenCondition { mainState is MainUiState.Loading }` и `enableEdgeToEdge()`.
- В `SubTrackApplication.kt` создать канал уведомлений и запустить в `applicationScope` `rescheduleAll()` для всех подписок.

- [ ] **Step 3: Добавить светлые и тёмные `@Preview` для всех 4 экранов и проверить сборку**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`, 0 lint errors.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/ru/subtrack/app/ui app/src/main/java/ru/subtrack/app/MainActivity.kt app/src/main/java/ru/subtrack/app/SubTrackApplication.kt
git commit -m "feat: implement Forma UI screens, navigation, deep links, and splash screen"
```

---

### Task 9: Debug Demo Data Receiver, Release Build (R8) Verification & README

**Files:**
- Create: `app/src/debug/AndroidManifest.xml`
- Create: `app/src/debug/java/ru/subtrack/app/debug/DemoDataReceiver.kt`
- Create: `README.md`
- Modify: `app/proguard-rules.pro` (если R8 выявит дополнительные предупреждения)

**Interfaces:**
- Consumes: `SubTrackDatabase`, `AppContainer` (Task 3, Task 7).
- Produces:
  - Broadcast action `ru.subtrack.app.debug.SEED_DEMO` (защищён `android.permission.DUMP`, только в debug), заполняющий БД ровно тем набором, что на макете v3 (Gemini просрочена на 1 день, Claude через 2 дня + 3 прошлых платежа, ChatGPT через 16 дней).
  - Проверенные `app-debug.apk` и `app-release-unsigned.apk` (с R8) + `README.md` с командой создания keystore и сборки подписанного APK для друзей.

- [ ] **Step 1: Создать `app/src/debug/AndroidManifest.xml` и `DemoDataReceiver.kt`**

Засевает 3 подписки по `2 200 ₽` относительно `LocalDate.now()` (`-1 день` Gemini AI Pro, `+2 дня` Claude Pro с 3 записями истории по `2 200 ₽`, `+16 дней` ChatGPT Plus) и перепланирует напоминания.

- [ ] **Step 2: Написать `README.md`**

Кратко описать возможности, дизайн-систему Forma, архитектуру, команды тестов/сборки, засев демо-данных через `adb`, а также пошаговую команду `keytool` + настройку `local.properties` для сборки подписанного `app-release.apk` для раздачи друзьям.

- [ ] **Step 3: Выполнить полную проверку: unit-тесты, lint, debug APK и release APK с R8**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
Expected: `BUILD SUCCESSFUL`, все unit-тесты зелёные, 0 ошибок lint, оба APK (`app-debug.apk` и `app-release*.apk`) собраны на диске.

- [ ] **Step 4: Commit**

```bash
git add app/src/debug app/proguard-rules.pro README.md
git commit -m "feat: add debug demo seeder, README, and verify R8 release build"
```
