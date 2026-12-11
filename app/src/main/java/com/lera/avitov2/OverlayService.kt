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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

class OverlayService : Service() {

    companion object {
        var instance: OverlayService? = null
        fun onGalleryImagePicked(base64: String) {
            Handler(Looper.getMainLooper()).post { instance?.handlePickedImage(base64) }
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var bubble: TextView
    private lateinit var panel: LinearLayout
    private var isOpen = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val sections = mutableMapOf<String, View>()
    private val tabButtons = mutableMapOf<String, TextView>()

    private lateinit var etChatInput: EditText
    private lateinit var etAiOutput: EditText

    private var selectedSize = "L"
    private var qtyBoy = 0
    private var qtyGirl = 0
    private var commissionPct = 8.5
    private lateinit var tvQtyBoy: TextView
    private lateinit var tvQtyGirl: TextView
    private lateinit var tvLotFinance: TextView
    private lateinit var etClientName: EditText
    private lateinit var etClientCity: EditText
    private lateinit var spDelivery: Spinner
    private lateinit var etCommCustom: EditText
    private lateinit var etFirstMsg: EditText
    private lateinit var etLotOutput: EditText
    private val sizeBtns = mutableMapOf<String, TextView>()

    private var ordersSubTab = "sold"
    private lateinit var ordersListBox: LinearLayout
    private lateinit var tvOrdersSummary: TextView
    private lateinit var btnSubSold: TextView
    private lateinit var btnSubWait: TextView

    private lateinit var stockListBox: LinearLayout
    private lateinit var incomeLogBox: LinearLayout
    private lateinit var incomeBox: LinearLayout
    private var incomeSize = "L"
    private lateinit var etIncBoy: EditText
    private lateinit var etIncGirl: EditText

    private var currentPhotoB64: String? = null
    private lateinit var etPhotoBadge: EditText
    private lateinit var ivPhotoPreview: ImageView

    private lateinit var etSbUrl: EditText
    private lateinit var etSbKey: EditText
    private lateinit var etZaiKey: EditText
    private lateinit var spZaiModel: Spinner
    private lateinit var tvTestResult: TextView
    private var availableModels = mutableListOf("glm-4.7-flash", "glm-4.5-flash", "glm-4.6v-flash", "glm-4.5-air", "glm-4.5", "glm-5.3-flash")

    private var batchesJson = JSONArray()
    private var stockJson = JSONArray()
    private var incomeLogJson = JSONArray()
    private var settingsObj = JSONObject()
    private var stopWordsJson = JSONArray()

    override fun onBind(intent: Intent?): IBinder? = null
    private fun prefs() = getSharedPreferences("avito_prefs", Context.MODE_PRIVATE)

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        instance = this
        startFgNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

        bubble = TextView(this).apply {
            text = "ИИ"; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#6C5CE7")); setPadding(28, 28, 28, 28)
        }

        val bParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 20; y = 260 }

        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
        bubble.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = bParams.x; iy = bParams.y; tx = ev.rawX; ty = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    bParams.x = ix + (tx - ev.rawX).toInt(); bParams.y = iy + (ev.rawY - ty).toInt()
                    wm.updateViewLayout(bubble, bParams); true
                }
                MotionEvent.ACTION_UP -> {
                    if (Math.abs(ev.rawX - tx) < 15 && Math.abs(ev.rawY - ty) < 15) togglePanel(); true
                }
                else -> false
            }
        }

        buildMainPanel()

        val pParams = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.95).toInt(),
            (resources.displayMetrics.heightPixels * 0.78).toInt(),
            overlayType, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        wm.addView(panel, pParams)
        wm.addView(bubble, bParams)
        loadAllDataAsync()
    }

    private fun buildMainPanel() {
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#F4F6F9")); visibility = View.GONE
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.parseColor("#6C5CE7")); setPadding(24, 14, 24, 14); gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Авито Помощник ИИ"; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "Свернуть ✕"; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#5243C2")); setPadding(20, 10, 20, 10)
            setOnClickListener { togglePanel() }
        })
        panel.addView(header)

        val tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.parseColor("#E0E4EC")); setPadding(6, 6, 6, 6)
        }
        val tabs = listOf("chat" to "🤖 ИИ", "lot" to "📦 Лот", "orders" to "💰 Заказы", "stock" to "📊 Склад", "photo" to "🖼 Фото", "settings" to "⚙️")
        for ((key, label) in tabs) {
            val tb = TextView(this).apply {
                text = label; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(4, 14, 4, 14)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { switchTab(key) }
            }
            tabButtons[key] = tb; tabsBar.addView(tb)
        }
        panel.addView(tabsBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f); setPadding(16, 16, 16, 16)
        }
        val container = FrameLayout(this)
        sections["chat"] = buildChatSection()
        sections["lot"] = buildLotSection()
        sections["orders"] = buildOrdersSection()
        sections["stock"] = buildStockSection()
        sections["photo"] = buildPhotoSection()
        sections["settings"] = buildSettingsSection()
        sections.values.forEach { container.addView(it) }
        scroll.addView(container); panel.addView(scroll); switchTab("chat")
    }

    private fun switchTab(active: String) {
        for ((k, v) in sections) v.visibility = if (k == active) View.VISIBLE else View.GONE
        for ((k, b) in tabButtons) {
            b.setBackgroundColor(if (k == active) Color.parseColor("#6C5CE7") else Color.TRANSPARENT)
            b.setTextColor(if (k == active) Color.WHITE else Color.parseColor("#222222"))
        }
        if (active == "orders") loadOrdersAndWaitlistAsync()
        if (active == "stock") loadAllDataAsync()
    }

    private fun buildChatSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "Переписка с экрана Авито:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(makeSmallBtn("🔄 Считать", "#DFE6E9", "#222222") {
            val txt = ScreenReaderService.grabAvitoChatText()
            etChatInput.setText(if (txt.isNotEmpty()) txt else "Откройте диалог в Авито и нажмите Считать")
            autoFillClientFromScreen(txt)
        })
        box.addView(topRow)
        etChatInput = makeMultilineInput("Текст чата...", 3); box.addView(etChatInput)
        box.addView(makeActionBtn("✨ Сгенерировать ответ ИИ", "#6C5CE7") { askAiAsync() })
box.addView(TextView(this).apply { text = "Готовый ответ (можно править):"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 12, 0, 4) })
etAiOutput = makeMultilineInput("Здесь появится ответ...", 5); box.addView(etAiOutput)
box.addView(makeActionBtn("📋 Скопировать ответ", "#00B894") { copyToClipboard(etAiOutput.text.toString()) })
return box
}
private fun buildLotSection(): LinearLayout {
val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
box.addView(TextView(this).apply { text = "1. Выберите размер:"; typeface = Typeface.DEFAULT_BOLD })
val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 6, 0, 10) }
for (sz in listOf("S", "M", "L")) {
val btn = TextView(this).apply {
text = "Размер $sz"; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; setPadding(12, 16, 12, 16)
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 0, 4, 0) }
setOnClickListener { selectSize(sz) }
}
sizeBtns[sz] = btn; sizeRow.addView(btn)
}
box.addView(sizeRow)
box.addView(TextView(this).apply { text = "2. Количество по полу (180 ₽/шт):"; typeface = Typeface.DEFAULT_BOLD })
val countersRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 6, 0, 10) }
val boyCard = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); setPadding(12, 10, 12, 10); gravity = Gravity.CENTER
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 6, 0) }
}
boyCard.addView(TextView(this).apply { text = "👦 Мальчик (М)"; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#0984E3")) })
val boyCtrl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 6, 0, 0) }
boyCtrl.addView(makeSmallBtn(" - ", "#DFE6E9", "#222222") { if (qtyBoy > 0) { qtyBoy--; updateLotCalculations() } })
tvQtyBoy = TextView(this).apply { text = "0"; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setPadding(22, 0, 22, 0) }
boyCtrl.addView(tvQtyBoy)
boyCtrl.addView(makeSmallBtn(" + ", "#0984E3", "#FFFFFF") { qtyBoy++; updateLotCalculations() })
boyCard.addView(boyCtrl)
val girlCard = LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); setPadding(12, 10, 12, 10); gravity = Gravity.CENTER
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(6, 0, 0, 0) }
}
girlCard.addView(TextView(this).apply { text = "👧 Девочка (Д)"; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E84393")) })
val girlCtrl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 6, 0, 0) }
girlCtrl.addView(makeSmallBtn(" - ", "#DFE6E9", "#222222") { if (qtyGirl > 0) { qtyGirl--; updateLotCalculations() } })
tvQtyGirl = TextView(this).apply { text = "0"; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setPadding(22, 0, 22, 0) }
girlCtrl.addView(tvQtyGirl)
girlCtrl.addView(makeSmallBtn(" + ", "#E84393", "#FFFFFF") { qtyGirl++; updateLotCalculations() })
girlCard.addView(girlCtrl)
countersRow.addView(boyCard); countersRow.addView(girlCard); box.addView(countersRow)
etClientName = makeInput("Имя клиентки (авто из чата или вручную)", "")
etClientCity = makeInput("Город получателя (например: Уфа)", "")
box.addView(etClientName); box.addView(etClientCity)
val delRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
spDelivery = Spinner(this).apply {
setBackgroundColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
}
spDelivery.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Авито Доставка", "Яндекс Доставка", "5Post", "Почта России", "СДЭК", "DPD"))
delRow.addView(spDelivery)
etCommCustom = EditText(this).apply {
hint = "Ком. %"; setText("8.5"); inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
setBackgroundColor(Color.WHITE); setPadding(14, 12, 14, 12)
layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f).apply { setMargins(8, 0, 0, 0) }
addTextChangedListener(object : TextWatcher {
override fun afterTextChanged(s: Editable?) {
commissionPct = s?.toString()?.replace(",", ".")?.toDoubleOrNull() ?: 8.5
updateLotCalculations()
}
override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
})
}
delRow.addView(etCommCustom); box.addView(delRow)
tvLotFinance = TextView(this).apply {
text = "Итого: 0 ₽ | Комиссия: 0 ₽ | Доход: 0 ₽"; typeface = Typeface.DEFAULT_BOLD
setTextColor(Color.parseColor("#2D3436")); setPadding(0, 8, 0, 6)
}
box.addView(tvLotFinance)
etLotOutput = makeMultilineInput("Текст для отправки клиентке...", 3); box.addView(etLotOutput)
box.addView(makeActionBtn("📋 Скопировать текст для клиентки", "#00B894") { copyToClipboard(etLotOutput.text.toString()) })
box.addView(makeActionBtn("📉 Списать со склада и записать заказ", "#6C5CE7") { writeOffOrderAsync() })
etFirstMsg = makeInput("Первое сообщение клиентки (для поиска в Авито)", ""); box.addView(etFirstMsg)
box.addView(makeActionBtn("⏳ Нет в наличии -> В лист ожидания", "#E17055") { addToWaitlistAsync() })
selectSize("L")
return box
}
