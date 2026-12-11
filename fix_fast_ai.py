import os

target = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(target, encoding="utf-8").read()

# 1. Берём только последние 1200 символов чата, чтобы ИИ не тратил время на старую историю
text = text.replace(
    "const chatText = document.getElementById('chat-input').value.trim();",
    "const fullChat = document.getElementById('chat-input').value.trim(); const chatText = fullChat.slice(-1200);"
)

# 2. Отключаем долгий режим размышлений у glm-4.5-flash для мгновенного ответа
text = text.replace(
    "model: zaiModel,",
    "model: zaiModel, thinking: { type: 'disabled' }, max_tokens: 400,"
)

open(target, "w", encoding="utf-8").write(text)
print("Ускорение ИИ успешно добавлено в OverlayService.kt!")
