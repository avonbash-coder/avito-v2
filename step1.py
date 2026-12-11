import os

def w(path, content):
    if os.path.dirname(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(content.lstrip("\n"))

ns_android = "http://schemas" + "." + "android" + "." + "com/apk/res/android"

w(".github/workflows/build.yml", """
name: Build Native APK
on:
  push:
    branches: [ main, master ]
  workflow_dispatch:
jobs:
  build:
    runs-on: ubuntu-22.04
    timeout-minutes: 5
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
      - uses: gradle/actions/setup-gradle@v3
        with:
          gradle-version: '8.2'
          cache-disabled: true
      - run: gradle assembleDebug --no-daemon --no-parallel
      - uses: actions/upload-artifact@v4
        with:
          name: AvitoHelper-v2
          path: app/build/outputs/apk/debug/app-debug.apk
""")

w("settings.gradle", """
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "AvitoHelperV2"
include ':app'
""")

w("build.gradle", """
plugins {
    id 'com.android.application' version '8.1.4' apply false
    id 'org.jetbrains.kotlin.android' version '1.9.10' apply false
}
""")

w("gradle.properties", """
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
org.gradle.parallel=false
kotlin.code.style=official
""")

w("app/build.gradle", """
plugins {
    id 'com.android.application'
    id 'org.jetbrains.kotlin.android'
}
android {
    namespace 'com.lera.avitov2'
    compileSdk 34
    defaultConfig {
        applicationId "com.lera.avitov2"
        minSdk 26
        targetSdk 34
        versionCode 1
        versionName "2.0"
    }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = '17' }
}
dependencies {}
""")

w("app/src/main/AndroidManifest.xml", f"""
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="{ns_android}">
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <application android:allowBackup="true" android:label="Авито Помощник" android:supportsRtl="true" android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <service android:name=".OverlayService" android:enabled="true" android:exported="false" android:foregroundServiceType="specialUse">
            <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Floating AI assistant" />
        </service>
        <service android:name=".ScreenReaderService" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE" android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data android:name="android.accessibilityservice" android:resource="@xml/accessibility_service_config" />
        </service>
    </application>
</manifest>
""")

w("app/src/main/res/xml/accessibility_service_config.xml", f"""
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="{ns_android}"
    android:accessibilityEventTypes="typeWindowContentChanged|typeWindowStateChanged|typeViewScrolled"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagReportViewIds|flagRetrieveInteractiveWindows"
    android:canRetrieveWindowContent="true"
    android:description="@string/acc_desc"
    android:notificationTimeout="150"
    android:packageNames="com.avito.android" />
""")

w("app/src/main/res/values/strings.xml", """
<resources>
    <string name="app_name">Авито Помощник</string>
    <string name="acc_desc">Накапливает и считывает переписку в Авито</string>
</resources>
""")

pkg = "app/src/main/java/com/lera/avitov2"
w(f"{pkg}/ScreenReaderService.kt", """
package com.lera.avitov2

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ScreenReaderService : AccessibilityService() {
    companion object {
        var instance: ScreenReaderService? = null
        val collectedMessages = LinkedHashSet<String>()

        private val stopPhrases = setOf(
            "Купить с доставкой", "Написать сообщение", "Сообщение", "Позвонить",
            "В сети", "Был(а) в сети", "Отправить", "Авито Доставка", "Показать ещё"
        )

        fun clearHistory() { collectedMessages.clear() }

        fun grabAndAccumulate(): String {
            val service = instance ?: return collectedMessages.joinToString("\\n")
            val windows = service.windows
            if (!windows.isNullOrEmpty()) {
                for (w in windows) {
                    val root = w.root ?: continue
                    if (root.packageName?.toString() == "com.avito.android") collectText(root)
                }
            } else {
                service.rootInActiveWindow?.let { collectText(it) }
            }
            return collectedMessages.joinToString("\\n")
        }

        private fun collectText(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val txt = node.text?.toString()?.trim()
            if (!txt.isNullOrEmpty() && txt.length > 2 && !stopPhrases.contains(txt)) {
                if (!txt.matches(Regex("^\\\\d{2}:\\\\d{2}$"))) collectedMessages.add(txt)
            }
            for (i in 0 until node.childCount) collectText(node.getChild(i))
        }
    }

    override fun onServiceConnected() { super.onServiceConnected(); instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == "com.avito.android") grabAndAccumulate()
    }
    override fun onInterrupt() {}
    override fun onDestroy() { super.onDestroy(); instance = null }
}
""")

print("Шаг 1 (чистый каркас и накопитель переписки) готов!")
    