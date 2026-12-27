# Акты лифтов — Android-приложение

Нативное приложение-оболочка (Java + WebView), внутри которого работает тот же акт, что и
в `akt-lifta-app.html`. Отличия от браузерной версии:

- архив актов уходит в **системное «Поделиться»** (Gmail, Яндекс.Почта, Mail.ru, Telegram) —
  без проблемы `file://`, из-за которой в браузере скачивался ZIP вместо письма;
- файлы сохраняются в **«Загрузки»** с подтверждением, если системное «Поделиться» недоступно;
- оформление и форма — те же, что в HTML-версии; пакет актов хранится в памяти приложения;
- работает без интернета, иконка в меню, запуск на весь экран.

## Что нужно, чтобы получить APK

Собрать APK можно бесплатно на серверах GitHub — компьютер не обязателен, но с телефона
загрузка файлов в репозиторий неудобна. Порядок:

1. Зарегистрируйтесь на github.com.
2. Создайте репозиторий: **New repository** → имя, например `akt-lifta` → **Public** → **Create**.
3. Загрузите содержимое этой папки в репозиторий (**Add file → Upload files**). Важно сохранить
   структуру папок: `.github/`, `app/`, `build.gradle.kts`, `settings.gradle.kts`,
   `gradle.properties`, `README.md`. Если загружаете с компьютера — просто перетащите всё
   содержимое папки целиком.
4. Откройте вкладку **Actions**. При первом запуске подтвердите разрешение на workflows
   («I understand my workflows, go ahead and enable them»).
5. Сборка запускается сама при загрузке файлов (`build-apk`). Дождитесь зелёной галочки
   (3–6 минут). Если не запустилась — откройте `build-apk` → **Run workflow**.
6. Внутри завершённого запуска внизу в разделе **Artifacts** скачайте `akt-lifta-apk`
   (это ZIP, внутри `app-debug.apk`).
7. Откройте ZIP, распакуйте APK и установите. Android спросит разрешение
   «Установка неизвестных приложений» — разрешите для браузера или файлового менеджера.
   Play Protect может предупредить, что приложение не из Google Play — «Установить всё равно».

## Как подписать своим ключом (необязательно)

APK с шага 6 подписан отладочным ключом — для установки на свой телефон этого достаточно.
Для постоянной подписи позже: сгенерируйте keystore (`keytool`) и добавьте в
`app/build.gradle.kts` `signingConfigs` + секреты репозитория, затем собирайте `assembleRelease`.
Скажите — подготовлю этот вариант.

## Структура

```
.github/workflows/build.yml        сборка APK на GitHub Actions
settings.gradle.kts                настройки проекта
build.gradle.kts                   версия Android Gradle Plugin (8.5.2)
gradle.properties
app/build.gradle.kts               модуль приложения: minSdk 24, targetSdk 34
app/src/main/AndroidManifest.xml
app/src/main/java/ru/inzhtehllift/akt/MainActivity.java
app/src/main/assets/akt-lifta-app.html   сам акт (версия с мостом AndroidBridge)
app/src/main/res/xml/file_paths.xml
app/src/main/res/drawable/ic_launcher_background.xml  фон иконки
app/src/main/res/drawable/ic_launcher_foreground.xml  рисунок иконки (лист акта + стрелки лифта)
app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml      адаптивная иконка (Android 8+)
app/src/main/res/mipmap-*/ic_launcher.png              иконка для старых версий (48/72/96/144/192 px)
```

## Как связаны приложение и акт

`MainActivity` открывает HTML из assets по адресу
`https://appassets.androidplatform.net/assets/akt-lifta-app.html` (через `WebViewAssetLoader`),
поэтому у страницы нормальный https-origin: `localStorage` (пакет актов) стабильно сохраняется.

В HTML добавлен маленький мост: если страница открыта в приложении, кнопки вызывают
`AndroidBridge.shareArchive(...)` / `AndroidBridge.saveFile(...)`, а в обычном браузере
работает прежняя логика. Один и тот же файл годится и для приложения, и для Chrome.

## Если сборка упала

Пришлите текст ошибки из лога Actions (шаг «Сборка APK») — поправлю. Версии подобраны
под JDK 17 / Gradle 8.7 / AGP 8.5.2, это стабильное сочетание.
