package com.lera.avitov2

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private fun canOpen(): Boolean = Settings.canDrawOverlays(this)

    private fun openApp() {
        val i = Intent(this, OverlayService::class.java).putExtra("OPEN_APP", true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.getBooleanExtra("PICK_IMAGE", false) == true) {
            val pickIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(Intent.createChooser(pickIntent, "Выберите фото расцветок"), 1001)
            return
        }

        if (canOpen()) {
            openApp()
            return
        }

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0B0B0D")) }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 72, 48, 48)
        }

        layout.addView(TextView(this).apply {
            text = "Авито Помощник ИИ"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 10)
        })
        layout.addView(TextView(this).apply {
            text = "Приложение открывается сразу по иконке. Для этого один раз разрешите доступ — шаги ниже."
            textSize = 14f
            setTextColor(Color.parseColor("#8E8E93"))
            setPadding(0, 0, 0, 28)
        })

        fun makeBtn(label: String, bgHex: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                setPadding(24, 28, 24, 28)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 20) }
                setOnClickListener { action() }
            }
        }

        fun stepTv(n: Int, txt: String, done: Boolean): TextView = TextView(this).apply {
            text = (if (done) "✅ " else "$n. ") + txt
            textSize = 14.5f
            setTextColor(if (done) Color.parseColor("#00B894") else Color.WHITE)
            setPadding(0, 0, 0, 20)
        }

        layout.addView(stepTv(1, "Показ поверх других окон", canOpen()))
        layout.addView(makeBtn("1. Разрешить поверх окон", "#6C5CE7") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this, "Уже разрешено ✅", Toast.LENGTH_SHORT).show()
            }
        })
        layout.addView(makeBtn("2. Настройки vivo — фон и автозапуск", "#0984E3") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        layout.addView(makeBtn("3. Спец. возможности — чтение чатов Авито", "#6C5CE7") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        layout.addView(makeBtn("🚀 Открыть приложение", "#00B894") {
            if (canOpen()) openApp()
            else Toast.makeText(this, "Сначала шаг 1 — «Разрешить поверх окон»", Toast.LENGTH_LONG).show()
        })
        layout.addView(TextView(this).apply {
            text = "Подсказка: круглую кнопку «ИИ» можно включить или убрать в разделе «Меню». Приложение всегда открывается по иконке."
            textSize = 12f
            setTextColor(Color.parseColor("#8E8E93"))
            setPadding(0, 16, 0, 0)
        })

        scroll.addView(layout)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (intent?.getBooleanExtra("PICK_IMAGE", false) != true && canOpen()) openApp()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001) {
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                try {
                    val bytes = contentResolver.openInputStream(data.data!!)?.use { it.readBytes() }
                    if (bytes != null) {
                        OverlayService.onImagePickedFromGallery(Base64.encodeToString(bytes, Base64.DEFAULT))
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Ошибка чтения фото: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            finish()
        }
    }
}
