# SoundScheduler (Android / Kotlin / Jetpack Compose)

Нативный планировщик звуковых сигналов для Android (minSdk 26 / Android 8.0, targetSdk 36 / Android 16).

## Возможности
- Точное расписание запуска (`ЧЧ:ММ:СС`) и быстрые пресеты (`+10 сек`, `+1 мин`, `+5 мин`, `+15 мин`, `+30 мин`).
- 5 встроенных синтезированных сигналов (`AudioTrack`), 3 системных звука (`RingtoneManager`) и выбор собственного аудиофайла (`OpenDocument`).
- Регулировка громкости и выбор аудиоканала (`Будильник` — играет даже в беззвучном режиме / `Медиа`).
- Настройка числа повторов за одно срабатывание (`1–100`) и паузы между повторами (`0–60 сек`).
- Циклы повторов: однократно, каждые `N` секунд (мин. 5 сек) / минут / часов, по дням недели (`Пн–Вс`) + опциональный лимит циклов.
- Фоновая работа через `AlarmManager.setAlarmClock` и `ForegroundService` (`foregroundServiceType="mediaPlayback"`), кнопка «Стоп» в уведомлении и восстановление расписания после перезагрузки (`BOOT_COMPLETED`).
- Журнал срабатываний и ошибок, локальное сохранение правил в `SharedPreferences`.

## Можете скачать апк сразу или:

## Стек
- AGP `9.5.0` (built-in Kotlin, без плагина `org.jetbrains.kotlin.android`)
- Gradle `9.6.0`
- Kotlin Compose Compiler `2.4.10`
- Jetpack Compose BOM `2025.12.00` (Material 3)
- JDK `17`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`

## Как собрать APK

### Способ 1 — Без Android Studio (GitHub Actions)
1. Создайте репозиторий на GitHub (публичный или приватный).
2. Загрузите в корень репозитория **содержимое** папки `SoundSchedulerAndroid/` (включая скрытую папку `.github/workflows/build-apk.yml`).
3. Откройте вкладку **Actions** → выберите workflow **Build Android APK** → нажмите **Run workflow** (или дождитесь автозапуска после push).
4. После успешной сборки скачайте артефакт **SoundScheduler-debug-apk** и распакуйте `app-debug.apk`.

### Способ 2 — Локально в Android Studio
1. Установите Android Studio с поддержкой AGP 9.5 (например, Rabbit 3 / `2026.2.3`).
2. Откройте `File → Open` и выберите папку `SoundSchedulerAndroid`.
3. Дождитесь завершения **Gradle Sync** (Gradle `9.6.0` и зависимости скачаются автоматически).
4. Выберите `Build → Build App Bundle(s) / APK(s) → Build APK(s)`.
5. Готовый файл появится по пути `app/build/outputs/apk/debug/app-debug.apk`.

Для подписанного Release APK: `Build → Generate Signed App Bundle / APK` → выберите `APK` → создайте/укажите keystore.
