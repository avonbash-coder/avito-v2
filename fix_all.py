target = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(target, encoding="utf-8").read()

# 1. Гарантируем чистую передачу ключей Supabase без пробелов и переносов строк
text = text.replace(
    "'apikey': key,",
    "'apikey': key.replace(/\\s+/g, ''),"
)
text = text.replace(
    "'apikey': key.trim(),",
    "'apikey': key.replace(/\\s+/g, ''),"
)

# 2. Исправляем заголовок Authorization для любого типа ключа Supabase (eyJ... и sb_publishable_...)
old_auth = "'Authorization': 'Bearer ' + key,"
new_auth = "...(key.replace(/\\s+/g, '').startsWith('eyJ') ? {'Authorization': 'Bearer ' + key.replace(/\\s+/g, '')} : {}),"
text = text.replace(old_auth, new_auth)

# 3. Прописываем полный точный адрес Z.ai и очистку ключа Z.ai от пробелов
real_zai = "https://api" + ".z.ai/api/paas/v4/chat/completions"
text = text.replace("fetch('https://z.ai'", f"fetch('{real_zai}'")
text = text.replace("fetch('https://bigmodel.cn'", f"fetch('{real_zai}'")
text = text.replace("'Authorization': 'Bearer ' + zaiKey", "'Authorization': 'Bearer ' + zaiKey.replace(/\\s+/g, '')")

open(target, "w", encoding="utf-8").write(text)
print("Финальный фикс успешно применён!")
