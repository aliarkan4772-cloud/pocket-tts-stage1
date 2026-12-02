package ir.pockettts.farsi

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import ir.pockettts.farsi.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private val pocketEngine: TtsEngine = PocketTtsEngine()
    private val onlineEngine = OnlineNeuralTtsEngine()
    private val kokoroSecondaryEngine: TtsEngine = KokoroFallbackEngine()
    private var mediaPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestStoragePermissionsIfNeeded()

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Color(0xFFF59E0B),
                        secondary = Color(0xFF10B981),
                        background = Color(0xFF0A0A0A),
                        surface = Color(0xFF171717)
                    )
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainScreenHost(
                            pocketEngine = pocketEngine,
                            onlineEngine = onlineEngine,
                            secondaryEngine = kokoroSecondaryEngine,
                            cacheDir = cacheDir,
                            onPlayWav = { wavFile -> playWavFile(wavFile) }
                        )
                    }
                }
            }
        }
    }

    private fun playWavFile(wavFile: File) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(wavFile.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun requestStoragePermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } catch (_: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                }
            }
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                1001
            )
        }
    }

    override fun onDestroy() {
        mediaPlayer?.release()
        pocketEngine.release()
        onlineEngine.release()
        kokoroSecondaryEngine.release()
        super.onDestroy()
    }
}

@Composable
fun MainScreenHost(
    pocketEngine: TtsEngine,
    onlineEngine: OnlineNeuralTtsEngine,
    secondaryEngine: TtsEngine,
    cacheDir: File,
    onPlayWav: (File) -> Unit
) {
    var topMode by remember { mutableStateOf("native") } // "native" or "webview"

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121212))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { topMode = "native" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (topMode == "native") Color(0xFFF59E0B) else Color(0xFF262626),
                    contentColor = if (topMode == "native") Color.Black else Color.White
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("موتورهای اپ (آفلاین + آنلاین)", fontSize = 12.sp)
            }
            Button(
                onClick = { topMode = "webview" },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (topMode == "webview") Color(0xFF10B981) else Color(0xFF262626),
                    contentColor = if (topMode == "webview") Color.Black else Color.White
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("استودیو آنلاین ۵ صدا (وب)", fontSize = 12.sp)
            }
        }

        if (topMode == "webview") {
            OnlineStudioWebViewScreen()
        } else {
            Stage1TestScreen(
                pocketEngine = pocketEngine,
                onlineEngine = onlineEngine,
                secondaryEngine = secondaryEngine,
                cacheDir = cacheDir,
                onPlayWav = onPlayWav
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OnlineStudioWebViewScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var webUrl by remember { mutableStateOf(OnlineNeuralTtsEngine.DEFAULT_DEV_URL) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF171717))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl))
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("باز کردن در کروم گوشی (نصب اپ + ۵ صدا)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        webUrl = if (webUrl == OnlineNeuralTtsEngine.DEFAULT_DEV_URL)
                            OnlineNeuralTtsEngine.DEFAULT_SHARED_URL
                        else
                            OnlineNeuralTtsEngine.DEFAULT_DEV_URL
                        webViewRef?.loadUrl(webUrl)
                    }
                ) {
                    Text("تغییر سرور", fontSize = 11.sp)
                }
            }
            Text(
                text = "اگر صفحه ورود گوگل خطا داد، دکمه سبز بالا را بزنید تا مستقیم در مرورگر کروم گوشی باز و نصب شود.",
                fontSize = 10.sp,
                color = Color(0xFFFBBF24)
            )
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    setDownloadListener(DownloadListener { url, _, _, _, _ ->
                        try {
                            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            ctx.startActivity(i)
                        } catch (_: Exception) {}
                    })
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl(webUrl)
                }
            }
        )
    }
}

@Composable
fun Stage1TestScreen(
    pocketEngine: TtsEngine,
    onlineEngine: OnlineNeuralTtsEngine,
    secondaryEngine: TtsEngine,
    cacheDir: File,
    onPlayWav: (File) -> Unit
) {
    val scope = rememberCoroutineScope()
    // پیش‌فرض: ۵ صدای احساسی آنلاین (Kore, Puck, Fenrir, Charon, Zephyr)
    var selectedEngineKey by remember { mutableStateOf("online") } // "online" | "pocket" | "kokoro"
    val activeEngine: TtsEngine = when (selectedEngineKey) {
        "online" -> onlineEngine
        "kokoro" -> secondaryEngine
        else -> pocketEngine
    }

    var modelDirPath by remember {
        mutableStateOf(
            File(Environment.getExternalStorageDirectory(), "PocketTTS/model").absolutePath
        )
    }
    var serverUrl by remember { mutableStateOf(onlineEngine.serverBaseUrl) }
    var onlineVoice by remember { mutableStateOf(onlineEngine.selectedVoice) }
    var onlineSecondaryVoice by remember { mutableStateOf(onlineEngine.secondaryVoice) }
    var onlineStyle by remember { mutableStateOf(onlineEngine.selectedStyle) }
    var onlineMultiSpeaker by remember { mutableStateOf(onlineEngine.multiSpeaker) }

    var initResult by remember { mutableStateOf<EngineInitResult?>(null) }
    var g2pResults by remember { mutableStateOf<List<G2pTestCaseResult>>(emptyList()) }
    var inputSentence by remember {
        mutableStateOf("کابل شارژر را به گوشی وصل کردم و منتظر ماندم تا صفحه روشن شود.")
    }
    var livePhonemes by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("آماده بارگذاری موتور انتخاب‌شده") }
    var isBusy by remember { mutableStateOf(false) }
    var lastSynthesis by remember { mutableStateOf<SynthesisResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "کتاب صوتی فارسی — موتور آفلاین + ۵ صدای آنلاین",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFFBBF24)
        )

        // ۱. انتخاب موتور پشت Interface TtsEngine
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171717))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("انتخاب موتور (Interface: TtsEngine):", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { selectedEngineKey = "pocket" },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedEngineKey == "pocket") Color(0xFFF59E0B) else Color(0xFF262626),
                            contentColor = if (selectedEngineKey == "pocket") Color.Black else Color.White
                        )
                    ) {
                        Text("Pocket-TTS v2 (آفلاین - پیش‌فرض)", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { selectedEngineKey = "online" },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedEngineKey == "online") Color(0xFF10B981) else Color(0xFF262626),
                            contentColor = if (selectedEngineKey == "online") Color.Black else Color.White
                        )
                    ) {
                        Text("۵ صدای آنلاین (Kore, Puck...)", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { selectedEngineKey = "kokoro" }) {
                        Text("Kokoro (دوم)", fontSize = 12.sp)
                    }
                }

                if (selectedEngineKey == "online") {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = {
                            serverUrl = it
                            onlineEngine.serverBaseUrl = it
                        },
                        label = { Text("آدرس سرور آنلاین (Shared URL یا localhost:3000)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Text("انتخاب گوینده فارسی (۵ صدا):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF34D399))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OnlineNeuralTtsEngine.VOICES.forEach { v ->
                            FilterChip(
                                selected = onlineVoice == v.id,
                                onClick = {
                                    onlineVoice = v.id
                                    onlineEngine.selectedVoice = v.id
                                },
                                label = { Text(v.titleFa, fontSize = 12.sp) }
                            )
                        }
                    }

                    Text("انتخاب لحن روایت:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFFBBF24))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OnlineNeuralTtsEngine.TONES.forEach { t ->
                            FilterChip(
                                selected = onlineStyle == t.id,
                                onClick = {
                                    onlineStyle = t.id
                                    onlineEngine.selectedStyle = t.id
                                },
                                label = { Text(t.titleFa, fontSize = 12.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("پخش چندگوینده (راوی + دیالوگ)", fontSize = 12.sp, color = Color(0xFFD4D4D8))
                        Switch(
                            checked = onlineMultiSpeaker,
                            onCheckedChange = {
                                onlineMultiSpeaker = it
                                onlineEngine.multiSpeaker = it
                            }
                        )
                    }

                    if (onlineMultiSpeaker) {
                        Text("صدای شخصیت دوم:", fontSize = 12.sp, color = Color(0xFF9CA3AF))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OnlineNeuralTtsEngine.VOICES.forEach { v ->
                                FilterChip(
                                    selected = onlineSecondaryVoice == v.id,
                                    onClick = {
                                        onlineSecondaryVoice = v.id
                                        onlineEngine.secondaryVoice = v.id
                                    },
                                    label = { Text(v.id, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                statusMessage = "در حال بررسی اتصال به سرور آنلاین..."
                                val res = withContext(Dispatchers.IO) {
                                    onlineEngine.initialize(File(modelDirPath))
                                }
                                initResult = res
                                statusMessage = res.message
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("۱. بررسی اتصال به سرور ۵ گوینده آنلاین")
                    }
                } else {
                    OutlinedTextField(
                        value = modelDirPath,
                        onValueChange = { modelDirPath = it },
                        label = { Text("مسیر پوشه مدل‌ها روی حافظه گوشی (بدون قرارگیری در assets)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                statusMessage = "در حال بررسی و بارگذاری مدل‌ها..."
                                val res = withContext(Dispatchers.IO) {
                                    activeEngine.initialize(File(modelDirPath))
                                }
                                initResult = res
                                statusMessage = res.message
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("۱. بارگذاری مدل‌ها از حافظه گوشی (ایجاد یک‌باره Sessionها)")
                    }
                }

                Text(text = statusMessage, fontSize = 12.sp, color = Color(0xFFD4D4D8))

                initResult?.let { res ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        res.fileChecks.forEach { chk ->
                            val badge = if (chk.exists) "✅ موجود" else "❌ غایب"
                            val mb = "%.2f MB".format(chk.sizeBytes / (1024.0 * 1024.0))
                            Text(
                                text = "$badge  ${chk.fileName} ($mb)",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (chk.exists) Color(0xFF34D399) else Color(0xFFF87171)
                            )
                        }
                    }
                }
            }
        }

        // ۲. تست قبولی G2P روی ۴ جمله مرجع (مخصوص موتور آفلاین Pocket-TTS v2)
        if (selectedEngineKey == "pocket") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF171717))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "۲. تست قبولی G2P (مقایسه دقیق فونم ۴ جمله مرجع)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFF34D399)
                    )

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                if (!activeEngine.isReady()) {
                                    initResult = withContext(Dispatchers.IO) {
                                        activeEngine.initialize(File(modelDirPath))
                                    }
                                }
                                g2pResults = withContext(Dispatchers.IO) {
                                    activeEngine.runG2pAcceptanceSuite()
                                }
                                isBusy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("اجرای تست قبولی G2P و چاپ فونم‌های هر ۴ جمله")
                    }

                    g2pResults.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A0A0A), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "جمله #${item.id}: ${item.inputPersian}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = if (item.passed) "✅ تطابق دقیق (PASS)" else "⚠️ عدم تطابق (DIFF)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.passed) Color(0xFF34D399) else Color(0xFFFBBF24)
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "REF: ${item.expectedPhonemes}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = Color(0xFF9CA3AF)
                                )
                                Text(
                                    text = "OUT: ${item.actualPhonemes}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = if (item.passed) Color(0xFF34D399) else Color(0xFFF87171)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ۳. تایپ جمله، ساخت صدا و پخش + گزارش حافظه
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171717))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (selectedEngineKey == "online")
                        "۳. ساخت صدا و پخش با گوینده آنلاین ($onlineVoice)"
                    else
                        "۳. ساخت صدا و پخش (FlowLM + Mimi Decoder 24kHz)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFFFBBF24)
                )

                OutlinedTextField(
                    value = inputSentence,
                    onValueChange = { inputSentence = it },
                    label = { Text("متن یا جمله فارسی را وارد کنید") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedEngineKey == "pocket") {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    if (!activeEngine.isReady()) {
                                        initResult = withContext(Dispatchers.IO) {
                                            activeEngine.initialize(File(modelDirPath))
                                        }
                                    }
                                    livePhonemes = withContext(Dispatchers.IO) {
                                        activeEngine.phonemise(inputSentence, keepEzafe = true)
                                    }
                                    isBusy = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("فقط استخراج فونم")
                        }
                    }

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                try {
                                    if (selectedEngineKey != "online" && !activeEngine.isReady()) {
                                        initResult = withContext(Dispatchers.IO) {
                                            activeEngine.initialize(File(modelDirPath))
                                        }
                                    }
                                    val outWav = File(cacheDir, "stage1_output.wav")
                                    val res = withContext(Dispatchers.IO) {
                                        activeEngine.synthesizeToWav(inputSentence, outWav) { progress ->
                                            statusMessage = progress
                                        }
                                    }
                                    livePhonemes = res.phonemesWithEzafe
                                    lastSynthesis = res
                                    statusMessage = "ساخت صدا کامل شد. در حال پخش..."
                                    onPlayWav(res.wavFile)
                                } catch (e: Exception) {
                                    statusMessage = "خطا: ${e.message}"
                                } finally {
                                    isBusy = false
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ساخت صدا و پخش ▶")
                    }
                }

                if (livePhonemes.isNotEmpty()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "Info/Phonemes: $livePhonemes",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A0A0A), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        )
                    }
                }

                lastSynthesis?.let { syn ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A0A0A), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("گزارش عملکرد و حافظه Native:", fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                        Text("• مدت زمان صدا: %.2f ثانیه (%d فریم)".format(syn.audioDurationSec, syn.totalFrames), fontSize = 12.sp)
                        Text("• زمان تولید: %.2f ثانیه | ضریب سرعت (RTF): %.2fx".format(syn.synthesisTimeSec, syn.rtf), fontSize = 12.sp)
                        Text(
                            "• حافظه Native قبل: %.1f MB | بعد: %.1f MB | تغییرات (Delta): %+.2f MB".format(
                                syn.memoryReport.nativeHeapBeforeMb,
                                syn.memoryReport.nativeHeapAfterMb,
                                syn.memoryReport.nativeHeapDeltaMb
                            ),
                            fontSize = 12.sp,
                            color = Color(0xFFFBBF24)
                        )
                        Text("• حافظه Java Heap مصرفی: %.1f MB".format(syn.memoryReport.javaHeapUsedMb), fontSize = 12.sp)
                        Button(
                            onClick = { onPlayWav(syn.wavFile) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("پخش مجدد فایل WAV ساخته شده")
                        }
                    }
                }
            }
        }
    }
}
