<div align="center">

<img src="ios/SubTrack/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png" width="96" height="96" alt="SubTrack icon" />

# SubTrack

**Локальный трекер общих AI-подписок для Android, macOS и iOS.**<br/>
Напоминает, когда пора перевести деньги за Claude, ChatGPT, Gemini или любую другую подписку — полностью офлайн, без аккаунтов, серверов и телеметрии.

<p>
  <a href="https://github.com/Unlucked01/subtrack/releases/tag/v1.1">
    <img src="https://img.shields.io/badge/release-v1.1-1E9A5F?style=flat-square" alt="Release v1.1" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-17191E?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/macOS-14%2B-17191E?style=flat-square&logo=apple&logoColor=white" alt="macOS 14+" />
  <img src="https://img.shields.io/badge/iOS-17%2B-17191E?style=flat-square&logo=ios&logoColor=white" alt="iOS 17+" />
  <img src="https://img.shields.io/badge/offline--first-100%25-3D414A?style=flat-square" alt="Offline-first" />
</p>

<p>
  <a href="#скачать">Скачать</a> ·
  <a href="#возможности">Возможности</a> ·
  <a href="#тарифы-и-валюты">Тарифы и валюты</a> ·
  <a href="#дизайн-система-forma">Дизайн Forma</a> ·
  <a href="#архитектура">Архитектура</a> ·
  <a href="#сборка-из-исходников">Сборка</a>
</p>

</div>

---

## Скачать

Готовые сборки доступны на странице [**Release v1.1**](https://github.com/Unlucked01/subtrack/releases/tag/v1.1):

| Платформа | Файл | Требования | Установка |
| :--- | :--- | :--- | :--- |
| **Android** | [`SubTrack-1.1.apk`](https://github.com/Unlucked01/subtrack/releases/download/v1.1/SubTrack-1.1.apk) | Android 8.0+ | Подписанный релизный APK — ставится напрямую на телефон |
| **macOS** | [`SubTrack-1.1-macOS.dmg`](https://github.com/Unlucked01/subtrack/releases/download/v1.1/SubTrack-1.1-macOS.dmg) | macOS 14+ (Apple Silicon) | Перетащите в `Applications`, при первом запуске: правый клик → **Открыть** |
| **iOS** | [`SubTrack-1.1-iOS.ipa`](https://github.com/Unlucked01/subtrack/releases/download/v1.1/SubTrack-1.1-iOS.ipa) | iOS 17+ (iPhone) | Неподписанный IPA — через **AltStore**, **SideStore**, **Sideloadly** или **TrollStore** |

> **Подсказка для macOS:** если Gatekeeper блокирует запуск приложения без сертификата Apple Developer ID, снимите атрибут карантина командой `xattr -cr /Applications/SubTrack.app`.

---

## Возможности

- **Единый дашборд в рублях** — для каждой зарубежной подписки рядом с оригинальной ценой показывается эквивалент (`≈ … ₽`), а в шапке считается общая сумма в месяц и разбивка по валютам.
- **Честный расчёт даты продления** — кнопка **«Оплатил · продлить до …»** сдвигает подписку на месяц вперёд, сохраняя исходный день оплаты (`billingAnchorDay`, без сползания на 28-е после февраля), записывает платёж в историю и даёт 7 секунд на отмену (**«Отменить»**).
- **Локальные push-уведомления** — напоминания за 3 дня, за 1 день и в день оплаты в выбранное локальное время. После продления старые слоты автоматически перепланируются, а тап по пушу ведёт сразу в карточку подписки (`subtrack://subscription/{id}`).
- **Интеграция с календарём на каждой платформе:**
  - Android — Google Календарь (`ACTION_INSERT`) с fallback на системный календарь.
  - macOS — экспорт повторяющегося ежемесячного события `.ics` в **Apple Календарь**.
  - iOS — нативный экран добавления события (`EKEventEditViewController`) без лишних запросов доступа к календарю на iOS 17+.
- **Меню-бар на macOS** — компактный поповер в строке меню показывает ближайший платёж и позволяет продлить подписку в один клик, не открывая основное окно.
- **Кастомный календарь Forma** — на macOS и iOS используется собственный монохромный пикер даты и времени с быстрыми кнопками `Сегодня` и `+1 месяц`.

---

## Тарифы и валюты

В редакторе встроены актуальные помесячные тарифы региона **Польша (с VAT 23%)** и свободный ввод для любых других сервисов в валютах `₽`, `zł`, `$`, `€`.

| Сервис | Валюта | Встроенные тарифы (в месяц) |
| :--- | :---: | :--- |
| **Claude** | `EUR` | `Pro` · 22,14 € &nbsp;·&nbsp; `Max 5x` · 110,70 € &nbsp;·&nbsp; `Max 20x` · 221,40 € &nbsp;·&nbsp; `Свой` |
| **ChatGPT** | `PLN` | `Go` · 34,99 zł &nbsp;·&nbsp; `Plus` · 99,99 zł &nbsp;·&nbsp; `Pro 100` · 439 zł &nbsp;·&nbsp; `Pro 200` · 999,99 zł &nbsp;·&nbsp; `Свой` |
| **Gemini** | `PLN` | `AI Plus` · 23,99 zł &nbsp;·&nbsp; `AI Pro` · 97,99 zł &nbsp;·&nbsp; `AI Ultra 5x` · 469,99 zł &nbsp;·&nbsp; `AI Ultra 20x` · 979,99 zł &nbsp;·&nbsp; `Свой` |
| **Своя** | `₽ / zł / $ / €` | Произвольное название, тариф и сумма в месяц |

**Курсы к рублю по умолчанию** (редактируются в *Настройки → Курсы к рублю* с учётом комиссий):

```text
1 zł = 22 ₽   ·   1 $ = 110 ₽   ·   1 € = 100 ₽
```

---

## Дизайн-система Forma

Все три клиента построены на единой монохромной дизайн-системе **Forma**:

- **Плоская типографическая сетка** — тонкие разделители `1 pt / 1 dp`, без карточек, теней, градиентов и лишнего визуального шума.
- **Шрифт Manrope** с табличными цифрами (`tnum` / `monospacedDigit`) для ровного выравнивания сумм и дат.
- **Точечные статусные акценты** (`7 pt / 7 dp`) только там, где это помогает мгновенно считать срок оплаты.

| Токен | Светлая тема | Тёмная тема | Назначение |
| :--- | :---: | :---: | :--- |
| `bg` | `#FFFFFF` | `#16181D` | Основной фон |
| `canvas` | `#F4F5F7` | `#202328` | Подложка контролов и сегментов |
| `line` | `#E8E9EC` | `#30343C` | Разделители `1 pt / 1 dp` |
| `ink` | `#17191E` | `#F2F3F5` | Основной текст и первичные кнопки |
| `ok` | `#1E9A5F` | `#63D69A` | Оплачено (больше 3 дней) |
| `warn` | `#C97A16` | `#E8A84C` | Скоро оплата (1–3 дня) |
| `danger` | `#C9372C` | `#F2736A` | Сегодня или просрочено |

---

## Архитектура

```text
subtrack/
├── app/                          # Android (Kotlin, Jetpack Compose, Room, WorkManager)
├── macos/
│   ├── Sources/SubTrackCore/     # Общее Swift-ядро для macOS и iOS (модели, даты, курсы, хранилище)
│   ├── Sources/SubTrackApp/      # macOS SwiftUI + MenuBarExtra + .ics календарь
│   ├── Tests/SubTrackCoreTests/  # Unit-тесты ядра
│   └── scripts/build-dmg.sh      # Сборка SubTrack.app и DMG
└── ios/
    ├── project.yml               # Спецификация XcodeGen (подключает ../macos/Sources/SubTrackCore)
    ├── SubTrack.xcodeproj/       # Готовый проект Xcode
    ├── SubTrack/                 # iOS SwiftUI + EKEventEditViewController + локальные пуши
    └── scripts/build-ipa.sh      # Сборка и упаковка SubTrack-1.1-iOS.ipa
```

| Платформа | Стек | Хранилище | Напоминания | Календарь |
| :--- | :--- | :--- | :--- | :--- |
| **Android** | Kotlin · Jetpack Compose · Material 3 | Room (SSOT) + DataStore | `WorkManager` | Google Calendar Intent (`ACTION_INSERT`) |
| **macOS** | Swift 6 · SwiftUI · `MenuBarExtra` | `LocalStore` (atomic JSON) | `UNUserNotificationCenter` | Apple Calendar (`.ics` + `RRULE`) |
| **iOS** | Swift 6 · SwiftUI · Observation | `LocalStore` (atomic JSON) | `UNUserNotificationCenter` | `EKEventEditViewController` |

---

## Сборка из исходников

<details>
<summary><strong>Android</strong> — Gradle, тесты, lint, подпись APK и демо-данные</summary>

```bash
# Unit-тесты (модели, расчёт дат, Room DAO, WorkManager, ViewModels)
./gradlew :app:testDebugUnitTest

# Android Lint
./gradlew :app:lintDebug

# Debug APK -> app/build/outputs/apk/debug/SubTrack-1.1-debug.apk
./gradlew :app:assembleDebug

# Release APK с R8 -> app/build/outputs/apk/release/SubTrack-1.1.apk
./gradlew :app:assembleRelease
```

#### Подпись релизного APK

Создайте keystore один раз и сохраните его в надёжном месте (файлы `*.jks` и `local.properties` уже в `.gitignore`):

```bash
keytool -genkeypair -v \
  -keystore subtrack-release.jks \
  -alias subtrack \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Укажите параметры в `local.properties` в корне репозитория:

```properties
RELEASE_STORE_FILE=subtrack-release.jks
RELEASE_STORE_PASSWORD=ваш_пароль_хранилища
RELEASE_KEY_ALIAS=subtrack
RELEASE_KEY_PASSWORD=ваш_пароль_ключа
```

#### Демо-данные (только debug-сборка)

Debug-сборка (`ru.subtrack.app.debug`) содержит `DemoDataReceiver` под разрешением `android.permission.DUMP`. Заполнить базу тремя тестовыми подписками можно через `adb`:

```bash
adb shell am broadcast \
  -a ru.subtrack.app.debug.SEED_DEMO \
  -n ru.subtrack.app.debug/ru.subtrack.app.debug.DemoDataReceiver
```

</details>

<details>
<summary><strong>macOS</strong> — SwiftPM тесты, <code>SubTrack.app</code> и <code>SubTrack-1.1-macOS.dmg</code></summary>

Требуется Xcode 16+ (Swift 6) на macOS 14+:

```bash
# Прогнать unit-тесты общего ядра SubTrackCore
cd macos && swift test

# Собрать релизный SubTrack.app и образ DMG
./macos/scripts/build-dmg.sh
```

Артефакты:
- `macos/dist/SubTrack.app`
- `macos/dist/SubTrack-1.1-macOS.dmg`

</details>

<details>
<summary><strong>iOS</strong> — XcodeGen, <code>SubTrack.xcodeproj</code> и <code>SubTrack-1.1-iOS.ipa</code></summary>

Требуется Xcode 16+ с установленным iOS SDK и [`xcodegen`](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`):

```bash
# Перегенерировать проект, проверить сборку на симуляторе и упаковать IPA
./ios/scripts/build-ipa.sh
```

Артефакт:
- `ios/dist/SubTrack-1.1-iOS.ipa`

Для прямой установки на свой iPhone со своим Apple ID достаточно открыть `ios/SubTrack.xcodeproj` в Xcode, выбрать свою команду в *Signing & Capabilities* и нажать **Run**.

</details>
