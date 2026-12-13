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
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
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
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

class OverlayService : Service() {

    companion object {
        var instance: OverlayService? = null

        fun onImagePickedFromGallery(b64: String) {
            Handler(Looper.getMainLooper()).post { instance?.handlePickedImage(b64) }
        }
    }

    // ══════════ Окно, панель, вкладки ══════════
    private lateinit var wm: WindowManager
    private lateinit var bubble: TextView
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private var isOpen = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sections = mutableMapOf<String, LinearLayout>()
    private val sectionKeys = listOf(
        "avitems", "avchats", "orders", "income", "stock",
        "menu", "chat", "lot", "photo", "settings", "about",
        "soon_items", "soon_demand", "soon_stats", "soon_reviews",
        "soon_returns", "soon_texts", "soon_titles", "soon_analysis"
    )
    // ══════════ WB-оформление: навигация, шрифт, бейдж ══════════
    private lateinit var topTitle: TextView
    private lateinit var topSearch: EditText
    private lateinit var chatBadge: TextView
    private val navIconKind = linkedMapOf(
        "avitems" to "home",
        "avchats" to "chat",
        "orders" to "orders",
        "stock" to "stock",
        "menu" to "menu"
    )
    private val navIconViews = mutableMapOf<String, ImageView>()
    private var fontRegular: Typeface? = null
    private var fontSemi: Typeface? = null
    private var fontBold: Typeface? = null
    private var fontsReady = false
    private var currentSection = "avitems"
    private var reserveMode = false
    private var lastUnread = 0
    private var avChatsCache: JSONArray? = null
    private var ordersCache = JSONArray()
    private var waitCache = JSONArray()

    // ══════════ Данные Supabase ══════════
    private var batchesJson = JSONArray()
    private var stockJson = JSONArray()
    private var incomeLogJson = JSONArray()
    private var settingsObj = JSONObject()
    private var stopWordsJson = JSONArray()
    private var availableModels = mutableListOf("glm-4.7-flash", "glm-4.5-flash", "glm-4.6v-flash", "glm-4.5-air", "glm-4.5")

    // ══════════ Вкладка ИИ ══════════
    private lateinit var etChatInput: EditText
    private lateinit var etAiOutput: EditText

    // ══════════ Вкладка Живые чаты ══════════
    private lateinit var panelScroll: ScrollView
    private lateinit var tvAvChatsStatus: TextView
    private lateinit var listAvChats: LinearLayout
    private lateinit var boxAvConv: LinearLayout
    private lateinit var tvAvConvTitle: TextView
    private lateinit var boxAvMsgs: LinearLayout
    private lateinit var etAvDraft: EditText
    private lateinit var tvAvSendStatus: TextView
    private var avCurrentChatId: String? = null
    private var avCurrentChatTitle = ""
    private var avLastTranscript = ""

    // ══════════ Резервный чат ИИ + карточки Главной ══════════
    private lateinit var reserveStatus: TextView
    private lateinit var reserveChatsList: LinearLayout
    private lateinit var reserveConvBox: LinearLayout
    private lateinit var tvReserveConvTitle: TextView
    private lateinit var reserveMsgsBox: LinearLayout
    private lateinit var etReserveBuyerMsg: EditText
    private lateinit var etReserveAiOut: EditText
    private lateinit var tvReserveSendStatus: TextView
    private lateinit var btnReserveSend: TextView
    private lateinit var tvHomeOrders: TextView
    private lateinit var tvHomeIncome: TextView
    private lateinit var tvHomeStock: TextView
    private lateinit var tvHomeUnread: TextView

    // ══════════ Вкладка Мои объявления ══════════
    private lateinit var tvAvItemsStatus: TextView
    private lateinit var avItemsSummary: TextView
    private lateinit var avItemsBox: LinearLayout

    // ══════════ Вкладка Лот ══════════
    private var selectedSize = "L"
    private val sizeBtns = mutableMapOf<String, TextView>()
    private var qtyBoy = 0
    private var qtyGirl = 0
    private var commissionPct = 8.5
    private lateinit var tvQtyBoy: TextView
    private lateinit var tvQtyGirl: TextView
    private lateinit var tvLotFinance: TextView
    private lateinit var etLotOutput: EditText
    private lateinit var etClientName: EditText
    private lateinit var etClientCity: EditText
    private lateinit var etFirstMsg: EditText
    private lateinit var spDelivery: Spinner
    private lateinit var etCommission: EditText

    // ══════════ Вкладка Заказы ══════════
    private lateinit var btnSubSold: TextView
    private lateinit var btnSubWait: TextView
    private var ordersSubTab = "sold"
    private lateinit var tvOrdersSummary: TextView
    private lateinit var ordersListBox: LinearLayout
    private lateinit var dateFilterBox: LinearLayout
    private lateinit var etDateFrom: EditText
    private lateinit var etDateTo: EditText
    private var periodMode = "all"
    private var lastSoldReport = ""
    private var lastWaitReport = ""
    private var lastStockWarnings: List<String> = emptyList()
    private lateinit var waitEditBox: LinearLayout
    private lateinit var etWaitEditName: EditText
    private lateinit var spWaitEditSize: Spinner
    private lateinit var etWaitEditBoy: EditText
    private lateinit var etWaitEditGirl: EditText
    private lateinit var etWaitEditMsg: EditText
    private var editingWaitId = -1
    private var pendingDeleteWaitId = -1

    // ══════════ Вкладка Доход ══════════
    private lateinit var btnIncAll: TextView
    private lateinit var btnIncMonth: TextView
    private var incomeMode = "all"
    private lateinit var tvIncomePlate: TextView
    private lateinit var tvIncomeSub: TextView
    private lateinit var tvIncomeBreakdown: TextView

    // ══════════ Вкладка Склад ══════════
    private lateinit var incomeBox: LinearLayout
    private lateinit var stockListBox: LinearLayout
    private lateinit var incomeLogBox: LinearLayout
    private lateinit var etIncBoy: EditText
    private lateinit var etIncGirl: EditText
    private var incomeSize = "L"

    // ══════════ Вкладка Фото ══════════
    private var currentBitmap: Bitmap? = null
    private var currentPhotoB64: String? = null
    private lateinit var ivPhotoPreview: ImageView
    private lateinit var etPhotoBadge: EditText

    // ══════════ Вкладка Настройки ══════════
    private lateinit var etSbUrl: EditText
    private lateinit var etSbKey: EditText
    private lateinit var etZaiKey: EditText
    private lateinit var spZaiModel: Spinner
    private lateinit var etMinStock: EditText
    private lateinit var tvTestResult: TextView
    private lateinit var etAvitoClientId: EditText
    private lateinit var etAvitoClientSecret: EditText
    private lateinit var tvAvitoResult: TextView
    private lateinit var tvAvitoStats: TextView
    private lateinit var etAvito2ClientId: EditText
    private lateinit var etAvito2ClientSecret: EditText
    private lateinit var tvAvito2Result: TextView

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        instance = this
        startFgNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColors(intArrayOf(Color.parseColor("#CB11AB"), Color.parseColor("#7D256F")))
            orientation = GradientDrawable.Orientation.TL_BR
            setStroke(2, Color.WHITE)
        }
        bubble = TextView(this).apply {
            text = "ИИ"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = circleBg
            alpha = 0.9f
            width = px(48)
            height = px(48)
        }

        bubbleParams = WindowManager.LayoutParams(
            px(48), px(48), overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = px(14); y = px(300) }

        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        var downAt = 0L; var moved = false
        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = bubbleParams.x; initY = bubbleParams.y
                    touchX = event.rawX; touchY = event.rawY
                    downAt = System.currentTimeMillis(); moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(event.rawX - touchX) > 12 || Math.abs(event.rawY - touchY) > 12) moved = true
                    bubbleParams.x = initX + (touchX - event.rawX).toInt()
                    bubbleParams.y = initY + (event.rawY - touchY).toInt()
                    wm.updateViewLayout(bubble, bubbleParams); true
                }
                MotionEvent.ACTION_UP -> {
                    val held = System.currentTimeMillis() - downAt
                    when {
                        held > 600 && !moved -> hideBubbleUntilRestart()
                        !moved -> openReserveChat()
                        else -> snapBubbleToEdge()
                    }
                    true
                }
                else -> false
            }
        }

        buildPanelUI()

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        wm.addView(panel, panelParams)
        prefs().edit().putBoolean("ai_bubble_hidden", false).apply()
        updateBubbleVisibility()
        loadAllDataAsync()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("OPEN_APP", false) == true) {
            mainHandler.post { openAppUI() }
        }
        return START_STICKY
    }

    private fun prefs() = getSharedPreferences("avito_v2_prefs", Context.MODE_PRIVATE)

    private fun buildPanelUI() {
        loadGolosFonts()
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(PAGE_BG))
            visibility = View.GONE
        }

        val statusBarH = sysDimen("status_bar_height").takeIf { it > 0 } ?: px(30)
        val topWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColors(intArrayOf(Color.parseColor(HEADER_PINK), Color.parseColor("#7D256F")))
                orientation = GradientDrawable.Orientation.TL_BR
            }
            setPadding(px(16), statusBarH + px(10), px(16), px(12))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topTitle = TextView(this).apply {
            text = "Главная"
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(topTitle)
        topBar.addView(TextView(this).apply {
            text = "🔔"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(px(40), px(40)).apply { setMargins(0, 0, px(10), 0) }
            setOnClickListener { showSection("avchats") }
        })
        topBar.addView(TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#780D72")) }
            layoutParams = LinearLayout.LayoutParams(px(40), px(40))
            setOnClickListener { togglePanel() }
        })
        topWrap.addView(topBar)
        topSearch = EditText(this).apply {
            hint = "🔍 Поиск"
            setSingleLine(true)
            setTextColor(Color.parseColor("#C7C7D1"))
            setHintTextColor(Color.parseColor("#8E8E93"))
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = px(24).toFloat() }
            setPadding(px(16), 0, px(16), 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(48)).apply { setMargins(0, px(10), 0, px(2)) }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    when (currentSection) {
                        "avchats" -> if ((if (reserveMode) reserveChatsList else listAvChats).visibility == View.VISIBLE) avChatsCache?.let { renderAvChatsList(it) }
                        "orders" -> if (ordersSubTab == "sold") { if (ordersCache.length() > 0) renderSoldOrders(ordersCache) } else { if (waitCache.length() > 0) renderWaitlist(waitCache) }
                        "stock" -> renderStockUI()
                    }
                    normalizePanel()
                }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
            setOnClickListener { if (currentSection == "avitems") showSection("avchats") }
        }
        topWrap.addView(topSearch)
        panel.addView(topWrap)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(20, 16, 20, 24)
        }
        val contentHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections["avitems"] = buildAvItemsSection()
        sections["avchats"] = buildAvChatsSection()
        sections["orders"] = buildOrdersSection()
        sections["income"] = buildIncomeSection()
        sections["stock"] = buildStockSection()
        sections["menu"] = buildMenuSection()
        sections["chat"] = buildReserveSection()
        sections["lot"] = buildLotSection()
        sections["photo"] = buildPhotoSection()
        sections["settings"] = buildSettingsSection()
        sections["about"] = buildAboutSection()
        sections["soon_items"] = buildSoonSection("🛠 Работа с объявлениями",
            "Сделаю в следующих сборках: смена цены прямо из приложения (API Авито это умеет), услуги продвижения, ИИ подготовит заголовок и описание для копирования в кабинет. Создание новых объявлений через официальный API закрыто — только через кабинет Авито.")
        sections["soon_demand"] = buildSoonSection("📊 Аналитика спроса",
            "Сделаю в следующих сборках: вставка поисковых запросов из твоего инструмента (скопировала — вставила), график по дням, история по городам и ИИ-выводы («спрос растёт — поднимай цену»). Важно: официального API по аналитике спроса у Авито нет, поэтому вставка, а не живые данные.")
        sections["soon_stats"] = buildSoonSection("📈 Статистика и уровень сервиса",
            "Сделаю в следующих сборках: сводка за 7/30 дней по всем объявлениям и карточка уровня сервиса, куда раз в неделю вносишь проценты — приложение будет хранить и показывать динамику. Пока статистика по объявлениям живёт в «Мои объявления».")
        sections["soon_reviews"] = buildSoonSection("⭐ Отзывы",
            "Сделаю в следующих сборках: список отзывов из API Авито, черновик ответа ИИ по твоему шаблону благодарности и отправка ответа прямо из приложения, плюс сообщение покупателю «написала вам отзыв, буду благодарна за ваш».")
        sections["soon_returns"] = buildSoonSection("↩️ Возвраты",
            "Сделаю в следующих сборках: все заказы с пометкой «Возврат» соберутся сюда — суммы, размеры, даты. Кнопка «Возврат / Отказ» уже работает в разделе «Заказы».")
        sections["soon_texts"] = buildSoonSection("📝 Уникализация текстов",
            "Сделаю в следующих сборках: вставляешь описание — ИИ переписывает его в 2–3 уникальных варианта, чтобы Авито не считал объявления дублями.")
        sections["soon_titles"] = buildSoonSection("🎯 Подбор заголовков",
            "Сделаю в следующих сборках: варианты заголовков на основе частотных поисковых запросов (из «Аналитики спроса») и ИИ.")
        sections["soon_analysis"] = buildSoonSection("🔍 Анализ объявлений",
            "Сделаю в следующих сборках: ИИ-разбор твоих объявлений и конкурентов — вставила текст, получила сильные и слабые стороны и чем перебить.")
        for (key in sectionKeys) contentHolder.addView(sections.getValue(key))
        scroll.addView(contentHolder)
        panelScroll = scroll
        panel.addView(scroll)

        val navBarH = sysDimen("navigation_bar_height").takeIf { it > 0 } ?: px(24)
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor(PAGE_BG))
            setPadding(px(10), px(8), px(10), navBarH.coerceAtLeast(px(12)))
            gravity = Gravity.CENTER_VERTICAL
        }
        for ((k, kind) in navIconKind) bottomBar.addView(buildNavItem(k, kind))
        panel.addView(bottomBar)
        showSection("avitems")
        normalizePanel()
    }

    private fun showSection(key: String) {
        currentSection = key
        reserveMode = (key == "chat")
        for (k in sectionKeys) {
            val v = sections[k] ?: continue
            v.visibility = if (k == key) View.VISIBLE else View.GONE
        }
        for ((k, iv) in navIconViews) {
            iv.setImageDrawable(drawNavIcon(navIconKind[k] ?: "home", k == key))
        }
        topTitle.text = when (key) {
            "avitems" -> homeCityName()
            "avchats" -> "Чаты"
            "orders" -> "Заказы"
            "income" -> "Доход"
            "stock" -> "Склад"
            "menu" -> "Меню"
            "chat" -> "Резервный чат ИИ"
            "lot" -> "Лот"
            "photo" -> "Фото"
            "settings" -> "Настройки"
            "about" -> "О приложении"
            "soon_items" -> "Работа с объявлениями"
            "soon_demand" -> "Аналитика спроса"
            "soon_stats" -> "Статистика"
            "soon_reviews" -> "Отзывы"
            "soon_returns" -> "Возвраты"
            "soon_texts" -> "Уникализация текстов"
            "soon_titles" -> "Подбор заголовков"
            "soon_analysis" -> "Анализ объявлений"
            else -> "Авито Помощник"
        }
        if (::topSearch.isInitialized) {
            topSearch.hint = when (key) {
                "avchats" -> "🔍 Поиск по чатам"
                "orders" -> "🔍 Поиск по заказам"
                "stock" -> "🔍 Поиск по складу"
                else -> "🔍 Поиск"
            }
            topSearch.visibility = if (key == "avitems" || key == "avchats" || key == "orders" || key == "stock") View.VISIBLE else View.GONE
            if (topSearch.text.isNotEmpty()) topSearch.setText("")
        }
        try { panelScroll.scrollTo(0, 0) } catch (_: Exception) {}
        when (key) {
            "stock" -> loadAllDataAsync()
            "orders" -> loadOrdersAndWaitlistAsync()
            "avchats" -> loadAvitoChatsAsync()
            "avitems" -> {
                loadAvitoItemsAsync()
                loadOrdersAndWaitlistAsync()
                refreshUnreadBadgeAsync()
            }
            "income" -> loadIncomeAsync()
            "chat" -> loadAvitoChatsAsync()
        }
        if (key == "avchats") refreshUnreadBadgeAsync()
    }

    private fun switchTab(key: String) {
        showSection(key)
    }

    private fun buildMenuSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply {
            text = "Все разделы"; textSize = 12.5f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 2, 0, 10)
        })
        addMenuRow(box, "📢", "Мои объявления", "Живые данные Авито: просмотры и контакты", "avitems")
        addMenuRow(box, "🛠", "Работа с объявлениями", "Цены, продвижение, тексты — скоро", "soon_items")
        addMenuRow(box, "💬", "Сообщения с ИИ", "Живые чаты Авито с черновиком ответа", "avchats")
        addMenuRow(box, "🧾", "Резервный чат ИИ", "Список чатов, ИИ-ответ и отправка", "chat")
        addMenuSwitchRow(box, "🟣", "Запасная кнопка ИИ", "Круглая кнопка «ИИ» поверх экрана")
        addMenuRow(box, "📦", "Заказы и заявки", "Продажи и лист ожидания", "orders")
        addMenuRow(box, "⏳", "Лист ожидания", "Кто ждёт привоз", "wait")
        addMenuRow(box, "📊", "Аналитика спроса", "Вставка запросов и ИИ-выводы — скоро", "soon_demand")
        addMenuRow(box, "📈", "Статистика и уровень сервиса", "Сводка за 7/30 дней — скоро", "soon_stats")
        addMenuRow(box, "🧮", "Лот", "Быстрый расчёт заказа", "lot")
        addMenuRow(box, "⭐", "Отзывы", "Ответы ИИ на отзывы — скоро", "soon_reviews")
        addMenuRow(box, "↩️", "Возвраты", "Возвраты и отказы — скоро", "soon_returns")
        addMenuRow(box, "💰", "Доход", "Выручка и чистый доход", "income")
        addMenuRow(box, "🗄", "Склад", "Остатки по размерам и приход", "stock")
        addMenuRow(box, "🖼", "Уникализация фото", "Фото перед публикацией", "photo")
        addMenuRow(box, "📝", "Уникализация текстов", "ИИ перепишет описание — скоро", "soon_texts")
        addMenuRow(box, "🎯", "Подбор заголовков", "Частотные запросы + ИИ — скоро", "soon_titles")
        addMenuRow(box, "🔍", "Анализ объявлений", "Твои и конкурентов — скоро", "soon_analysis")
        addMenuRow(box, "⚙️", "Настройки", "Ключи и проверка связи", "settings")
        addMenuRow(box, "ℹ️", "О приложении (v3.7)", "Что умеет помощник", "about")
        box.addView(TextView(this).apply {
            text = "Авито Помощник v3.7 — тёмная тема в стиле WB"; textSize = 11f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 14, 0, 0)
        })
        return box
    }

    private fun addMenuRow(parent: LinearLayout, icon: String, label: String, sub: String, key: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(6), px(12), px(6), px(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                if (key == "wait") {
                    ordersSubTab = "wait"
                    showSection("orders")
                } else showSection(key)
            }
        }
        val tile = TextView(this).apply {
            text = icon; textSize = 20f; gravity = Gravity.CENTER
            background = roundedBg(CARD_BG, 14)
            layoutParams = LinearLayout.LayoutParams(px(46), px(46))
        }
        row.addView(tile)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), 0, 0, 0) }
        col.addView(TextView(this).apply {
            text = label; typeface = Typeface.DEFAULT_BOLD; textSize = 14f
        })
        col.addView(TextView(this).apply {
            text = sub; textSize = 11.5f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 2, 0, 0)
        })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (key.startsWith("soon")) {
            row.addView(TextView(this).apply {
                text = "скоро"; textSize = 10f; setTextColor(Color.WHITE)
                background = roundedBg(PURPLE_BTN, 10); setPadding(8, 3, 8, 3)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, px(8), 0) }
            })
        }
        row.addView(TextView(this).apply {
            text = "›"; textSize = 18f; setTextColor(Color.parseColor("#6E6E78")); typeface = Typeface.DEFAULT_BOLD
        })
        parent.addView(row)
        parent.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(DIVIDER_BG))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)).apply { setMargins(px(66), 0, 0, 0) }
        })
    }

    private fun addMenuSwitchRow(parent: LinearLayout, icon: String, label: String, sub: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(6), px(12), px(6), px(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val tile = TextView(this).apply {
            text = icon; textSize = 20f; gravity = Gravity.CENTER
            background = roundedBg(CARD_BG, 14)
            layoutParams = LinearLayout.LayoutParams(px(46), px(46))
        }
        row.addView(tile)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), 0, 0, 0) }
        col.addView(TextView(this).apply {
            text = label; typeface = Typeface.DEFAULT_BOLD; textSize = 14f
        })
        col.addView(TextView(this).apply {
            text = sub; textSize = 11.5f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 2, 0, 0)
        })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = (prefs().getString("ai_bubble_enabled", "1") ?: "1") != "0"
            setOnClickListener {
                prefs().edit().putString("ai_bubble_enabled", if (isChecked) "1" else "0").apply()
                updateBubbleVisibility()
                Toast.makeText(this@OverlayService, if (isChecked) "Запасная кнопка включена" else "Запасная кнопка выключена", Toast.LENGTH_SHORT).show()
            }
        })
        parent.addView(row)
        parent.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(DIVIDER_BG))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1)).apply { setMargins(px(66), 0, 0, 0) }
        })
    }

    private fun buildSoonSection(title: String, body: String): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#FFFFFF", 16)
            setPadding(16, 14, 16, 16)
        }
        card.addView(TextView(this).apply { text = title; typeface = Typeface.DEFAULT_BOLD; textSize = 15f })
        card.addView(TextView(this).apply {
            text = body; textSize = 12.5f; setTextColor(Color.DKGRAY); setPadding(0, 8, 0, 8)
        })
        card.addView(TextView(this).apply {
            text = "В планах — скажи «делаем», и этот раздел приедет в следующей сборке."
            textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#8D297F"))
        })
        box.addView(card)
        return box
    }

    private fun buildAboutSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(CARD_BG, 16)
            setPadding(16, 16, 16, 16)
        }
        card.addView(TextView(this).apply { text = "Авито Помощник ИИ — v3.7"; typeface = Typeface.DEFAULT_BOLD; textSize = 16f })
        card.addView(TextView(this).apply {
            text = "Что нового в v3.7:\n• Широкие кнопки в стиле WB — крупные оранжевые действия и удобные «+/−»\n• Активная вкладка внизу подсвечивается сиреневым\n• Верхний бар с поиском по чатам, заказам и складу\n• Обычное приложение: открывается сразу по иконке\n• Резервный чат ИИ и запасная круглая кнопка «ИИ»\n• Разделы Главная, Заказы и Склад с живыми данными"
            textSize = 13f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 10, 0, 10)
        })
        card.addView(TextView(this).apply {
            text = "Все ключи, склад и заказы хранятся там же, где раньше. Ничего перенастраивать не нужно."
            textSize = 12f; setTextColor(Color.parseColor(TXT_SEC))
        })
        box.addView(card)
        return box
    }

    private fun buildReserveSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val listTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listTop.addView(TextView(this).apply {
            text = "💬 Чаты Авито:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        listTop.addView(makeSmallBtn("🔄 Обновить", "#F1F1F5", "#222222") { loadAvitoChatsAsync() })
        box.addView(listTop)
        reserveStatus = TextView(this).apply {
            text = "Нажми «Обновить» — загружу активные чаты Авито."; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 6, 0, 8)
        }
        box.addView(reserveStatus)
        reserveChatsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(reserveChatsList)

        reserveConvBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        val convTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 8, 0, 4) }
        convTop.addView(makeSmallBtn("↩ К списку", "#F1F1F5", "#222222") {
            reserveConvBox.visibility = View.GONE
            reserveChatsList.visibility = View.VISIBLE
        })
        tvReserveConvTitle = TextView(this).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 13f; setPadding(10, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        convTop.addView(tvReserveConvTitle)
        reserveConvBox.addView(convTop)
        reserveMsgsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 6, 0, 6) }
        reserveConvBox.addView(reserveMsgsBox)

        reserveConvBox.addView(TextView(this).apply {
            text = "✉️ Сообщение покупателя (можно вписать вручную):"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 10, 0, 4)
        })
        etReserveBuyerMsg = makeInput("Сообщение покупателя", "")
        reserveConvBox.addView(etReserveBuyerMsg)
        reserveConvBox.addView(makeActionBtn("✨ Сгенерировать ответ") { genAvChatDraftAsync() })
        etReserveAiOut = makeMultilineInput("Готовый ответ ИИ — можно отредактировать...", 4)
        reserveConvBox.addView(etReserveAiOut)
        reserveConvBox.addView(makeActionBtn("📋 Копировать") { copyToClipboard(etReserveAiOut.text.toString()) })
        btnReserveSend = makeActionBtn("📤 Отправить в чат") {
            if (avCurrentChatId == null) { tvReserveSendStatus.text = "Сначала выбери чат из списка."; return@makeActionBtn }
            sendAvChatMessageAsync()
        }
        btnReserveSend.alpha = 0.5f
        reserveConvBox.addView(btnReserveSend)
        tvReserveSendStatus = TextView(this).apply {
            textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#8D297F")); setPadding(0, 2, 0, 8)
        }
        reserveConvBox.addView(tvReserveSendStatus)
        box.addView(reserveConvBox)

        box.addView(TextView(this).apply {
            text = "📖 Запасной способ — считать переписку с экрана Авито:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 14, 0, 4)
        })
        val rowTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowTop.addView(makeSmallBtn("🔄 Считать чат", "#CB11AB", "#FFFFFF") {
            val txt = ScreenReaderService.grabAvitoChatText()
            etChatInput.setText(txt)
            autoFillClientFromScreen(txt)
        })
        rowTop.addView(makeSmallBtn("🗑 Очистить", "#F1F1F5", "#222222") {
            ScreenReaderService.clearHistory()
            etChatInput.setText("")
            etAiOutput.setText("")
            Toast.makeText(this@OverlayService, "История очищена", Toast.LENGTH_SHORT).show()
        })
        box.addView(rowTop)

        etChatInput = makeMultilineInput("Переписка с экрана Авито...", 4)
        box.addView(etChatInput)

        box.addView(makeActionBtn("✨ Сгенерировать ответ (Z.ai)") { askAiAsync() })

        etAiOutput = makeMultilineInput("Готовый ответ ИИ...", 5)
        box.addView(etAiOutput)

        box.addView(makeActionBtn("📋 Скопировать ответ и свернуть") {
            copyToClipboard(etAiOutput.text.toString())
            togglePanel()
        })
        box.addView(makeActionBtn("📥 Вставить ответ в чат Авито") { insertReplyIntoAvitoChat() })
        box.addView(makeActionBtn("⏳ Записать клиентку в ожидание (из чата)") { addClientToWaitlistFromChat() })
        return box
    }

    // ══════════ 💬 Живые чаты Авито ══════════

    private fun buildAvChatsSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "💬 Живые чаты Авито:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(makeSmallBtn("🔄 Обновить", "#F1F1F5", "#222222") { loadAvitoChatsAsync() })
        box.addView(topRow)
        tvAvChatsStatus = TextView(this).apply {
            text = "Нажми 🔄 Обновить — подтяну переписки прямо из Авито."; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 6, 0, 8)
        }
        box.addView(tvAvChatsStatus)
        listAvChats = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(listAvChats)

        boxAvConv = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        val convTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 8, 0, 4) }
        convTop.addView(makeSmallBtn("↩ К списку", "#8D297F", "#FFFFFF") {
            boxAvConv.visibility = View.GONE
            listAvChats.visibility = View.VISIBLE
        })
        tvAvConvTitle = TextView(this).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 13f; setPadding(10, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        convTop.addView(tvAvConvTitle)
        boxAvConv.addView(convTop)
        boxAvMsgs = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 6, 0, 6) }
        boxAvConv.addView(boxAvMsgs)
        boxAvConv.addView(makeActionBtn("✨ Черновик ИИ по этой переписке", "#CB11AB") { genAvChatDraftAsync() })
        etAvDraft = makeMultilineInput("Черновик ответа — можно отредактировать...", 4)
        boxAvConv.addView(etAvDraft)
        boxAvConv.addView(makeActionBtn("📤 Отправить") { sendAvChatMessageAsync() })
        val sendRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sendRow.addView(makeSmallBtn("📋 Скопировать", "#F1F1F5", "#222222") { copyToClipboard(etAvDraft.text.toString()) })
        sendRow.addView(makeSmallBtn("👁 Прочитано", "#B2BEC3", "#FFFFFF") { markAvChatReadAsync() })
        boxAvConv.addView(sendRow)
        boxAvConv.addView(TextView(this).apply {
            text = "«Отправить» — настоящее сообщение от твоего аккаунта. Без этой кнопки ничего не уходит."
            textSize = 10.5f; setTextColor(Color.GRAY); setPadding(0, 6, 0, 2)
        })
        tvAvSendStatus = TextView(this).apply {
            textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#8D297F")); setPadding(0, 2, 0, 8)
        }
        boxAvConv.addView(tvAvSendStatus)
        box.addView(boxAvConv)
        return box
    }

    private fun loadAvitoChatsAsync() {
        val listView = if (reserveMode) reserveChatsList else listAvChats
        val statusView = if (reserveMode) reserveStatus else tvAvChatsStatus
        val convBox = if (reserveMode) reserveConvBox else boxAvConv
        val clientId = prefs().getString("avito_client_id", "") ?: ""
        if (clientId.isEmpty()) {
            statusView.text = "Сначала введи ключи Авито в ⚙️ и нажми «Проверить связь с Авито»."
            return
        }
        convBox.visibility = View.GONE
        listView.visibility = View.VISIBLE
        listView.removeAllViews()
        statusView.text = "Загружаю чаты... ⏳"
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    mainHandler.post { statusView.text = "Ключи не приняты (HTTP $tc). Открой ⚙️ → «Проверить связь с Авито»." }
                    return@Thread
                }
                val token = tRes
                val userId = getAvitoUserIdSync(token)
                if (userId == null) {
                    mainHandler.post { statusView.text = "Не удалось определить профиль — нажми «Проверить связь с Авито» в ⚙️." }
                    return@Thread
                }
                val chatsUrl = "https://api.avito.ru/messenger/v2/accounts/$userId/chats"
                var cc = -1; var cRes = ""
                val (c1, r1) = avitoHttp("$chatsUrl?limit=50&offset=0&chat_types=u2i,u2u", "GET", token)
                cc = c1; cRes = r1
                if (cc !in 200..299) {
                    val (c2, r2) = avitoHttp(chatsUrl, "GET", token)
                    if (c2 in 200..299) { cc = c2; cRes = r2 }
                }
                if (cc !in 200..299) {
                    val hint = if (cc == 403) " (нет доступа на тарифе)" else ""
                    mainHandler.post { statusView.text = "Чаты: HTTP $cc$hint" }
                    return@Thread
                }
                val chats = JSONObject(cRes).optJSONArray("chats") ?: JSONArray()
                avChatsCache = chats
                mainHandler.post { renderAvChatsList(chats) }
            } catch (e: Exception) {
                mainHandler.post { statusView.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun renderAvChatsList(chats: JSONArray) {
        val listView = if (reserveMode) reserveChatsList else listAvChats
        val statusView = if (reserveMode) reserveStatus else tvAvChatsStatus
        val convBox = if (reserveMode) reserveConvBox else boxAvConv
        listView.removeAllViews()
        convBox.visibility = View.GONE
        listView.visibility = View.VISIBLE
        if (chats.length() == 0) {
            statusView.text = "Чатов пока нет — как только клиентка напишет, чат появится здесь."
            updateChatBadge(0)
            return
        }
        statusView.text = "Последние ${chats.length()} чатов — нажми на чат, чтобы открыть переписку:"
        val q = searchQuery().lowercase(Locale.ROOT)
        var totalUnread = 0
        var shownCount = 0
        for (i in 0 until chats.length()) {
            val c = chats.getJSONObject(i)
            val chatId = c.optString("id", "")
            if (chatId.isEmpty()) continue
            val ctx = c.optJSONObject("context")
            val ctxVal = ctx?.optJSONObject("value")
            var title = ""
            if (ctxVal != null) title = ctxVal.optString("title", "")
            if (title.isEmpty() && ctxVal != null) title = ctxVal.optString("name", "")
            var clientName = ""
            val users = c.optJSONArray("users")
            if (users != null && users.length() > 0) clientName = users.getJSONObject(0).optString("name", "")
            val displayTitle = if (title.isNotEmpty()) title else if (clientName.isNotEmpty()) clientName else "Чат"
            val lm = c.optJSONObject("last_message")
            val lmDir = lm?.optString("direction", "") ?: ""
            val lmType = lm?.optString("type", "") ?: ""
            val lmTime = avFmtTime(lm?.optLong("created", 0) ?: 0)
            val lmText = avMsgContentText(if (lm != null) lm.optJSONObject("content") else null, lmType)
            val unread = c.optJSONObject("counters")?.optInt("unread", 0) ?: 0
            totalUnread += unread
            if (q.isNotEmpty()) {
                val hay = (displayTitle + " " + clientName + " " + lmText).lowercase(Locale.ROOT)
                if (!hay.contains(q)) continue
            }
            shownCount++
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg("#FFFFFF", 14)
                setPadding(14, 10, 14, 10)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 8) }
                setOnClickListener { openAvChatAsync(chatId, displayTitle) }
            }
            val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            topRow.addView(TextView(this).apply {
                text = displayTitle; typeface = Typeface.DEFAULT_BOLD; textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (unread > 0) topRow.addView(TextView(this).apply {
                text = "🔴 $unread"; typeface = Typeface.DEFAULT_BOLD; textSize = 11f
                background = roundedBg("#FF7675", 8); setTextColor(Color.WHITE); setPadding(8, 2, 8, 2)
            })
            card.addView(topRow)
            card.addView(TextView(this).apply {
                text = (if (lmDir == "out") "🛍 Вы: " else "🙋 Клиентка: ") + lmText.take(70) + "  •  " + lmTime
                textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 3, 0, 0)
            })
            listView.addView(card)
        }
        if (q.isNotEmpty() && shownCount == 0) statusView.text = "По запросу «$q» ничего не нашла"
        updateChatBadge(totalUnread)
        normalizePanel()
    }

    private fun openAvChatAsync(chatId: String, title: String, keepStatus: Boolean = false) {
        val convBox = if (reserveMode) reserveConvBox else boxAvConv
        val listView = if (reserveMode) reserveChatsList else listAvChats
        val msgsBox = if (reserveMode) reserveMsgsBox else boxAvMsgs
        val titleTv = if (reserveMode) tvReserveConvTitle else tvAvConvTitle
        val stv = if (reserveMode) tvReserveSendStatus else tvAvSendStatus
        val wasReserve = reserveMode
        avCurrentChatId = chatId
        avCurrentChatTitle = title
        titleTv.text = title
        if (!keepStatus) stv.text = ""
        if (reserveMode && ::btnReserveSend.isInitialized) btnReserveSend.alpha = 1f
        convBox.visibility = View.VISIBLE
        listView.visibility = View.GONE
        msgsBox.removeAllViews()
        msgsBox.addView(TextView(this).apply { text = "Загружаю сообщения... ⏳"; setPadding(0, 6, 0, 6) })
        if (!keepStatus) mainHandler.post { try { panelScroll.scrollTo(0, 0) } catch (_: Exception) {} }
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    mainHandler.post { stv.text = "Ключи не приняты (HTTP $tc)" }
                    return@Thread
                }
                val token = tRes
                val userId = getAvitoUserIdSync(token)
                if (userId == null) {
                    mainHandler.post { stv.text = "Нет ID профиля — нажми «Проверить связь с Авито» в ⚙️" }
                    return@Thread
                }
                val msgsUrl = "https://api.avito.ru/messenger/v3/accounts/$userId/chats/$chatId/messages/"
                var mc = -1; var mRes = ""
                val (m1, mr1) = avitoHttp("$msgsUrl?limit=50", "GET", token)
                mc = m1; mRes = mr1
                if (mc !in 200..299) {
                    val (m2, mr2) = avitoHttp(msgsUrl, "GET", token)
                    if (m2 in 200..299) { mc = m2; mRes = mr2 }
                }
                if (mc !in 200..299) {
                    mainHandler.post { stv.text = "Не удалось открыть чат: HTTP $mc" }
                    return@Thread
                }
                val msgs = try { JSONArray(mRes) } catch (_: Exception) { JSONObject(mRes).optJSONArray("messages") ?: JSONArray() }
                val list = mutableListOf<JSONObject>()
                for (i in 0 until msgs.length()) list.add(msgs.getJSONObject(i))
                list.sortBy { it.optLong("created", 0) }
                val sorted = JSONArray()
                for (m in list) sorted.put(m)
                mainHandler.post { renderAvMessages(sorted, wasReserve); normalizePanel() }
            } catch (e: Exception) {
                mainHandler.post { stv.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun renderAvMessages(msgs: JSONArray, reserve: Boolean = reserveMode) {
        val msgsBox = if (reserve) reserveMsgsBox else boxAvMsgs
        msgsBox.removeAllViews()
        if (msgs.length() == 0) {
            msgsBox.addView(TextView(this).apply { text = "Сообщений пока нет"; setPadding(0, 6, 0, 6) })
            avLastTranscript = ""
            return
        }
        val lines = mutableListOf<String>()
        var cnt = 0
        for (i in msgs.length() - 1 downTo 0) {
            val m = msgs.getJSONObject(i)
            val t = m.optString("type", "text")
            if (t == "system") continue
            val who = if (m.optString("direction", "in") == "out") "Лера" else "Клиентка"
            lines.add("$who: ${avMsgContentText(m.optJSONObject("content"), t)}")
            cnt++
            if (cnt >= 14) break
        }
        avLastTranscript = lines.reversed().joinToString("\n").take(2500)
        for (i in 0 until msgs.length()) {
            val m = msgs.getJSONObject(i)
            val dir = m.optString("direction", "in")
            val type = m.optString("type", "text")
            val msgText = avMsgContentText(m.optJSONObject("content"), type)
            val time = avFmtTime(m.optLong("created", 0))
            if (type == "system") {
                msgsBox.addView(TextView(this).apply {
                    text = "⚙️ $time — $msgText"
                    textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.GRAY); setPadding(0, 4, 0, 4)
                })
                continue
            }
            val isMine = dir == "out"
            msgsBox.addView(TextView(this).apply {
                text = (if (isMine) "🛍 " else "🙋 ") + time + "\n" + msgText
                textSize = 13f
                setPadding(14, 10, 14, 10)
                background = roundedBg(if (isMine) "#F6DCF6" else "#FFFFFF", 12)
                setTextIsSelectable(true)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 2, 0, 2) }
            })
        }
        mainHandler.post { try { panelScroll.scrollTo(0, panelScroll.getChildAt(0)?.height ?: 0) } catch (_: Exception) {} }
    }

    private fun genAvChatDraftAsync() {
        val stv = if (reserveMode) tvReserveSendStatus else tvAvSendStatus
        val draftOut = if (reserveMode) etReserveAiOut else etAvDraft
        val transcript = avLastTranscript
        val buyerMsg = if (reserveMode) etReserveBuyerMsg.text.toString().trim() else ""
        if (reserveMode) {
            if (transcript.isEmpty() && buyerMsg.isEmpty()) { stv.text = "Выбери чат из списка или напиши сообщение покупателя."; return }
        } else {
            if (avCurrentChatId == null) { stv.text = "Сначала открой чат из списка."; return }
            if (transcript.isEmpty()) { stv.text = "Нет переписки — открой чат из списка."; return }
        }
        val zaiKey = (prefs().getString("zai_key", "") ?: "").trim()
        val primaryModel = spZaiModel.selectedItem?.toString() ?: "glm-4.7-flash"
        if (zaiKey.isEmpty()) { stv.text = "Укажи ключ Z.ai в ⚙️."; return }
        stv.text = "ИИ думает ($primaryModel)... ⏳"
        Thread {
            val models = listOf(primaryModel, "glm-4.7-flash", "glm-4.5-flash", "glm-4.5-air").distinct()
            val sysPrompt = "Ты — заботливая мама в декрете Лера из г. Стерлитамак, продаёшь новые многоразовые трусики для приучения к горшку на Авито (180 руб/шт). ${buildStockInfoLine()} Характеристики товара: ${settingsObj.optString("material_info")}. Условия доставки: ${settingsObj.optString("delivery_info")}. Не упоминай Озон, ВБ, Ватсап, Телеграм. При заказе напиши: итого Н шт × 180 = СУММА ₽. Делать объявление для оформления?\n\nНиже переписка из чата Авито (Клиентка — покупательница, Лера — ты). Напиши СЛЕДУЮЩИЙ ответ Леры: тепло, вежливо, 1–4 предложения, по делу, отвечай на последний вопрос клиентки. Выведи только текст ответа, без кавычек и пояснений."
            var uc = ""
            if (transcript.isNotEmpty()) uc += "Переписка:\n$transcript"
            if (buyerMsg.isNotEmpty()) uc += (if (uc.isEmpty()) "" else "\n\n") + "Сообщение покупателя: $buyerMsg"
            val userContent = uc
            var reply = ""; var lastErr = ""
            for (m in models) {
                try {
                    val ep = "https://api" + ".z.ai/api/paas/v4/chat/completions"
                    val body = JSONObject()
                        .put("model", m)
                        .put("thinking", JSONObject().put("type", "disabled"))
                        .put("max_tokens", 400)
                        .put("messages", JSONArray()
                            .put(JSONObject().put("role", "system").put("content", sysPrompt))
                            .put(JSONObject().put("role", "user").put("content", userContent)))
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 12000
                        readTimeout = 15000
                        doOutput = true
                    }
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        reply = JSONObject(conn.inputStream.bufferedReader().readText())
                            .getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                        if (reply.isNotEmpty()) break
                    } else {
                        lastErr = "$code " + (conn.errorStream?.bufferedReader()?.readText() ?: "")
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: "timeout"
                }
            }
            try {
                for (k in 0 until stopWordsJson.length()) {
                    val sw = stopWordsJson.getJSONObject(k)
                    reply = reply.replace(sw.getString("bad_word"), sw.optString("safe_replacement", "***"), true)
                }
            } catch (_: Exception) {}
            mainHandler.post {
                if (reply.isNotEmpty()) {
                    draftOut.setText(reply.trim())
                    stv.text = "Черновик готов — проверь и жми 📤"
                } else {
                    stv.text = "Не получилось: ${translateError(lastErr)}"
                }
            }
        }.start()
    }

    private fun sendAvChatMessageAsync() {
        val stv = if (reserveMode) tvReserveSendStatus else tvAvSendStatus
        val chatId = avCurrentChatId
        if (chatId == null) { stv.text = "Сначала выбери чат из списка."; return }
        val text = if (reserveMode) etReserveAiOut.text.toString().trim() else etAvDraft.text.toString().trim()
        if (text.isEmpty()) { stv.text = "Пусто — нажми ✨ Сгенерировать или напиши ответ сама."; return }
        val sendText = if (text.length > 1000) text.take(1000) else text
        stv.text = "Отправляю... ⏳"
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    mainHandler.post { stv.text = "Ключи не приняты (HTTP $tc)" }
                    return@Thread
                }
                val token = tRes
                val userId = getAvitoUserIdSync(token)
                if (userId == null) {
                    mainHandler.post { stv.text = "Нет ID профиля — нажми «Проверить связь с Авито» в ⚙️" }
                    return@Thread
                }
                val sendUrl = "https://api.avito.ru/messenger/v1/accounts/$userId/chats/$chatId/messages"
                var sc = -1
                val b1 = JSONObject().put("message", JSONObject().put("text", sendText)).put("type", "text")
                val (s1, _) = avitoHttp(sendUrl, "POST", token, b1.toString())
                sc = s1
                if (sc !in 200..299) {
                    val b2 = JSONObject().put("message", JSONObject().put("text", sendText).put("type", "text"))
                    val (s2, _) = avitoHttp(sendUrl, "POST", token, b2.toString())
                    sc = s2
                }
                if (sc in 200..299) {
                    mainHandler.post {
                        if (reserveMode) etReserveAiOut.setText("") else etAvDraft.setText("")
                        stv.text = "✅ Отправлено! Клиентка увидит сообщение в Авито."
                        Toast.makeText(this@OverlayService, "Сообщение отправлено ✅", Toast.LENGTH_SHORT).show()
                        openAvChatAsync(chatId, avCurrentChatTitle, keepStatus = true)
                    }
                } else {
                    val hint = when (sc) {
                        403 -> " (нет доступа на тарифе)"
                        404 -> " (чат не найден)"
                        400 -> " (сервер не принял текст)"
                        else -> ""
                    }
                    mainHandler.post { stv.text = "Не отправилось: HTTP $sc$hint" }
                }
            } catch (e: Exception) {
                mainHandler.post { stv.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun markAvChatReadAsync() {
        val chatId = avCurrentChatId
        if (chatId == null) { tvAvSendStatus.text = "Сначала открой чат из списка."; return }
        tvAvSendStatus.text = "Отмечаю прочитанным... ⏳"
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    mainHandler.post { tvAvSendStatus.text = "Ключи не приняты (HTTP $tc)" }
                    return@Thread
                }
                val token = tRes
                val userId = getAvitoUserIdSync(token)
                if (userId == null) {
                    mainHandler.post { tvAvSendStatus.text = "Нет ID профиля — нажми «Проверить связь с Авито» в ⚙️" }
                    return@Thread
                }
                val (rc, _) = avitoHttp("https://api.avito.ru/messenger/v1/accounts/$userId/chats/$chatId/read", "POST", token, "{}")
                mainHandler.post {
                    tvAvSendStatus.text = if (rc in 200..299) "👁 Чат отмечен прочитанным" else "Не получилось: HTTP $rc"
                    if (rc in 200..299) refreshUnreadBadgeAsync()
                }
            } catch (e: Exception) {
                mainHandler.post { tvAvSendStatus.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun getAvitoUserIdSync(token: String): String? {
        val saved = prefs().getString("avito_user_id", "") ?: ""
        if (saved.isNotEmpty()) return saved
        return try {
            val (pc, pRes) = avitoHttp("https://api.avito.ru/core/v1/accounts/self", "GET", token)
            if (pc in 200..299) {
                val id = JSONObject(pRes).optLong("id", -1)
                if (id > 0) {
                    prefs().edit().putString("avito_user_id", id.toString()).apply()
                    id.toString()
                } else null
            } else null
        } catch (_: Exception) { null }
    }

    private fun buildStockInfoLine(): String {
        var any = false
        val sb = StringBuilder()
        for (i in 0 until batchesJson.length()) {
            val b = batchesJson.getJSONObject(i)
            val avail = mutableListOf<String>()
            for (j in 0 until stockJson.length()) {
                val s = stockJson.getJSONObject(j)
                if (s.getInt("batch_id") == b.getInt("id") && s.getInt("quantity") > 0) {
                    avail.add("${s.getString("gender")}: ${s.getInt("quantity")} шт")
                }
            }
            if (avail.isNotEmpty()) {
                sb.append("${b.getString("batch_name")} (${b.optInt("price_per_unit", 180)} ₽/шт) — ${avail.joinToString(", ")}. ")
                any = true
            }
        }
        return if (any) "Доступно на складе: $sb" else "Склад: цена 180 ₽/шт (данные склада ещё не загрузились)."
    }

    private fun avMsgContentText(content: JSONObject?, type: String): String {
        if (content != null) {
            val t = content.optString("text", "")
            if (t.isNotEmpty()) return t
        }
        return when (type) {
            "image" -> "[фото]"
            "voice" -> "[голосовое]"
            "item" -> "[объявление]"
            "link" -> "[ссылка]"
            "location" -> "[геолокация]"
            "call" -> "[звонок]"
            "system" -> "[системное сообщение]"
            else -> "[сообщение]"
        }
    }

    private fun avFmtTime(unix: Long): String {
        if (unix <= 0) return ""
        return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(unix * 1000))
    }

    // ══════════ 📢 Мои объявления (живые данные Авито) ══════════

    private class AvItem(val id: Long, val title: String, val price: Int, val status: String)

    private fun searchQuery(): String = if (::topSearch.isInitialized) topSearch.text.toString().trim() else ""

    private fun homeCityName(): String {
        val c = settingsObj.optString("city", "").trim()
        return if (c.isNotEmpty()) c else "Стерлитамак"
    }

    private fun buildHomeCards(): LinearLayout {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, 12) }
        fun homeCard(): TextView = TextView(this).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 14f; setTextColor(Color.parseColor(TXT_MAIN))
            background = roundedBg(CARD_BG, 16)
            setPadding(16, 16, 16, 16)
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tvHomeOrders = homeCard().apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, px(8), 0) }
            text = "Заказы сегодня: —"
        }
        tvHomeIncome = homeCard().apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "Доход сегодня: —"
        }
        row1.addView(tvHomeOrders); row1.addView(tvHomeIncome)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, px(8), 0, 0) }
        tvHomeStock = homeCard().apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, px(8), 0) }
            text = "Остаток: — шт"
        }
        tvHomeUnread = homeCard().apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "Непрочитанные: —"
        }
        row2.addView(tvHomeStock); row2.addView(tvHomeUnread)
        wrap.addView(row1); wrap.addView(row2)
        wrap.addView(makeActionBtn("🔄 Обновить данные") {
            loadAllDataAsync(); loadOrdersAndWaitlistAsync(); loadAvitoItemsAsync(); refreshUnreadBadgeAsync()
            Toast.makeText(this@OverlayService, "Обновляю данные... ⏳", Toast.LENGTH_SHORT).show()
        })
        wrap.addView(makeSmallBtn("💬 Открыть чаты", "#F1F1F5", "#222222") { showSection("avchats") }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        return wrap
    }

    private fun updateHomeCards() {
        if (!::tvHomeOrders.isInitialized) return
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        var n = 0; var sum = 0
        for (i in 0 until ordersCache.length()) {
            val o = ordersCache.getJSONObject(i)
            if (o.optString("created_at_str", "").startsWith(today) && !o.optBoolean("is_returned", false)) {
                n++; sum += o.optInt("total_sum", 0)
            }
        }
        tvHomeOrders.text = "Заказы сегодня: $n"
        tvHomeIncome.text = "Доход сегодня: $sum ₽"
        var stockTotal = 0
        for (i in 0 until stockJson.length()) stockTotal += stockJson.getJSONObject(i).optInt("quantity", 0)
        tvHomeStock.text = "Остаток: $stockTotal шт"
        tvHomeUnread.text = "Непрочитанные: $lastUnread"
    }

    private fun buildAvItemsSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(buildHomeCards())
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "📢 Мои объявления:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(makeSmallBtn("🔄 Обновить", "#F1F1F5", "#222222") { loadAvitoItemsAsync() })
        box.addView(topRow)
        tvAvItemsStatus = TextView(this).apply {
            text = "Подтягиваю объявления и статистику прямо из Авито."; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 6, 0, 8)
        }
        box.addView(tvAvItemsStatus)
        avItemsSummary = TextView(this).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 12.5f; setTextColor(Color.parseColor("#8D297F")); setPadding(0, 0, 0, 6)
        }
        box.addView(avItemsSummary)
        avItemsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(avItemsBox)
        return box
    }

    private fun loadAvitoItemsAsync() {
        val clientId = prefs().getString("avito_client_id", "") ?: ""
        if (clientId.isEmpty()) {
            tvAvItemsStatus.text = "Сначала введи ключи Авито в ⚙️ и нажми «Проверить связь с Авито»."
            return
        }
        tvAvItemsStatus.text = "Загружаю объявления и статистику... ⏳"
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    mainHandler.post { tvAvItemsStatus.text = "Ключи не приняты (HTTP $tc) — проверь ⚙️." }
                    return@Thread
                }
                val token = tRes
                val userId = getAvitoUserIdSync(token)
                if (userId == null) {
                    mainHandler.post { tvAvItemsStatus.text = "Не удалось определить профиль — нажми «Проверить связь с Авито» в ⚙️." }
                    return@Thread
                }
                var ic = -1; var iRes = ""
                val (i1, ir1) = avitoHttp("https://api.avito.ru/core/v1/items?per_page=100", "GET", token)
                ic = i1; iRes = ir1
                if (ic !in 200..299) {
                    val (i2, ir2) = avitoHttp("https://api.avito.ru/core/v1/items", "GET", token)
                    if (i2 in 200..299) { ic = i2; iRes = ir2 }
                }
                if (ic !in 200..299) {
                    mainHandler.post { tvAvItemsStatus.text = "Объявления: HTTP $ic" }
                    return@Thread
                }
                val rootItems = JSONObject(iRes)
                val arr = rootItems.optJSONArray("resources") ?: rootItems.optJSONArray("items")
                val items = mutableListOf<AvItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optLong("id", o.optLong("item_id", -1))
                        if (id <= 0) continue
                        items.add(AvItem(id, o.optString("title", "Объявление").ifEmpty { "Объявление" }, o.optInt("price", -1), o.optString("status", "")))
                    }
                }
                if (items.isEmpty()) {
                    mainHandler.post { renderAvItems(emptyList(), emptyMap(), false); normalizePanel() }
                    return@Thread
                }
                val ids = items.map { it.id }
                val perItem = HashMap<Long, IntArray>()
                var lastSc = -1
                var statsHint = ""
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val cal = java.util.Calendar.getInstance()
                val dateTo = sdf.format(cal.time)
                cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
                val dateFrom = sdf.format(cal.time)
                var idx = 0
                while (idx < ids.size) {
                    val end = Math.min(idx + 20, ids.size)
                    val idsArr = JSONArray()
                    for (j in idx until end) idsArr.put(ids[j])
                    val body = JSONObject().put("itemIds", idsArr).put("dateFrom", dateFrom).put("dateTo", dateTo)
                    val (sc, sRes) = avitoHttp("https://api.avito.ru/stats/v1/accounts/$userId/items", "POST", token, body.toString())
                    lastSc = sc
                    if (sc in 200..299) {
                        val sRoot = JSONObject(sRes)
                        val itemsArr = sRoot.optJSONObject("result")?.optJSONArray("items") ?: sRoot.optJSONArray("items")
                        if (itemsArr != null) {
                            for (i in 0 until itemsArr.length()) {
                                val it2 = itemsArr.getJSONObject(i)
                                val iid = it2.optLong("itemId", -1)
                                val st = it2.optJSONArray("stats") ?: continue
                                var v = 0; var c = 0; var f = 0
                                for (j in 0 until st.length()) {
                                    val d = st.getJSONObject(j)
                                    v += d.optInt("uniqViews", d.optInt("views", 0))
                                    c += d.optInt("uniqContacts", d.optInt("contacts", 0))
                                    f += d.optInt("uniqFavorites", d.optInt("favorites", 0))
                                }
                                val prev = perItem[iid] ?: intArrayOf(0, 0, 0)
                                perItem[iid] = intArrayOf(prev[0] + v, prev[1] + c, prev[2] + f)
                            }
                        }
                    } else if (sc == 403) {
                        statsHint = " Статистика закрыта на тарифе (HTTP 403) — покажу объявления без цифр."
                    }
                    idx = end
                }
                val statsOk = lastSc in 200..299
                mainHandler.post {
                    renderAvItems(items, perItem, statsOk)
                    normalizePanel()
                    if (!statsOk) tvAvItemsStatus.text = "Объявления получены, но статистика не пришла (HTTP $lastSc).$statsHint"
                }
            } catch (e: Exception) {
                mainHandler.post { tvAvItemsStatus.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun renderAvItems(items: List<AvItem>, stats: Map<Long, IntArray>, statsOk: Boolean) {
        avItemsBox.removeAllViews()
        if (items.isEmpty()) {
            avItemsSummary.text = ""
            avItemsBox.addView(TextView(this).apply {
                text = "Объявления не найдены — проверь «Проверить связь с Авито» в ⚙️."
                setPadding(0, 4, 0, 4)
            })
            tvAvItemsStatus.text = "Обновлено: " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            return
        }
        val active = items.count { it.status == "active" }
        var totV = 0; var totC = 0; var totF = 0
        for (it2 in items) {
            val s = stats[it2.id]
            if (s != null) { totV += s[0]; totC += s[1]; totF += s[2] }
        }
        avItemsSummary.text = "Объявлений: ${items.size} (активных: $active)\nЗа 30 дней: $totV просм. · $totC контактов · $totF в избранном"
        val sorted = items.sortedByDescending { stats[it.id]?.get(0) ?: 0 }
        for (item in sorted) {
            val s = stats[item.id] ?: intArrayOf(0, 0, 0)
            val pct = if (s[0] > 0) String.format(Locale.getDefault(), "%.1f", s[1] * 100.0 / s[0]) else "—"
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg("#FFFFFF", 14)
                setPadding(14, 10, 14, 10)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 8) }
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(TextView(this).apply {
                text = item.title.take(50); typeface = Typeface.DEFAULT_BOLD; textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            top.addView(TextView(this).apply {
                text = avitoStatusRu(item.status); textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                background = roundedBg(if (item.status == "active") "#00B894" else "#B2BEC3", 8); setPadding(8, 2, 8, 2)
            })
            card.addView(top)
            card.addView(TextView(this).apply {
                text = (if (item.price > 0) "${item.price} ₽  ·  " else "") + "👁 ${s[0]}  ·  ✉ ${s[1]}  ·  ❤ ${s[2]}  ·  конверсия $pct%"
                textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 3, 0, 0)
            })
            avItemsBox.addView(card)
        }
        if (statsOk) tvAvItemsStatus.text = "Обновлено: " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    private fun avitoStatusRu(status: String): String = when (status) {
        "active" -> "Активно"
        "expired" -> "Истёк срок"
        "completed" -> "Завершено"
        "archived" -> "В архиве"
        "banned" -> "Заблокировано"
        "rejected" -> "Отклонено"
        "" -> "—"
        else -> status
    }

    // ══════════ 💰 Доход ══════════

    private fun buildIncomeSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 8) }
        btnIncAll = TextView(this).apply {
            text = "За всё время"; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; setPadding(10, 12, 10, 12)
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 4, 0) }
            setOnClickListener { incomeMode = "all"; loadIncomeAsync() }
        }
        btnIncMonth = TextView(this).apply {
            text = "Этот месяц"; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; setPadding(10, 12, 10, 12)
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 0, 0, 0) }
            setOnClickListener { incomeMode = "month"; loadIncomeAsync() }
        }
        modeRow.addView(btnIncAll); modeRow.addView(btnIncMonth); box.addView(modeRow)

        val plate = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#FFFFFF", 16)
            setPadding(16, 14, 16, 14)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 10) }
        }
        val coinBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = px(16).toFloat()
            setColors(intArrayOf(Color.parseColor("#A021F4"), Color.parseColor("#E80DF2")))
            orientation = GradientDrawable.Orientation.TL_BR
        }
        plate.addView(TextView(this).apply {
            text = "₽"; setTextColor(Color.WHITE); textSize = 24f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = coinBg
            layoutParams = LinearLayout.LayoutParams(px(56), px(56)).apply { setMargins(0, 0, 14, 0) }
        })
        val plateCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tvIncomePlate = TextView(this).apply {
            text = "0 ₽"; typeface = Typeface.DEFAULT_BOLD; textSize = 22f; setTextColor(Color.parseColor("#2D3436"))
        }
        plateCol.addView(tvIncomePlate)
        plateCol.addView(TextView(this).apply { text = "принесли продажи на Авито"; textSize = 12f; setTextColor(Color.DKGRAY) })
        tvIncomeSub = TextView(this).apply { text = "за всё время"; textSize = 11f; setTextColor(Color.GRAY) }
        plateCol.addView(tvIncomeSub)
        plate.addView(plateCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(plate)

        tvIncomeBreakdown = TextView(this).apply { textSize = 12.5f; setPadding(0, 4, 0, 4) }
        box.addView(tvIncomeBreakdown)
        box.addView(makeSmallBtn("📋 Скопировать отчёт по доходу", "#F1F1F5", "#222222") { copyToClipboard(tvIncomeBreakdown.text.toString()) })
        return box
    }

    private fun loadIncomeAsync() {
        if (::btnIncAll.isInitialized) {
            btnIncAll.background = roundedBg(if (incomeMode == "all") "#CB11AB" else "#FFFFFF", 12, "#E7DFEE")
            btnIncAll.setTextColor(if (incomeMode == "all") Color.WHITE else Color.BLACK)
            btnIncMonth.background = roundedBg(if (incomeMode == "month") "#CB11AB" else "#FFFFFF", 12, "#E7DFEE")
            btnIncMonth.setTextColor(if (incomeMode == "month") Color.WHITE else Color.BLACK)
            tvIncomeSub.text = if (incomeMode == "month") "за этот месяц" else "за всё время"
            normalizePanel()
        }
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        if (sbUrl.isEmpty() || sbKey.isEmpty()) {
            tvIncomePlate.text = "— ₽"
            tvIncomeBreakdown.text = "Заполни ключи Supabase в ⚙️ — и здесь появится доход."
            return
        }
        tvIncomeBreakdown.text = "Считаю по заказам... ⏳"
        Thread {
            try {
                val (c, res) = httpReq("$sbUrl/rest/v1/orders?select=*&order=id.desc&limit=300", sbKey)
                val arr = if (c in 200..299) JSONArray(res) else JSONArray()
                mainHandler.post { renderIncome(arr); normalizePanel() }
            } catch (e: Exception) {
                mainHandler.post { tvIncomeBreakdown.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun renderIncome(arr: JSONArray) {
        val monthKey = SimpleDateFormat("MM.yyyy", Locale.getDefault()).format(Date())
        var rev = 0; var net = 0; var comm = 0; var cnt = 0; var ret = 0; var units = 0
        val monthAgg = HashMap<String, IntArray>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val dt = o.optString("created_at_str", "")
            if (incomeMode == "month" && dt.length < 10) continue
            if (incomeMode == "month" && dt.substring(3, 10) != monthKey) continue
            val returned = o.optBoolean("is_returned", false)
            if (returned) { ret++; continue }
            val r = o.optInt("total_sum", 0)
            rev += r
            net += o.optInt("net_income", 0)
            comm += o.optInt("commission_rub", 0)
            cnt++
            units += o.optInt("qty_boy", 0) + o.optInt("qty_girl", 0)
            if (dt.length >= 10) {
                val mk = dt.substring(3, 10)
                val m = monthAgg[mk] ?: intArrayOf(0, 0, 0)
                monthAgg[mk] = intArrayOf(m[0] + r, m[1] + o.optInt("net_income", 0), m[2] + 1)
            }
        }
        tvIncomePlate.text = "$rev ₽"
        val sb = StringBuilder()
        sb.append("Продаж: $cnt · Трусов продано: $units шт · Комиссия Авито: -$comm ₽ · Чистый доход: $net ₽")
        if (ret > 0) sb.append(" · Возвратов: $ret")
        val months = monthAgg.keys.sortedDescending()
        for (mk in months) {
            val m = monthAgg[mk] ?: continue
            sb.append("\n${monthRu(mk)} — ${m[0]} ₽ (доход ${m[1]} ₽, заказов ${m[2]})")
        }
        sb.append("\n\nВыручка — суммы лотов; чистый доход уже за вычетом комиссии Авито.")
        tvIncomeBreakdown.text = sb.toString()
    }

    private fun monthRu(mk: String): String {
        val names = listOf("январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь")
        val m = mk.substringBefore(".").toIntOrNull() ?: return mk
        return if (m in 1..12) "${names[m - 1]} ${mk.substringAfter(".")}" else mk
    }

    private fun buildLotSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        box.addView(TextView(this).apply {
            text = "1. Выберите размер:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 8, 0, 4)
        })
        val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (sz in listOf("S", "M", "L")) {
            val b = makeSmallBtn("Размер $sz", "#FFFFFF", "#222222") { selectSize(sz) }
            sizeBtns[sz] = b
            sizeRow.addView(b)
        }
        box.addView(sizeRow)

        box.addView(TextView(this).apply {
            text = "2. Количество (180 ₽/шт):"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 12, 0, 4)
        })
        val boyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        boyRow.addView(TextView(this).apply {
            text = "Мальчик:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        boyRow.addView(makeStepper("-") { if (qtyBoy > 0) { qtyBoy-- }; updateLotCalculations() })
        tvQtyBoy = TextView(this).apply {
            text = "0"; typeface = Typeface.DEFAULT_BOLD; textSize = 15f; setPadding(16, 0, 16, 0)
        }
        boyRow.addView(tvQtyBoy)
        boyRow.addView(makeStepper("+") { qtyBoy++; updateLotCalculations() })
        box.addView(boyRow)

        val girlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4, 0, 0) }
        girlRow.addView(TextView(this).apply {
            text = "Девочка:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        girlRow.addView(makeStepper("-") { if (qtyGirl > 0) { qtyGirl-- }; updateLotCalculations() })
        tvQtyGirl = TextView(this).apply {
            text = "0"; typeface = Typeface.DEFAULT_BOLD; textSize = 15f; setPadding(16, 0, 16, 0)
        }
        girlRow.addView(tvQtyGirl)
        girlRow.addView(makeStepper("+") { qtyGirl++; updateLotCalculations() })
        box.addView(girlRow)

        box.addView(TextView(this).apply {
            text = "3. Данные покупателя:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 12, 0, 4)
        })
        etClientName = makeInput("Имя клиентки", "")
        box.addView(etClientName)
        etClientCity = makeInput("Город", "")
        box.addView(etClientCity)

        spDelivery = Spinner(this).apply {
            adapter = wbSpinnerAdapter(listOf("Авито Доставка", "Яндекс Доставка", "5Post", "Почта России", "СДЭК", "DPD"))
            background = roundedBg("#FFFFFF", 12, "#E7DFEE")
        }
        box.addView(spDelivery)

        etCommission = makeInput("Комиссия Авито, % (по умолчанию 8.5)", "8.5").apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        etCommission.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                commissionPct = s?.toString()?.replace(",", ".")?.toDoubleOrNull() ?: 8.5
                updateLotCalculations()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        box.addView(etCommission)

        tvLotFinance = TextView(this).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = 13f
            setTextColor(Color.parseColor("#00B894")); setPadding(0, 10, 0, 6)
        }
        box.addView(tvLotFinance)

        box.addView(TextView(this).apply {
            text = "4. Текст предложения:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 8, 0, 4)
        })
        etLotOutput = makeMultilineInput("", 4)
        box.addView(etLotOutput)
        box.addView(makeActionBtn("📋 Скопировать оффер") {
            copyToClipboard(etLotOutput.text.toString())
        })

        box.addView(makeActionBtn("✅ Списать со склада и записать заказ", "#00B894") { writeOffOrderAsync() })
        box.addView(makeActionBtn("⏳ В лист ожидания", "#E17055") { addToWaitlistAsync() })
        etFirstMsg = makeInput("Первое сообщение клиентки (для листа ожидания)", "")
        box.addView(etFirstMsg)

        selectSize("L")
        return box
    }

    private fun selectSize(sz: String) {
        selectedSize = sz
        for ((k, b) in sizeBtns) {
            b.background = roundedBg(if (k == sz) "#CB11AB" else "#FFFFFF", 10, "#E7DFEE")
            b.setTextColor(if (k == sz) Color.WHITE else Color.parseColor("#222222"))
        }
        updateLotCalculations()
        normalizePanel()
    }

    private fun updateLotCalculations() {
        tvQtyBoy.text = qtyBoy.toString()
        tvQtyGirl.text = qtyGirl.toString()
        val totalQty = qtyBoy + qtyGirl
        val totalSum = totalQty * 180
        val commRub = Math.round(totalSum * (commissionPct / 100.0)).toInt()
        val netIncome = totalSum - commRub
        tvLotFinance.text = "Лот: $totalSum ₽  |  Ком. $commissionPct%: -$commRub ₽  |  Доход: $netIncome ₽"

        val name = etClientName.text.toString().trim()
        val greet = if (name.isNotEmpty()) "$name, " else ""
        val parts = mutableListOf<String>()
        if (qtyBoy > 0) parts.add("мальчик — $qtyBoy шт")
        if (qtyGirl > 0) parts.add("девочка — $qtyGirl шт")
        val compStr = if (parts.isNotEmpty()) " (${parts.joinToString(", ")}, размер $selectedSize)" else ""

        if (totalQty > 0) {
            etLotOutput.setText("${greet}итого $totalQty шт$compStr × 180 = $totalSum ₽.\n\nЧтобы доставка вышла выгоднее и всё приехало одной посылкой, я создам для вас персональное объявление ровно на $totalQty шт. Делать объявление для оформления? 😊")
        } else {
            etLotOutput.setText("")
        }
    }

    private fun buildOrdersSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 8) }
        btnSubSold = TextView(this).apply {
            text = "✅ Проданные"; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; setPadding(10, 8, 10, 8)
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 4, 0) }
            setOnClickListener { ordersSubTab = "sold"; loadOrdersAndWaitlistAsync() }
        }
        btnSubWait = TextView(this).apply {
            text = "⏳ Лист ожидания"; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; setPadding(10, 8, 10, 8)
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 0, 0, 0) }
            setOnClickListener { ordersSubTab = "wait"; loadOrdersAndWaitlistAsync() }
        }
        subRow.addView(btnSubSold); subRow.addView(btnSubWait); box.addView(subRow)
        box.addView(makeSmallBtn("🔄 Обновить", "#F1F1F5", "#222222") { loadOrdersAndWaitlistAsync() })

        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 2, 0, 6) }
        pRow.addView(makeSmallBtn("Все", "#F1F1F5", "#222222") { periodMode = "all"; dateFilterBox.visibility = View.GONE; loadOrdersAndWaitlistAsync() })
        pRow.addView(makeSmallBtn("Сегодня", "#F1F1F5", "#222222") { periodMode = "today"; dateFilterBox.visibility = View.GONE; loadOrdersAndWaitlistAsync() })
        pRow.addView(makeSmallBtn("Месяц", "#F1F1F5", "#222222") { periodMode = "month"; dateFilterBox.visibility = View.GONE; loadOrdersAndWaitlistAsync() })
        pRow.addView(makeSmallBtn("📅 Даты", "#F1F1F5", "#222222") {
            periodMode = "custom"
            dateFilterBox.visibility = if (dateFilterBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        box.addView(pRow)

        dateFilterBox = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE; gravity = Gravity.CENTER_VERTICAL }
        val todayStr = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        etDateFrom = makeInput("От (01.12.2026)", "01." + todayStr.substring(3)).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        etDateTo = makeInput("До ($todayStr)", todayStr).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(6, 0, 6, 0) }
        }
        dateFilterBox.addView(etDateFrom); dateFilterBox.addView(etDateTo)
        dateFilterBox.addView(makeSmallBtn("ОК", "#CB11AB", "#FFFFFF") { loadOrdersAndWaitlistAsync() })
        box.addView(dateFilterBox)

        waitEditBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            background = roundedBg("#F7E8F7", 14); setPadding(14, 12, 14, 14)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 8) }
        }
        waitEditBox.addView(TextView(this).apply { text = "✏️ Изменение записи листа ожидания"; typeface = Typeface.DEFAULT_BOLD })
        etWaitEditName = makeInput("Имя клиентки", "")
        waitEditBox.addView(etWaitEditName)
        spWaitEditSize = Spinner(this).apply {
            adapter = wbSpinnerAdapter(listOf("Размер S", "Размер M", "Размер L"))
            background = roundedBg("#FFFFFF", 12, "#E7DFEE")
        }
        waitEditBox.addView(spWaitEditSize)
        val waitQtyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        waitQtyRow.addView(TextView(this).apply {
            text = "Ждёт:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        etWaitEditBoy = makeInput("Мальчик (шт)", "").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        etWaitEditGirl = makeInput("Девочка (шт)", "").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(6, 0, 0, 8) }
        }
        waitQtyRow.addView(etWaitEditBoy); waitQtyRow.addView(etWaitEditGirl)
        waitEditBox.addView(waitQtyRow)
        etWaitEditMsg = makeMultilineInput("Сообщение клиентки", 2)
        waitEditBox.addView(etWaitEditMsg)
        val waitEditBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        waitEditBtns.addView(makeSmallBtn("💾 Сохранить", "#00B894", "#FFFFFF") { saveWaitlistEditAsync() })
        waitEditBtns.addView(makeSmallBtn("✖ Отмена", "#F1F1F5", "#222222") {
            editingWaitId = -1
            waitEditBox.visibility = View.GONE
            ordersListBox.visibility = View.VISIBLE
        })
        waitEditBox.addView(waitEditBtns)
        box.addView(waitEditBox)

        val sumCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = roundedBg("#FFFFFF", 14); setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 4, 0, 8) }
        }
        tvOrdersSummary = TextView(this).apply { text = "Загрузка..."; typeface = Typeface.DEFAULT_BOLD; textSize = 13f }
        sumCard.addView(tvOrdersSummary)
        sumCard.addView(makeSmallBtn("📋 Скопировать полный отчёт", "#00B894", "#FFFFFF") {
            val rep = buildFullReport()
            if (rep.isEmpty()) Toast.makeText(this@OverlayService, "Данные ещё загружаются...", Toast.LENGTH_SHORT).show()
            else copyToClipboard(rep)
        })
        box.addView(sumCard)

        ordersListBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(ordersListBox)
        return box
    }

    private fun buildStockSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "Склад по размерам:"; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(makeSmallBtn("📥 Приход", "#00B894", "#FFFFFF") {
            incomeBox.visibility = if (incomeBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        topRow.addView(makeSmallBtn("🔄", "#F1F1F5", "#222222") { loadAllDataAsync() })
        box.addView(topRow)

        incomeBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = roundedBg("#FFFFFF", 14); setPadding(16, 14, 16, 14); visibility = View.GONE
        }
        incomeBox.addView(TextView(this).apply {
            text = "Оформить приход новой партии:"; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00B894"))
        })
        val incSizeSpinner = Spinner(this).apply {
            adapter = wbSpinnerAdapter(listOf("Размер L", "Размер M", "Размер S"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p0: AdapterView<*>?, p1: View?, pos: Int, p3: Long) {
                    incomeSize = listOf("L", "M", "S")[pos]
                }
                override fun onNothingSelected(p0: AdapterView<*>?) {}
            }
        }
        incomeBox.addView(incSizeSpinner)
        etIncBoy = makeInput("Пришло Мальчик (шт)", "").apply { inputType = InputType.TYPE_CLASS_NUMBER }
        etIncGirl = makeInput("Пришло Девочка (шт)", "").apply { inputType = InputType.TYPE_CLASS_NUMBER }
        incomeBox.addView(etIncBoy); incomeBox.addView(etIncGirl)
        incomeBox.addView(makeActionBtn("✅ Прибавить к остаткам (с датой)", "#00B894") {
            val addB = etIncBoy.text.toString().toIntOrNull() ?: 0
            val addG = etIncGirl.text.toString().toIntOrNull() ?: 0
            if (addB > 0 || addG > 0) {
                adjustStockByGenderAsync(incomeSize, addB, addG, true)
                logStockIncomeAsync(incomeSize, addB, addG)
                etIncBoy.setText(""); etIncGirl.setText(""); incomeBox.visibility = View.GONE
            }
        })
        box.addView(incomeBox)

        stockListBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 12) }
        box.addView(stockListBox)

        box.addView(TextView(this).apply { text = "📅 История приходов:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 8, 0, 4) })
        incomeLogBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(incomeLogBox)
        return box
    }

    private fun buildPhotoSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply { text = "Уникализация фото перед публикацией:"; typeface = Typeface.DEFAULT_BOLD })
        box.addView(makeActionBtn("📂 Выбрать фото из галереи", "#CB11AB") {
            startActivity(Intent(this@OverlayService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("PICK_IMAGE", true)
            })
        })
        etPhotoBadge = makeInput("Надпись на фото (например: Набор 5 шт)", "")
        box.addView(etPhotoBadge)
        ivPhotoPreview = ImageView(this).apply { adjustViewBounds = true; maxHeight = 450 }
        box.addView(ivPhotoPreview)
        box.addView(makeActionBtn("💾 Сохранить уникальное фото", "#00B894") { saveUniquePhotoToGallery() })
        return box
    }

    private fun buildSettingsSection(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections["settings"] = box
        etSbUrl = addFieldWithPaste("Supabase URL:", prefs().getString("sb_url", "https://mcdplyjwtozlteealgv.supabase.co") ?: "")
        etSbKey = addFieldWithPaste("Supabase Key:", prefs().getString("sb_key", "") ?: "", true)
        etZaiKey = addFieldWithPaste("Z.ai API Key:", prefs().getString("zai_key", "") ?: "", true)

        spZaiModel = Spinner(this).apply { background = roundedBg("#FFFFFF", 12, "#E7DFEE"); setPadding(16, 16, 16, 16) }
        spZaiModel.adapter = wbSpinnerAdapter(availableModels)
        val savedM = prefs().getString("zai_model", "glm-4.7-flash") ?: "glm-4.7-flash"
        val idx = availableModels.indexOf(savedM)
        if (idx >= 0) spZaiModel.setSelection(idx)
        box.addView(TextView(this).apply { text = "Модель Z.ai (список из базы):"; typeface = Typeface.DEFAULT_BOLD })
        box.addView(spZaiModel)
        box.addView(TextView(this).apply { text = "Сигнал «пора заказывать партию»:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 10, 0, 0) })
        etMinStock = makeInput("Минимальный остаток для сигнала (по умолчанию 5)", prefs().getString("min_stock", "5") ?: "5").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        box.addView(etMinStock)
        box.addView(makeActionBtn("💾 Сохранить настройки", "#00B894") {
            prefs().edit()
                .putString("sb_url", etSbUrl.text.toString().trim().removeSuffix("/"))
                .putString("sb_key", etSbKey.text.toString().trim())
                .putString("zai_key", etZaiKey.text.toString().trim())
                .putString("zai_model", spZaiModel.selectedItem?.toString() ?: "glm-4.7-flash")
                .putString("min_stock", (etMinStock.text.toString().toIntOrNull() ?: 5).toString())
                .putString("avito_client_id", etAvitoClientId.text.toString().trim())
                .putString("avito_client_secret", etAvitoClientSecret.text.toString().trim())
                .putString("avito2_client_id", etAvito2ClientId.text.toString().trim())
                .putString("avito2_client_secret", etAvito2ClientSecret.text.toString().trim())
                .apply()
            Toast.makeText(this@OverlayService, "Настройки сохранены! ✅", Toast.LENGTH_SHORT).show()
            loadAllDataAsync()
        })
        box.addView(makeActionBtn("🔍 Проверить связь (Supabase + Z.ai)", "#CB11AB") { testConnectionsAsync() })
        tvTestResult = TextView(this).apply { setPadding(0, 8, 0, 8); textSize = 13f }
        box.addView(tvTestResult)
        box.addView(makeSmallBtn("📋 Скопировать текст ошибки", "#F1F1F5", "#222222") { copyToClipboard(tvTestResult.text.toString()) })

        box.addView(TextView(this).apply { text = "🔌 Авито API (официальная интеграция):"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 18, 0, 4) })
        etAvitoClientId = addFieldWithPaste("Client ID (с сайта developers.avito.ru):", prefs().getString("avito_client_id", "") ?: "")
        etAvitoClientSecret = addFieldWithPaste("Client Secret:", prefs().getString("avito_client_secret", "") ?: "", true)
        box.addView(makeActionBtn("🔌 Проверить связь с Авито", "#8D297F") { testAvitoApiAsync() })
        tvAvitoResult = TextView(this).apply { setPadding(0, 6, 0, 8); textSize = 12.5f }
        box.addView(tvAvitoResult)
        box.addView(makeSmallBtn("📋 Скопировать результат Авито", "#F1F1F5", "#222222") { copyToClipboard(tvAvitoResult.text.toString()) })

        box.addView(TextView(this).apply { text = "📊 Кабинет аналитики (второй аккаунт):"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 18, 0, 4) })
        box.addView(TextView(this).apply {
            text = "У тебя два кабинета? Вставь сюда ключи второго — приложение проверит его отдельно, основные ключи не тронет."
            textSize = 11.5f; setTextColor(Color.GRAY); setPadding(0, 0, 0, 4)
        })
        etAvito2ClientId = addFieldWithPaste("Client ID второго кабинета:", prefs().getString("avito2_client_id", "") ?: "")
        etAvito2ClientSecret = addFieldWithPaste("Client Secret второго кабинета:", prefs().getString("avito2_client_secret", "") ?: "", true)
        box.addView(makeActionBtn("📊 Проверить кабинет аналитики", "#0984E3") { testAvito2ApiAsync() })
        tvAvito2Result = TextView(this).apply { setPadding(0, 6, 0, 8); textSize = 12.5f }
        box.addView(tvAvito2Result)
        box.addView(makeSmallBtn("📋 Скопировать результат проверки", "#F1F1F5", "#222222") { copyToClipboard(tvAvito2Result.text.toString()) })

        box.addView(TextView(this).apply {
            text = "🧭 Все разделы — вкладка «Меню» внизу. Внизу: Главная · Чаты · Заказы · Склад · Меню."
            textSize = 11.5f; setTextColor(Color.parseColor("#8D297F")); setPadding(0, 6, 0, 8)
        })

        box.addView(makeActionBtn("📈 Популярность объявлений (30 дней)", "#BC3D96") { loadAvitoPopularityAsync() })
        tvAvitoStats = TextView(this).apply { setPadding(0, 6, 0, 8); textSize = 12.5f }
        box.addView(tvAvitoStats)
        box.addView(makeSmallBtn("📋 Скопировать популярность", "#F1F1F5", "#222222") { copyToClipboard(tvAvitoStats.text.toString()) })
        return box
    }

    private fun autoFillClientFromScreen(raw: String) {
        if (raw.isEmpty()) return
        val lines = raw.lines().map { it.trim() }.filter { it.length > 1 }
        if (lines.isNotEmpty() && etClientName.text.isEmpty()) etClientName.setText(lines[0].take(30))
        val msgCandidate = lines.firstOrNull { it.length > 15 && !it.contains("В сети") && !it.contains("Трусики") && !it.contains("180 ₽") }
        if (msgCandidate != null && etFirstMsg.text.isEmpty()) etFirstMsg.setText(msgCandidate.take(160))
    }

    private fun nowDateTimeStr(): String = SimpleDateFormat("dd.MM.yyyy • HH:mm", Locale.getDefault()).format(Date())

    private fun httpReq(urlStr: String, key: String, method: String = "GET", jsonBody: String? = null): Pair<Int, String> {
        val cleanKey = key.filter { !it.isWhitespace() }
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("apikey", cleanKey)
            if (cleanKey.startsWith("eyJ")) setRequestProperty("Authorization", "Bearer $cleanKey")
            setRequestProperty("Content-Type", "application/json")
            if (method == "POST" || method == "PATCH") {
                setRequestProperty("Prefer", "return=representation")
                doOutput = true
            }
            connectTimeout = 12000; readTimeout = 15000
        }
        if (jsonBody != null) conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return code to (stream?.bufferedReader()?.readText() ?: "")
    }

    private fun loadAllDataAsync() {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        if (sbUrl.isEmpty() || sbKey.isEmpty()) return
        Thread {
            try {
                val (c1, bRes) = httpReq("$sbUrl/rest/v1/batches?select=*&order=id.asc", sbKey)
                val (c2, sRes) = httpReq("$sbUrl/rest/v1/stock_items?select=*&order=id.asc", sbKey)
                val (c3, incRes) = httpReq("$sbUrl/rest/v1/stock_income_log?select=*&order=id.desc&limit=15", sbKey)
                val (_, stRes) = httpReq("$sbUrl/rest/v1/store_settings?select=*", sbKey)
                val (_, swRes) = httpReq("$sbUrl/rest/v1/stop_words?select=*", sbKey)
                if (c1 in 200..299) batchesJson = JSONArray(bRes)
                if (c2 in 200..299) stockJson = JSONArray(sRes)
                if (c3 in 200..299) incomeLogJson = JSONArray(incRes)
                if (stRes.startsWith("[") && JSONArray(stRes).length() > 0) settingsObj = JSONArray(stRes).getJSONObject(0)
                if (swRes.startsWith("[")) stopWordsJson = JSONArray(swRes)
                try {
                    val (cm, mRes) = httpReq("$sbUrl/rest/v1/ai_models?select=model_code&order=id.asc", sbKey)
                    if (cm in 200..299) {
                        val mArr = JSONArray(mRes)
                        if (mArr.length() > 0) {
                            val fresh = mutableListOf<String>()
                            for (i in 0 until mArr.length()) fresh.add(mArr.getJSONObject(i).getString("model_code"))
                            mainHandler.post {
                                val cur = spZaiModel.selectedItem?.toString() ?: prefs().getString("zai_model", "glm-4.7-flash")
                                availableModels.clear()
                                availableModels.addAll(fresh)
                                (spZaiModel.adapter as? ArrayAdapter<*>)?.notifyDataSetChanged()
                                val idx = availableModels.indexOf(cur)
                                if (idx >= 0) spZaiModel.setSelection(idx)
                            }
                        }
                    }
                } catch (_: Exception) {}
                mainHandler.post { renderStockUI(); normalizePanel() }
            } catch (_: Exception) {}
        }.start()
    }

    private fun renderStockUI() {
        stockListBox.removeAllViews()
        val minStock = (prefs().getString("min_stock", "5") ?: "5").toIntOrNull() ?: 5
        val stockWarns = computeLowStockWarnings(batchesJson, stockJson, minStock)
        val q = searchQuery().lowercase(Locale.ROOT)
        if (batchesJson.length() == 0) {
            stockListBox.addView(TextView(this@OverlayService).apply { text = "Нет данных склада. Проверьте ключи в ⚙️" })
        } else {
            if (stockWarns.isNotEmpty() && q.isEmpty()) {
                stockListBox.addView(TextView(this@OverlayService).apply {
                    text = "⚠️ Пора заказывать партию:\n" + stockWarns.joinToString("\n") { "• $it" }
                    typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E17055")); setPadding(0, 4, 0, 8)
                })
            }
            for (i in 0 until batchesJson.length()) {
                val b = batchesJson.getJSONObject(i)
                val bId = b.getInt("id")
                val batchName = b.getString("batch_name")
                val rows = mutableListOf<LinearLayout>()
                for (j in 0 until stockJson.length()) {
                    val item = stockJson.getJSONObject(j)
                    if (item.getInt("batch_id") != bId) continue
                    val itemId = item.getInt("id"); val qty = item.getInt("quantity")
                    val colorLbl = item.optString("color_label", "")
                    val gender = item.getString("gender")
                    val hay = (batchName + " " + gender + " " + colorLbl).lowercase(Locale.ROOT)
                    if (q.isNotEmpty() && !hay.contains(q)) continue
                    val row = LinearLayout(this@OverlayService).apply {
                        orientation = LinearLayout.HORIZONTAL; background = roundedBg("#FFFFFF", 12); setPadding(14, 10, 14, 10); gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 2, 0, 2) }
                    }
                    row.addView(TextView(this@OverlayService).apply {
                        text = if (colorLbl.isNotEmpty()) "$gender • $colorLbl" else gender
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    row.addView(makeStepper("-") { if (qty > 0) patchStockItemAsync(itemId, qty - 1) })
                    row.addView(TextView(this@OverlayService).apply {
                        text = " $qty шт "
                        typeface = Typeface.DEFAULT_BOLD
                        if (qty <= minStock) setTextColor(Color.parseColor("#E17055"))
                    })
                    if (qty <= minStock) row.addView(TextView(this@OverlayService).apply {
                        text = "Мало"; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.WHITE); background = roundedBg("#D63031", 8); setPadding(8, 2, 8, 2)
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(px(4), 0, 0, 0) }
                    })
                    row.addView(makeStepper("+") { patchStockItemAsync(itemId, qty + 1) })
                    rows.add(row)
                }
                if (rows.isEmpty()) continue
                stockListBox.addView(TextView(this@OverlayService).apply {
                    text = "$batchName (${b.optInt("price_per_unit", 180)} ₽)"
                    typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#CB11AB")); setPadding(0, 12, 0, 4)
                })
                for (r in rows) stockListBox.addView(r)
            }
        }
        incomeLogBox.removeAllViews()
        for (k in 0 until incomeLogJson.length()) {
            val inc = incomeLogJson.getJSONObject(k)
            incomeLogBox.addView(TextView(this@OverlayService).apply {
                text = "${inc.optString("created_at_str")} — Размер ${inc.optString("size_code")}: М +${inc.optInt("qty_boy")} шт, Д +${inc.optInt("qty_girl")} шт"
                textSize = 12f; background = roundedBg("#FFFFFF", 10); setPadding(12, 8, 12, 8)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 2, 0, 2) }
            })
        }
        updateHomeCards()
        if (currentSection == "avitems") topTitle.text = homeCityName()
        normalizePanel()
    }

    private fun logStockIncomeAsync(sz: String, b: Int, g: Int) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            val payload = JSONObject().put("created_at_str", nowDateTimeStr()).put("size_code", sz).put("qty_boy", b).put("qty_girl", g)
            httpReq("$sbUrl/rest/v1/stock_income_log", sbKey, "POST", payload.toString())
            loadAllDataAsync()
        }.start()
    }

    private fun patchStockItemAsync(itemId: Int, newQty: Int) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            httpReq("$sbUrl/rest/v1/stock_items?id=eq.$itemId", sbKey, "PATCH", JSONObject().put("quantity", newQty).toString())
            loadAllDataAsync()
        }.start()
    }

    private fun adjustStockByGenderAsync(sizeCode: String, deltaBoy: Int, deltaGirl: Int, isIncome: Boolean) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            try {
                val (_, bRes) = httpReq("$sbUrl/rest/v1/batches?select=*&order=id.asc", sbKey)
                val (_, sRes) = httpReq("$sbUrl/rest/v1/stock_items?select=*&order=id.asc", sbKey)
                val bArr = JSONArray(bRes); val sArr = JSONArray(sRes)
                var targetBatchId = -1
                for (i in 0 until bArr.length()) {
                    val b = bArr.getJSONObject(i)
                    if (b.getString("batch_name").contains(" $sizeCode", true) || b.getString("batch_name").endsWith(sizeCode, true)) {
                        targetBatchId = b.getInt("id"); break
                    }
                }
                if (targetBatchId == -1 && bArr.length() > 0) targetBatchId = bArr.getJSONObject(0).getInt("id")
                var remB = deltaBoy; var remG = deltaGirl
                for (j in 0 until sArr.length()) {
                    val item = sArr.getJSONObject(j)
                    if (item.getInt("batch_id") != targetBatchId) continue
                    val g = item.getString("gender"); val q = item.getInt("quantity"); val id = item.getInt("id")
                    if (g.startsWith("М", true) && remB > 0) {
                        val nextQ = if (isIncome) q + remB else maxOf(0, q - remB)
                        if (!isIncome) remB -= (q - nextQ) else remB = 0
                        httpReq("$sbUrl/rest/v1/stock_items?id=eq.$id", sbKey, "PATCH", JSONObject().put("quantity", nextQ).toString())
                    } else if (g.startsWith("Д", true) && remG > 0) {
                        val nextQ = if (isIncome) q + remG else maxOf(0, q - remG)
                        if (!isIncome) remG -= (q - nextQ) else remG = 0
                        httpReq("$sbUrl/rest/v1/stock_items?id=eq.$id", sbKey, "PATCH", JSONObject().put("quantity", nextQ).toString())
                    }
                }
                loadAllDataAsync()
                mainHandler.post {
                    Toast.makeText(this@OverlayService, if (isIncome) "Приход записан! ✅" else "Списано со склада! ✅", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun writeOffOrderAsync() {
        val totalQty = qtyBoy + qtyGirl
        if (totalQty == 0) { Toast.makeText(this@OverlayService, "Укажите количество М или Д!", Toast.LENGTH_SHORT).show(); return }
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        val client = etClientName.text.toString().trim().ifEmpty { "Покупательница" }
        val city = etClientCity.text.toString().trim()
        val delivery = spDelivery.selectedItem?.toString() ?: "Авито Доставка"
        val totalSum = totalQty * 180
        val commRub = Math.round(totalSum * (commissionPct / 100.0)).toInt()
        val netIncome = totalSum - commRub
        val curB = qtyBoy; val curG = qtyGirl; val curSz = selectedSize
        Thread {
            val payload = JSONObject()
                .put("created_at_str", nowDateTimeStr()).put("client_name", client)
                .put("delivery_service", delivery).put("city", city).put("size_code", curSz)
                .put("qty_boy", curB).put("qty_girl", curG).put("total_sum", totalSum)
                .put("commission_pct", commissionPct).put("commission_rub", commRub)
                .put("net_income", netIncome).put("is_returned", false)
            httpReq("$sbUrl/rest/v1/orders", sbKey, "POST", payload.toString())
            adjustStockByGenderAsync(curSz, curB, curG, false)
            mainHandler.post {
                qtyBoy = 0; qtyGirl = 0
                etClientName.setText(""); etClientCity.setText("")
                updateLotCalculations()
            }
        }.start()
    }

    private fun addToWaitlistAsync() {
        val totalQty = qtyBoy + qtyGirl
        if (totalQty == 0) { Toast.makeText(this@OverlayService, "Укажите нужное количество М или Д!", Toast.LENGTH_SHORT).show(); return }
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        val client = etClientName.text.toString().trim().ifEmpty { "Клиентка Авито" }
        val firstMsg = etFirstMsg.text.toString().trim()
        Thread {
            val payload = JSONObject()
                .put("created_at_str", nowDateTimeStr()).put("client_name", client)
                .put("first_message", firstMsg).put("size_code", selectedSize)
                .put("qty_boy", qtyBoy).put("qty_girl", qtyGirl)
            httpReq("$sbUrl/rest/v1/waitlist", sbKey, "POST", payload.toString())
            mainHandler.post {
                Toast.makeText(this@OverlayService, "Добавлено в лист ожидания! ⏳", Toast.LENGTH_SHORT).show()
                qtyBoy = 0; qtyGirl = 0
                etFirstMsg.setText("")
                updateLotCalculations()
            }
        }.start()
    }

    private fun matchesPeriod(dateTimeStr: String): Boolean {
        if (periodMode == "all" || dateTimeStr.length < 10) return true
        val datePart = dateTimeStr.substring(0, 10)
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        val todayStr = sdf.format(Date())
        if (periodMode == "today") return datePart == todayStr
        if (periodMode == "month") return datePart.substring(3) == todayStr.substring(3)
        if (periodMode == "custom") {
            return try {
                val d = sdf.parse(datePart) ?: return true
                val dFrom = sdf.parse(etDateFrom.text.toString().trim())
                val dTo = sdf.parse(etDateTo.text.toString().trim())
                (dFrom == null || !d.before(dFrom)) && (dTo == null || !d.after(dTo))
            } catch (_: Exception) {
                true
            }
        }
        return true
    }

    private fun loadOrdersAndWaitlistAsync() {
        if (::waitEditBox.isInitialized) {
            editingWaitId = -1
            waitEditBox.visibility = View.GONE
            ordersListBox.visibility = View.VISIBLE
        }
        btnSubSold.background = roundedBg(if (ordersSubTab == "sold") "#CB11AB" else "#FFFFFF", 12, "#E7DFEE")
        btnSubSold.setTextColor(if (ordersSubTab == "sold") Color.WHITE else Color.BLACK)
        btnSubWait.background = roundedBg(if (ordersSubTab == "wait") "#E17055" else "#FFFFFF", 12, "#E7DFEE")
        btnSubWait.setTextColor(if (ordersSubTab == "wait") Color.WHITE else Color.BLACK)
        normalizePanel()
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            try {
                try {
                    val (cb, bres) = httpReq("$sbUrl/rest/v1/batches?select=*&order=id.asc", sbKey)
                    val (cs, sres) = httpReq("$sbUrl/rest/v1/stock_items?select=*&order=id.asc", sbKey)
                    lastStockWarnings = if (cb in 200..299 && cs in 200..299) {
                        val minStock = (prefs().getString("min_stock", "5") ?: "5").toIntOrNull() ?: 5
                        computeLowStockWarnings(JSONArray(bres), JSONArray(sres), minStock)
                    } else emptyList()
                } catch (_: Exception) { lastStockWarnings = emptyList() }
                if (ordersSubTab == "sold") {
                    val (c, res) = httpReq("$sbUrl/rest/v1/orders?select=*&order=id.desc", sbKey)
                    mainHandler.post { renderSoldOrders(if (c in 200..299) JSONArray(res) else JSONArray()); normalizePanel() }
                } else {
                    val (c, res) = httpReq("$sbUrl/rest/v1/waitlist?select=*&order=id.desc", sbKey)
                    mainHandler.post { renderWaitlist(if (c in 200..299) JSONArray(res) else JSONArray()); normalizePanel() }
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun renderSoldOrders(arr: JSONArray) {
        ordersCache = arr
        ordersListBox.removeAllViews()
        var totalRev = 0; var totalNet = 0; var totalComm = 0; var soldB = 0; var soldG = 0; var retCount = 0
        val q = searchQuery().lowercase(Locale.ROOT)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val dtStr = o.optString("created_at_str", "")
            if (!matchesPeriod(dtStr)) continue
            if (q.isNotEmpty()) {
                val hay = (dtStr + " " + o.optString("client_name", "") + " " + o.optString("city", "") + " " + o.optString("size_code", "") + " " + o.optString("delivery_service", "")).lowercase(Locale.ROOT)
                if (!hay.contains(q)) continue
            }
            val returned = o.optBoolean("is_returned", false)
            if (!returned) {
                totalRev += o.optInt("total_sum", 0)
                totalComm += o.optInt("commission_rub", 0)
                totalNet += o.optInt("net_income", 0)
                soldB += o.optInt("qty_boy", 0)
                soldG += o.optInt("qty_girl", 0)
            } else {
                retCount++
            }
            val card = LinearLayout(this@OverlayService).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(if (returned) "#FFEAA7" else "#FFFFFF", 14)
                setPadding(14, 12, 14, 12)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 10) }
            }
            val topRow = LinearLayout(this@OverlayService).apply { orientation = LinearLayout.HORIZONTAL }
            topRow.addView(TextView(this@OverlayService).apply {
                text = dtStr; textSize = 11.5f; setTextColor(Color.GRAY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this@OverlayService).apply {
                text = "Размер ${o.optString("size_code", "L")}"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
                background = roundedBg("#F1F1F5", 8); setPadding(10, 2, 10, 2)
            })
            card.addView(topRow)
            card.addView(TextView(this@OverlayService).apply {
                text = "${o.optString("client_name", "Без имени")} • ${o.optString("city", "")} (${o.optString("delivery_service", "")})"
                typeface = Typeface.DEFAULT_BOLD; setPadding(0, 4, 0, 2)
            })
            card.addView(TextView(this@OverlayService).apply { text = "М: ${o.optInt("qty_boy")} шт • Д: ${o.optInt("qty_girl")} шт"; textSize = 13f })
            card.addView(TextView(this@OverlayService).apply {
                text = "Лот ${o.optInt("total_sum")} ₽ − ком. ${o.optDouble("commission_pct")}% (${o.optInt("commission_rub")} ₽) = Доход ${o.optInt("net_income")} ₽"
                typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00B894")); setPadding(0, 4, 0, 6)
            })
            if (!returned) {
                card.addView(makeSmallBtn("↩️ Возврат / Отказ", "#FAB1A0", "#2D3436") {
                    markOrderReturnedAsync(o.getInt("id"), o.optString("size_code", "L"), o.optInt("qty_boy"), o.optInt("qty_girl"))
                })
            } else {
                card.addView(TextView(this@OverlayService).apply { text = "⚠️ Возврат (остатки восстановлены)"; textSize = 12f; setTextColor(Color.RED) })
            }
            ordersListBox.addView(card)
        }
        val periodLabel = when (periodMode) {
            "today" -> "Сегодня"
            "month" -> "За текущий месяц"
            "custom" -> "За период ${etDateFrom.text} — ${etDateTo.text}"
            else -> "За всё время"
        }
        lastSoldReport = "Продано: ${soldB + soldG} шт (М: $soldB, Д: $soldG)\nВыручка: $totalRev ₽\nКомиссия Авито: -$totalComm ₽\nЧистый доход: $totalNet ₽\nВозвратов: $retCount"
        val warnHint = if (lastStockWarnings.isNotEmpty()) "\n⚠️ Мало на складе: ${lastStockWarnings.size} поз. — подробнее в отчёте" else ""
        tvOrdersSummary.text = "$periodLabel: Продано ${soldB + soldG} шт (М:$soldB, Д:$soldG)\nВыручка: $totalRev ₽ | Ком: -$totalComm ₽ | Доход: $totalNet ₽$warnHint"
        updateHomeCards()
    }

    private fun markOrderReturnedAsync(orderId: Int, sz: String, b: Int, g: Int) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            httpReq("$sbUrl/rest/v1/orders?id=eq.$orderId", sbKey, "PATCH", JSONObject().put("is_returned", true).toString())
            adjustStockByGenderAsync(sz, b, g, true)
            mainHandler.post { loadOrdersAndWaitlistAsync() }
        }.start()
    }

    private fun renderWaitlist(arr: JSONArray) {
        waitCache = arr
        ordersListBox.removeAllViews()
        var needB = 0; var needG = 0; var staleCount = 0
        val q = searchQuery().lowercase(Locale.ROOT)
        for (i in 0 until arr.length()) {
            val w = arr.getJSONObject(i)
            if (q.isNotEmpty()) {
                val hay = (w.optString("created_at_str", "") + " " + w.optString("client_name", "") + " " + w.optString("first_message", "") + " " + w.optString("size_code", "")).lowercase(Locale.ROOT)
                if (!hay.contains(q)) continue
            }
            val b = w.optInt("qty_boy"); val g = w.optInt("qty_girl")
            needB += b; needG += g
            val sz = w.optString("size_code", "L")
            val name = w.optString("client_name", "Без имени")
            val msg = w.optString("first_message", "")
            val days = daysSince(w.optString("created_at_str", ""))
            if (days >= 3) staleCount++
            val card = LinearLayout(this@OverlayService).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(if (days >= 3) "#FFF8E1" else "#FFFFFF", 14)
                setPadding(14, 12, 14, 12)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 10) }
            }
            val topRow = LinearLayout(this@OverlayService).apply { orientation = LinearLayout.HORIZONTAL }
            topRow.addView(TextView(this@OverlayService).apply {
                text = w.optString("created_at_str", ""); textSize = 11.5f; setTextColor(Color.GRAY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this@OverlayService).apply {
                text = "Размер $sz"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
                background = roundedBg("#FFEAA7", 8); setPadding(10, 2, 10, 2)
            })
            if (days >= 3) topRow.addView(TextView(this@OverlayService).apply {
                text = "⏰ $days дн."; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
                background = roundedBg("#FDCB6E", 8); setPadding(10, 2, 10, 2)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(6, 0, 0, 0) }
            })
            card.addView(topRow)
            card.addView(TextView(this@OverlayService).apply {
                text = "$name • Ждёт: М $b шт, Д $g шт"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 4, 0, 2)
            })
            if (msg.isNotEmpty()) card.addView(TextView(this@OverlayService).apply {
                text = "«$msg»"; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0, 2, 0, 6)
            })
            val btnRow = LinearLayout(this@OverlayService).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(makeSmallBtn("🔍 Поиск", "#F1F1F5", "#222222") {
                val hint = if (msg.length > 8) msg.take(35) else name
                copyToClipboard(hint)
                Toast.makeText(this@OverlayService, "Скопировано для поиска: $hint", Toast.LENGTH_LONG).show()
            })
            btnRow.addView(makeSmallBtn("📣 О привозе", "#CB11AB", "#FFFFFF") {
                val tot = (b + g) * 180
                copyToClipboard("$name, здравствуйте! Вы интересовались трусиками (размер $sz). Приехала свежая партия, отложила для вас (М: $b шт, Д: $g шт = $tot ₽). Подскажите, актуально ещё, делать персональное объявление? 😊")
            })
            btnRow.addView(makeSmallBtn("✅ Оформить", "#00B894", "#FFFFFF") { convertWaitlistToOrderAsync(w.getInt("id"), name, sz, b, g) })
            card.addView(btnRow)
            val waitIdNum = w.getInt("id")
            val manageRow = LinearLayout(this@OverlayService).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 4, 0, 0) }
            manageRow.addView(makeSmallBtn("✏️ Изменить", "#8D297F", "#FFFFFF") { showWaitlistEditForm(w) })
            val delBtn = makeSmallBtn("🗑 Удалить", "#D63031", "#FFFFFF") { }
            delBtn.setOnClickListener {
                if (pendingDeleteWaitId == waitIdNum) {
                    pendingDeleteWaitId = -1
                    deleteWaitlistAsync(waitIdNum, name)
                } else {
                    pendingDeleteWaitId = waitIdNum
                    delBtn.text = "🗑 Точно удалить?"
                    delBtn.setBackgroundColor(Color.parseColor("#E17055"))
                    mainHandler.postDelayed({
                        if (pendingDeleteWaitId == waitIdNum) {
                            pendingDeleteWaitId = -1
                            delBtn.text = "🗑 Удалить"
                            delBtn.setBackgroundColor(Color.parseColor("#D63031"))
                        }
                    }, 4000)
                }
            }
            manageRow.addView(delBtn)
            card.addView(manageRow)
            ordersListBox.addView(card)
        }
        lastWaitReport = "Всего ждут привоз — Мальчик: $needB шт, Девочка: $needG шт" +
                (if (staleCount > 0) "\n⏰ Давних записей (3+ дня): $staleCount — напомните о себе!" else "")
        val warnHint = if (lastStockWarnings.isNotEmpty()) "\n⚠️ Мало на складе: ${lastStockWarnings.size} поз. — подробнее в отчёте" else ""
        tvOrdersSummary.text = "⏳ $lastWaitReport$warnHint"
    }

    private fun convertWaitlistToOrderAsync(waitId: Int, name: String, sz: String, b: Int, g: Int) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            httpReq("$sbUrl/rest/v1/waitlist?id=eq.$waitId", sbKey, "DELETE")
            mainHandler.post {
                etClientName.setText(name); selectSize(sz); qtyBoy = b; qtyGirl = g; updateLotCalculations(); switchTab("lot")
                Toast.makeText(this@OverlayService, "Перенесено в Лот — проверьте доставку и нажмите Списать!", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun showWaitlistEditForm(w: JSONObject) {
        editingWaitId = w.getInt("id")
        etWaitEditName.setText(w.optString("client_name", ""))
        val sz = w.optString("size_code", "L")
        val sizes = listOf("S", "M", "L")
        spWaitEditSize.setSelection(sizes.indexOf(sz).coerceAtLeast(0))
        etWaitEditBoy.setText(w.optInt("qty_boy", 0).toString())
        etWaitEditGirl.setText(w.optInt("qty_girl", 0).toString())
        etWaitEditMsg.setText(w.optString("first_message", ""))
        waitEditBox.visibility = View.VISIBLE
        ordersListBox.visibility = View.GONE
    }

    private fun saveWaitlistEditAsync() {
        val id = editingWaitId
        if (id == -1) return
        val newBoy = etWaitEditBoy.text.toString().toIntOrNull() ?: 0
        val newGirl = etWaitEditGirl.text.toString().toIntOrNull() ?: 0
        if (newBoy + newGirl <= 0) {
            Toast.makeText(this, "Укажите хотя бы 1 шт (М или Д)!", Toast.LENGTH_SHORT).show()
            return
        }
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        val payload = JSONObject()
            .put("client_name", etWaitEditName.text.toString().trim().ifEmpty { "Клиентка Авито" })
            .put("size_code", listOf("S", "M", "L")[spWaitEditSize.selectedItemPosition.coerceIn(0, 2)])
            .put("qty_boy", newBoy).put("qty_girl", newGirl)
            .put("first_message", etWaitEditMsg.text.toString().trim())
        Thread {
            httpReq("$sbUrl/rest/v1/waitlist?id=eq.$id", sbKey, "PATCH", payload.toString())
            mainHandler.post {
                editingWaitId = -1
                waitEditBox.visibility = View.GONE
                ordersListBox.visibility = View.VISIBLE
                Toast.makeText(this@OverlayService, "Запись обновлена! ✅", Toast.LENGTH_SHORT).show()
                loadOrdersAndWaitlistAsync()
            }
        }.start()
    }

    private fun deleteWaitlistAsync(waitId: Int, name: String) {
        val sbUrl = (prefs().getString("sb_url", "") ?: "").trim().removeSuffix("/")
        val sbKey = (prefs().getString("sb_key", "") ?: "").trim()
        Thread {
            httpReq("$sbUrl/rest/v1/waitlist?id=eq.$waitId", sbKey, "DELETE")
            mainHandler.post {
                Toast.makeText(this@OverlayService, "Запись «$name» удалена 🗑", Toast.LENGTH_SHORT).show()
                loadOrdersAndWaitlistAsync()
            }
        }.start()
    }

    private fun insertReplyIntoAvitoChat() {
        val reply = etAiOutput.text.toString().trim()
        val isNotReply = reply.isEmpty() || reply.startsWith("Думаю") || reply.startsWith("Укажите ключ") ||
                reply.startsWith("⚠️") || reply.startsWith("❓") || reply.startsWith("💳") || reply.startsWith("🔑") || reply.startsWith("🌐")
        if (isNotReply) { Toast.makeText(this, "Сначала сгенерируйте ответ (✨)", Toast.LENGTH_SHORT).show(); return }
        val ok = ScreenReaderService.insertTextIntoAvitoChat(reply)
        if (ok) {
            togglePanel()
            Toast.makeText(this, "Ответ вставлен в чат — проверьте и нажмите «Отправить» ✅", Toast.LENGTH_LONG).show()
        } else {
            copyToClipboard(reply)
            Toast.makeText(this, "Не нашла поле ввода чата. Откройте чат в Авито и попробуйте ещё раз (ответ уже в буфере).", Toast.LENGTH_LONG).show()
        }
    }

    private fun addClientToWaitlistFromChat() {
        val chat = etChatInput.text.toString().trim()
        if (chat.isEmpty()) { Toast.makeText(this, "Сначала нажмите «🔄 Считать чат»", Toast.LENGTH_SHORT).show(); return }
        val p = parseClientFromChat(chat)
        if (p.name.isNotEmpty()) etClientName.setText(p.name)
        if (p.firstMsg.isNotEmpty()) etFirstMsg.setText(p.firstMsg)
        if (p.size.isNotEmpty()) selectSize(p.size)
        if (p.boy > 0) qtyBoy = p.boy
        if (p.girl > 0) qtyGirl = p.girl
        if (p.boy == 0 && p.girl == 0) qtyBoy = 1
        updateLotCalculations()
        switchTab("lot")
        Toast.makeText(this, "Данные из чата подставлены — проверьте количество и нажмите «⏳ В лист ожидания»", Toast.LENGTH_LONG).show()
    }

    private class ParsedClient(val name: String, val size: String, val boy: Int, val girl: Int, val firstMsg: String)

    private fun parseClientFromChat(chat: String): ParsedClient {
        val lines = chat.lines().map { it.trim() }.filter { it.length > 1 }
        val name = (lines.firstOrNull() ?: "").take(30)
        val firstMsg = lines.firstOrNull { it.length > 15 && !it.contains("В сети") && !it.contains("Трусики") && !it.contains("180 ₽") && it != name } ?: ""
        val size = when (Regex("\\b(xxl|2xl|xl|l|m|s)\\b", RegexOption.IGNORE_CASE).find(chat)?.value?.toUpperCase(Locale.ROOT)) {
            "XXL", "2XL", "XL" -> "L"
            "L" -> "L"
            "M" -> "M"
            "S" -> "S"
            else -> ""
        }
        val mQty = Regex("(\\d{1,2})\\s*(шт|пар|пары|пару|трусик)", RegexOption.IGNORE_CASE).find(chat)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mWant = Regex("(?:хочу|нужно|возьм\\w*|отдам|будет)\\s+(\\d{1,2})", RegexOption.IGNORE_CASE).find(chat)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        var qty = maxOf(mQty, mWant)
        if (qty == 0) {
            val words = listOf("две" to 2, "два" to 2, "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6, "семь" to 7)
            for ((wd, n) in words) {
                if (Regex("(?<![а-яёА-ЯЁ])" + wd + "(?![а-яёА-ЯЁ])", RegexOption.IGNORE_CASE).containsMatchIn(chat)) { qty = n; break }
            }
        }
        if (qty > 20) qty = 20
        val isGirl = Regex("девочк|дочк", RegexOption.IGNORE_CASE).containsMatchIn(chat)
        val isBoy = Regex("мальч|сын", RegexOption.IGNORE_CASE).containsMatchIn(chat)
        var boy = 0; var girl = 0
        if (qty > 0) { if (isGirl && !isBoy) girl = qty else boy = qty }
        return ParsedClient(name, size, boy, girl, firstMsg)
    }

    private fun computeLowStockWarnings(batchesArr: JSONArray, stockArr: JSONArray, minStock: Int): List<String> {
        val out = mutableListOf<String>()
        try {
            for (i in 0 until batchesArr.length()) {
                val b = batchesArr.getJSONObject(i)
                val bId = b.getInt("id")
                var qBoy = 0; var qGirl = 0
                for (j in 0 until stockArr.length()) {
                    val s = stockArr.getJSONObject(j)
                    if (s.getInt("batch_id") != bId) continue
                    val g = s.getString("gender")
                    if (g.startsWith("М", true)) qBoy += s.getInt("quantity") else if (g.startsWith("Д", true)) qGirl += s.getInt("quantity")
                }
                if (qBoy <= minStock) out.add("${b.getString("batch_name")} — Мальчик: осталось $qBoy шт")
                if (qGirl <= minStock) out.add("${b.getString("batch_name")} — Девочка: осталось $qGirl шт")
            }
        } catch (_: Exception) {}
        return out
    }

    private fun buildFullReport(): String {
        if (lastSoldReport.isEmpty() && lastWaitReport.isEmpty()) return ""
        val periodLabel = when (periodMode) {
            "today" -> "Сегодня"
            "month" -> "За текущий месяц"
            "custom" -> "За период ${etDateFrom.text} — ${etDateTo.text}"
            else -> "За всё время"
        }
        val sb = StringBuilder()
        sb.append("📊 Отчёт Авито ($periodLabel)")
        if (lastSoldReport.isNotEmpty()) sb.append("\n\n— Продажи —\n").append(lastSoldReport)
        if (lastWaitReport.isNotEmpty()) sb.append("\n\n— Лист ожидания —\n").append(lastWaitReport)
        if (lastStockWarnings.isNotEmpty()) sb.append("\n\n— ⚠️ Пора заказывать партию —\n").append(lastStockWarnings.joinToString("\n") { "• $it" })
        return sb.toString()
    }

    private fun daysSince(dateStr: String): Int {
        return try {
            if (dateStr.length < 10) 0
            else {
                val d = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).parse(dateStr.substring(0, 10))
                if (d == null) 0 else ((Date().time - d.time) / 86400000L).toInt()
            }
        } catch (_: Exception) { 0 }
    }

    private fun askAiAsync() {
        val chatText = etChatInput.text.toString().trim().takeLast(1200)
        val zaiKey = (prefs().getString("zai_key", "") ?: "").trim()
        val primaryModel = spZaiModel.selectedItem?.toString() ?: "glm-4.7-flash"
        if (zaiKey.isEmpty()) { etAiOutput.setText("Укажите ключ Z.ai в ⚙️"); return }
        etAiOutput.setText("Думаю ($primaryModel)... ⏳")
        Thread {
            val models = listOf(primaryModel, "glm-4.7-flash", "glm-4.5-flash", "glm-4.5-air").distinct()
            val stockInfo = StringBuilder()
            for (i in 0 until batchesJson.length()) {
                val b = batchesJson.getJSONObject(i)
                val avail = mutableListOf<String>()
                for (j in 0 until stockJson.length()) {
                    val s = stockJson.getJSONObject(j)
                    if (s.getInt("batch_id") == b.getInt("id") && s.getInt("quantity") > 0) {
                        avail.add("${s.getString("gender")}: ${s.getInt("quantity")} шт")
                    }
                }
                if (avail.isNotEmpty()) stockInfo.append("${b.getString("batch_name")} (${b.optInt("price_per_unit", 180)} ₽/шт) — ${avail.joinToString(", ")}. ")
            }
            val sysPrompt = "Ты — заботливая мама в декрете Лера из г. Стерлитамак, продаёшь новые многоразовые трусики для приучения к горшку на Авито (180 руб/шт). Общайся тепло, вежливо, по делу. Доступно на складе: $stockInfo Характеристики товара: ${settingsObj.optString("material_info")}. Условия доставки: ${settingsObj.optString("delivery_info")}. Не упоминай Озон, ВБ, Ватсап, Телеграм. При заказе напиши: итого Н шт × 180 = СУММА ₽. Делать объявление для оформления?"
            var reply = ""; var lastErr = ""
            for (m in models) {
                try {
                    val ep = "https://api" + ".z.ai/api/paas/v4/chat/completions"
                    val body = JSONObject()
                        .put("model", m)
                        .put("thinking", JSONObject().put("type", "disabled"))
                        .put("max_tokens", 400)
                        .put("messages", JSONArray()
                            .put(JSONObject().put("role", "system").put("content", sysPrompt))
                            .put(JSONObject().put("role", "user").put("content", chatText)))
                    val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        setRequestProperty("Authorization", "Bearer $zaiKey")
                        setRequestProperty("Content-Type", "application/json")
                        connectTimeout = 12000
                        readTimeout = 15000
                        doOutput = true
                    }
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        reply = JSONObject(conn.inputStream.bufferedReader().readText())
                            .getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                        if (reply.isNotEmpty()) break
                    } else {
                        lastErr = "$code " + (conn.errorStream?.bufferedReader()?.readText() ?: "")
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: "timeout"
                }
            }
            try {
                for (k in 0 until stopWordsJson.length()) {
                    val sw = stopWordsJson.getJSONObject(k)
                    reply = reply.replace(sw.getString("bad_word"), sw.optString("safe_replacement", "***"), true)
                }
            } catch (_: Exception) {}
            mainHandler.post { etAiOutput.setText(if (reply.isNotEmpty()) reply else translateError(lastErr)) }
        }.start()
    }

    private fun testConnectionsAsync() {
        val sbUrl = etSbUrl.text.toString().trim().removeSuffix("/")
        val sbKey = etSbKey.text.toString().trim()
        val zaiKey = etZaiKey.text.toString().trim()
        val zaiModel = spZaiModel.selectedItem?.toString() ?: "glm-4.7-flash"
        tvTestResult.text = "Проверяю связь..."
        Thread {
            val sb = StringBuilder()
            try {
                val (c, res) = httpReq("$sbUrl/rest/v1/batches?select=id", sbKey)
                if (c in 200..299) sb.append("Supabase: ОК (${JSONArray(res).length()} размеров). ")
                else sb.append("Supabase ошибка: HTTP $c. ")
            } catch (e: Exception) {
                sb.append("Supabase сеть: ${e.message}. ")
            }
            try {
                val ep = "https://api" + ".z.ai/api/paas/v4/chat/completions"
                val body = JSONObject().put("model", zaiModel).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Привет")))
                val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Authorization", "Bearer $zaiKey")
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 10000
                    readTimeout = 12000
                    doOutput = true
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) sb.append("Z.ai ($zaiModel): ОК!")
                else sb.append(translateError("$code " + (conn.errorStream?.bufferedReader()?.readText() ?: "")))
            } catch (e: Exception) {
                sb.append(translateError(e.message ?: ""))
            }
            mainHandler.post { tvTestResult.text = sb.toString() }
        }.start()
    }

    private fun translateError(raw: String): String {
        return when {
            raw.contains("1305") || raw.contains("429") -> "⏳ Сервер модели временно перегружен (429/1305). Выберите другую модель из списка или нажмите ещё раз."
            raw.contains("1211") || raw.contains("Unknown Model") -> "❓ Такой модели нет на сервере (1211). Выберите другую модель из списка."
            raw.contains("1113") || raw.contains("balance") -> "💳 Модель платная, а на балансе 0 (1113). Выберите модель с окончанием -flash."
            raw.contains("401") -> "🔑 Неверный ключ (401). Проверьте ключ и нажмите Сохранить."
            raw.contains("timeout") -> "🌐 Сервер долго отвечает. Попробуйте ещё раз."
            else -> "⚠️ Ошибка: $raw"
        }
    }

    private fun avitoHttp(urlStr: String, method: String, token: String? = null, body: String? = null, formBody: Boolean = false): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", if (formBody) "application/x-www-form-urlencoded" else "application/json")
            connectTimeout = 12000; readTimeout = 15000
            if (body != null) doOutput = true
        }
        if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return code to (stream?.bufferedReader()?.readText() ?: "")
    }

    private fun fetchAvitoToken(): Pair<Int, String> {
        val clientId = prefs().getString("avito_client_id", "") ?: ""
        val clientSecret = prefs().getString("avito_client_secret", "") ?: ""
        if (clientId.isEmpty() || clientSecret.isEmpty()) return 0 to "нет ключей в настройках"
        val form = "grant_type=client_credentials" +
                "&client_id=" + java.net.URLEncoder.encode(clientId, "UTF-8") +
                "&client_secret=" + java.net.URLEncoder.encode(clientSecret, "UTF-8")
        val (tc, tRes) = avitoHttp("https://api.avito.ru/token", "POST", null, form, formBody = true)
        if (tc in 200..299) return 200 to JSONObject(tRes).getString("access_token")
        return tc to tRes
    }

    private fun fetchAvitoToken2(): Pair<Int, String> {
        val clientId = prefs().getString("avito2_client_id", "") ?: ""
        val clientSecret = prefs().getString("avito2_client_secret", "") ?: ""
        if (clientId.isEmpty() || clientSecret.isEmpty()) return 0 to "нет ключей второго кабинета"
        val form = "grant_type=client_credentials" +
                "&client_id=" + java.net.URLEncoder.encode(clientId, "UTF-8") +
                "&client_secret=" + java.net.URLEncoder.encode(clientSecret, "UTF-8")
        val (tc, tRes) = avitoHttp("https://api.avito.ru/token", "POST", null, form, formBody = true)
        if (tc in 200..299) return 200 to JSONObject(tRes).getString("access_token")
        return tc to tRes
    }

    private fun getAvitoUserId2Sync(token: String): String? {
        val saved = prefs().getString("avito2_user_id", "") ?: ""
        if (saved.isNotEmpty()) return saved
        return try {
            val (pc, pRes) = avitoHttp("https://api.avito.ru/core/v1/accounts/self", "GET", token)
            if (pc in 200..299) {
                val id = JSONObject(pRes).optLong("id", -1)
                if (id > 0) {
                    prefs().edit().putString("avito2_user_id", id.toString()).apply()
                    id.toString()
                } else null
            } else null
        } catch (_: Exception) { null }
    }

    private fun sumStats(root: JSONObject): IntArray {
        var v = 0; var c = 0; var f = 0
        try {
            val items = root.optJSONObject("result")?.optJSONArray("items") ?: root.optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val st = items.getJSONObject(i).optJSONArray("stats") ?: continue
                    for (j in 0 until st.length()) {
                        val d = st.getJSONObject(j)
                        v += d.optInt("uniqViews", d.optInt("views", 0))
                        c += d.optInt("uniqContacts", d.optInt("contacts", 0))
                        f += d.optInt("uniqFavorites", d.optInt("favorites", 0))
                    }
                }
            }
        } catch (_: Exception) {}
        return intArrayOf(v, c, f)
    }

    private fun testAvitoApiAsync() {
        val clientId = etAvitoClientId.text.toString().trim()
        val clientSecret = etAvitoClientSecret.text.toString().trim()
        if (clientId.isEmpty() || clientSecret.isEmpty()) {
            tvAvitoResult.text = "Сначала вставьте Client ID и Client Secret (developers.avito.ru → «Мои приложения») и нажмите «Проверить связь с Авито»."
            return
        }
        prefs().edit().putString("avito_client_id", clientId).putString("avito_client_secret", clientSecret).remove("avito_user_id").apply()
        tvAvitoResult.text = "Проверяю связь с Авито... ⏳"
        Thread {
            val sb = StringBuilder()
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    sb.append("Ключи не приняты (HTTP $tc).\nПроверьте Client ID и Secret, и что приложение создано на developers.avito.ru.\nОтвет сервера: ${tRes.take(180)}")
                } else {
                    val token = tRes
                    sb.append("✅ Ключи приняты — доступ к API есть\n")
                    var userId = -1L
                    try {
                        val (pc, pRes) = avitoHttp("https://api.avito.ru/core/v1/accounts/self", "GET", token)
                        if (pc in 200..299) {
                            val pj = JSONObject(pRes)
                            userId = pj.optLong("id", -1)
                            if (userId > 0) prefs().edit().putString("avito_user_id", userId.toString()).apply()
                            sb.append("✅ Профиль: ${pj.optString("name", "?")} (ID $userId)\n")
                        } else sb.append("— Профиль: HTTP $pc\n")
                    } catch (e: Exception) { sb.append("— Профиль: ${e.message}\n") }

                    val itemIds = mutableListOf<Long>()
                    try {
                        val (ic, iRes) = avitoHttp("https://api.avito.ru/core/v1/items?per_page=100", "GET", token)
                        if (ic in 200..299) {
                            val ij = JSONObject(iRes)
                            val arr = ij.optJSONArray("resources") ?: ij.optJSONArray("items")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val id = o.optLong("id", o.optLong("item_id", -1))
                                    if (id > 0) itemIds.add(id)
                                }
                            }
                            sb.append("✅ Объявления: доступно (видно ${itemIds.size})\n")
                            if (itemIds.isEmpty() && arr != null && arr.length() > 0) {
                                val keys = arr.getJSONObject(0).keys().asSequence().take(8).joinToString(", ")
                                sb.append("   Не нашли id в ответе, ключи первого объявления: $keys\n")
                            }
                        } else sb.append("— Объявления: HTTP $ic\n")
                    } catch (e: Exception) { sb.append("— Объявления: ${e.message}\n") }

                    if (itemIds.isNotEmpty() && userId > 0) {
                        try {
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            val cal = java.util.Calendar.getInstance()
                            val dateTo = sdf.format(cal.time)
                            cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
                            val dateFrom = sdf.format(cal.time)
                            val statsBody = JSONObject()
                                .put("itemIds", JSONArray().put(itemIds[0]))
                                .put("dateFrom", dateFrom)
                                .put("dateTo", dateTo)
                            val (sc, sRes) = avitoHttp("https://api.avito.ru/stats/v1/accounts/$userId/items", "POST", token, statsBody.toString())
                            if (sc in 200..299) {
                                val s = sumStats(JSONObject(sRes))
                                sb.append("✅ Статистика: доступна — за 30 дней: ${s[0]} просм., ${s[2]} избр., ${s[1]} контактов\n")
                            } else sb.append("— Статистика: HTTP $sc${if (sc == 403) " (нет на вашем тарифе)" else ""}\n")
                        } catch (e: Exception) { sb.append("— Статистика: ${e.message}\n") }
                    }

                    if (userId > 0) {
                        try {
                            val (mc, mRes) = avitoHttp("https://api.avito.ru/messenger/v2/accounts/$userId/chats", "GET", token)
                            if (mc in 200..299) {
                                val chats = JSONObject(mRes).optJSONArray("chats") ?: JSONArray()
                                var chatInfo = ""
                                if (chats.length() > 0) {
                                    val c0 = chats.getJSONObject(0)
                                    val title = c0.optJSONObject("context")?.optJSONObject("value")?.optString("title", "") ?: ""
                                    if (title.isNotEmpty()) chatInfo = " (например: «${title.take(40)}»)"
                                }
                                sb.append("✅ Чаты: ДОСТУПНЫ (видно ${chats.length()}$chatInfo) — вкладка «Чаты» готова к работе!\n")
                            } else {
                                val hint = when (mc) {
                                    403 -> " (закрыто на вашем тарифе — в «Товарах» мессенджер только на «Максимальном»)"
                                    404 -> " (маршрут не найден)"
                                    else -> ""
                                }
                                sb.append("— Чаты: HTTP $mc$hint\n")
                            }
                        } catch (e: Exception) { sb.append("— Чаты: ${e.message}\n") }
                    }
                    sb.append("\nПроверка только читает — ничего не меняет.\nПодсказка: 403 = нет на вашем тарифе, 401 = неверные ключи.")
                }
                mainHandler.post { tvAvitoResult.text = sb.toString() }
            } catch (e: Exception) {
                mainHandler.post { tvAvitoResult.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun testAvito2ApiAsync() {
        val clientId = etAvito2ClientId.text.toString().trim()
        val clientSecret = etAvito2ClientSecret.text.toString().trim()
        if (clientId.isEmpty() || clientSecret.isEmpty()) {
            tvAvito2Result.text = "Вставь Client ID и Client Secret второго кабинета (у него своя регистрация приложения на developers.avito.ru) и нажми кнопку снова."
            return
        }
        prefs().edit().putString("avito2_client_id", clientId).putString("avito2_client_secret", clientSecret).remove("avito2_user_id").apply()
        tvAvito2Result.text = "Проверяю кабинет аналитики... ⏳"
        Thread {
            val sb = StringBuilder()
            try {
                val (tc, tRes) = fetchAvitoToken2()
                if (tc != 200) {
                    sb.append("Ключи второго кабинета не приняты (HTTP $tc).\nОтвет сервера: ${tRes.take(180)}")
                } else {
                    val token = tRes
                    sb.append("✅ Ключи второго кабинета приняты\n")
                    var userId = -1L
                    try {
                        val (pc, pRes) = avitoHttp("https://api.avito.ru/core/v1/accounts/self", "GET", token)
                        if (pc in 200..299) {
                            val pj = JSONObject(pRes)
                            userId = pj.optLong("id", -1)
                            if (userId > 0) prefs().edit().putString("avito2_user_id", userId.toString()).apply()
                            sb.append("✅ Кабинет: ${pj.optString("name", "?")} (ID $userId)\n")
                        } else sb.append("— Профиль: HTTP $pc\n")
                    } catch (e: Exception) { sb.append("— Профиль: ${e.message}\n") }

                    val itemIds = mutableListOf<Long>()
                    try {
                        val (ic, iRes) = avitoHttp("https://api.avito.ru/core/v1/items?per_page=100", "GET", token)
                        if (ic in 200..299) {
                            val arr = JSONObject(iRes).optJSONArray("resources") ?: JSONObject(iRes).optJSONArray("items")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val id = o.optLong("id", o.optLong("item_id", -1))
                                    if (id > 0) itemIds.add(id)
                                }
                            }
                            sb.append("✅ Объявления кабинета: видно ${itemIds.size}\n")
                        } else sb.append("— Объявления: HTTP $ic\n")
                    } catch (e: Exception) { sb.append("— Объявления: ${e.message}\n") }

                    if (itemIds.isNotEmpty() && userId > 0) {
                        try {
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            val cal = java.util.Calendar.getInstance()
                            val dateTo = sdf.format(cal.time)
                            cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
                            val dateFrom = sdf.format(cal.time)
                            val idsArr = JSONArray()
                            for (id in itemIds) idsArr.put(id)
                            val body = JSONObject().put("itemIds", idsArr).put("dateFrom", dateFrom).put("dateTo", dateTo)
                            val (sc, sRes) = avitoHttp("https://api.avito.ru/stats/v1/accounts/$userId/items", "POST", token, body.toString())
                            if (sc in 200..299) {
                                val s = sumStats(JSONObject(sRes))
                                sb.append("✅ Статистика кабинета: 30 дней — ${s[0]} просм., ${s[2]} избр., ${s[1]} контактов\n")
                            } else sb.append("— Статистика: HTTP $sc\n")
                        } catch (e: Exception) { sb.append("— Статистика: ${e.message}\n") }
                    }

                    if (userId > 0) {
                        try {
                            val (mc, mRes) = avitoHttp("https://api.avito.ru/messenger/v2/accounts/$userId/chats", "GET", token)
                            if (mc in 200..299) sb.append("✅ Чаты кабинета: видно ${JSONObject(mRes).optJSONArray("chats")?.length() ?: 0}\n")
                            else sb.append("— Чаты: HTTP $mc\n")
                        } catch (e: Exception) { sb.append("— Чаты: ${e.message}\n") }
                    }
                    sb.append("\nЧестно: поисковых запросов и спроса в категориях в официальном API Авито нет — их не покажет ни один кабинет, аналитику импортируем копипастой в разделе «Аналитика спроса».\nОсновные ключи не тронуты — второй кабинет хранится отдельно.")
                }
                mainHandler.post { tvAvito2Result.text = sb.toString() }
            } catch (e: Exception) {
                mainHandler.post { tvAvito2Result.text = "Ошибка сети: ${e.message}" }
            }
        }.start()
    }

    private fun loadAvitoPopularityAsync() {
        tvAvitoStats.text = "Собираю популярность объявлений... ⏳"
        Thread {
            val sb = StringBuilder()
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) {
                    sb.append("Ключи не приняты (HTTP $tc). Нажмите «Проверить связь с Авито» — там подробности.")
                } else {
                    val token = tRes
                    var userId = -1L
                    var pc = -1
                    try {
                        val (c, res) = avitoHttp("https://api.avito.ru/core/v1/accounts/self", "GET", token)
                        pc = c
                        if (c in 200..299) userId = JSONObject(res).optLong("id", -1)
                    } catch (_: Exception) {}
                    if (userId <= 0) {
                        sb.append("Не удалось определить профиль (HTTP $pc).")
                    } else {
                        val (ic, iRes) = avitoHttp("https://api.avito.ru/core/v1/items?per_page=100", "GET", token)
                        if (ic !in 200..299) {
                            sb.append("Не удалось получить объявления (HTTP $ic).")
                        } else {
                            val arr = JSONObject(iRes).optJSONArray("resources") ?: JSONObject(iRes).optJSONArray("items")
                            val titleMap = HashMap<Long, String>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val o = arr.getJSONObject(i)
                                    val id = o.optLong("id", o.optLong("item_id", -1))
                                    if (id > 0 && titleMap.size < 50 && !titleMap.containsKey(id)) {
                                        titleMap[id] = o.optString("title", "").ifEmpty { "Объявление ${titleMap.size + 1}" }
                                    }
                                }
                            }
                            if (titleMap.isEmpty()) {
                                sb.append("Объявления не найдены (или их id не получилось прочитать).")
                            } else {
                                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                val cal = java.util.Calendar.getInstance()
                                val dateTo = sdf.format(cal.time)
                                cal.add(java.util.Calendar.DAY_OF_YEAR, -30)
                                val dateFrom = sdf.format(cal.time)
                                val idsArr = JSONArray()
                                for (id in titleMap.keys) idsArr.put(id)
                                val body = JSONObject()
                                    .put("itemIds", idsArr)
                                    .put("dateFrom", dateFrom)
                                    .put("dateTo", dateTo)
                                val (sc, sRes) = avitoHttp("https://api.avito.ru/stats/v1/accounts/$userId/items", "POST", token, body.toString())
                                if (sc !in 200..299) {
                                    sb.append("Статистика недоступна (HTTP $sc)." + if (sc == 403) " Похоже, её нет на вашем тарифе." else "")
                                } else {
                                    val rows = mutableListOf<Triple<String, Int, Pair<Int, Int>>>()
                                    val root = JSONObject(sRes)
                                    val items = root.optJSONObject("result")?.optJSONArray("items") ?: root.optJSONArray("items")
                                    if (items != null) {
                                        for (i in 0 until items.length()) {
                                            val it2 = items.getJSONObject(i)
                                            val st = it2.optJSONArray("stats")
                                            var v = 0; var c = 0; var f = 0
                                            if (st != null) {
                                                for (j in 0 until st.length()) {
                                                    val d = st.getJSONObject(j)
                                                    v += d.optInt("uniqViews", d.optInt("views", 0))
                                                    c += d.optInt("uniqContacts", d.optInt("contacts", 0))
                                                    f += d.optInt("uniqFavorites", d.optInt("favorites", 0))
                                                }
                                            }
                                            val id = it2.optLong("itemId", -1)
                                            val title = titleMap[id] ?: "Объявление"
                                            rows.add(Triple(title, v, Pair(f, c)))
                                        }
                                    }
                                    if (rows.isEmpty()) {
                                        sb.append("Статистика пришла пустой — напишите мне, что показывает «Проверить связь».")
                                    } else {
                                        rows.sortByDescending { it.second }
                                        sb.append("📈 Популярность за 30 дней:\n")
                                        for ((n, r) in rows.withIndex()) {
                                            sb.append("${n + 1}. «${r.first.take(45)}» — ${r.second} просм., ${r.third.first} избр., ${r.third.second} контактов\n")
                                        }
                                        val top = rows.first()
                                        if (top.second > 0) sb.append("\nСовет: больше всего смотрят «${top.first.take(45)}» — таких размеров/цветов заказывай впрок.")
                                    }
                                }
                            }
                        }
                    }
                }
                mainHandler.post { tvAvitoStats.text = sb.toString().trim() }
            } catch (e: Exception) {
                mainHandler.post { tvAvitoStats.text = "Ошибка: ${e.message}" }
            }
        }.start()
    }

    // ══════════ WB-тема: константы, шрифт, иконки, бейдж ══════════

    private val HEADER_PINK = "#E80DF2"
    private val PAGE_BG = "#0B0B0D"
    private val CARD_BG = "#1C1C1E"
    private val CHIP_BG = "#2A2A2E"
    private val PURPLE_BTN = "#A021F4"
    private val BTN_ORANGE = "#FB6C0F"
    private val BADGE_RED = "#F3004D"
    private val DIVIDER_BG = "#2A2A2E"
    private val TXT_MAIN = "#F1F0F5"
    private val TXT_SEC = "#8E8E93"
    private val VIOLET_TXT = "#C9A6FF"

    private val keepTextColors = hashSetOf(
        Color.WHITE, Color.GRAY, Color.RED,
        Color.parseColor("#CB11AB"), Color.parseColor("#E17055"),
        Color.parseColor("#0984E3"), Color.parseColor("#FF7675"),
        Color.parseColor(VIOLET_TXT), Color.parseColor(TXT_MAIN),
        Color.parseColor("#C7C7D1")
    )

    private fun loadGolosFonts() {
        if (fontsReady) return
        Thread {
            val reg = golosFile(
                "GolosText-Regular.ttf",
                "https://fonts.gstatic.com/s/golostext/v7/q5uXsoe9Lv5t7Meb31EcOR9UdVTNs822plVRRQ5c.ttf"
            )
            val semi = golosFile(
                "GolosText-SemiBold.ttf",
                "https://fonts.gstatic.com/s/golostext/v7/q5uXsoe9Lv5t7Meb31EcOR9UdVTNs822plWPQg5c.ttf"
            )
            if (reg != null && semi != null) {
                try {
                    fontRegular = Typeface.createFromFile(reg)
                    fontSemi = Typeface.createFromFile(semi)
                    fontsReady = true
                    mainHandler.post { normalizePanel() }
                } catch (_: Exception) {}
            }
        }.start()
    }

    private fun golosFile(name: String, url: String): java.io.File? = try {
        val f = java.io.File(filesDir, name)
        if (!f.exists() || f.length() < 1000L) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 20000
            }
            conn.inputStream.use { inp -> f.outputStream().use { inp.copyTo(it) } }
        }
        if (f.length() > 1000L) f else null
    } catch (_: Exception) { null }

    private fun sysDimen(name: String): Int = try {
        val id = resources.getIdentifier(name, "dimen", "android")
        if (id > 0) resources.getDimensionPixelSize(id) else 0
    } catch (_: Exception) { 0 }

    private fun luminanceOf(c: Int): Double =
        (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0

    private fun normalizePanel() {
        if (::panel.isInitialized) normalizeTextColors(panel)
    }

    private fun normalizeTextColors(root: View) {
        if (root is TextView) {
            try {
                val c = root.textColors.defaultColor
                val mapped = when {
                    c == Color.parseColor("#00B894") || c == Color.parseColor("#8D297F") -> Color.parseColor(VIOLET_TXT)
                    c == Color.DKGRAY -> Color.parseColor("#C7C7D1")
                    keepTextColors.contains(c) -> c
                    luminanceOf(c) < 0.45 -> Color.parseColor(TXT_MAIN)
                    else -> c
                }
                if (mapped != c) root.setTextColor(mapped)
                val tf = root.typeface
                if (tf != null && tf.isBold) {
                    (fontSemi ?: fontBold)?.let { root.typeface = it }
                } else {
                    fontRegular?.let { root.typeface = it }
                }
            } catch (_: Exception) {}
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) normalizeTextColors(root.getChildAt(i))
        }
    }

    private fun drawNavIcon(kind: String, active: Boolean): BitmapDrawable {
        val color = if (active) Color.parseColor("#B78CFF") else Color.parseColor("#8E8E93")
        val s = px(26)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = px(2).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }
        fun f(v: Float): Float = v * s / 26f
        val path = Path()
        when (kind) {
            "home" -> {
                path.moveTo(f(3f), f(12f)); path.lineTo(f(13f), f(4f)); path.lineTo(f(23f), f(12f))
                c.drawPath(path, p)
                path.reset()
                path.moveTo(f(6f), f(11f)); path.lineTo(f(6f), f(22f)); path.lineTo(f(20f), f(22f)); path.lineTo(f(20f), f(11f))
                c.drawPath(path, p)
                path.reset()
                path.moveTo(f(11f), f(22f)); path.lineTo(f(11f), f(16f)); path.lineTo(f(15f), f(16f)); path.lineTo(f(15f), f(22f))
                c.drawPath(path, p)
            }
            "chat" -> {
                c.drawRoundRect(f(3f), f(4f), f(23f), f(18f), f(5f), f(5f), p)
                path.reset()
                path.moveTo(f(8f), f(18f)); path.lineTo(f(7f), f(22f)); path.lineTo(f(12f), f(18f))
                c.drawPath(path, p)
                val dotPaint = Paint(p).apply { style = Paint.Style.FILL }
                for (dx in listOf(9f, 13f, 17f)) c.drawCircle(f(dx), f(11f), f(1.2f), dotPaint)
            }
            "orders" -> {
                c.drawRoundRect(f(4f), f(7f), f(22f), f(22f), f(3f), f(3f), p)
                c.drawLine(f(4f), f(12f), f(22f), f(12f), p)
                c.drawLine(f(13f), f(7f), f(13f), f(12f), p)
            }
            "stock" -> {
                c.drawRoundRect(f(4f), f(10f), f(22f), f(13.5f), f(2f), f(2f), p)
                c.drawRoundRect(f(4f), f(16f), f(22f), f(22f), f(3f), f(3f), p)
                c.drawLine(f(10f), f(19f), f(16f), f(19f), p)
            }
            else -> {
                c.drawLine(f(4f), f(7f), f(22f), f(7f), p)
                c.drawLine(f(4f), f(13f), f(22f), f(13f), p)
                c.drawLine(f(4f), f(19f), f(16f), f(19f), p)
            }
        }
        return BitmapDrawable(resources, bmp)
    }

    private fun buildNavItem(key: String, kind: String): FrameLayout {
        val frame = FrameLayout(this)
        val iv = ImageView(this).apply {
            setImageDrawable(drawNavIcon(kind, false))
            layoutParams = FrameLayout.LayoutParams(px(26), px(26), Gravity.CENTER)
        }
        navIconViews[key] = iv
        frame.addView(iv)
        val badge = TextView(this).apply {
            text = "0"
            setTextColor(Color.WHITE)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(BADGE_RED)) }
            minWidth = px(17)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(17), Gravity.TOP or Gravity.END).apply { setMargins(0, 0, px(-2), 0) }
        }
        if (key == "avchats") chatBadge = badge
        frame.addView(badge)
        frame.setPadding(0, px(6), 0, px(6))
        frame.minimumHeight = px(48)
        frame.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        frame.setOnClickListener { showSection(key) }
        return frame
    }

    private fun updateChatBadge(n: Int) {
        lastUnread = n
        updateHomeCards()
        if (!::chatBadge.isInitialized) return
        if (n > 0) {
            chatBadge.text = if (n > 99) "99+" else n.toString()
            chatBadge.visibility = View.VISIBLE
        } else {
            chatBadge.visibility = View.GONE
        }
    }

    private fun refreshUnreadBadgeAsync() {
        Thread {
            try {
                val (tc, tRes) = fetchAvitoToken()
                if (tc != 200) return@Thread
                val token = tRes
                val userId = getAvitoUserIdSync(token) ?: return@Thread
                val (cc, cRes) = avitoHttp(
                    "https://api.avito.ru/messenger/v2/accounts/$userId/chats?unread_only=true&limit=100&chat_types=u2i,u2u",
                    "GET", token
                )
                if (cc !in 200..299) return@Thread
                val chats = JSONObject(cRes).optJSONArray("chats") ?: JSONArray()
                var cnt = 0
                for (i in 0 until chats.length()) {
                    cnt += chats.getJSONObject(i).optJSONObject("counters")?.optInt("unread", 0) ?: 1
                }
                if (cnt == 0) cnt = chats.length()
                val finalCount = cnt
                mainHandler.post { updateChatBadge(finalCount) }
            } catch (_: Exception) {}
        }.start()
    }

    private fun wbSpinnerAdapter(items: List<String>): ArrayAdapter<String> {
        return object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.parseColor(TXT_MAIN))
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Color.parseColor(TXT_MAIN))
                v.setBackgroundColor(Color.parseColor(CARD_BG))
                return v
            }
        }
    }

    private fun px(dpVal: Int): Int = (dpVal * resources.displayMetrics.density).toInt()

    private fun wbSurface(hex: String): String = when (hex.uppercase(Locale.ROOT)) {
        "#FFFFFF" -> CARD_BG
        "#F1F1F5" -> CHIP_BG
        "#F6DCF6" -> "#33203B"
        "#F7E8F7" -> "#2B2233"
        "#FFEAA7" -> "#332B12"
        "#FFF8E1" -> "#2E2710"
        "#FDCB6E" -> "#4A3A12"
        "#FAB1A0" -> "#6B3A34"
        "#00B894" -> PURPLE_BTN
        "#8D297F" -> PURPLE_BTN
        "#BC3D96" -> PURPLE_BTN
        "#B2BEC3" -> "#3A3A44"
        "#E7DFEE" -> DIVIDER_BG
        else -> hex
    }

    private fun roundedBg(hex: String, radiusDp: Int = 12, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(wbSurface(hex)))
            cornerRadius = px(radiusDp).toFloat()
            if (strokeHex != null) setStroke(px(1), Color.parseColor(wbSurface(strokeHex)))
        }
    }

    private fun makeInput(hintText: String, initVal: String, isPass: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText; setText(initVal); setTextColor(Color.parseColor(TXT_MAIN)); setHintTextColor(Color.parseColor("#8A8A94")); background = roundedBg("#FFFFFF", 12, "#E7DFEE"); setPadding(14, 12, 14, 12); textSize = 13f
            minHeight = px(48)
            if (isPass) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 4, 0, 8) }
        }
    }

    private fun makeMultilineInput(hintText: String, lines: Int): EditText {
        return EditText(this).apply {
            hint = hintText; minLines = lines; gravity = Gravity.TOP or Gravity.START; setTextColor(Color.parseColor(TXT_MAIN)); setHintTextColor(Color.parseColor("#8A8A94")); background = roundedBg("#FFFFFF", 12, "#E7DFEE"); setPadding(14, 12, 14, 12); textSize = 13f
            minHeight = px(48)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 4, 0, 8) }
        }
    }

    private fun makeActionBtn(label: String, bgHex: String = BTN_ORANGE, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; textSize = 16f; gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            background = roundedBg(BTN_ORANGE, 16)
            setPadding(16, 0, 16, 0)
            minHeight = px(52)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(52)).apply { setMargins(0, 6, 0, 8) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSmallBtn(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label; setTextColor(Color.parseColor(fgHex)); typeface = Typeface.DEFAULT_BOLD; textSize = 15f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            background = roundedBg(bgHex, 12); setPadding(px(14), px(6), px(14), px(6))
            minHeight = px(48); minWidth = px(44)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(4, 0, 4, 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeStepper(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; textSize = 20f
            gravity = Gravity.CENTER
            background = roundedBg(CHIP_BG, 12)
            layoutParams = LinearLayout.LayoutParams(px(44), px(44)).apply { setMargins(px(4), 0, px(4), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun addFieldWithPaste(label: String, initVal: String, isPass: Boolean = false): EditText {
        val parent = sections["settings"] as? LinearLayout
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(this).apply {
            text = label; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val et = makeInput("", initVal, isPass)
        row.addView(makeSmallBtn("📋 Вставить", "#F1F1F5", "#222222") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            if (clip.isNotEmpty()) et.setText(clip.trim())
        })
        parent?.addView(row); parent?.addView(et)
        return et
    }

    private fun copyToClipboard(txt: String) {
        if (txt.isEmpty()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Avito", txt))
        Toast.makeText(this, "Скопировано! ✅", Toast.LENGTH_SHORT).show()
    }

    private fun handlePickedImage(b64: String) {
        try {
            currentPhotoB64 = b64
            val raw = Base64.decode(b64.substringAfter(","), Base64.DEFAULT)
            val orig = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return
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
                val bgPaint = Paint().apply { color = Color.argb(225, 203, 17, 171) }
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
            if (!isOpen) togglePanel()
        } catch (e: Exception) {
            Toast.makeText(this@OverlayService, "Ошибка фото: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveUniquePhotoToGallery() {
        val bmp = currentBitmap
        if (bmp == null) {
            Toast.makeText(this@OverlayService, "Сначала выберите фото", Toast.LENGTH_SHORT).show()
            return
        }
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
                Toast.makeText(this@OverlayService, "Сохранено в Pictures/AvitoHelper! ✅", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this@OverlayService, "Ошибка сохранения: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun togglePanel() {
        isOpen = !isOpen
        if (isOpen) {
            val txt = ScreenReaderService.grabAvitoChatText()
            if (txt.isNotEmpty()) { etChatInput.setText(txt); autoFillClientFromScreen(txt) }
            panel.visibility = View.VISIBLE
            refreshUnreadBadgeAsync()
        } else {
            panel.visibility = View.GONE
        }
        updateBubbleVisibility()
    }

    private fun openAppUI() {
        if (!::panel.isInitialized) return
        if (!isOpen) {
            isOpen = true
            panel.visibility = View.VISIBLE
            refreshUnreadBadgeAsync()
        }
        showSection(currentSection)
        updateBubbleVisibility()
    }

    private fun openReserveChat() {
        if (!::panel.isInitialized) return
        if (!isOpen) {
            isOpen = true
            panel.visibility = View.VISIBLE
            refreshUnreadBadgeAsync()
        }
        showSection("chat")
        updateBubbleVisibility()
    }

    private fun updateBubbleVisibility() {
        if (!::bubble.isInitialized || !::bubbleParams.isInitialized) return
        val enabled = (prefs().getString("ai_bubble_enabled", "1") ?: "1") != "0"
        val hidden = prefs().getBoolean("ai_bubble_hidden", false)
        val want = enabled && !hidden && !isOpen
        try {
            if (want && bubble.parent == null) {
                wm.addView(bubble, bubbleParams)
            } else if (!want && bubble.parent != null) {
                wm.removeView(bubble)
            }
        } catch (_: Exception) {}
    }

    private fun hideBubbleUntilRestart() {
        prefs().edit().putBoolean("ai_bubble_hidden", true).apply()
        updateBubbleVisibility()
        Toast.makeText(this, "Кнопка «ИИ» скрыта до перезапуска приложения", Toast.LENGTH_SHORT).show()
    }

    private fun snapBubbleToEdge() {
        try {
            val dw = resources.displayMetrics.widthPixels
            val dh = resources.displayMetrics.heightPixels
            val centerX = dw - bubbleParams.x - bubble.width / 2
            bubbleParams.x = if (centerX < dw / 2) dw - bubble.width else 0
            if (bubbleParams.y < 0) bubbleParams.y = 0
            if (bubbleParams.y > dh - bubble.height * 2) bubbleParams.y = dh - bubble.height * 2
            wm.updateViewLayout(bubble, bubbleParams)
        } catch (_: Exception) {}
    }

    private fun startFgNotification() {
        val chId = "avito_v2_ch"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(chId, "Авито Помощник", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = android.app.Notification.Builder(this@OverlayService, chId)
            .setContentTitle("Авито Помощник активен")
            .setContentText("Нажмите на кнопку ИИ поверх Авито")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notif)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        if (::bubble.isInitialized && bubble.parent != null) wm.removeView(bubble)
        if (::panel.isInitialized) wm.removeView(panel)
    }
}
