p = "app/src/main/java/com/lera/avitov2/OverlayService.kt"
lines = open(p, encoding="utf-8").read().splitlines()

# Оставляем только первую чистую часть до дублей (до метода updateStockQtyAsync)
cut = 0
for i, line in enumerate(lines):
    if "fun updateStockQtyAsync" in line:
        cut = i
        break

clean_head = "\n".join(lines[:cut])

tail = r"""    private fun updateStockQtyAsync(id: Int, newQty: Int) {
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
                OutputStreamWriter(conn.outputStream).use { it.write(JSONObject().put("quantity", newQty).toString()) }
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
            Toast.makeText(this, "Укажите API ключ Z.ai во вкладке настроек", Toast.LENGTH_LONG).show()
            return
        }
        etAiOutput.setText("Генерирую ответ...")
        Thread {
            val sb = StringBuilder()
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
                sb.append("${b.getString("batch_name")} (${b.getInt("price_per_unit")}р). Вес: ${b.getString("weight_range")}. Замеры: ${b.getString("measurements")}. Остаток: ${if (avail.isEmpty()) "нет" else avail.joinToString(", ")}; ")
            }
            val sysPrompt = "Ты — заботливая мама Лера, продаёшь новые многоразовые трусики на Авито из г. Стерлитамак. Общайся тепло и по делу. Склад: $sb Характеристики: ${settingsObj.optString("material_info")}. Доставка: ${settingsObj.optString("delivery_info")}. Правила: не упоминай Озон, ВБ, Ватсап, Телеграм. При заказе напиши: Итого: 180 * ШТ = СУММА руб. Делать объявление для оформления?"
            val eps = listOf("https://api" + ".z.ai/api/paas/v4/chat/completions", "https://open" + ".bigmodel.cn/api/paas/v4/chat/completions")
            var reply = ""
            for (ep in eps) {
                try {
                    val body = JSONObject().put("model", zaiModel).put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", sysPrompt)).put(JSONObject().put("role", "user").put("content", chatText)))
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 15000
                        readTimeout = 25000
                        doOutput = true
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
                    if (conn.responseCode in 200..299) {
                        reply = JSONObject(conn.inputStream.bufferedReader().readText()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                        break
                    } else {
                        reply = "Ошибка (${conn.responseCode}): ${conn.errorStream?.bufferedReader()?.readText()}"
                    }
                } catch (e: Exception) { reply = "Ошибка сети: ${e.message}" }
            }
            for (k in 0 until stopWordsJson.length()) {
                val sw = stopWordsJson.getJSONObject(k)
                reply = reply.replace(sw.getString("bad_word"), sw.getString("safe_replacement"), ignoreCase = true)
            }
            mainHandler.post { etAiOutput.setText(reply) }
        }.start()
    }

    private fun testConnectionsAsync() {
        val sbUrl = etSbUrl.text.toString().trim().removeSuffix("/")
        val sbKey = etSbKey.text.toString().trim()
        val zaiKey = etZaiKey.text.toString().trim()
        val zaiModel = etZaiModel.text.toString().trim()
        tvTestResult.text = "Проверяю связь..."
        Thread {
            val rep = StringBuilder()
            try {
                val arr = JSONArray(httpGet("$sbUrl/rest/v1/batches?select=*", sbKey))
                rep.append("Supabase: ОК (${arr.length()} размеров). ")
            } catch (e: Exception) { rep.append("Supabase ошибка: ${e.message}. ") }
            val eps = listOf("https://api" + ".z.ai/api/paas/v4/chat/completions", "https://open" + ".bigmodel.cn/api/paas/v4/chat/completions")
            var ok = false
            for (ep in eps) {
                try {
                    val body = JSONObject().put("model", zaiModel).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Привет")))
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 10000
                        doOutput = true
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
                    if (conn.responseCode in 200..299) { rep.append("Z.ai: ОК!"); ok = true; break }
                } catch (_: Exception) {}
            }
            if (!ok) rep.append("Z.ai: ошибка ключа или сети")
            mainHandler.post { tvTestResult.text = rep.toString() }
        }.start()
    }

    private fun httpGet(urlStr: String, apiKey: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $apiKey")
            connectTimeout = 10000
        }
        if (conn.responseCode !in 200..299) throw Exception("HTTP ${conn.responseCode}")
        return conn.inputStream.bufferedReader().readText()
    }

    private fun copyToClipboard(text: String) {
        if (text.isEmpty()) return
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("AvitoHelper", text))
        Toast.makeText(this, "Скопировано!", Toast.LENGTH_SHORT).show()
    }

    private fun togglePanel() {
        isPanelOpen = !isPanelOpen
        if (isPanelOpen) {
            val txt = ScreenReaderService.grabAndAccumulate()
            if (txt.isNotEmpty()) etChatInput.setText(txt)
            panelView.visibility = View.VISIBLE
        } else { panelView.visibility = View.GONE }
    }

    private fun startForegroundNotification() {
        val channelId = "avito_v2_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Авито Помощник", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif = android.app.Notification.Builder(this, channelId)
            .setContentTitle("Авито Помощник активен")
            .setContentText("Нажмите на кнопку ИИ поверх Авито")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notif)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        if (::bubbleView.isInitialized) windowManager.removeView(bubbleView)
        if (::panelView.isInitialized) windowManager.removeView(panelView)
    }
}
"""

open(p, "w", encoding="utf-8", newline="\n").write(clean_head + "\n" + tail)
print("Дубли удалены, чистый финал записан! Строк:", len((clean_head + "\n" + tail).splitlines()))
