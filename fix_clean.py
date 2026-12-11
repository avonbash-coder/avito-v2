p = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
text = open(p, encoding="utf-8").read()

# 1. Вырезаем старые функции updateStockQtyAsync, askAiAsync и testConnectionsAsync целиком
start_idx = text.find("    private fun updateStockQtyAsync")
end_idx = text.find("    private fun httpGet")

# 2. Заменяем их на 100% чистый код без кривых кавычек и разрывов строк
clean_block = r"""    private fun updateStockQtyAsync(id: Int, newQty: Int) {
        val sbUrl = prefs().getString("sb_url", "") ?: return
        val sbKey = prefs().getString("sb_key", "") ?: return
        Thread {
            try {
                val conn = (URL("$sbUrl/rest/v1/stock_items?id=eq.$id").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PATCH"
                    setRequestProperty("apikey", sbKey)
                    setRequestProperty("Authorization", "Bearer $sbKey")
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                val body = JSONObject().put("quantity", newQty).toString()
                OutputStreamWriter(conn.outputStream).use { it.write(body) }
                conn.responseCode
                loadSupabaseAsync()
            } catch (_: Exception) {}
        }.start()
    }

    private fun askAiAsync() {
        val chatText = etChatInput.text.toString().trim()
        val zaiKey = prefs().getString("zai_key", "") ?: ""
        val zaiModel = prefs().getString("zai_model", "glm-4-flash") ?: "glm-4-flash"

        if (zaiKey.isEmpty()) {
            Toast.makeText(this, "Укажите API ключ Z.ai во вкладке ⚙️", Toast.LENGTH_LONG).show()
            return
        }
        etAiOutput.setText("Генерирую ответ... ⏳")

        Thread {
            val stockSummary = StringBuilder()
            for (i in 0 until batchesJson.length()) {
                val b = batchesJson.getJSONObject(i)
                val bId = b.getInt("id")
                val avail = mutableListOf<String>()
                for (j in 0 until stockJson.length()) {
                    val s = stockJson.getJSONObject(j)
                    if (s.getInt("batch_id") == bId && s.getInt("quantity") > 0) {
                        avail.add("${s.getString("gender")}: ${s.getInt("quantity")} шт")
                    }
                }
                val line = "${b.getString("batch_name")} (${b.getInt("price_per_unit")}₽). Вес: ${b.getString("weight_range")}. Замеры: ${b.getString("measurements")}. Остаток: ${if (avail.isEmpty()) "нет" else avail.joinToString(", ")}"
                stockSummary.append(line).append("\n")
            }

            val sysPrompt = buildString {
                append("Ты — заботливая мама в декрете Лера, продаёшь новые многоразовые трусики для приучения к горшку на Авито из г. Стерлитамак.\n")
                append("Общайся тепло, вежливо, по делу.\n")
                append("Актуальный склад:\n").append(stockSummary).append("\n")
                append("Ткань и уход: ").append(settingsObj.optString("material_info")).append("\n")
                append("Доставка: ").append(settingsObj.optString("delivery_info")).append("\n")
                append("Личный опыт: ").append(settingsObj.optString("personal_experience")).append("\n")
                append("ПРАВИЛА: Не упоминай Озон, ВБ, Ватсап, Телеграм. Если покупатель готов брать — напиши расчёт: 'Итого: 180 * ШТ = СУММА ₽. Делать объявление для оформления? 😊'")
            }

            val endpoints = listOf(
                "https://api" + ".z.ai/api/paas/v4/chat/completions",
                "https://open" + ".bigmodel.cn/api/paas/v4/chat/completions"
            )

            var finalReply = ""
            for (ep in endpoints) {
                try {
                    val bodyJson = JSONObject().apply {
                        put("model", zaiModel)
                        put("messages", JSONArray().apply {
                            put(JSONObject().put("role", "system").put("content", sysPrompt))
                            put(JSONObject().put("role", "user").put("content", "Переписка из чата Авито:\n$chatText"))
                        })
                    }
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 15000
                        readTimeout = 25000
                        doOutput = true
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(bodyJson.toString()) }
                    if (conn.responseCode in 200..299) {
                        val respObj = JSONObject(conn.inputStream.bufferedReader().readText())
                        finalReply = respObj.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                        break
                    } else {
                        finalReply = "Ошибка сервера ($ep): ${conn.errorStream?.bufferedReader()?.readText()}"
                    }
                } catch (e: Exception) {
                    finalReply = "Ошибка сети: ${e.message}"
                }
            }

            for (k in 0 until stopWordsJson.length()) {
                val sw = stopWordsJson.getJSONObject(k)
                finalReply = finalReply.replace(sw.getString("bad_word"), sw.getString("safe_replacement"), ignoreCase = true)
            }
            mainHandler.post { etAiOutput.setText(finalReply) }
        }.start()
    }

    private fun testConnectionsAsync() {
        val sbUrl = etSbUrl.text.toString().trim().removeSuffix("/")
        val sbKey = etSbKey.text.toString().trim()
        val zaiKey = etZaiKey.text.toString().trim()
        val zaiModel = etZaiModel.text.toString().trim()
        tvTestResult.text = "Проверяю связь... ⏳"

        Thread {
            val report = StringBuilder()
            try {
                val arr = JSONArray(httpGet("$sbUrl/rest/v1/batches?select=*", sbKey))
                report.append("✅ Supabase: ОК (найдено размеров: ${arr.length()})\n")
            } catch (e: Exception) {
                report.append("❌ Supabase ошибка: ${e.message}\n")
            }

            val endpoints = listOf(
                "https://api" + ".z.ai/api/paas/v4/chat/completions",
                "https://open" + ".bigmodel.cn/api/paas/v4/chat/completions"
            )
            var zOk = false
            for (ep in endpoints) {
                try {
                    val bodyJson = JSONObject().apply {
                        put("model", zaiModel)
                        put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Привет")))
                    }
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 10000
                        doOutput = true
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(bodyJson.toString()) }
                    if (conn.responseCode in 200..299) {
                        report.append("✅ Z.ai: ОК (работает через $ep)")
                        zOk = true
                        break
                    }
                } catch (_: Exception) {}
            }
            if (!zOk) report.append("❌ Z.ai: не удалось подключиться")
            mainHandler.post { tvTestResult.text = report.toString() }
        }.start()
    }

"""

new_text = text[:start_idx] + clean_block + text[end_idx:]
open(p, "w", encoding="utf-8", newline="\n").write(new_text)
print("Блок в OverlayService.kt чисто заменён!")
