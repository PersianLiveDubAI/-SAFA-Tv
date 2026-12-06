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

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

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

    var search by remember { mutableStateOf("") }

    var status by remember {
        mutableStateOf("به SAFA TV خوش آمدید")
    }

    var playerStatus by remember {
        mutableStateOf("آماده پخش")
    }

    var loading by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }

    var playlistUrl by remember { mutableStateOf("") }

    var aiKey by remember {
        mutableStateOf(
            prefs.getString("gemini_key", "") ?: ""
        )
    }

    var aiInput by remember { mutableStateOf("") }
    var aiOutput by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    var ttsReady by remember { mutableStateOf(false) }
    var retryCount by remember { mutableIntStateOf(0) }

    // تنظیمات شبکه و پخش‌کننده
    val exoPlayer = remember {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("SAFA-TV-Android/1.3")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(30000)
            .setReadTimeoutMs(45000)

        val mediaSourceFactory =
            DefaultMediaSourceFactory(httpFactory)
                .setLoadErrorHandlingPolicy(
                    DefaultLoadErrorHandlingPolicy(4)
                )

        val loadControl = DefaultLoadControl.Builder()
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

            override fun onPlayerError(error: PlaybackException) {
                val failedChannel = selectedChannel

                if (retryCount < 2 && failedChannel != null) {
                    retryCount++

                    playerStatus =
                        "اتصال ناموفق؛ تلاش مجدد $retryCount از ۲"

                    scope.launch {
                        delay(1800)

                        if (
                            selectedChannel?.url == failedChannel.url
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

            override fun onIsPlayingChanged(isPlaying: Boolean) {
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

    fun playChannel(channel: TVChannel) {
        if (channel.url.isBlank()) {
            status = "لینک پخش این شبکه موجود نیست"
            return
        }

        try {
            retryCount = 0
            selectedChannel = channel
            playerStatus = "در حال اتصال به ${channel.name}"

            val isHls = channel.url
                .lowercase(Locale.ROOT)
                .contains(".m3u8")

            val mediaItem = if (isHls) {
                MediaItem.Builder()
                    .setUri(channel.url)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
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
        status = "در حال دریافت شبکه‌های ${country.name}..."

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

            channels = (channels + result).distinctBy { it.url }
            loading = false
            showPlaylist = false

            status = if (result.isEmpty()) {
                "فهرست خالی است یا قابل دریافت نیست"
            } else {
                "${result.size} شبکه اضافه شد"
            }
        }
    }

    fun askGemini() {
        if (aiKey.isBlank()) {
            aiOutput = "ابتدا کلید API گوگل Gemini را وارد کنید."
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

        val language = tts.setLanguage(Locale("fa", "IR"))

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

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val words = result.data?.getStringArrayListExtra(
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

    // دریافت خودکار شبکه‌های فارسی هنگام اجرای برنامه
    LaunchedEffect(Unit) {
        loadCountry(countries.first())
    }

    BackHandler(
        enabled = fullScreen ||
            selectedChannel != null ||
            showAi ||
            showPlaylist
    ) {
        when {
            fullScreen -> fullScreen = false
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
            selectedChannel != null -> closePlayer()
        }
    }

    val visibleChannels = channels.filter {
        it.name.contains(search, ignoreCase = true) ||
            it.group.contains(search, ignoreCase = true)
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF123B59),
                                Color(0xFF0A2039)
                            )
                        ),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                Column {
                    Text(
                        "SAFA TV",
                        color = Crystal,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        "GLOBAL TELEVISION",
                        color = Gold,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = {
                        showAi = true
                    }) {
                        Text("هوش مصنوعی")
                    }

                    OutlinedButton(onClick = {
                        showPlaylist = true
                    }) {
                        Text("افزودن لیست")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                "انتخاب کشور",
                color = Gold,
                fontWeight = FontWeight.Bold
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(countries) { country ->
                    FilterChip(
                        selected =
                            selectedCountry.code == country.code,
                        onClick = {
                            loadCountry(country)
                        },
                        label = {
                            Text(country.name)
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("جست‌وجوی شبکه") },
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))

            Text(
                status,
                color = Crystal,
                style = MaterialTheme.typography.bodySmall
            )

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedChannel != null) {
                val current = selectedChannel!!

                Spacer(Modifier.height(8.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.Black
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {

                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Text(
                                current.name,
                                color = Gold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )

                            TextButton(onClick = {
                                zoomed = !zoomed
                            }) {
                                Text(
                                    if (zoomed) "اندازه عادی"
                                    else "بزرگ‌نمایی"
                                )
                            }

                            TextButton(onClick = {
                                fullScreen = true
                            }) {
                                Text("تمام‌صفحه")
                            }

                            TextButton(onClick = {
                                closePlayer()
                            }) {
                                Text("بستن")
                            }
                        }

                        // در حالت تمام‌صفحه، PlayerView دوم ساخته نمی‌شود.
                        if (!fullScreen) {
                            AndroidView(
                                factory = { viewContext ->
                                    PlayerView(viewContext).apply {
                                        this.player = exoPlayer
                                        useController = true
                                        controllerAutoShow = true
                                        setShowBuffering(
                                            PlayerView.SHOW_BUFFERING_ALWAYS
                                        )
                                        resizeMode =
                                            if (zoomed) {
                                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            } else {
                                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                                            }
                                    }
                                },
                                update = { view ->
                                    view.player = exoPlayer
                                    view.resizeMode =
                                        if (zoomed) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        } else {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }

                        Text(
                            playerStatus,
                            color = Crystal,
                            modifier = Modifier.padding(10.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement =
                                Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                playChannel(current)
                            }) {
                                Text("تلاش مجدد")
                            }

                            TextButton(onClick = {
                                exoPlayer.pause()
                            }) {
                                Text("توقف")
                            }

                            TextButton(onClick = {
                                exoPlayer.play()
                            }) {
                                Text("ادامه پخش")
                            }
                        }
                    }
                }

            } else {

                Text(
                    "فهرست شبکه‌ها",
                    color = Gold,
                    fontWeight = FontWeight.Bold
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    items(visibleChannels) { channel ->

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playChannel(channel)
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = Panel
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Column(
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        channel.name,
                                        color = Gold,
                                        fontWeight = FontWeight.Bold
                                    )

                                    if (channel.group.isNotBlank()) {
                                        Text(
                                            channel.group,
                                            color = Crystal,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }

                                Text(
                                    "▶ پخش",
                                    color = Blue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (visibleChannels.isEmpty()) {
                        item {
                            Text(
                                "برای دریافت شبکه‌ها یک کشور انتخاب کنید یا فهرست M3U اضافه کنید.",
                                color = Crystal,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (fullScreen && selectedChannel != null) {
        Dialog(
            onDismissRequest = {
                fullScreen = false
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {

            DisposableEffect(Unit) {
                val oldOrientation =
                    activity?.requestedOrientation

                activity?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

                onDispose {
                    if (oldOrientation != null) {
                        activity?.requestedOrientation =
                            oldOrientation
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {

                AndroidView(
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            this.player = exoPlayer
                            useController = true
                            controllerAutoShow = true
                            setShowBuffering(
                                PlayerView.SHOW_BUFFERING_ALWAYS
                            )
                            resizeMode =
                                if (zoomed) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                        view.resizeMode =
                            if (zoomed) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                TextButton(
                    onClick = {
                        fullScreen = false
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Text("خروج از تمام‌صفحه", color = Crystal)
                }

                TextButton(
                    onClick = {
                        zoomed = !zoomed
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    Text(
                        if (zoomed) "اندازه عادی" else "بزرگ‌نمایی",
                        color = Crystal
                    )
                }
            }
        }
    }

    if (showAi) {
        AlertDialog(
            onDismissRequest = {
                showAi = false
            },
            title = {
                Text("هوش مصنوعی Gemini")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedTextField(
                        value = aiKey,
                        onValueChange = {
                            aiKey = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("کلید API گوگل Gemini")
                        },
                        singleLine = true,
                        visualTransformation =
                            PasswordVisualTransformation()
                    )

                    Button(
                        onClick = {
                            prefs.edit()
                                .putString("gemini_key", aiKey)
                                .apply()

                            status =
                                "کلید روی این دستگاه ذخیره شد"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ذخیره کلید")
                    }

                    OutlinedTextField(
                        value = aiInput,
                        onValueChange = {
                            aiInput = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("متن برای ترجمه یا پرسش")
                        },
                        minLines = 2
                    )

                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {

                        OutlinedButton(onClick = {
                            startVoiceInput()
                        }) {
                            Text("🎙 گفتار")
                        }

                        Button(
                            onClick = {
                                askGemini()
                            },
                            enabled = !aiBusy
                        ) {
                            Text(
                                if (aiBusy) "در حال پردازش..."
                                else "ارسال به Gemini"
                            )
                        }
                    }

                    if (aiOutput.isNotBlank()) {
                        Text(
                            aiOutput,
                            color = Crystal
                        )

                        OutlinedButton(onClick = {
                            speak(aiOutput)
                        }) {
                            Text("🔊 خواندن پاسخ")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showAi = false
                }) {
                    Text("بستن")
                }
            }
        )
    }

    if (showPlaylist) {
        AlertDialog(
            onDismissRequest = {
                showPlaylist = false
            },
            title = {
                Text("افزودن فهرست M3U")
            },
            text = {
                OutlinedTextField(
                    value = playlistUrl,
                    onValueChange = {
                        playlistUrl = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("نشانی فایل M3U")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    addPlaylist(playlistUrl)
                }) {
                    Text("دریافت")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPlaylist = false
                }) {
                    Text("لغو")
                }
            }
        )
    }
}

private suspend fun downloadChannels(
    code: String
): List<TVChannel> = withContext(Dispatchers.IO) {

    val url = "$BACKEND_URL/channels?type=" +
        (if (code == "fas") "languages" else "countries") +
        "&code=$code"

    downloadM3u(url)
}

private suspend fun downloadM3u(
    address: String
): List<TVChannel> = withContext(Dispatchers.IO) {

    val connection =
        (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "SAFA-TV-Android/1.3"
            )
            setRequestProperty(
                "Accept",
                "*/*"
            )
        }

    try {
        val responseCode = connection.responseCode

        if (responseCode !in 200..299) {
            throw IllegalStateException("HTTP $responseCode")
        }

        connection.inputStream
            .bufferedReader(Charsets.UTF_8)
            .use { reader ->

                val output = mutableListOf<TVChannel>()
                var name = ""
                var group = ""

                reader.forEachLine { line ->

                    val trimmed = line.trim()

                    when {

                        trimmed.startsWith(
                            "#EXTINF",
                            ignoreCase = true
                        ) -> {

                            group = Regex(
                                "group-title=\"([^\"]*)\""
                            ).find(trimmed)
                                ?.groupValues
                                ?.getOrNull(1)
                                .orEmpty()

                            name = trimmed
                                .substringAfterLast(",", "شبکه")
                                .trim()
                        }

                        trimmed.startsWith("http://") ||
                            trimmed.startsWith("https://") -> {

                            if (name.isBlank()) {
                                name = "شبکه بدون نام"
                            }

                            output.add(
                                TVChannel(
                                    name = name,
                                    url = trimmed,
                                    group = group
                                )
                            )

                            name = ""
                            group = ""
                        }
                    }
                }

                output.distinctBy { it.url }
            }

    } finally {
        connection.disconnect()
    }
}

private suspend fun callGemini(
    apiKey: String,
    prompt: String
): String = withContext(Dispatchers.IO) {

    val endpoint = URL(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
    )

    val connection =
        (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true

            setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
            )
        }

    try {

        val body = JSONObject()
            .put(
                "contents",
                org.json.JSONArray().put(
                    JSONObject().put(
                        "parts",
                        org.json.JSONArray().put(
                            JSONObject().put("text", prompt)
                        )
                    )
                )
            )
            .toString()

        connection.outputStream.use {
            it.write(body.toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode

        val stream =
            if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val response = stream
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        if (responseCode !in 200..299) {
            val message = JSONObject(response)
                .optJSONObject("error")
                ?.optString("message")

            throw IllegalStateException(
                message ?: "HTTP $responseCode"
            )
        }

        JSONObject(response)
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() }
            ?: "پاسخی از Gemini دریافت نشد"

    } finally {
        connection.disconnect()
    }
}
