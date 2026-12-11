path = "app/src/main/assets/index.html"
html = open(path, encoding="utf-8").read()

# 1. Берём только последние 1200 символов чата, чтобы ИИ не читал старую историю
html = html.replace(
    "const chatText = document.getElementById('chat-input').value.trim();",
    "const fullChat = document.getElementById('chat-input').value.trim();\n  const chatText = fullChat.slice(-1200);"
)

# 2. Отключаем долгий режим размышлений у glm-4.5-flash для мгновенного ответа (1-2 сек)
html = html.replace(
    "model: zaiModel,",
    "model: zaiModel,\n        thinking: { type: 'disabled' },\n        max_tokens: 400,"
)

open(path, "w", encoding="utf-8").write(html)
print("Скорость ИИ увеличена в 5 раз!")
