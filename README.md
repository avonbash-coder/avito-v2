# Авито Помощник ИИ (avito-v2)

Нативное Android-приложение на Kotlin (без внешних зависимостей): плавающий виджет поверх Авито
с ИИ-ответами покупателям (Z.ai), учётом остатков и CRM (Supabase).

## Структура
- `app/src/main/java/com/lera/avitov2/MainActivity.kt` — разрешения, запуск/остановка виджета, выбор фото.
- `app/src/main/java/com/lera/avitov2/OverlayService.kt` — плавающая панель, 6 вкладок: 🤖 ИИ, 📦 Лот, 💰 Заказы, 📊 Склад, 🖼 Фото, ⚙️ Настройки.
- `app/src/main/java/com/lera/avitov2/ScreenReaderService.kt` — чтение диалогов Авито (AccessibilityService).

## База данных (Supabase)
Таблицы: `batches`, `stock_items`, `orders`, `waitlist`, `stock_income_log`, `ai_models`, `store_settings`, `stop_words` (RLS отключён).

## Сборка APK
1. Зайдите на GitHub → вкладка **Actions** → workflow **Build Native APK**.
2. Дождитесь зелёной галочки → откройте запуск → скачайте артефакт **AvitoHelper-v2**.
3. Установите APK на телефон.

## Обновление локальной копии (VS Code)
1. Откройте папку `C:\avito-v2` в VS Code.
2. Слева нажмите значок веток (Source Control, Ctrl+Shift+G).
3. Нажмите кнопку **…** → **Pull, Push** → **Pull** — локальные файлы обновятся с GitHub.
