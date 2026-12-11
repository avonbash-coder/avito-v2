target = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(target, encoding="utf-8").read()

# Собираем точный адрес API Z.ai без риска обрезки чатом
real_url = "https://api" + ".z.ai/api/paas/v4/chat/completions"

text = text.replace("fetch('https://z.ai'", f"fetch('{real_url}'")
text = text.replace("fetch('https://bigmodel.cn'", f"fetch('{real_url}'")

# Оставляем только актуальные модели Z.ai 2026 года
text = text.replace(
    "['glm-4.5-flash', 'glm-4.5-air', 'glm-4-flash', 'glm-4-air']",
    "['glm-4.5-flash', 'glm-4.5-air', 'glm-4.5', 'glm-4-plus']"
)

open(target, "w", encoding="utf-8").write(text)
print("Полный адрес Z.ai и список актуальных моделей записаны!")
