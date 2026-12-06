package com.safatv.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Navy = Color(0xFF041321)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val Crystal = Color(0xFFBDEFFF)
private val Gold = Color(0xFFFFD978)

private const val BACKEND_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

private const val ADULT_PASSWORD = "2027"

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = ""
)

data class Country(
    val name: String,
    val code: String
)

private val countries = listOf(
    Country("شبکه‌های فارسی", "fas"),
    Country("ایران", "ir"),
    Country("افغانستان", "af"),
    Country("تاجیکستان", "tj"),
    Country("آمریکا", "us"),
    Country("انگلستان", "gb"),
    Country("آلمان", "de"),
    Country("فرانسه", "fr"),
    Country("ترکیه", "tr"),
    Country("عراق", "iq"),
    Country("امارات", "ae"),
    Country("کانادا", "ca"),
    Country("استرالیا", "au"),
    Country("ایتالیا", "it"),
    Country("روسیه", "ru"),
    Country("ژاپن", "jp"),
    Country("کره جنوبی", "kr"),
    Country("پاکستان", "pk"),
    Country("هند", "in"),
    Country("چین", "cn"),
    Country("مالزی", "my"),
    Country("اسپانیا", "es")
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    secondary = Crystal,
                    background = Navy,
                    surface = Panel
                )
            ) {
                SafaScreen()
            }
        }
    }
}

@Composable
private fun SafaScreen() {

    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    val prefs = remember {
        context.getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        )
    }

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var selectedCountry by remember {
        mutableStateOf(countries.first())
    }

    var selectedChannel by remember {
        mutableStateOf<TVChannel?>(null)
    }

    var search by remember {
        mutableStateOf("")
    }

    var status by remember {
        mutableStateOf("به SAFA TV خوش آمدید")
    }

    var playerStatus by remember {
        mutableStateOf("آماده پخش")
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var showAi by remember {
        mutableStateOf(false)
    }

    var showPlaylist by remember {
        mutableStateOf(false)
    }

    var showAdult by remember {
        mutableStateOf(false)
    }

    var adultUnlocked by remember {
        mutableStateOf(false)
    }

    var adultPassword by remember {
        mutableStateOf("")
    }

    var adultPlaylist by remember {
        mutableStateOf("")
    }

    var adultChannels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var fullScreen by remember {
        mutableStateOf(false)
    }

    var zoomed by remember {
        mutableStateOf(false)
    }

    var playlistUrl by remember {
        mutableStateOf("")
    }

    var aiKey by remember {
        mutableStateOf(
            prefs.getString("gemini_key", "") ?: ""
        )
    }

    var aiInput by remember {
        mutableStateOf("")
    }

    var aiOutput by remember {
        mutableStateOf("")
    }

    var aiBusy by remember {
        mutableStateOf(false)
    }

    var ttsReady by remember {
        mutableStateOf(false)
    }

    var retryCount by remember {
        mutableIntStateOf(0)
    }

    // پخش‌کننده و تنظیمات اینترنت
    val exoPlayer = remember {

        val httpFactory =
            DefaultHttpDataSource.Factory()
                .setUserAgent("SAFA-TV-Android/1.3")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(30000)
                .setReadTimeoutMs(45000)

        val mediaSourceFactory =
            DefaultMediaSourceFactory(httpFactory)
                .setLoadErrorHandlingPolicy(
                    DefaultLoadErrorHandlingPolicy(4)
                )

        val loadControl =
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    15000,
                    50000,
                    1500,
                    5000
                )
                .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
        }
    }

    DisposableEffect(exoPlayer) {

        val listener = object : Player.Listener {

            override fun onPlayerError(
                error: PlaybackException
            ) {

                val failedChannel = selectedChannel

                if (
                    retryCount < 2 &&
                    failedChannel != null
                ) {

                    retryCount++

                    playerStatus =
                        "اتصال ناموفق؛ تلاش مجدد $retryCount از ۲"

                    scope.launch {
                        delay(1800)

                        if (
                            selectedChannel?.url ==
                            failedChannel.url
                        ) {
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                        }
                    }

                } else {

                    playerStatus =
                        "پخش ناموفق بود: ${error.errorCodeName}"

                    status =
                        "این شبکه ممکن است آفلاین یا محدود شده باشد"
                }
            }

            override fun onPlaybackStateChanged(state: Int) {

                playerStatus = when (state) {

                    Player.STATE_BUFFERING ->
                        "در حال بارگذاری تصویر و صدا..."

                    Player.STATE_READY ->
                        "اتصال برقرار شد؛ آماده پخش"

                    Player.STATE_ENDED ->
                        "پخش پایان یافت"

                    Player.STATE_IDLE ->
                        "آماده پخش"

                    else -> playerStatus
                }
            }

            override fun onIsPlayingChanged(
                isPlaying: Boolean
            ) {
                if (isPlaying) {
                    playerStatus = "در حال پخش شبکه"
                }
            }
        }

        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            tts.stop()
            tts.shutdown()
        }
    }

    fun closePlayer() {

        fullScreen = false
        zoomed = false

        exoPlayer.pause()
        exoPlayer.stop()

        selectedChannel = null
        retryCount = 0

        playerStatus = "آماده پخش"
    }

    fun lockAdultSection() {

        adultUnlocked = false
        adultPassword = ""
        adultChannels = emptyList()
        showAdult = false
    }

    fun playChannel(channel: TVChannel) {

        if (channel.url.isBlank()) {
            status = "لینک پخش این شبکه موجود نیست"
            return
        }

        try {

            retryCount = 0
            selectedChannel = channel

            playerStatus =
                "در حال اتصال به ${channel.name}"

            val isHls = channel.url
                .lowercase(Locale.ROOT)
                .contains(".m3u8")

            val mediaItem = if (isHls) {

                MediaItem.Builder()
                    .setUri(channel.url)
                    .setMimeType(
                        MimeTypes.APPLICATION_M3U8
                    )
                    .build()

            } else {

                MediaItem.fromUri(channel.url)
            }

            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true

        } catch (e: Exception) {

            playerStatus =
                "خطا در باز کردن شبکه: ${e.message ?: "نامشخص"}"
        }
    }

    fun loadCountry(country: Country) {

        selectedCountry = country
        loading = true

        status =
            "در حال دریافت شبکه‌های ${country.name}..."

        scope.launch {

            val result = withContext(Dispatchers.IO) {
                try {
                    downloadChannels(country.code)
                } catch (e: Exception) {
                    emptyList()
                }
            }

            channels = result
            loading = false

            status = if (result.isEmpty()) {
                "شبکه‌ای دریافت نشد؛ اتصال اینترنت را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun addPlaylist(address: String) {

        if (
            !address.startsWith("https://") &&
            !address.startsWith("http://")
        ) {
            status = "آدرس فهرست معتبر نیست"
            return
        }

        loading = true
        status = "در حال دریافت فهرست..."

        scope.launch {

            val result = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(address)
                } catch (e: Exception) {
                    emptyList()
                }
            }

            channels =
                (channels + result).distinctBy { it.url }

            loading = false
            showPlaylist = false

            status = if (result.isEmpty()) {
                "فهرست خالی است یا قابل دریافت نیست"
            } else {
                "${result.size} شبکه اضافه شد"
            }
        }
    }

    fun addAdultPlaylist(address: String) {

        if (
            !address.startsWith("https://") &&
            !address.startsWith("http://")
        ) {
            status = "آدرس فهرست معتبر نیست"
            return
        }

        loading = true

        status =
            "در حال دریافت فهرست مجاز بزرگسالان..."

        scope.launch {

            val result = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(address)
                } catch (e: Exception) {
                    emptyList()
                }
            }

            adultChannels = result
            loading = false

            status = if (result.isEmpty()) {
                "فهرست خالی است یا قابل دریافت نیست"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun askGemini() {

        if (aiKey.isBlank()) {
            aiOutput =
                "ابتدا کلید API گوگل Gemini را وارد کنید."
            return
        }

        if (aiInput.isBlank()) return

        aiBusy = true
        aiOutput = ""

        scope.launch {

            val answer = withContext(Dispatchers.IO) {
                try {
                    callGemini(aiKey, aiInput)
                } catch (e: Exception) {
                    "خطا در ارتباط با Gemini: ${e.message}"
                }
            }

            aiOutput = answer
            aiBusy = false
        }
    }

    fun speak(text: String) {

        if (text.isBlank()) return

        if (!ttsReady) {
            status = "موتور گفتار آماده نیست"
            return
        }

        val language =
            tts.setLanguage(Locale("fa", "IR"))

        if (
            language == TextToSpeech.LANG_MISSING_DATA ||
            language == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            status =
                "زبان فارسی در موتور گفتار دستگاه پشتیبانی نمی‌شود"
            return
        }

        tts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "safa_voice"
        )
    }

    val speechLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val words =
                result.data?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )

            if (!words.isNullOrEmpty()) {
                aiInput = words.first()
            }
        }

    fun startVoiceInput() {

        try {

            val intent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    "fa-IR"
                )

                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "صحبت کنید"
                )
            }

            speechLauncher.launch(intent)

        } catch (e: Exception) {

            status =
                "تشخیص گفتار در این دستگاه در دسترس نیست"
        }
    }

    // دریافت خودکار شبکه‌های فارسی
    LaunchedEffect(Unit) {
        loadCountry(countries.first())
    }

    // مدیریت دکمه برگشت گوشی
    BackHandler(
        enabled =
            fullScreen ||
            selectedChannel != null ||
            showAi ||
            showPlaylist ||
            showAdult
    ) {

        when {

            fullScreen -> {
                fullScreen = false
            }

            showAdult -> {
                lockAdultSection()
            }

            showAi -> {
                showAi = false
            }

            showPlaylist -> {
                showPlaylist = false
            }

            selectedChannel != null -> {
                closePlayer()
            }
        }
    }

    val visibleChannels = channels.filter {

        it.name.contains(
            search,
            ignoreCase = true
        ) || it.group.contains(
            search,
            ignoreCase = true
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF061A2B),
                        Navy,
                        Color(0xFF020A12)
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {

            // سربرگ اصلی
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF123B59),
                                Color(0
