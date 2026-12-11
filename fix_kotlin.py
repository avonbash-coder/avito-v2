p = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
lines = open(p, encoding="utf-8").readlines()

# Собираем чистый файл, исправляя разорванные переносы строк и лишние слэши
text = "".join(lines)
text = text.replace('{\\"quantity\\":$newQty}', '{"quantity":' + '$newQty}')
text = text.replace(' горшку на Авито из г. Стерлитамак.\n" +\n                    "Общайся тепло, вежливо, по делу.\nАктуальный склад:\n$stockSummary\n" +', ' горшку на Авито из г. Стерлитамак. Общайся тепло, вежливо, по делу. Актуальный склад: $stockSummary " +')
text = text.replace('размеров: ${arr.length()})\n")', 'размеров: ${arr.length()})")')
text = text.replace('ошибка: ${e.message}\n")', 'ошибка: ${e.message}")')

# Убираем любые случайные реальные переносы внутри обычных одинарных кавычек "..."
fixed_lines = []
for line in text.splitlines():
    if line.count('"') % 2 != 0 and not line.strip().endswith('+'):
        fixed_lines.append(line + ' " +')
    elif line.count('"') % 2 != 0 and line.strip().endswith('")'):
        fixed_lines.append('"' + line)
    else:
        fixed_lines.append(line)

open(p, "w", encoding="utf-8", newline="\n").write("\n".join(fixed_lines))
print("Ошибки кавычек и переносов исправлены!")
