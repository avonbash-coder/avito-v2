p = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(p, encoding="utf-8").read()

# 1. Добавляем кнопку копирования ошибки под tvTestResult
old_tv = """        tvTestResult = TextView(this).apply { textSize = 13f; setPadding(8, 8, 8, 16) }
        box.addView(tvTestResult)"""

new_tv = """        tvTestResult = TextView(this).apply { textSize = 13f; setPadding(8, 8, 8, 16) }
        box.addView(tvTestResult)
        box.addView(makeActionBtn("📋 Скопировать текст ошибки", "#B2BEC3") {
            copyToClipboard(tvTestResult.text.toString())
        })"""

text = text.replace(old_tv, new_tv)

# 2. Добавляем вывод точного кода и причины от Z.ai при проверке связи
old_z = """                    if (conn.responseCode in 200..299) { rep.append("Z.ai: ОК!"); ok = true; break }
                } catch (_: Exception) {}"""

new_z = """                    if (conn.responseCode in 200..299) { rep.append("Z.ai: ОК!"); ok = true; break }
                    else { rep.append("Z.ai (${conn.responseCode}): ${conn.errorStream?.bufferedReader()?.readText()} ") }
                } catch (e: Exception) { rep.append("Z.ai сеть: ${e.message} ") }"""

text = text.replace(old_z, new_z)

open(p, "w", encoding="utf-8", newline="\n").write(text)
print("Кнопка копирования ошибки добавлена!")
