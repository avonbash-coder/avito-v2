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

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#F4F6F9")) }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Авито Помощник v3.0"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2D3436"))
            setPadding(0, 0, 0, 16)
        }

        val desc = TextView(this).apply {
            text = "Настройка для vivo X300 Pro:\n" +
                   "1. Разрешите показ поверх других окон.\n" +
                   "2. В настройках приложения vivo включите 'Всплывающие окна в фоне'.\n" +
                   "3. Включите 'Спец. возможности' для чтения чатов Авито.\n" +
                   "4. Нажмите 'Запустить плавающий виджет'."
            textSize = 14f
            setTextColor(Color.parseColor("#636E72"))
            setPadding(0, 0, 0, 32)
        }

        fun makeBtn(label: String, bgHex: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                setPadding(24, 28, 24, 28)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 20) }
                layoutParams = lp
                setOnClickListener { action() }
            }
        }

        layout.addView(title)
        layout.addView(desc)

        layout.addView(makeBtn("1. Разрешить поверх окон", "#6C5CE7") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this, "Уже разрешено ✅", Toast.LENGTH_SHORT).show()
            }
        })

        layout.addView(makeBtn("2. Настройки разрешений vivo (фон)", "#0984E3") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            startActivity(intent)
        })

        layout.addView(makeBtn("3. Включить чтение чата Авито", "#6C5CE7") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        layout.addView(makeBtn("4. Запустить плавающий виджет 🚀", "#00B894") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала выполните шаг 1!", Toast.LENGTH_LONG).show()
                return@makeBtn
            }
            val i = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
            Toast.makeText(this, "Виджет запущен! Откройте Авито", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        })

        layout.addView(makeBtn("Остановить виджет", "#B2BEC3") {
            stopService(Intent(this, OverlayService::class.java))
            Toast.makeText(this, "Виджет остановлен", Toast.LENGTH_SHORT).show()
        })

        scroll.addView(layout)
        setContentView(scroll)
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
