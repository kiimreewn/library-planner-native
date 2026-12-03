package com.kiimreewn.libraryplanner

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val REQ_POST_NOTIFICATIONS = 1001
    private val LIBRARY_WEB_URL = "https://uml.yonsei.ac.kr/relation/seat"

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

    @SuppressLint("SetJavaScriptEnabled")
    fun openWebSyncDialog() {
        val dialog = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.WHITE)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#7469B6"))
            setPadding(28, 22, 28, 22)
        }

        val titleView = TextView(this).apply {
            text = "도서관 웹 예약 조회 (1회성)"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = Button(this).apply {
            text = "닫기"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#5e539e"))
            setPadding(24, 8, 24, 8)
            setOnClickListener { dialog.dismiss() }
        }

        topBar.addView(titleView)
        topBar.addView(closeBtn)

        val guideBanner = TextView(this).apply {
            text = "로그인 후 [좌석배정 / 시설예약 내역]을 눌러 시설예약 상세정보를 띄운 뒤 아래 버튼을 누르세요."
            setTextColor(Color.parseColor("#2D2440"))
            setBackgroundColor(Color.parseColor("#FFE6E6"))
            textSize = 12.5f
            setPadding(28, 20, 28, 20)
        }

        val syncWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.setSupportMultipleWindows(true)
            settings.javaScriptCanOpenWindowsAutomatically = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean {
                    return false
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean {
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    val tempWebView = WebView(this@MainActivity).apply {
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                v: WebView?,
                                req: android.webkit.WebResourceRequest?
                            ): Boolean {
                                val targetUrl = req?.url?.toString()
                                if (!targetUrl.isNullOrEmpty()) {
                                    view?.loadUrl(targetUrl)
                                }
                                return true
                            }
                        }
                    }
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }
            }
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(syncWebView, true)
        syncWebView.loadUrl(LIBRARY_WEB_URL)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#FFF8F9"))
            setPadding(24, 18, 24, 24)
        }

        val fetchBtn = Button(this).apply {
            text = "✓ 현재 화면에서 예약 내역 1회 가져오기"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#7469B6"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(24, 28, 24, 28)
            setOnClickListener {
                extractFromSyncWebView(syncWebView) { count, addedOrUpdated ->
                    if (count == 0) {
                        Toast.makeText(
                            this@MainActivity,
                            "시설예약내역(시설물명·사용날짜)을 찾지 못했습니다. 예약현황 탭을 연 뒤 다시 눌러주세요.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        CookieManager.getInstance().flush()
                        webView.evaluateJavascript("if (window.onAndroidResume) { window.onAndroidResume(); }", null)
                        Toast.makeText(
                            this@MainActivity,
                            "총 ${count}건 조회 완료 (${addedOrUpdated}건 새로 반영·갱신됨)",
                            Toast.LENGTH_SHORT
                        ).show()
                        dialog.dismiss()
                    }
                }
            }
        }

        bottomBar.addView(fetchBtn)

        root.addView(topBar)
        root.addView(guideBanner)
        root.addView(syncWebView)
        root.addView(bottomBar)

        dialog.setContentView(root)
        dialog.setOnDismissListener {
            syncWebView.destroy()
        }
        dialog.show()
    }

    private fun extractFromSyncWebView(targetWebView: WebView, onDone: (Int, Int) -> Unit) {
        val js = "(function(){var texts=[];function collect(doc){if(!doc||!doc.body)return;var t=doc.body.innerText||doc.body.textContent||'';if(t)texts.push(t);var frames=doc.querySelectorAll('iframe,frame');for(var i=0;i<frames.length;i++){try{collect(frames[i].contentDocument||frames[i].contentWindow.document);}catch(e){}}}collect(document);return texts.join('\\n');})();"

        targetWebView.evaluateJavascript(js) { rawResult ->
            val plainText = decodeJsString(rawResult)
            val parsed = parseFacilityBookingsFromText(plainText)
            if (parsed.isEmpty()) {
                onDone(0, 0)
            } else {
                val changedCount = mergeBookings(parsed)
                if (changedCount > 0) {
                    AlarmScheduler.rescheduleAll(this)
                }
                onDone(parsed.size, changedCount)
            }
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try {
            JSONObject("{\"v\":$raw}").optString("v", "")
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    data class ParsedBooking(
        val category: String,
        val room: String,
        val date: String,
        val startTime: String,
        val endTime: String,
        val memo: String,
        val checkedIn: Boolean
    )

    private fun parseFacilityBookingsFromText(rawText: String): List<ParsedBooking> {
        val lines = rawText.lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        val results = mutableListOf<ParsedBooking>()
        val facilityRegex = Regex("시설물명\\s*:?\\s*(.+)")
        val usageRegex = Regex("사용날짜\\s*:?\\s*(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{1,2}:\\d{2})\\s*~\\s*(\\d{1,2}:\\d{2})")
        val statusRegex = Regex("입실처리\\s*상태\\s*:?\\s*(.+)")

        var currentFacilityRaw: String? = null
        var currentCheckedIn = false

        for (i in lines.indices) {
            val line = lines[i]

            val facMatch = facilityRegex.find(line)
            if (facMatch != null) {
                var raw = facMatch.groupValues[1].trim()
                if (raw.isEmpty() && i + 1 < lines.size) {
                    raw = lines[i + 1].trim()
                }
                currentFacilityRaw = raw
                currentCheckedIn = false
            }

            val stMatch = statusRegex.find(line)
            if (stMatch != null) {
                val stVal = stMatch.groupValues[1].trim()
                currentCheckedIn = !stVal.contains("미확인") &&
                    (stVal.contains("완료") || stVal.contains("입실") || stVal.contains("인증"))
                if (results.isNotEmpty()) {
                    val last = results.last()
                    if (last.checkedIn != currentCheckedIn) {
                        results[results.lastIndex] = last.copy(checkedIn = currentCheckedIn)
                    }
                }
            }

            val useMatch = usageRegex.find(line)
            if (useMatch != null) {
                val dateStr = useMatch.groupValues[1]
                val startNorm = normalizeTime(useMatch.groupValues[2])
                val endNorm = normalizeTime(useMatch.groupValues[3])

                var facSource = currentFacilityRaw
                if (facSource == null) {
                    for (j in maxOf(0, i - 4) until i) {
                        if (lines[j].contains("캐럴") || lines[j].contains("스터디룸")) {
                            facSource = lines[j]
                            break
                        }
                    }
                }

                if (facSource != null && startNorm != null && endNorm != null) {
                    val (cat, room) = mapFacilityAndRoom(facSource)
                    if (cat != null && room != null) {
                        val duplicate = results.any {
                            it.date == dateStr && it.room == room && it.startTime == startNorm && it.endTime == endNorm
                        }
                        if (!duplicate) {
                            results.add(
                                ParsedBooking(
                                    category = cat,
                                    room = room,
                                    date = dateStr,
                                    startTime = startNorm,
                                    endTime = endNorm,
                                    memo = "도서관 웹 조회 반영",
                                    checkedIn = currentCheckedIn
                                )
                            )
                        }
                    }
                }
            }
        }

        return results
    }

    private fun normalizeTime(raw: String): String? {
        val parts = raw.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h == 0 && m == 0) return "24:00"
        if (h !in 0..24 || m !in 0..59) return null
        return String.format("%02d:%02d", h, m)
    }

    private fun mapFacilityAndRoom(raw: String): Pair<String?, String?> {
        val roomMatch = Regex("\\b([356][A-Z]\\d{2})\\b").find(raw)
        val room = roomMatch?.groupValues?.get(1) ?: return Pair(null, null)

        val category = when {
            raw.contains("3F") && raw.contains("그룹스터디룸") -> "3F 그룹스터디룸"
            raw.contains("5F") && raw.contains("그룹스터디룸") -> "5F 그룹스터디룸"
            raw.contains("5F") && raw.contains("캐럴1") -> "5F 캐럴1"
            raw.contains("5F") && raw.contains("캐럴2") -> "5F 캐럴2"
            raw.contains("6F") && raw.contains("캐럴4") -> "6F 캐럴4"
            room.startsWith("3A") -> "3F 그룹스터디룸"
            room.startsWith("5E") -> "5F 그룹스터디룸"
            room.startsWith("5D0") && (room.last().digitToIntOrNull() ?: 0) <= 5 -> "5F 캐럴1"
            room.startsWith("5D") -> "5F 캐럴2"
            room.startsWith("6D") -> "6F 캐럴4"
            else -> null
        }
        return Pair(category, room)
    }

    private fun mergeBookings(incoming: List<ParsedBooking>): Int {
        val existingArr = try {
            JSONArray(StorageHelper.loadBookingsJson(this))
        } catch (_: Exception) {
            JSONArray()
        }

        val list = mutableListOf<JSONObject>()
        for (i in 0 until existingArr.length()) {
            val obj = existingArr.optJSONObject(i)
            if (obj != null) list.add(obj)
        }

        var changedCount = 0
        for (inc in incoming) {
            val matchedIdx = list.indexOfFirst { obj ->
                obj.optString("date") == inc.date &&
                    obj.optString("room") == inc.room &&
                    obj.optString("startTime") == inc.startTime &&
                    obj.optString("endTime") == inc.endTime
            }
            if (matchedIdx >= 0) {
                val cur = list[matchedIdx]
                if (inc.checkedIn && !cur.optBoolean("checkedIn", false)) {
                    cur.put("checkedIn", true)
                    changedCount++
                }
            } else {
                val newObj = JSONObject().apply {
                    put("id", "bk_web_${inc.date}_${inc.room}_${inc.startTime.replace(":", "")}_${inc.endTime.replace(":", "")}")
                    put("category", inc.category)
                    put("room", inc.room)
                    put("date", inc.date)
                    put("startTime", inc.startTime)
                    put("endTime", inc.endTime)
                    put("memo", inc.memo)
                    put("checkedIn", inc.checkedIn)
                }
                list.add(newObj)
                changedCount++
            }
        }

        if (changedCount > 0) {
            val outArr = JSONArray()
            for (item in list) outArr.put(item)
            StorageHelper.saveBookingsJson(this, outArr.toString())
        }
        return changedCount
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
        fun openWebSync() {
            activity.runOnUiThread {
                activity.openWebSyncDialog()
            }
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
