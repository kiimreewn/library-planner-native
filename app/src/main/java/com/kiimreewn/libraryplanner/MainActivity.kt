package com.kiimreewn.libraryplanner

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val REQ_POST_NOTIFICATIONS = 1001

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationHelper.ensureChannels(this)

        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(WebAppInterface(this), "AndroidBridge")
        webView.loadUrl("file:///android_asset/index.html")

        requestNotificationPermissionIfNeeded()
        AlarmScheduler.rescheduleAll(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(function(){ if (window.closeOpenModals && window.closeOpenModals()) return 'closed'; return 'none'; })();"
                ) { result ->
                    if (result != "\"closed\"") {
                        finish()
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.evaluateJavascript("if (window.onAndroidResume) { window.onAndroidResume(); }", null)
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_POST_NOTIFICATIONS
                )
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFICATIONS && ::webView.isInitialized) {
            webView.evaluateJavascript("if (window.onAndroidResume) { window.onAndroidResume(); }", null)
        }
    }

    inner class WebAppInterface(private val activity: MainActivity) {

        @JavascriptInterface
        fun loadBookings(): String {
            return StorageHelper.loadBookingsJson(activity)
        }

        @JavascriptInterface
        fun saveBookings(json: String) {
            StorageHelper.saveBookingsJson(activity, json)
            AlarmScheduler.rescheduleAll(activity)
        }

        @JavascriptInterface
        fun loadPrefs(): String {
            return StorageHelper.loadPrefsJson(activity)
        }

        @JavascriptInterface
        fun savePrefs(json: String) {
            StorageHelper.savePrefsJson(activity, json)
            AlarmScheduler.rescheduleAll(activity)
        }

        @JavascriptInterface
        fun openLibraryApp(packageName: String): Boolean {
            val pkg = packageName.trim().ifEmpty { StorageHelper.DEFAULT_PACKAGE }
            val launchIntent = activity.packageManager.getLaunchIntentForPackage(pkg)
            return if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activity.runOnUiThread {
                    activity.startActivity(launchIntent)
                }
                true
            } else {
                activity.runOnUiThread {
                    Toast.makeText(
                        activity,
                        "앱($pkg)이 설치되어 있지 않거나 실행할 수 없습니다.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                false
            }
        }

        @JavascriptInterface
        fun requestNotificationPermission() {
            activity.runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        activity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        Toast.makeText(activity, "알림 권한이 이미 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
                    } else {
                        ActivityCompat.requestPermissions(
                            activity,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            REQ_POST_NOTIFICATIONS
                        )
                    }
                } else {
                    Toast.makeText(activity, "알림 권한이 허용되어 있습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openExactAlarmSettings() {
            activity.runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${activity.packageName}")
                        }
                        activity.startActivity(intent)
                    } catch (_: Exception) {
                        openAppDetails()
                    }
                } else {
                    Toast.makeText(activity, "이 기기는 별도 설정 없이 정확한 알람을 지원합니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openBatterySettings() {
            activity.runOnUiThread {
                try {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    activity.startActivity(intent)
                } catch (_: Exception) {
                    openAppDetails()
                }
            }
        }

        private fun openAppDetails() {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
        }

        @JavascriptInterface
        fun getPermissionStatus(): String {
            val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

            val exactGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val am = activity.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.canScheduleExactAlarms()
            } else {
                true
            }

            val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            val batteryUnrestricted = pm.isIgnoringBatteryOptimizations(activity.packageName)

            return JSONObject().apply {
                put("notifications", notifGranted)
                put("exactAlarm", exactGranted)
                put("batteryUnrestricted", batteryUnrestricted)
            }.toString()
        }

        @JavascriptInterface
        fun sendTestNotificationNow() {
            NotificationHelper.showNotification(
                context = activity,
                notificationId = 888001,
                title = "🚨 현장 인증 마감 10분 전! (즉시 테스트)",
                body = "3F 그룹스터디룸 3A01 현장 인증을 완료해 주세요.",
                isUrgent = true,
                includeLibraryAppAction = true
            )
        }

        @JavascriptInterface
        fun scheduleTestNotification5s() {
            AlarmScheduler.scheduleTestAlarmIn5Seconds(activity)
        }
    }
}
