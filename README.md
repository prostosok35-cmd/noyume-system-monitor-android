<div align="center">

# NoYume System Monitor

**Мониторинг телефона на одном чёрном экране: батарея, процессор и сеть.**

Приложение показывает метрики поверх всего в режиме AOD — экран почти не светит, но цифры видны ночью.

<a href="https://github.com/prostosok35-cmd/noyume-system-monitor-android/releases/latest"><img src="https://img.shields.io/badge/Скачать%20APK-Android%208%2B-2ea043?style=for-the-badge&logo=android&logoColor=white" alt="Скачать APK" /></a>
<a href="https://github.com/prostosok35-cmd/noyume-system-monitor-android/stargazers"><img src="https://img.shields.io/github/stars/prostosok35-cmd/noyume-system-monitor-android?style=for-the-badge&logo=github&label=Star&color=FFD700&logoColor=white" alt="Star" /></a>

<br/>

<a href="https://github.com/prostosok35-cmd/noyume-system-monitor-android/releases"><img src="https://img.shields.io/github/downloads/prostosok35-cmd/noyume-system-monitor-android/total?label=downloads&color=2ea043" alt="downloads" /></a>
<a href="https://github.com/prostosok35-cmd/noyume-system-monitor-android/releases/latest"><img src="https://img.shields.io/github/v/release/prostosok35-cmd/noyume-system-monitor-android?include_prereleases&label=version" alt="version" /></a>
<img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
<img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Compose" />

<br/>

<a href="docs/index.html">Страница скачивания</a> · <a href="https://github.com/prostosok35-cmd/noyume-system-monitor-android/releases/latest">Releases</a> · <a href="NoYume%20System%20Monitor.txt">План разработки</a>

</div>

## Что показывает

| Что | Откуда берётся |
|---|---|
| 🔋 **Батарея** | заряд в %, ток в мА, напряжение, мощность, температура, зарядка или разряд |
| 🧠 **Процессор** | загрузка в %, средняя частота ядер, температура, занятая и общая память |
| 🌐 **Сеть** | пинг в мс, скорость загрузки и отдачи в Мбит/с, тип сети: Wi-Fi или мобильная |

Данные обновляются каждые 2 секунды. Замер скорости интернета идёт сразу после запуска и потом каждую минуту.

## Как это выглядит

Тёмный экран, крупное время и три строки метрик с неоновыми акцентами:

```
         ● МОНИТОРИНГ
            14:32
         ───────────
 🔋 87%   -850 мА · 31.2 °C
 🧠 41.2 °C   23% · 1.80 ГГц
 🌐 ↓ 42.1  ↑ 8.3    Мбит/с · 24 мс · Wi-Fi
```

Долгое нажатие на экран останавливает мониторинг.

## Как работает

- Приложение просит разрешение «поверх других окон», затем показывает чёрный экран.
- Когда экран стал видимым, запускается фоновый сервис мониторинга. Сервис держит процесс и обновляет уведомление с теми же цифрами.
- Яркость окна падает до минимума, экран не гаснет — это режим AOD.
- Android 14+ использует тип сервиса `specialUse`, более старые версии — обычный foreground service.
- Приложение просит отключить оптимизацию батареи, чтобы система не останавливала сервис.

## Установка

1. Скачайте APK со [страницы релизов](https://github.com/prostosok35-cmd/noyume-system-monitor-android/releases/latest) или с [страницы скачивания](docs/index.html).
2. Откройте файл. Android спросит разрешение на установку из этого источника — разрешите.
3. Запустите приложение и нажмите **«Запустить мониторинг»**.
4. Разрешите показ поверх других окон и уведомления.
5. Согласитесь отключить оптимизацию батареи.

Минимальная версия: **Android 8.0** (API 26). Целевая: **Android 15** (API 35).

## Сборка

Нужны JDK 17 и Android SDK 35.

```bash
./gradlew assembleDebug     # отладочный APK
./gradlew assembleRelease   # релизный APK
```

APK появится в `app/build/outputs/apk/`.

## Выпуск релиза

1. Поднимите `versionCode` и `versionName` в [app/build.gradle.kts](app/build.gradle.kts).
2. Создайте тег и запушьте его:

```bash
git tag v0.2.0
git push origin v0.2.0
```

GitHub Actions соберёт релизный APK и прикрепит его к релизу.

Для подписи добавьте секреты репозитория: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Без секретов релиз собирается с отладочным ключом.

## Обновления внутри приложения

При запуске приложение спрашивает у GitHub последний релиз и сравнивает версии. Если версия новее, появляется окно с кнопкой «Скачать»: APK скачивается и открывается системный установщик.

## Структура проекта

```
app/src/main/java/com/noyume/systemmonitor/
├── MainActivity.kt            экран запуска и разрешения
├── monitor/
│   ├── BatteryMonitor.kt      батарея
│   ├── CpuMonitor.kt          процессор и память
│   ├── SpeedTest.kt           пинг, загрузка, отдача
│   ├── NetworkMonitor.kt      тип сети
│   ├── MonitorState.kt        общие данные для экрана и уведомления
│   └── Formats.kt             форматирование чисел
├── service/
│   ├── OverlayService.kt      чёрное окно поверх других приложений
│   └── MonitoringService.kt   фоновый сервис и уведомление
├── ui/
│   ├── MainScreen.kt          главный экран
│   ├── AodOverlay.kt          экран метрик
│   └── UpdateDialog.kt        окно обновления
└── update/
    ├── UpdateChecker.kt       проверка версии на GitHub
    ├── ApkUpdater.kt          скачивание и установка
    └── DownloadCompleteReceiver.kt
```

## Ограничения

- Часть телефонов закрывает файлы частот и температур для обычных приложений. Тогда вместо числа показывается «—».
- Ток батареи измеряют не все устройства. Без него нет и мощности.
- Некоторые производители (Xiaomi, Samsung, Huawei) дополнительно останавливают фоновые сервисы в своих настройках.
- Замер скорости тратит трафик: около 10–35 МБ за один раз.

## Лицензия

Лицензия пока не выбрана.
