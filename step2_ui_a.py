pkg = "app/src/main/java/com/lera/avitov2"

part_a = """package com.lera.avitov2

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

    private val defaultTplChat = "Итого: 180 * {ШТ} = {СУММА} ₽\\nДелать объявление для оформления? 😊"
    private val defaultTplDesc = "Персональный набор для оформления заказа 🌸\\n" +
            "• Товар: Многоразовые трусики для приучения к горшку\\n" +
            "• Размер: {РАЗМЕР} ({ВЕС}, пояс {ПОЯС})\\n" +
            "• Количество: {ШТ} шт.\\n" +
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
"""
with open(f"{pkg}/OverlayService.kt", "w", encoding="utf-8", newline="\n") as f:
    f.write(part_a)
print("Часть А интерфейса записана без ошибок!")