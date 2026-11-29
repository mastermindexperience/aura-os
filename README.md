# AuraOS — iOS Customization & Zero-Drain Widgets

Приложение-студия и набор нативных виджетов в стиле iOS для **Infinix Note 30 Pro** на прошивке **Project Infinity X** (с поддержкой Root / Magisk / KernelSU и без него).

## Архитектура (Zero-Drain & Low RAM)
* **Нативные виджеты (`RemoteViews` + `TextClock` / `AnalogClock`)**: обновление времени выполняется самим лаунчером — **0 фоновых сервисов**, **0 пробуждений по будильнику**, чистый чёрный `#000000` AMOLED-режим.
* **Студия на HTML5 + CSS3 + Vanilla JS (`app/src/main/assets/www/`)**: открывается мгновенно, без тяжёлых фреймворков, и выгружает `WebView` при закрытии.
* **Root-мост (`RootBridge.kt`)**: безопасные разовые команды через `su` (анимации iOS, чистый статус-бар, 120 Гц / авточастота) + компаньон-модуль `magisk-module/aura-ios-module.zip`.

## Сборка APK
В `local.properties` укажите путь к Android SDK (`sdk.dir=...`) и выполните `gradle assembleDebug` (или `assembleRelease`).
Готовый отладочный APK после сборки находится в `app/build/outputs/apk/debug/app-debug.apk`.
