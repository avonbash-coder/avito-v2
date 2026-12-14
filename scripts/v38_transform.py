#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
v3.8: превращает «плавающий слой» v3.7.1 в настоящее приложение.

Вход : app/src/main/java/com/lera/avitov2/OverlayService.kt  (v3.7.1, весь UI в сервисе)
Выход: AppCore.kt        — ядро интерфейса в обычном окне Activity (весь экран)
       MainActivity.kt   — тонкий запускатель (иконка всегда открывает приложение)
       OverlayService.kt — сервис только с опциональной кнопкой-пузырём «ИИ»

Скрипт идемпотентный: если AppCore.kt уже есть — молча выходит с 0.
Каждая замена проверяется по числу вхождений; при несовпадении — ненулевой код выхода.
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PKG = os.path.join(ROOT, "app", "src", "main", "java", "com", "lera", "avitov2")
SRC = os.path.join(PKG, "OverlayService.kt")
APPCORE = os.path.join(PKG, "AppCore.kt")
MAIN = os.path.join(PKG, "MainActivity.kt")
OV = os.path.join(PKG, "OverlayService.kt")


def log(m):
    print("V38: " + m, flush=True)


def die(m):
    log("ОШИБКА: " + m)
    sys.exit(1)


if os.path.exists(APPCORE):
    log("AppCore.kt уже существует — v3.8 применена ранее, пропускаю.")
    sys.exit(0)

if not os.path.exists(SRC):
    die("не найден исходник OverlayService.kt")

src = open(SRC, encoding="utf-8").read()


def rep(s, tag, old, new, expect=1):
    c = s.count(old)
    if c != expect:
        die("якорь «%s» найден %d раз (ожидалось %d)" % (tag, c, expect))
    log("патч %-22s ok" % tag)
    return s.replace(old, new)


# ══════════════ 1. Импорты ══════════════
src = rep(src, "import Service",
          "import android.app.Service\n",
          "import android.app.Activity\nimport android.net.Uri\nimport android.provider.Settings\n")
src = rep(src, "import NotificationChannel",
          "import android.app.NotificationChannel\n", "")
src = rep(src, "import NotificationManager",
          "import android.app.NotificationManager\n", "")
src = rep(src, "import PixelFormat",
          "import android.graphics.PixelFormat\n", "")
src = rep(src, "import Bundle",
          "import android.os.Build\n",
          "import android.os.Build\nimport android.os.Bundle\n")
src = rep(src, "import IBinder",
          "import android.os.IBinder\n", "")
src = rep(src, "import MotionEvent",
          "import android.view.MotionEvent\n", "")
src = rep(src, "import WindowManager",
          "import android.view.WindowManager\n", "")

# ══════════════ 2. Класс и companion ══════════════
src = rep(src, "class decl",
          "class OverlayService : Service() {",
          "open class AppCore : Activity() {")
src = rep(src, "companion instance",
          "        var instance: OverlayService? = null",
          "        var instance: AppCore? = null")

# ══════════════ 3. Поля окна: без WindowManager/пузыря ══════════════
src = rep(src, "fields window",
"""    // ══════════ Окно, панель, вкладки ══════════
    private lateinit var wm: WindowManager
    private lateinit var bubble: TextView
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private var isOpen = false""",
"""    // ══════════ Окно (Activity), панель, вкладки ══════════
    private lateinit var panel: LinearLayout""")

# ══════════ 4. Раздельные состояния двух вкладок чатов ══════════
src = rep(src, "chat state fields",
"""    private var avCurrentChatId: String? = null
    private var avCurrentChatTitle = ""
    private var avLastTranscript = \"\"""",
"""    private var avCurrentChatId: String? = null
    private var avCurrentChatTitle = ""
    private var rvCurrentChatId: String? = null
    private var rvCurrentChatTitle = ""
    private var avLastTranscript = \"\"""")

src = rep(src, "open chat state",
"""        val wasReserve = reserveMode
        avCurrentChatId = chatId
        avCurrentChatTitle = title
        titleTv.text = title""",
"""        val wasReserve = reserveMode
        if (wasReserve) { rvCurrentChatId = chatId; rvCurrentChatTitle = title } else { avCurrentChatId = chatId; avCurrentChatTitle = title }
        titleTv.text = title""")

src = rep(src, "reserve send guard",
"""            if (avCurrentChatId == null) { tvReserveSendStatus.text = "Сначала выбери чат из списка."; return@makeActionBtn }""",
"""            if (rvCurrentChatId == null) { tvReserveSendStatus.text = "Сначала выбери чат из списка."; return@makeActionBtn }""")

src = rep(src, "send chat id",
"""        val stv = if (reserveMode) tvReserveSendStatus else tvAvSendStatus
        val chatId = avCurrentChatId""",
"""        val stv = if (reserveMode) tvReserveSendStatus else tvAvSendStatus
        val chatId = if (reserveMode) rvCurrentChatId else avCurrentChatId""")

src = rep(src, "send reopen title",
"""                        openAvChatAsync(chatId, avCurrentChatTitle, keepStatus = true)""",
"""                        openAvChatAsync(chatId, if (reserveMode) rvCurrentChatTitle else avCurrentChatTitle, keepStatus = true)""")

# ══════════ 5. onCreate → настоящий onCreate Activity ══════════
START = '    @SuppressLint("ClickableViewAccessibility")\n    override fun onCreate() {'
END = '        loadAllDataAsync()\n    }'
i = src.find(START)
if i < 0:
    die("не найдено начало onCreate")
j = src.find(END, i)
if j < 0:
    die("не найден конец onCreate")
NEW_ONCREATE = '''    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        buildPanelUI()
        panel.visibility = View.VISIBLE
        setContentView(panel)
        try {
            window.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        } catch (_: Exception) {}
        hideSystemBars()
        loadAllDataAsync()
        // v3.8.1: разовый сброс унаследованного от v3.7.1 включенного пузыря
        if (!prefs().getBoolean("v38_bubble_reset", false)) {
            prefs().edit().putBoolean("v38_bubble_reset", true).putString("ai_bubble_enabled", "0").apply()
        }
        if ((prefs().getString("ai_bubble_enabled", "0") ?: "0") == "1" && canDrawOverlays()) {
            try { OverlayService.startBubble(this, true) } catch (_: Exception) {}
        }
        val openSection = intent?.getStringExtra("OPEN_SECTION")
        if (openSection != null) showSection(openSection)
    }
'''
src = src[:i] + NEW_ONCREATE + src[j + len(END):]
log("патч %-22s ok" % "onCreate")

# onStartCommand и onBind больше не нужны
src = rep(src, "onStartCommand",
'''    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("OPEN_APP", false) == true) {
            mainHandler.post { openAppUI() }
        }
        return START_STICKY
    }

''', "")
src = rep(src, "onBind",
'''    override fun onBind(intent: Intent?): IBinder? = null

''', "")

# ══════════ 6. Закрытие окна вместо togglePanel ══════════
src = rep(src, "close btn",
          "            setOnClickListener { togglePanel() }",
          "            setOnClickListener { closeApp() }")

src = rep(src, "copy+minimize",
'''        box.addView(makeActionBtn("📋 Скопировать ответ и свернуть") {
            copyToClipboard(etAiOutput.text.toString())
            togglePanel()
        })''',
'''        box.addView(makeActionBtn("📋 Скопировать ответ и свернуть") {
            copyToClipboard(etAiOutput.text.toString())
            closeApp()
        })''')

src = rep(src, "insert reply minimize",
'''        if (ok) {
            togglePanel()
            Toast.makeText(this, "Ответ вставлен в чат — проверьте и нажмите «Отправить» ✅", Toast.LENGTH_LONG).show()''',
'''        if (ok) {
            Toast.makeText(this, "Ответ вставлен в чат — проверьте и нажмите «Отправить» ✅", Toast.LENGTH_LONG).show()''')

# ══════════ 7. Фото: выбор прямо из окна (без трамплина) ══════════
src = rep(src, "photo picker",
'''        box.addView(makeActionBtn("📂 Выбрать фото из галереи", "#CB11AB") {
            startActivity(Intent(this@OverlayService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("PICK_IMAGE", true)
            })
        })''',
'''        box.addView(makeActionBtn("📂 Выбрать фото из галереи", "#CB11AB") {
            try {
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }, 1001)
            } catch (e: Exception) {
                Toast.makeText(this@AppCore, "Галерея недоступна: ${e.message}", Toast.LENGTH_LONG).show()
            }
        })''')

src = rep(src, "picked image tail",
'''            currentBitmap = result
            ivPhotoPreview.setImageBitmap(result)
            if (!isOpen) togglePanel()''',
'''            currentBitmap = result
            ivPhotoPreview.setImageBitmap(result)''')

# ══════════ 8. Карточка разрешений в «Настройках» ══════════
src = rep(src, "fields perm status",
'''    private lateinit var etAvito2ClientSecret: EditText
    private lateinit var tvAvito2Result: TextView''',
'''    private lateinit var etAvito2ClientSecret: EditText
    private lateinit var tvAvito2Result: TextView
    private lateinit var tvOverlayPermStatus: TextView
    private lateinit var tvAccPermStatus: TextView''')

src = rep(src, "settings perm card",
'''        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections["settings"] = box
''',
'''        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections["settings"] = box
        box.addView(TextView(this).apply { text = "🔐 Разрешения и доступы:"; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, 6) })
        val permCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#FFFFFF", 14)
            setPadding(14, 12, 14, 12)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 10) }
        }
        val rowOv = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        rowOv.addView(TextView(this).apply {
            text = "Показ поверх других окон"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tvOverlayPermStatus = TextView(this).apply { textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        rowOv.addView(tvOverlayPermStatus)
        permCard.addView(rowOv)
        permCard.addView(TextView(this).apply {
            text = "Нужно только для круглой кнопки «ИИ» поверх экрана. Без неё приложение работает как обычное."
            textSize = 11f; setTextColor(Color.GRAY); setPadding(0, 2, 0, 6)
        })
        permCard.addView(makeSmallBtn("Разрешить поверх окон", "#CB11AB", "#FFFFFF") {
            if (!canDrawOverlays()) askOverlayPermission() else Toast.makeText(this@AppCore, "Уже разрешено ✅", Toast.LENGTH_SHORT).show()
        })
        val rowAcc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 10, 0, 0) }
        rowAcc.addView(TextView(this).apply {
            text = "Спец. возможности (Авито)"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tvAccPermStatus = TextView(this).apply { textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        rowAcc.addView(tvAccPermStatus)
        permCard.addView(rowAcc)
        permCard.addView(TextView(this).apply {
            text = "Нужно для запасного способа «Считать чат» и «Вставить ответ в чат Авито»."
            textSize = 11f; setTextColor(Color.GRAY); setPadding(0, 2, 0, 6)
        })
        permCard.addView(makeSmallBtn("Открыть спец. возможности", "#CB11AB", "#FFFFFF") { askAccessibilityPermission() })
        permCard.addView(makeSmallBtn("Настройки vivo (фон, автозапуск)", "#0984E3", "#FFFFFF") {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
        })
        box.addView(permCard)
''')

# статус разрешений обновляется при открытии «Настроек»
src = rep(src, "settings refresh",
'''        if (key == "avchats") refreshUnreadBadgeAsync()
    }''',
'''        if (key == "avchats") refreshUnreadBadgeAsync()
        if (key == "settings") refreshPermissionsCard()
    }''')

# ══════════ 9. Кнопка-пузырь — добровольная опция ══════════
src = rep(src, "menu switch bubble",
'''        row.addView(Switch(this).apply {
            isChecked = (prefs().getString("ai_bubble_enabled", "1") ?: "1") != "0"
            setOnClickListener {
                prefs().edit().putString("ai_bubble_enabled", if (isChecked) "1" else "0").apply()
                updateBubbleVisibility()
                Toast.makeText(this@OverlayService, if (isChecked) "Запасная кнопка включена" else "Запасная кнопка выключена", Toast.LENGTH_SHORT).show()
            }
        })''',
'''        row.addView(Switch(this).apply {
            isChecked = (prefs().getString("ai_bubble_enabled", "0") ?: "0") == "1"
            setOnClickListener {
                prefs().edit().putString("ai_bubble_enabled", if (isChecked) "1" else "0").apply()
                if (isChecked) {
                    if (!canDrawOverlays()) {
                        Toast.makeText(this@AppCore, "Разрешите «поверх других окон» — открываю настройку", Toast.LENGTH_LONG).show()
                        askOverlayPermission()
                    }
                    OverlayService.startBubble(this@AppCore, true)
                    Toast.makeText(this@AppCore, "Запасная кнопка включена", Toast.LENGTH_SHORT).show()
                } else {
                    OverlayService.startBubble(this@AppCore, false)
                    Toast.makeText(this@AppCore, "Запасная кнопка выключена", Toast.LENGTH_SHORT).show()
                }
            }
        })''')

# ══════════ 10. Версии и «О приложении» ══════════
src = rep(src, "ver about",
          r'''        card.addView(TextView(this).apply { text = "Авито Помощник ИИ — v3.7"; typeface = Typeface.DEFAULT_BOLD; textSize = 16f })''',
          r'''        card.addView(TextView(this).apply { text = "Авито Помощник ИИ — v3.8"; typeface = Typeface.DEFAULT_BOLD; textSize = 16f })''')

src = rep(src, "about changelog",
          r'''            text = "Что нового в v3.7:\n• Широкие кнопки в стиле WB — крупные оранжевые действия и удобные «+/−»\n• Активная вкладка внизу подсвечивается сиреневым\n• Верхний бар с поиском по чатам, заказам и складу\n• Обычное приложение: открывается сразу по иконке\n• Резервный чат ИИ и запасная круглая кнопка «ИИ»\n• Разделы Главная, Заказы и Склад с живыми данными"''',
          r'''            text = "Что нового в v3.8:\n• Настоящее окно приложения на весь экран — без рамок и скруглений плавающего слоя\n• Кнопка «Все приложения» сжимает его в карточку, как у других приложений\n• Первый запуск — сразу «Главная», без экрана разрешений\n• Разрешения переехали в «Настройки» и запрашиваются при включении функции\n• Строки чатов как в Авито: аватарка, имя, бейдж непрочитанных\n• Живые чаты и Резервный чат ИИ — раздельные состояния"''')

src = rep(src, "menu about label",
          '''        addMenuRow(box, "ℹ️", "О приложении (v3.7)", "Что умеет помощник", "about")''',
          '''        addMenuRow(box, "ℹ️", "О приложении (v3.8)", "Что умеет помощник", "about")''')

src = rep(src, "menu footer",
          '''            text = "Авито Помощник v3.7 — тёмная тема в стиле WB"; textSize = 11f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 14, 0, 0)''',
          '''            text = "Авито Помощник v3.8 — настоящее окно на весь экран"; textSize = 11f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, 14, 0, 0)''')

# ══════════ 11. Строки чатов «как в Авито» (раньше — build-time патч, теперь в коде) ══════════
src = rep(src, "avito bubbles",
r'''            val isMine = dir == "out"
            msgsBox.addView(TextView(this).apply {
                text = (if (isMine) "🛍 " else "🙋 ") + time + "\n" + msgText
                textSize = 13f
                setPadding(14, 10, 14, 10)
                background = roundedBg(if (isMine) "#F6DCF6" else "#FFFFFF", 12)
                setTextIsSelectable(true)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 2, 0, 2) }
            })''',
r'''            val isMine = dir == "out"
            val bubRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (isMine) Gravity.END else Gravity.START
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, px(6)) }
            }
            val bubCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(if (isMine) "#00AAFF" else "#2A2A2E", 18)
                setPadding(px(14), px(10), px(14), px(8))
            }
            // AVITO_CHAT_STYLE_V38
            bubCol.addView(TextView(this).apply {
                text = msgText
                textSize = 15f
                setTextColor(Color.parseColor(TXT_MAIN))
                maxWidth = (resources.displayMetrics.widthPixels * 0.8).toInt()
                setTextIsSelectable(true)
            })
            bubCol.addView(TextView(this).apply {
                text = time
                textSize = 10f
                setTextColor(Color.parseColor(TXT_SEC))
                gravity = if (isMine) Gravity.END else Gravity.START
                setPadding(0, px(2), 0, 0)
            })
            bubRow.addView(bubCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(if (isMine) px(60) else px(8), 0, if (isMine) px(8) else px(60), 0)
            })
            msgsBox.addView(bubRow)''')

src = rep(src, "avito chatlist",
r'''            shownCount++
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
        }''',
r'''            shownCount++
            val avName = if (clientName.isNotEmpty()) clientName else displayTitle
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, px(10), 0, px(10))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener { openAvChatAsync(chatId, displayTitle) }
            }
            card.addView(TextView(this).apply {
                text = avName.take(1).uppercase(Locale.ROOT)
                setTextColor(Color.WHITE); textSize = 16f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                background = roundedBg("#8D297F", 23)
                layoutParams = LinearLayout.LayoutParams(px(46), px(46))
            })
            val avCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(12), 0, 0, 0) }
            val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            nameRow.addView(TextView(this).apply {
                text = avName; typeface = Typeface.DEFAULT_BOLD; textSize = 15f
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (unread > 0) nameRow.addView(TextView(this).apply {
                text = unread.toString(); typeface = Typeface.DEFAULT_BOLD; textSize = 11f; gravity = Gravity.CENTER
                background = roundedBg("#F3004D", 10); setTextColor(Color.WHITE); setPadding(px(7), 1, px(7), 1)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(px(8), 0, 0, 0) }
            })
            nameRow.addView(TextView(this).apply {
                text = lmTime; textSize = 11f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(px(8), 0, 0, 0)
            })
            avCol.addView(nameRow)
            if (title.isNotEmpty() && title != avName) avCol.addView(TextView(this).apply {
                text = title; textSize = 11.5f; setTextColor(Color.parseColor(TXT_SEC)); setPadding(0, px(1), 0, 0)
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            })
            avCol.addView(TextView(this).apply {
                text = (if (lmDir == "out") "Вы: " else "") + lmText.take(80)
                textSize = 13f; setTextColor(Color.parseColor(TXT_MAIN)); setPadding(0, px(2), 0, 0)
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            })
            card.addView(avCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            listView.addView(card)
            listView.addView(View(this).apply {
                setBackgroundColor(Color.parseColor(DIVIDER_BG))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(1))
            })
        }''')

# ══════════ 12. Хвост класса: сервисные методы → оконные ══════════
TAIL_MARK = "    private fun togglePanel() {"
i = src.find(TAIL_MARK)
if i < 0:
    die("не найден хвост класса (togglePanel)")
NEW_TAIL = '''    // ══════════ v3.8: настоящее окно — закрытие, намерения, разрешения ══════════

    private fun closeApp() {
        moveTaskToBack(true)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        val openSection = intent?.getStringExtra("OPEN_SECTION")
        if (openSection != null) showSection(openSection)
        refreshPermissionsCard()
    }

    // v3.8.1: настоящий полный экран — прячем статус-бар и панель навигации.
    // Свайп от края экрана показывает полосы временно (transient).
    private fun hideSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.apply {
                    hide(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
                    systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                window.decorView.systemUiVisibility = (
                    android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                        or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
            }
            window.statusBarColor = android.graphics.Color.TRANSPARENT
        } catch (_: Exception) {}
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionsCard()
        hideSystemBars()
        // v3.8.1: если кнопке «ИИ» только что выдали «поверх окон» — поднимаем сервис
        if (OverlayService.instance == null &&
            (prefs().getString("ai_bubble_enabled", "0") ?: "0") == "1" && canDrawOverlays()
        ) {
            try { OverlayService.startBubble(this, true) } catch (_: Exception) {}
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001) {
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                try {
                    val bytes = contentResolver.openInputStream(data.data!!)?.use { it.readBytes() }
                    if (bytes != null) {
                        handlePickedImage(Base64.encodeToString(bytes, Base64.DEFAULT))
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Ошибка чтения фото: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(this)

    fun askOverlayPermission() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Exception) {}
    }

    fun isAccessibilityOn(): Boolean {
        return try {
            val svc = ScreenReaderService::class.java.name
            val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            enabled.split(":").map { it.trim() }.any { it.endsWith(svc) }
        } catch (_: Exception) { false }
    }

    fun askAccessibilityPermission() {
        try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
    }

    private fun refreshPermissionsCard() {
        if (::tvOverlayPermStatus.isInitialized) {
            tvOverlayPermStatus.text = if (canDrawOverlays()) "✅ Разрешено" else "❌ Не разрешено"
            tvOverlayPermStatus.setTextColor(Color.parseColor(if (canDrawOverlays()) "#00B894" else "#E17055"))
        }
        if (::tvAccPermStatus.isInitialized) {
            tvAccPermStatus.text = if (isAccessibilityOn()) "✅ Включено" else "❌ Выключено"
            tvAccPermStatus.setTextColor(Color.parseColor(if (isAccessibilityOn()) "#00B894" else "#E17055"))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }
}
'''
src = src[:i] + NEW_TAIL
log("патч %-22s ok" % "tail (окно+разрешения)")

# ══════════ 13. Ссылки на контекст сервиса → контекст окна ══════════
n = src.count("this@OverlayService")
if n < 10:
    die("слишком мало ссылок this@OverlayService (%d) — что-то не так" % n)
src = src.replace("this@OverlayService", "this@AppCore")
log("патч %-22s ok (%d вхождений)" % ("this@AppCore", n))

for bad in ["togglePanel", "updateBubbleVisibility", "openAppUI", "openReserveChat", "hideBubbleUntilRestart", "snapBubbleToEdge", "startFgNotification", "isOpen", "bubbleParams", "onStartCommand", "IBinder"]:
    if bad in src:
        die("в AppCore.kt остался сервисный символ: %s" % bad)

# ══════════ 14. Запись результатов ══════════
MAINACT = '''package com.lera.avitov2

/**
 * v3.8: настоящий запуск приложения.
 * Вся логика и интерфейс живут в AppCore.kt — этот класс только точка входа.
 * Иконка на рабочем столе всегда открывает приложение (исправление «приложение пропало»).
 */
class MainActivity : AppCore()
'''

OVERLAY = '''package com.lera.avitov2

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

/**
 * v3.8.1: сервис — только опциональная круглая кнопка «ИИ» поверх экрана.
 * По умолчанию выключена: унаследованное от v3.7.1 включение сбрасывается
 * один раз (v38_bubble_reset). Сервис живёт только пока кнопка включена
 * (START_NOT_STICKY, без автоперезапуска после убийства процесса).
 */
class OverlayService : Service() {

    companion object {
        var instance: OverlayService? = null

        fun startBubble(context: Context, show: Boolean) {
            val i = Intent(context, OverlayService::class.java)
                .putExtra("SHOW_BUBBLE", show)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var bubble: TextView
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun prefs() = getSharedPreferences("avito_v2_prefs", Context.MODE_PRIVATE)

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        instance = this
        // v3.8.1: разовый сброс унаследованного от v3.7.1 включенного пузыря
        if (!prefs().getBoolean("v38_bubble_reset", false)) {
            prefs().edit().putBoolean("v38_bubble_reset", true).putString("ai_bubble_enabled", "0").apply()
        }
        // «скрыта до перезапуска» — снимаем скрытие при новом запуске сервиса
        prefs().edit().putBoolean("ai_bubble_hidden", false).apply()
        startFgNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildBubble()
        mainHandler.post { updateBubbleVisibility() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.hasExtra("SHOW_BUBBLE") == true) {
            prefs().edit().putString("ai_bubble_enabled", if (intent.getBooleanExtra("SHOW_BUBBLE", false)) "1" else "0").apply()
        }
        updateBubbleVisibility()
        // v3.8.1: сервис кнопки не должен сам возрождаться после убийства
        // процесса — раньше START_STICKY возвращал кнопку без запуска приложения
        if (!bubbleEnabled() || !canDraw()) stopSelf()
        return START_NOT_STICKY
    }

    private fun buildBubble() {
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
                    try { wm.updateViewLayout(bubble, bubbleParams) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val held = System.currentTimeMillis() - downAt
                    when {
                        held > 600 && !moved -> hideBubbleUntilRestart()
                        !moved -> openApp()
                        else -> snapBubbleToEdge()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun bubbleEnabled(): Boolean = (prefs().getString("ai_bubble_enabled", "0") ?: "0") == "1"

    private fun canDraw(): Boolean = Settings.canDrawOverlays(this)

    private fun updateBubbleVisibility() {
        if (!::bubble.isInitialized || !::bubbleParams.isInitialized) return
        val want = bubbleEnabled() && canDraw() && !prefs().getBoolean("ai_bubble_hidden", false)
        try {
            if (want && bubble.parent == null) {
                wm.addView(bubble, bubbleParams)
            } else if (!want && bubble.parent != null) {
                wm.removeView(bubble)
            }
        } catch (_: Exception) {}
    }

    private fun openApp() {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("OPEN_SECTION", "chat")
        startActivity(i)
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
            try { wm.updateViewLayout(bubble, bubbleParams) } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    private fun startFgNotification() {
        val chId = "avito_v2_ch"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(chId, "Авито Помощник", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = android.app.Notification.Builder(this, chId)
            .setContentTitle("Авито Помощник активен")
            .setContentText("Нажмите на кнопку ИИ поверх Авито")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notif)
    }

    private fun px(dpVal: Int): Int = (dpVal * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        try {
            if (::bubble.isInitialized && bubble.parent != null) wm.removeView(bubble)
        } catch (_: Exception) {}
    }
}
'''

with open(APPCORE, "w", encoding="utf-8", newline="\n") as f:
    f.write(src)
with open(MAIN, "w", encoding="utf-8", newline="\n") as f:
    f.write(MAINACT)
with open(OV, "w", encoding="utf-8", newline="\n") as f:
    f.write(OVERLAY)

log("AppCore.kt: %d байт, %d строк" % (len(src.encode()), src.count(chr(10)) + 1))
log("MainActivity.kt: тонкий запускатель")
log("OverlayService.kt: только пузырь")
log("v3.8 применена успешно.")
sys.exit(0)
