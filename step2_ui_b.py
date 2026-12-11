pkg = "app/src/main/java/com/lera/avitov2"

part_b = """
    private fun buildStockSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(makeActionBtn("🔄 Обновить остатки из Supabase", "#6C5CE7") { loadSupabaseAsync() })
        stockContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(stockContainer)
        return box
    }

    private fun renderStockList() {
        stockContainer.removeAllViews()
        if (batchesJson.length() == 0) {
            stockContainer.addView(TextView(this).apply { text = "Нет данных. Проверьте ключи во вкладке ⚙️" })
            return
        }
        for (i in 0 until batchesJson.length()) {
            val b = batchesJson.getJSONObject(i)
            val bId = b.getInt("id")
            stockContainer.addView(TextView(this).apply {
                text = b.getString("batch_name")
                setTextColor(Color.parseColor("#6C5CE7"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 16, 0, 6)
            })

            for (j in 0 until stockJson.length()) {
                val s = stockJson.getJSONObject(j)
                if (s.getInt("batch_id") == bId) {
                    val sId = s.getInt("id")
                    val gender = s.getString("gender")
                    val qty = s.getInt("quantity")

                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setBackgroundColor(Color.WHITE)
                        setPadding(20, 12, 20, 12)
                        gravity = Gravity.CENTER_VERTICAL
                        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        lp.setMargins(0, 0, 0, 8)
                        layoutParams = lp
                    }
                    val tvName = TextView(this).apply {
                        text = "$gender: $qty шт."
                        textSize = 15f
                        setTypeface(null, Typeface.BOLD)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val btnMinus = Button(this).apply {
                        text = "-1"
                        setOnClickListener { if (qty > 0) updateStockQtyAsync(sId, qty - 1) }
                    }
                    val btnPlus = Button(this).apply {
                        text = "+1"
                        setOnClickListener { updateStockQtyAsync(sId, qty + 1) }
                    }
                    row.addView(tvName); row.addView(btnMinus); row.addView(btnPlus)
                    stockContainer.addView(row)
                }
            }
        }
    }

    private fun buildPhotoSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(makeActionBtn("📂 Выбрать фото из галереи", "#6C5CE7") {
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("PICK_IMAGE", true)
            }
            startActivity(intent)
        })
        etPhotoBadge = makeInput("Подпись на фото (например: Набор 5 шт)", 1)
        box.addView(etPhotoBadge)

        ivPhotoPreview = ImageView(this).apply {
            adjustViewBounds = true
            maxHeight = 500
            visibility = View.GONE
        }
        box.addView(ivPhotoPreview)

        btnSavePhoto = makeActionBtn("💾 Сохранить в Галерею", "#00B894") {
            saveBitmapToGallery()
        }.apply { visibility = View.GONE }
        box.addView(btnSavePhoto)
        return box
    }

    private fun handleSelectedImage(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri)
            val orig = BitmapFactory.decodeStream(stream) ?: return
            val rnd = Random()

            val cropW = (orig.width * 0.96).toInt()
            val cropH = (orig.height * 0.96).toInt()
            val startX = (orig.width - cropW) / 2
            val startY = (orig.height - cropH) / 2

            val matrix = Matrix()
            matrix.postRotate((rnd.nextFloat() * 1.4f) - 0.7f)

            val transformed = Bitmap.createBitmap(orig, startX, startY, cropW, cropH, matrix, true)
            val result = transformed.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(result)

            val cm = ColorMatrix().apply {
                val scale = 0.98f + rnd.nextFloat() * 0.04f
                setScale(scale, scale, scale, 1f)
            }
            canvas.drawBitmap(transformed, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })

            val badge = etPhotoBadge.text.toString().trim()
            if (badge.isNotEmpty()) {
                val bgPaint = Paint().apply { color = Color.argb(225, 108, 92, 231) }
                val txtPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = (result.width * 0.045f).coerceAtLeast(32f)
                    typeface = Typeface.DEFAULT_BOLD
                    isAntiAlias = true
                }
                val tw = txtPaint.measureText(badge)
                canvas.drawRect(30f, result.height - 110f, 86f + tw, result.height - 30f, bgPaint)
                canvas.drawText(badge, 58f, result.height - 55f, txtPaint)
            }

            currentBitmap = result
            ivPhotoPreview.setImageBitmap(result)
            ivPhotoPreview.visibility = View.VISIBLE
            btnSavePhoto.visibility = View.VISIBLE
            showSection(3)
            if (!isPanelOpen) togglePanel()
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка фото: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveBitmapToGallery() {
        val bmp = currentBitmap ?: return
        try {
            val filename = "avito_unique_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AvitoHelper")
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                Toast.makeText(this, "Сохранено в Pictures/AvitoHelper ✅", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка сохранения: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun buildSettingsSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun addFieldWithPaste(label: String, initial: String, isPass: Boolean = false): EditText {
            box.addView(TextView(this).apply { text = label; setTypeface(null, Typeface.BOLD) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val et = EditText(this).apply {
                setText(initial)
                setBackgroundColor(Color.WHITE)
                setPadding(16, 14, 16, 14)
                textSize = 13f
                if (isPass) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnPaste = Button(this).apply {
                text = "📋 Вставить"
                setOnClickListener {
                    val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cb.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                    if (clip.isNotEmpty()) {
                        et.setText(clip.trim())
                        Toast.makeText(this@OverlayService, "Вставлено ✅", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            row.addView(et); row.addView(btnPaste)
            box.addView(row)
            return et
        }

        etSbUrl = addFieldWithPaste("Supabase URL:", prefs().getString("sb_url", "https://supabase.co") ?: "")
        etSbKey = addFieldWithPaste("Supabase Key:", prefs().getString("sb_key", "") ?: "")
        etZaiKey = addFieldWithPaste("Z.ai API Key:", prefs().getString("zai_key", "") ?: "", true)
        etZaiModel = addFieldWithPaste("Модель Z.ai:", prefs().getString("zai_model", "glm-4-flash") ?: "glm-4-flash")

        box.addView(makeActionBtn("💾 Сохранить настройки", "#00B894") {
            prefs().edit()
                .putString("sb_url", etSbUrl.text.toString().trim().removeSuffix("/"))
                .putString("sb_key", etSbKey.text.toString().trim())
                .putString("zai_key", etZaiKey.text.toString().trim())
                .putString("zai_model", etZaiModel.text.toString().trim())
                .apply()
            Toast.makeText(this, "Настройки сохранены ✅", Toast.LENGTH_SHORT).show()
            loadSupabaseAsync()
        })

        box.addView(makeActionBtn("🔍 Проверить связь (Supabase + Z.ai)", "#6C5CE7") { testConnectionsAsync() })
        tvTestResult = TextView(this).apply { textSize = 13f; setPadding(8, 8, 8, 16) }
        box.addView(tvTestResult)
        return box
    }

    private fun loadSupabaseAsync() {
        val sbUrl = prefs().getString("sb_url", "") ?: ""
        val sbKey = prefs().getString("sb_key", "") ?: ""
if (sbUrl.isEmpty() || sbKey.isEmpty()) return
Thread {
try {
batchesJson = JSONArray(httpGet("$sbUrl/rest/v1/batches?select=&order=id.asc", sbKey))
stockJson = JSONArray(httpGet("$sbUrl/rest/v1/stock_items?select=&order=id.asc", sbKey))
val setArr = JSONArray(httpGet("$sbUrl/rest/v1/store_settings?select=", sbKey))
if (setArr.length() > 0) settingsObj = setArr.getJSONObject(0)
stopWordsJson = JSONArray(httpGet("$sbUrl/rest/v1/stop_words?select=", sbKey))
mainHandler.post { renderStockList() }
} catch (e: Exception) {
mainHandler.post {
stockContainer.removeAllViews()
stockContainer.addView(TextView(this).apply { text = "Ошибка Supabase: ${e.message}"; setTextColor(Color.RED) })
}
}
}.start()
}
private fun updateStockQtyAsync(id: Int, newQty: Int) {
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
OutputStreamWriter(conn.outputStream).use { it.write("{\"quantity\":$newQty}") }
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
val avail = mutableListOf()
for (j in 0 until stockJson.length()) {
val s = stockJson.getJSONObject(j)
if (s.getInt("batch_id") == bId && s.getInt("quantity") > 0) {
avail.add("${s.getString("gender")}: ${s.getInt("quantity")} шт")
}
}
stockSummary.append("${b.getString("batch_name")} (${b.getInt("price_per_unit")}₽). Вес: ${b.getString("weight_range")}. Замеры: ${b.getString("measurements")}. Остаток: ${if (avail.isEmpty()) "нет" else avail.joinToString(", ")}\n")
}
val sysPrompt = "Ты — заботливая мама в декрете Лера, продаёшь новые многоразовые трусики для приучения к горшку на Авито из г. Стерлитамак.\n" +
"Общайся тепло, вежливо, по делу.\nАктуальный склад:\n$stockSummary\n" +
"Ткань и уход: ${settingsObj.optString("material_info")}\n" +
"Доставка: ${settingsObj.optString("delivery_info")}\n" +
"Личный опыт: ${settingsObj.optString("personal_experience")}\n" +
"ПРАВИЛА: Не упоминай Озон, ВБ, Ватсап, Телеграм. Если покупатель готов брать — напиши расчёт: 'Итого: 180 * ШТ = СУММА ₽. Делать объявление для оформления? 😊'"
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
private fun httpGet(urlStr: String, apiKey: String): String {
val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
requestMethod = "GET"
setRequestProperty("apikey", apiKey)
setRequestProperty("Authorization", "Bearer $apiKey")
connectTimeout = 10000
}
if (conn.responseCode !in 200..299) {
throw Exception("HTTP ${conn.responseCode}: ${conn.errorStream?.bufferedReader()?.readText()}")
}
return conn.inputStream.bufferedReader().readText()
}
private fun copyToClipboard(text: String) {
if (text.isEmpty()) return
val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
cb.setPrimaryClip(ClipData.newPlainText("AvitoHelper", text))
Toast.makeText(this, "Скопировано в буфер! ✅", Toast.LENGTH_SHORT).show()
}
private fun togglePanel() {
isPanelOpen = !isPanelOpen
if (isPanelOpen) {
val txt = ScreenReaderService.grabAndAccumulate()
if (txt.isNotEmpty()) etChatInput.setText(txt)
panelView.visibility = View.VISIBLE
} else {
panelView.visibility = View.GONE
}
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
with open(f"{pkg}/OverlayService.kt", "a", encoding="utf-8", newline="\n") as f:
    f.write(part_b)
print("Часть Б успешно дописана! Приложение v2.0 полностью готово!")