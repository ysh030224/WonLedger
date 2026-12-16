package com.fincoach.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var isDarkTheme: Boolean = false
    private var currentSurfaceColor: Int = Color.parseColor("#EBF2FE")
    private var isPageLoaded: Boolean = false
    private var pendingCameraUri: Uri? = null
    private var pendingCsvContent: String? = null
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchReceiptCameraInternal()
            } else {
                evalJs("window.onReceiptOcrError && window.onReceiptOcrError('카메라 권한이 거부되었습니다. 설정에서 권한을 허용하거나 갤러리에서 선택해 주세요.');")
            }
        }

    private val takeReceiptPictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val uri = pendingCameraUri
            if (success && uri != null) {
                processReceiptImage(uri)
            } else {
                evalJs("window.onReceiptOcrCanceled && window.onReceiptOcrCanceled();")
            }
        }

    private val pickReceiptImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                processReceiptImage(uri)
            } else {
                evalJs("window.onReceiptOcrCanceled && window.onReceiptOcrCanceled();")
            }
        }

    private val speechRecognizerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                if (spoken.isNotEmpty()) {
                    val quoted = JSONObject.quote(spoken)
                    evalJs("window.onNativeVoiceResult && window.onNativeVoiceResult($quoted);")
                } else {
                    evalJs("window.onNativeVoiceError && window.onNativeVoiceError('인식된 음성이 없습니다. 다시 말씀해 주세요.');")
                }
            } else {
                evalJs("window.onNativeVoiceCanceled && window.onNativeVoiceCanceled();")
            }
        }

    private val createCsvDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
            val csv = pendingCsvContent
            pendingCsvContent = null
            if (uri != null && csv != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                    evalJs("window.onCsvExportResult && window.onCsvExportResult(true, '결제 내역 CSV 파일을 기기에 저장했습니다.');")
                } catch (e: Exception) {
                    evalJs("window.onCsvExportResult && window.onCsvExportResult(false, 'CSV 파일 저장에 실패했습니다.');")
                }
            }
        }

    private val webFileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val cb = fileChooserCallback
            fileChooserCallback = null
            if (cb == null) return@registerForActivityResult
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            cb.onReceiveValue(uris)
        }

    private val paymentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val merchant = intent?.getStringExtra("merchant") ?: return
            val amount = intent.getIntExtra("amount", 0)
            val category = intent.getStringExtra("category") ?: "식비"
            val installments = intent.getIntExtra("installments", 0)
            val type = intent.getStringExtra("type") ?: "expense"
            val timestamp = intent.getLongExtra("timestamp", System.currentTimeMillis())
            val eventId = intent.getStringExtra("eventId") ?: ""
            val replaceEventId = intent.getStringExtra("replaceEventId") ?: ""
            val pushTitle = intent.getStringExtra("pushTitle") ?: ""
            val pushBody = intent.getStringExtra("pushBody") ?: ""
            if (isPageLoaded) {
                dispatchToWebView(
                    type, merchant, amount, category, installments, timestamp,
                    eventId, replaceEventId, pushTitle, pushBody
                )
                removePendingByEventId(eventId, replaceEventId)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge + 상태바 안전 영역(FrameLayout 패딩) 확보
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        WebView.setWebContentsDebuggingEnabled(true)

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(currentSurfaceColor)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            setBackgroundColor(currentSurfaceColor)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isPageLoaded = true
                    syncNotificationAccessState()
                    flushPendingPayments()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = filePathCallback
                    return try {
                        val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        webFileChooserLauncher.launch(intent)
                        true
                    } catch (e: Exception) {
                        fileChooserCallback = null
                        false
                    }
                }
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            loadUrl("file:///android_asset/index.html")
        }

        rootContainer.addView(webView)

        // WebView 자체 padding 대신 부모 FrameLayout에 WindowInsets 패딩을 적용해
        // 실제 폰의 상태바(시간/와이파이/배터리)·펀치홀·키보드에 화면이 가리지 않도록 보장
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { v, insets ->
            val sysTop = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val navVisible = insets.isVisible(WindowInsetsCompat.Type.navigationBars())
            val topInset = sysTop.top
            val leftInset = sysTop.left
            val rightInset = sysTop.right
            val bottomInset = max(ime.bottom, if (navVisible) navBars.bottom else 0)
            v.setPadding(leftInset, topInset, rightInset, bottomInset)
            if (navVisible) {
                applyImmersiveSystemBars()
            }
            WindowInsetsCompat.CONSUMED
        }

        setContentView(rootContainer)
        ViewCompat.requestApplyInsets(rootContainer)
        applyImmersiveSystemBars()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("(window.handleAndroidBack && window.handleAndroidBack()) || false") { res ->
                    if (res != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    private fun applyImmersiveSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
        controller.isAppearanceLightStatusBars = !isDarkTheme
        controller.isAppearanceLightNavigationBars = !isDarkTheme
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            window.decorView.systemUiVisibility = (
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveSystemBars()
        }
    }

    private fun evalJs(script: String) {
        webView.post { webView.evaluateJavascript(script, null) }
    }

    private fun isNotificationListenerGranted(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        return enabled.contains(packageName)
    }

    private fun syncNotificationAccessState() {
        val granted = isNotificationListenerGranted()
        evalJs("window.onNativePermState && window.onNativePermState($granted);")
    }

    private fun flushPendingPayments() {
        if (!isPageLoaded) return
        val prefs = getSharedPreferences(PaymentNotificationListener.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PaymentNotificationListener.KEY_PENDING, "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        if (arr.length() == 0) return
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            dispatchToWebView(
                obj.optString("type", "expense"),
                obj.optString("merchant", "카드 결제"),
                obj.optInt("amount", 0),
                obj.optString("category", "식비"),
                obj.optInt("installments", 0),
                obj.optLong("timestamp", System.currentTimeMillis()),
                obj.optString("eventId", ""),
                obj.optString("replaceEventId", ""),
                obj.optString("pushTitle", ""),
                obj.optString("pushBody", "")
            )
        }
        clearPendingQueue()
    }

    private fun clearPendingQueue() {
        getSharedPreferences(PaymentNotificationListener.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(PaymentNotificationListener.KEY_PENDING).apply()
    }

    private fun removePendingByEventId(eventId: String, replaceEventId: String) {
        if (eventId.isEmpty() && replaceEventId.isEmpty()) {
            clearPendingQueue()
            return
        }
        val prefs = getSharedPreferences(PaymentNotificationListener.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PaymentNotificationListener.KEY_PENDING, "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { return }
        if (arr.length() == 0) return
        val kept = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val itemEvId = obj.optString("eventId", "")
            val itemRepId = obj.optString("replaceEventId", "")
            val isDelivered = (eventId.isNotEmpty() && itemEvId == eventId) ||
                (replaceEventId.isNotEmpty() && (itemEvId == replaceEventId || itemRepId == replaceEventId))
            if (!isDelivered) kept.put(obj)
        }
        if (kept.length() == 0) prefs.edit().remove(PaymentNotificationListener.KEY_PENDING).apply()
        else prefs.edit().putString(PaymentNotificationListener.KEY_PENDING, kept.toString()).apply()
    }

    private fun dispatchToWebView(
        type: String,
        merchant: String,
        amount: Int,
        category: String,
        installments: Int,
        timestamp: Long = System.currentTimeMillis(),
        eventId: String = "",
        replaceEventId: String = "",
        pushTitle: String = "",
        pushBody: String = ""
    ) {
        val safeType = JSONObject.quote(type)
        val safeMerchant = JSONObject.quote(merchant)
        val safeCategory = JSONObject.quote(category)
        val safeEventId = JSONObject.quote(eventId)
        val safeReplaceId = JSONObject.quote(replaceEventId)
        val safePushTitle = JSONObject.quote(pushTitle)
        val safePushBody = JSONObject.quote(pushBody)
        val js = "window.onNativePayment && window.onNativePayment($safeMerchant, $amount, $safeCategory, $installments, $safeType, $timestamp, $safeEventId, $safeReplaceId, $safePushTitle, $safePushBody);"
        evalJs(js)
    }

    private fun launchReceiptCameraInternal() {
        try {
            val dir = File(cacheDir, "receipts").apply { mkdirs() }
            val photoFile = File.createTempFile("receipt_", ".jpg", dir)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
            pendingCameraUri = uri
            takeReceiptPictureLauncher.launch(uri)
        } catch (e: Exception) {
            evalJs("window.onReceiptOcrError && window.onReceiptOcrError('카메라를 실행할 수 없습니다.');")
        }
    }

    private fun loadScaledDataUrl(uri: Uri): String {
        return try {
            val srcBitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > 1080) {
                        val sample = max(1, maxDim / 1080)
                        decoder.setTargetSampleSize(sample)
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(contentResolver, uri)
            }
            val maxSide = 900f
            val ratio = minOf(1f, maxSide / max(srcBitmap.width, srcBitmap.height).toFloat())
            val targetW = max(1, (srcBitmap.width * ratio).toInt())
            val targetH = max(1, (srcBitmap.height * ratio).toInt())
            val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(srcBitmap, targetW, targetH, true) else srcBitmap
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
            "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) {
            ""
        }
    }

    private fun processReceiptImage(uri: Uri) {
        evalJs("window.onReceiptOcrStarted && window.onReceiptOcrStarted();")
        Thread {
            val previewDataUrl = loadScaledDataUrl(uri)
            try {
                val inputImage = InputImage.fromFilePath(this, uri)
                val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val parsed = parseReceiptVisionText(visionText, previewDataUrl)
                        val safeJson = JSONObject.quote(parsed.toString())
                        evalJs("window.onReceiptOcrResult && window.onReceiptOcrResult(JSON.parse($safeJson));")
                    }
                    .addOnFailureListener {
                        evalJs("window.onReceiptOcrError && window.onReceiptOcrError('영수증 텍스트 인식 중 오류가 발생했습니다.');")
                    }
            } catch (e: Exception) {
                evalJs("window.onReceiptOcrError && window.onReceiptOcrError('영수증 이미지를 불러오지 못했습니다.');")
            }
        }.start()
    }

    private data class SpatialLine(
        val text: String,
        val left: Int,
        val right: Int,
        val centerY: Int,
        val height: Int
    )

    private fun normalizeReceiptNumbers(input: String): String {
        var out = input
        // OCR에서 천 단위 구분자 앞뒤 공백(예: "48, 000", "4 , 725") 및 마침표 오인식("48.000")을 표준 쉼표로 정규화
        val spacedCommaRegex = Regex("""(\d)\s*,\s*(\d{3})(?!\d)""")
        repeat(3) {
            out = spacedCommaRegex.replace(out, "$1,$2")
        }
        // 날짜(2026.11.30)나 소수가 아닌 3자리 금액 마침표(예: "12.000", "3. 000") 보정
        val dotThousandsRegex = Regex("""(?<![\d.\-/])([1-9]\d{0,2})\s*\.\s*(\d{3})(?![\d.\-/])""")
        repeat(2) {
            out = dotThousandsRegex.replace(out, "$1,$2")
        }
        return out
    }

    private fun horizontalOverlapRatio(a: SpatialLine, b: SpatialLine): Float {
        val overlap = minOf(a.right, b.right) - maxOf(a.left, b.left)
        if (overlap <= 0) return 0f
        val minW = max(1, minOf(a.right - a.left, b.right - b.left))
        return overlap.toFloat() / minW.toFloat()
    }

    private fun parseReceiptVisionText(visionText: Text, previewDataUrl: String): JSONObject {
        val rawLines = mutableListOf<SpatialLine>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox
                val t = line.text.trim()
                if (t.isNotEmpty()) {
                    rawLines.add(
                        SpatialLine(
                            text = t,
                            left = box?.left ?: 0,
                            right = box?.right ?: ((box?.left ?: 0) + t.length * 14),
                            centerY = box?.centerY() ?: 0,
                            height = max(12, box?.height() ?: 24)
                        )
                    )
                }
            }
        }
        rawLines.sortWith(compareBy<SpatialLine> { it.centerY }.thenBy { it.left })

        // 같은 가로 줄에 위치한 품목명(좌)과 단가/수량/금액(우)을 병합 (같은 열의 위아래 줄 오병합 방지)
        val mergedRows = mutableListOf<String>()
        val used = BooleanArray(rawLines.size)
        for (i in rawLines.indices) {
            if (used[i]) continue
            used[i] = true
            val group = mutableListOf(rawLines[i])
            for (j in i + 1 until rawLines.size) {
                if (used[j]) continue
                val cand = rawLines[j]
                val avgY = group.map { it.centerY }.average()
                val refH = max(group.maxOf { it.height }, cand.height)
                val tol = max(16, (refH * 0.85f).toInt())
                if (abs(cand.centerY - avgY) <= tol) {
                    // X축이 크게 겹치면 같은 열의 다음 행이므로 병합하지 않음
                    val overlapsSameCol = group.any { horizontalOverlapRatio(it, cand) >= 0.35f }
                    if (!overlapsSameCol) {
                        used[j] = true
                        group.add(cand)
                    }
                }
            }
            group.sortBy { it.left }
            mergedRows.add(normalizeReceiptNumbers(group.joinToString("  ") { it.text }))
        }

        val skipHeaderKeywords = listOf(
            "영수증", "매출전표", "신용승인", "고객용", "가맹점", "사업자", "대표자", "전화", "TEL", "주소", "단말기", "전표",
            "특별시", "광역시", "경기도", "충청", "전라", "경상", "강원", "제주", "거래일시", "승인일시", "주문번호", "POS",
            "상품명", "메뉴명", "품목명", "품명", "단가", "수량", "금액", "합계", "부가세", "과세", "카드종류"
        )
        val addressRegex = Regex("""(서울|경기|인천|부산|대구|대전|광주|울산|세종|충북|충남|전북|전남|경북|경남|강원|제주).*(시|군|구|로|길|동)""")
        val bizNoRegex = Regex("""\d{3}-\d{2}-\d{5}""")
        val phoneRegex = Regex("""0\d{1,2}-\d{3,4}-\d{4}""")
        val totalKeywords = listOf(
            "합계금액", "합계", "결제금액", "승인금액", "총액", "총구매액", "받을금액", "청구금액", "실결제", "총결제"
        )
        val tableHeaderKeywords = listOf("상품명", "메뉴명", "품목명", "품명", "단가", "수량")
        val summaryStopKeywords = listOf(
            "과세물품", "물품가액", "과세금액", "면세금액", "면세물품", "공급가액", "부가세", "부과세",
            "합계금액", "합계", "총액", "총구매액", "받을금액", "청구금액", "결제금액", "승인금액",
            "판매금액", "신용승인", "카드종류", "카드번호", "할부개월", "승인번호", "거래승인", "현금영수증",
            "받은돈", "거스름돈", "결제수단", "매금액", "매글액", "가세"
        )
        val ignoreItemKeywords = listOf(
            "부가세", "부과세", "가세", "과세", "면세", "공급가액", "물품가액", "품가액", "봉사료", "할인",
            "거스름돈", "받은돈", "현금", "신용카드", "신용승인", "카드종류", "카드번호", "승인번호", "승인금액",
            "판매금액", "매금액", "매글액", "유효기간", "할부", "일시불", "포인트", "적립", "잔액", "사업자", "전화",
            "주소", "대표", "감사합니다", "교환", "환불", "품목", "상품명", "메뉴명", "품명", "단가", "수량", "금액",
            "특별시", "광역시", "번길", "지하", "주차", "영수증", "전표", "가맹점", "단말기", "고객용"
        )

        var merchant = ""
        for (row in mergedRows.take(10)) {
            val rowCompact = row.replace(Regex("""[\s:：*\[\]()\-]+"""), "")
            // 테이블 헤더(단가·수량·금액·상품명)에 도달하면 그 아래는 품목 영역이므로 상호명 탐색 종료
            if (tableHeaderKeywords.count { rowCompact.contains(it) } >= 2 ||
                (rowCompact.contains("단가") && rowCompact.contains("금액")) ||
                (rowCompact.contains("수량") && rowCompact.contains("금액"))
            ) {
                break
            }
            // "원조생고기두루치기전문 / 133-10-74820 / 반석열"처럼 사업자번호와 같은 줄에 있는 상호명 우선 추출
            var candidate = row
            val bizMatch = bizNoRegex.find(candidate)
            if (bizMatch != null) {
                candidate = candidate.substring(0, bizMatch.range.first)
                    .trim()
                    .trimEnd('/', '|', ':', '·', '-', ' ')
            }
            candidate = candidate.split(Regex("""\s{2,}|[/|]""")).first().trim()
            val compact = candidate.replace(Regex("""[\s:：*\[\]()\-]+"""), "")
            if (compact.length < 2) continue
            if (skipHeaderKeywords.any { compact.contains(it, ignoreCase = true) }) continue
            if (addressRegex.containsMatchIn(candidate)) continue
            if (phoneRegex.containsMatchIn(candidate)) continue
            if (Regex("""^[\d\-\s:/.,()]+$""").matches(candidate)) continue
            if (candidate.count { it in '가'..'힣' || it in 'A'..'Z' || it in 'a'..'z' } < 2) continue
            merchant = candidate.take(28)
            if (merchant.isNotEmpty()) break
        }
        if (merchant.isBlank()) merchant = "영수증 가맹점"

        val priceRegex = Regex("""(?<![0-9\-])([1-9][0-9]{0,2}(?:,[0-9]{3})+|[1-9][0-9]{2,6})\s*원?$""")
        val unitQtyEndRegex = Regex("""(?<![0-9\-])([1-9][0-9]{0,2}(?:,[0-9]{3})+)\s+([1-9][0-9]?)\s*$""")
        val anyAmountRegex = Regex("""([1-9][0-9]{0,2}(?:,[0-9]{3})+|[1-9][0-9]{2,6})\s*원?""")
        val dateRegex = Regex("""(20\d{2})[.\-/년\s]+(\d{1,2})[.\-/월\s]+(\d{1,2})""")

        var detectedDate = ""
        for (row in mergedRows) {
            val dm = dateRegex.find(row)
            if (dm != null) {
                val yyyy = dm.groupValues[1]
                val mm = dm.groupValues[2].padStart(2, '0')
                val dd = dm.groupValues[3].padStart(2, '0')
                detectedDate = "$yyyy-$mm-$dd"
                break
            }
        }

        var totalAmount = 0
        var tableHeaderSeen = false
        var itemsSectionEnded = false
        val itemsArr = JSONArray()

        for (row in mergedRows) {
            val normalized = row.trim()
            val noSpace = normalized.replace(Regex("""[\s:：*\[\]()\-]+"""), "")
            if (noSpace.isEmpty()) continue

            // 테이블 헤더("상품명 단가 수량 금액") 감지
            if (!itemsSectionEnded && tableHeaderKeywords.count { noSpace.contains(it) } >= 2) {
                tableHeaderSeen = true
                continue
            }

            // 합계 / 승인금액은 영수증 어느 위치에 있든 추출
            if (totalKeywords.any { noSpace.contains(it) }) {
                val matches = anyAmountRegex.findAll(normalized).toList()
                val candidate = matches.lastOrNull()?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0
                if (candidate in 100..50_000_000) {
                    totalAmount = max(totalAmount, candidate)
                }
                if (tableHeaderSeen || itemsArr.length() > 0) {
                    itemsSectionEnded = true
                }
                continue
            }

            // 정산(부가세·과세·공급가액) 또는 신용승인정보 섹션 진입 시 품목 수집 종료
            // (영수증 최상단 제목에 "신용승인" 등이 적힌 경우는 해당 줄만 건너뛰고 품목 수집 유지)
            if (summaryStopKeywords.any { noSpace.contains(it) }) {
                if (tableHeaderSeen || itemsArr.length() > 0) {
                    itemsSectionEnded = true
                }
                continue
            }
            if (itemsSectionEnded) continue

            if (bizNoRegex.containsMatchIn(normalized)) continue
            if (phoneRegex.containsMatchIn(normalized)) continue
            if (dateRegex.containsMatchIn(normalized)) continue
            if (ignoreItemKeywords.any { noSpace.contains(it) }) continue
            if (addressRegex.containsMatchIn(normalized)) continue
            // 카드 마스킹 패턴(4273-52**-****) 제외
            if (normalized.contains("**") || normalized.contains("****")) continue

            var price = 0
            var beforePrice = ""
            val pm = priceRegex.find(normalized)
            if (pm != null) {
                price = pm.groupValues[1].replace(",", "").toIntOrNull() ?: 0
                beforePrice = normalized.substring(0, pm.range.first)
            } else {
                // 우측 합계 열이 잘려 "두루치기 12,000 4" 형태로 끝난 경우 단가×수량 보정
                val uqm = unitQtyEndRegex.find(normalized)
                if (uqm != null) {
                    val unit = uqm.groupValues[1].replace(",", "").toIntOrNull() ?: 0
                    val qty = uqm.groupValues[2].toIntOrNull() ?: 1
                    if (unit in 500..10_000_000 && qty in 1..99) {
                        price = unit * qty
                        beforePrice = normalized.substring(0, uqm.range.first)
                    }
                }
            }
            if (price < 100 || price > 20_000_000) continue

            // 품목명 뒤의 수량/단가 열을 반복적으로 깨끗하게 제거 (예: "두루치기  12,000  4" -> "두루치기")
            var itemName = beforePrice.trim()
            repeat(3) {
                itemName = itemName
                    .replace(Regex("""\s+[xX*]?\s*[0-9]{1,3}\s*개?\s*$"""), "")
                    .replace(Regex("""\s+[1-9][0-9]{0,2}(?:,[0-9]{3})+\s*원?\s*$"""), "")
                    .replace(Regex("""\s+[1-9][0-9]{2,6}\s*원?\s*$"""), "")
                    .trim()
            }
            itemName = itemName
                .replace(Regex("""^[\d.*\-•\[\]()]+\s*"""), "")
                .replace(Regex("""[:：,\s]+$"""), "")
                .trim()

            val itemCompact = itemName.replace(Regex("""[\s:：,\-]+"""), "")
            if (itemCompact.length < 2 || Regex("""^[\d\-\s:/.,]+$""").matches(itemName)) continue
            if (ignoreItemKeywords.any { itemCompact.contains(it) }) continue
            if (itemName == merchant && itemsArr.length() == 0) continue

            itemsArr.put(JSONObject().apply {
                put("name", itemName.take(30))
                put("price", price)
                put("category", guessItemCategory(itemName, merchant))
            })
        }

        // 카드 단말기 영수증처럼 품목 없이 합계만 있는 경우 합계 1건 자동 생성
        if (itemsArr.length() == 0 && totalAmount > 0) {
            itemsArr.put(JSONObject().apply {
                put("name", merchant)
                put("price", totalAmount)
                put("category", guessItemCategory(merchant, merchant))
            })
        }

        if (totalAmount == 0) {
            var sum = 0
            for (i in 0 until itemsArr.length()) {
                sum += itemsArr.getJSONObject(i).optInt("price", 0)
            }
            totalAmount = sum
        }

        return JSONObject().apply {
            put("merchant", merchant)
            put("date", detectedDate)
            put("totalAmount", totalAmount)
            put("rawText", mergedRows.joinToString("\n"))
            put("imageDataUrl", previewDataUrl)
            put("items", itemsArr)
        }
    }

    private fun guessItemCategory(itemName: String, merchant: String): String {
        val combined = "$itemName $merchant"
        return when {
            combined.contains("아메리카노") || combined.contains("라떼") || combined.contains("커피") || combined.contains("카페") || combined.contains("스타벅스") || combined.contains("베이커리") || combined.contains("디저트") -> "카페·간식"
            combined.contains("택시") || combined.contains("교통") || combined.contains("주차") || combined.contains("주유") -> "교통·택시"
            combined.contains("건전지") || combined.contains("세제") || combined.contains("휴지") || combined.contains("샴푸") || combined.contains("다이소") || combined.contains("올리브영") -> "생활용품"
            combined.contains("약국") || combined.contains("병원") || combined.contains("의원") || combined.contains("타이레놀") -> "의료·건강"
            combined.contains("배달") || combined.contains("치킨") || combined.contains("피자") || combined.contains("야식") -> "배달·야식"
            else -> "식비"
        }
    }

    override fun onResume() {
        super.onResume()
        ViewCompat.requestApplyInsets(rootContainer)
        applyImmersiveSystemBars()
        val filter = IntentFilter(PaymentNotificationListener.ACTION_PAYMENT_DETECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(paymentReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(paymentReceiver, filter)
        }
        if (isPageLoaded) {
            syncNotificationAccessState()
            flushPendingPayments()
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(paymentReceiver)
    }

    @Suppress("unused")
    inner class AndroidBridge {
        @JavascriptInterface
        fun openNotificationSettings() {
            runOnUiThread {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        @JavascriptInterface
        fun isNotificationServiceEnabled(): Boolean {
            return isNotificationListenerGranted()
        }

        @JavascriptInterface
        fun setDarkTheme(dark: Boolean) {
            runOnUiThread {
                isDarkTheme = dark
                currentSurfaceColor = if (dark) Color.parseColor("#0A0D14") else Color.parseColor("#F3F6FA")
                rootContainer.setBackgroundColor(currentSurfaceColor)
                webView.setBackgroundColor(currentSurfaceColor)
                applyImmersiveSystemBars()
            }
        }

        @JavascriptInterface
        fun setSurfaceColor(hexColor: String, dark: Boolean) {
            runOnUiThread {
                isDarkTheme = dark
                currentSurfaceColor = try {
                    Color.parseColor(hexColor)
                } catch (e: Exception) {
                    if (dark) Color.parseColor("#101012") else Color.parseColor("#EBF2FE")
                }
                rootContainer.setBackgroundColor(currentSurfaceColor)
                webView.setBackgroundColor(currentSurfaceColor)
                applyImmersiveSystemBars()
            }
        }

        @JavascriptInterface
        fun captureReceiptCamera() {
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    launchReceiptCameraInternal()
                } else {
                    requestCameraPermission.launch(Manifest.permission.CAMERA)
                }
            }
        }

        @JavascriptInterface
        fun pickReceiptGallery() {
            runOnUiThread {
                pickReceiptImageLauncher.launch("image/*")
            }
        }

        @JavascriptInterface
        fun startVoiceInput() {
            runOnUiThread {
                try {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "지출·수익 내역을 말씀해 주세요 (예: 스타벅스 4,500원)")
                    }
                    speechRecognizerLauncher.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    evalJs("window.onNativeVoiceError && window.onNativeVoiceError('기기에 음성 인식 서비스가 설치되어 있지 않습니다.');")
                }
            }
        }

        @JavascriptInterface
        fun authenticateBiometric() {
            runOnUiThread {
                val manager = BiometricManager.from(this@MainActivity)
                val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
                    evalJs("window.onBiometricResult && window.onBiometricResult(true, '기기 잠금이 설정되어 있지 않아 바로 해제되었습니다.');")
                    return@runOnUiThread
                }
                val executor = ContextCompat.getMainExecutor(this@MainActivity)
                val prompt = BiometricPrompt(
                    this@MainActivity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            evalJs("window.onBiometricResult && window.onBiometricResult(true, '생체인증으로 잠금이 해제되었습니다.');")
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            val msg = JSONObject.quote(errString.toString())
                            evalJs("window.onBiometricResult && window.onBiometricResult(false, $msg);")
                        }
                    }
                )
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("원렛저 잠금 해제")
                    .setSubtitle("로컬 금융 장부를 열기 위해 본인 인증을 진행해 주세요.")
                    .setAllowedAuthenticators(authenticators)
                    .build()
                prompt.authenticate(info)
            }
        }

        @JavascriptInterface
        fun exportCsv(fileName: String, csvContent: String) {
            runOnUiThread {
                pendingCsvContent = csvContent
                createCsvDocumentLauncher.launch(fileName)
            }
        }

        @JavascriptInterface
        fun setSelfTransferAliases(raw: String) {
            getSharedPreferences(PaymentNotificationListener.PREFS_SETTINGS, Context.MODE_PRIVATE)
                .edit()
                .putString(PaymentNotificationListener.KEY_SELF_ALIASES, raw.trim())
                .apply()
        }

        @JavascriptInterface
        fun getSelfTransferAliases(): String {
            return getSharedPreferences(PaymentNotificationListener.PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PaymentNotificationListener.KEY_SELF_ALIASES, "")
                .orEmpty()
        }
    }
}
