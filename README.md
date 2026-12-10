# SunTok Patcher

Android-приложение (патчер) для модификации TikTok (`com.zhiliaoapp.musically`) в **SunTok**.

## Что делает патчер
- Берёт исходник: выбор APK через SAF (в т.ч. split-набор) или извлечение установленного TikTok (base + splits).
- Патчит манифест: имя -> `SunTok`, пакет -> `com.suntok` (можно ставить рядом с оригиналом).
- Внедряет модуль SunTok (DEX + `ContentProvider` init + Activity настроек).
- Подписывает APK своим debug-ключом (apksig v1/v2/v3).
- Устанавливает результат (одиночный APK или split через `PackageInstaller`).

## Что есть в моде (внутри пропатченного TikTok)
- Экран **«Настройки SunTok»** (`com.suntok.mod.ui.SunTokSettingsActivity`).
- Настройки (локально): обход региональных ограничений (код региона), скрытие рекламы/эфиров/фото в ленте, кастом профиля (цвет ника, форма аватарки).
- Экспорт/импорт профиля в `.sp` (Sun Profile).

## Сборка
```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
./gradlew :mod:assembleRelease
# обновить внедряемый DEX:
# unzip -o mod/build/outputs/aar/mod-release.aar classes.jar -d /tmp/moddex
# d8 --min-api 26 --lib $ANDROID_HOME/platforms/android-35/android.jar --output /tmp/moddex/out /tmp/moddex/classes.jar
# cp /tmp/moddex/out/classes.dex app/src/main/assets/suntok-mod.dex
./gradlew assembleDebug
```

## Статус / что осталось для «полной» готовности
- Каркас патчера и внедрения мода готов и собирается.
- Экран настроек SunTok и хранение/экспорт `.sp` готовы.
- Реальные хуки под TikTok (обход региона, фильтрация ленты, применение кастома профиля в UI TikTok, встраивание пункта в родные настройки TikTok) требуют привязки к конкретной версии APK `com.zhiliaoapp.musically` (реверс + точки хуков/DEX-патчи) и теста на устройстве.
- Замена иконки в целевом APK пока не автоматизирована (имя/пакет меняются).
