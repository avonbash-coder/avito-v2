package com.lera.avitov2

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Random

class OverlayService : Service() {

    companion object {
        var instance: OverlayService? = null
        fun onImagePickedFromGallery(uri: Uri) {
            Handler(Looper.getMainLooper()).post {
                instance?.handleSelectedImage(uri)
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: TextView
    private lateinit var panelView: LinearLayout
    private var isPanelOpen = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var secChat: LinearLayout
    private lateinit var secLot: LinearLayout
    private lateinit var secStock: LinearLayout
    private lateinit var secPhoto: LinearLayout
    private lateinit var secSettings: LinearLayout

    private lateinit var etChatInput: EditText
    private lateinit var etAiOutput: EditText

    private var selectedSize = "L"
    private val selectedNumbers = LinkedHashSet<Int>()
    private lateinit var etLotChatOut: EditText
    private lateinit var etLotDescOut: EditText
    private lateinit var etTplChat: EditText
    private lateinit var etTplDesc: EditText

    private lateinit var stockContainer: LinearLayout

    private var currentBitmap: Bitmap? = null
    private lateinit var ivPhotoPreview: ImageView
    private lateinit var etPhotoBadge: EditText
    private lateinit var btnSavePhoto: Button

    private lateinit var etSbUrl: EditText
    private lateinit var etSbKey: EditText
    private lateinit var etZaiKey: EditText
    private lateinit var etZaiModel: EditText
    private lateinit var tvTestResult: TextView

    private var batchesJson = JSONArray()
    private var stockJson = JSONArray()
    private var settingsObj = JSONObject()
    private var stopWordsJson = JSONArray()

    private val defaultTplChat = "Итого: 180 * {ШТ} = {СУММА} ₽\nДелать объявление для оформления? 😊"
    private val defaultTplDesc = "Персональный набор для оформления заказа 🌸\n" +
            "• Товар: Многоразовые трусики для приучения к горшку\n" +
            "• Размер: {РАЗМЕР} ({ВЕС}, пояс {ПОЯС})\n" +
            "• Количество: {ШТ} шт.\n" +
            "Выбранные расцветки в наборе: {НОМЕРА}"

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        instance = this
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#6C5CE7"))
            setStroke(4, Color.WHITE)
        }
        bubbleView = TextView(this).apply {
            text = "ИИ"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = circleBg
            width = 130
            height = 130
        }

        val bubbleParams = WindowManager.LayoutParams(
            130, 130, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 320 }

        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = bubbleParams.x; initY = bubbleParams.y
                    touchX = event.rawX; touchY = event.rawY; true
                }
                MotionEvent.ACTION_MOVE -> {
                    bubbleParams.x = initX + (touchX - event.rawX).toInt()
                    bubbleParams.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(bubbleView, bubbleParams); true
                }
                MotionEvent.ACTION_UP -> {
                    if (Math.abs(event.rawX - touchX) < 15 && Math.abs(event.rawY - touchY) < 15) togglePanel()
                    true
                }
                else -> false
            }
        }

        buildPanelUI()

        val panelParams = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.94).toInt(),
            (resources.displayMetrics.heightPixels * 0.76).toInt(),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        windowManager.addView(panelView, panelParams)
        windowManager.addView(bubbleView, bubbleParams)
        loadSupabaseAsync()
    }

    private fun prefs() = getSharedPreferences("avito_v2_prefs", Context.MODE_PRIVATE)

    private fun buildPanelUI() {
        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F4F6F9"))
            visibility = View.GONE
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#6C5CE7"))
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvHeader = TextView(this).apply {
            text = "Авито Помощник"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnClose = Button(this).apply {
            text = "Свернуть ✕"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#5849BE"))
            setOnClickListener { togglePanel() }
        }
        topBar.addView(tvHeader); topBar.addView(btnClose)
        panelView.addView(topBar)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(8, 8, 8, 8)
        }
        val tabNames = listOf("🤖 ИИ", "📦 Лот", "📊 Склад", "🖼 Фото", "⚙️")
        tabNames.forEachIndexed { idx, name ->
            val b = Button(this).apply {
                text = name
                textSize = 12f
                setPadding(4, 12, 4, 12)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { showSection(idx) }
            }
            tabBar.addView(b)
        }
        panelView.addView(tabBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(20, 16, 20, 24)
        }
        val contentHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        secChat = buildChatSection()
        secLot = buildLotSection()
        secStock = buildStockSection()
        secPhoto = buildPhotoSection()
        secSettings = buildSettingsSection()

        contentHolder.addView(secChat)
        contentHolder.addView(secLot)
        contentHolder.addView(secStock)
        contentHolder.addView(secPhoto)
        contentHolder.addView(secSettings)

        scroll.addView(contentHolder)
        panelView.addView(scroll)
        showSection(0)
    }

    private fun showSection(index: Int) {
        secChat.visibility = if (index == 0) View.VISIBLE else View.GONE
        secLot.visibility = if (index == 1) View.VISIBLE else View.GONE
        secStock.visibility = if (index == 2) View.VISIBLE else View.GONE
        secPhoto.visibility = if (index == 3) View.VISIBLE else View.GONE
        secSettings.visibility = if (index == 4) View.VISIBLE else View.GONE
        if (index == 2) loadSupabaseAsync()
    }

    private fun makeInput(hintText: String, lines: Int = 1, isPassword: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText
            setBackgroundColor(Color.WHITE)
            setPadding(20, 16, 20, 16)
            textSize = 14f
            if (lines > 1) {
                minLines = lines
                gravity = Gravity.TOP or Gravity.START
            }
if (isPassword) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
lp.setMargins(0, 8, 0, 14)
layoutParams = lp
}
}
private fun makeActionBtn(label: String, colorHex: String, onClick: () -> Unit): Button {
return Button(this).apply {
text = label
setTextColor(Color.WHITE)
setBackgroundColor(Color.parseColor(colorHex))
setPadding(16, 20, 16, 20)
val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
lp.setMargins(0, 4, 0, 12)
layoutParams = lp
setOnClickListener { onClick() }
}
}
private fun buildChatSection(): LinearLayout {
val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
val rowTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
val btnRead = Button(this).apply {
text = "🔄 Считать чат"
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
setOnClickListener { etChatInput.setText(ScreenReaderService.grabAndAccumulate()) }
}
val btnClear = Button(this).apply {
text = "🗑 Очистить"
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
setOnClickListener {
ScreenReaderService.clearHistory()
etChatInput.setText("")
etAiOutput.setText("")
Toast.makeText(this@OverlayService, "История очищена", Toast.LENGTH_SHORT).show()
}
}
rowTop.addView(btnRead); rowTop.addView(btnClear)
box.addView(rowTop)
etChatInput = makeInput("Переписка с экрана Авито...", 4)
box.addView(etChatInput)
box.addView(makeActionBtn("✨ Сгенерировать ответ (Z.ai)", "#6C5CE7") { askAiAsync() })
etAiOutput = makeInput("Готовый ответ ИИ...", 5)
box.addView(etAiOutput)
box.addView(makeActionBtn("📋 Скопировать ответ и свернуть", "#00B894") {
copyToClipboard(etAiOutput.text.toString())
togglePanel()
})
return box
}
private fun buildLotSection(): LinearLayout {
val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
box.addView(TextView(this).apply { text = "1. Выберите размер:"; setTypeface(null, Typeface.BOLD) })
val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
listOf("S", "M", "L").forEach { sz ->
val b = Button(this).apply {
text = "Размер $sz"
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
setOnClickListener {
selectedSize = sz
recalcLotTexts()
Toast.makeText(this@OverlayService, "Выбран размер $sz", Toast.LENGTH_SHORT).show()
}
}
sizeRow.addView(b)
}
box.addView(sizeRow)
box.addView(TextView(this).apply {
text = "2. Отметьте номера расцветок:"
setTypeface(null, Typeface.BOLD)
setPadding(0, 12, 0, 4)
})
val numRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
for (n in 1..6) {
val cb = CheckBox(this).apply {
text = "№$n"
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
setOnCheckedChangeListener { _, isChecked ->
if (isChecked) selectedNumbers.add(n) else selectedNumbers.remove(n)
recalcLotTexts()
}
}
numRow.addView(cb)
}
box.addView(numRow)
box.addView(TextView(this).apply { text = "Сообщение в чат:"; setTypeface(null, Typeface.BOLD) })
etLotChatOut = makeInput("", 2)
box.addView(etLotChatOut)
box.addView(makeActionBtn("📋 Скопировать сообщение в чат", "#00B894") {
copyToClipboard(etLotChatOut.text.toString())
})
box.addView(TextView(this).apply { text = "Описание объявления:"; setTypeface(null, Typeface.BOLD) })
etLotDescOut = makeInput("", 5)
box.addView(etLotDescOut)
box.addView(makeActionBtn("📋 Скопировать описание лота", "#0984E3") {
copyToClipboard(etLotDescOut.text.toString())
})
box.addView(TextView(this).apply {
text = "✏️ Редактирование шаблонов (сохраняются навсегда):"
setTypeface(null, Typeface.BOLD)
setPadding(0, 16, 0, 4)
})
etTplChat = makeInput("Шаблон в чат", 2).apply { setText(prefs().getString("tpl_chat", defaultTplChat)) }
etTplDesc = makeInput("Шаблон описания", 5).apply { setText(prefs().getString("tpl_desc", defaultTplDesc)) }
box.addView(etTplChat)
box.addView(etTplDesc)
box.addView(makeActionBtn("💾 Сохранить шаблоны", "#6C5CE7") {
prefs().edit()
.putString("tpl_chat", etTplChat.text.toString())
.putString("tpl_desc", etTplDesc.text.toString())
.apply()
recalcLotTexts()
Toast.makeText(this, "Шаблоны сохранены! ✅", Toast.LENGTH_SHORT).show()
})
recalcLotTexts()
return box
}
private fun recalcLotTexts() {
val count = if (selectedNumbers.isEmpty()) 1 else selectedNumbers.size
val sum = 180 * count
val numsStr = if (selectedNumbers.isEmpty()) "не выбраны" else selectedNumbers.sorted().joinToString(", ") { "№ $it" }
val weightInfo = when (selectedSize) { "S" -> "0–9 кг"; "M" -> "8–12 кг"; else -> "11–18 кг" }
val waistInfo = when (selectedSize) { "S" -> "уточнить"; "M" -> "19–20 см, тянется до 50–52 см"; else -> "20–21 см, тянется до 54–56 см" }
val tplC = prefs().getString("tpl_chat", defaultTplChat) ?: defaultTplChat
val tplD = prefs().getString("tpl_desc", defaultTplDesc) ?: defaultTplDesc
etLotChatOut.setText(tplC.replace("{ШТ}", count.toString()).replace("{СУММА}", sum.toString()))
etLotDescOut.setText(
tplD.replace("{РАЗМЕР}", selectedSize)
.replace("{ВЕС}", weightInfo)
.replace("{ПОЯС}", waistInfo)
.replace("{ШТ}", count.toString())
.replace("{СУММА}", sum.toString())
.replace("{НОМЕРА}", numsStr)
)
}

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
OutputStreamWriter(conn.outputStream).use { it.write("{"quantity":$newQty}") }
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
stockSummary.append("${b.getString("batch_name")} (${b.getInt("price_per_unit")}₽). Вес: ${b.getString("weight_range")}. Замеры: ${b.getString("measurements")}. Остаток: ${if (avail.isEmpty()) "нет" else avail.joinToString(", ")} " +
") " +
}
val sysPrompt = "Ты — заботливая мама в декрете Лера, продаёшь новые многоразовые трусики для приучения к горшку на Авито из г. Стерлитамак. " +
" +
"Общайся тепло, вежливо, по делу. " +
Актуальный склад:
$stockSummary
" +
"Ткань и уход: ${settingsObj.optString("material_info")} " +
" +
"Доставка: ${settingsObj.optString("delivery_info")} " +
" +
"Личный опыт: ${settingsObj.optString("personal_experience")} " +
" +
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
put(JSONObject().put("role", "user").put("content", "Переписка из чата Авито: " +
$chatText")) " +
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
report.append("✅ Supabase: ОК (найдено размеров: ${arr.length()})")
} catch (e: Exception) {
report.append("❌ Supabase ошибка: ${e.message}")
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

}