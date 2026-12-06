package com.safatv.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private val Night = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFFA9C9DF)
private val Gold = Color(0xFF8FE8FF)

private const val ADULT_PASSWORD = "2027"

private const val WORKER_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

private data class Country(
    val name: String,
    val code: String,
    val flag: String,
    val isLanguage: Boolean = false
)

private data class TVChannel(
    val name: String,
    val url: String,
    val group: String = ""
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isTV = packageManager.hasSystemFeature(
            PackageManager.FEATURE_LEANBACK
        )

        requestedOrientation = if (isTV) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    secondary = Crystal,
                    background = Night,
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
    val scope = rememberCoroutineScope()

    val isTV = remember {
        context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_LEANBACK
        )
    }

    val countries = remember {
        listOf(
            Country("فارسی", "fas", "🌐", true),
            Country("ایران", "ir", "🇮🇷"),
            Country("افغانستان", "af", "🇦🇫"),
            Country("تاجیکستان", "tj", "🇹🇯"),
            Country("آمریکا", "us", "🇺🇸"),
            Country("انگلستان", "gb", "🇬🇧"),
            Country("آلمان", "de", "🇩🇪"),
            Country("فرانسه", "fr", "🇫🇷"),
            Country("ترکیه", "tr", "🇹🇷"),
            Country("عراق", "iq", "🇮🇶"),
            Country("امارات", "ae", "🇦🇪"),
            Country("کانادا", "ca", "🇨🇦"),
            Country("استرالیا", "au", "🇦🇺"),
            Country("ایتالیا", "it", "🇮🇹"),
            Country("روسیه", "ru", "🇷🇺"),
            Country("ژاپن", "jp", "🇯🇵"),
            Country("کره جنوبی", "kr", "🇰🇷"),
            Country("پاکستان", "pk", "🇵🇰"),
            Country("هند", "in", "🇮🇳"),
            Country("چین", "cn", "🇨🇳"),
            Country("مالزی", "my", "🇲🇾"),
            Country("اسپانیا", "es", "🇪🇸")
        )
    }

    var selectedCountry by remember {
        mutableStateOf(countries.first())
    }

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var selectedChannel by remember {
        mutableStateOf<TVChannel?>(null)
    }

    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("به SAFA TV خوش آمدید") }
    var search by remember { mutableStateOf("") }

    var playlistUrl by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showAI by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }

    var showAdultPin by remember { mutableStateOf(false) }
    var showAdultSection by remember { mutableStateOf(false) }
    var adultUnlocked by remember { mutableStateOf(false) }
    var adultPassword by remember { mutableStateOf("") }
    var adultPlaylistUrl by remember { mutableStateOf("") }
    var adultChannels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    val preferences = remember {
        context.getSharedPreferences("safa_settings", 0)
    }

    var geminiKey by remember {
        mutableStateOf(
            preferences.getString("gemini_key", "") ?: ""
        )
    }

    var temporaryKey by remember { mutableStateOf(geminiKey) }
    var geminiConnected by remember { mutableStateOf(false) }
    var testingGemini by remember { mutableStateOf(false) }

    var aiText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }

    var playerVolume by remember { mutableFloatStateOf(1f) }
    var retryCount by remember { mutableIntStateOf(0) }

    val exoPlayer = remember {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("SAFA-TV-Android/2.0")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(30000)
            .setReadTimeoutMs(45000)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(httpFactory)
            )
            .build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {

            override fun onPlayerError(error: PlaybackException) {
                if (retryCount < 1) {
                    retryCount++
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.play()
                } else {
                    status = "خطای پخش: ${error.errorCodeName}"
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING ->
                        status = "در حال بارگذاری..."

                    Player.STATE_READY ->
                        status = "پخش آماده است"

                    Player.STATE_ENDED ->
                        status = "پخش شبکه پایان یافت"
                }
            }
        }

        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )
                ?.firstOrNull()

            if (!spoken.isNullOrBlank()) {
                aiText = spoken
            }
        }
    }

    fun loadCountry(country: Country) {
        selectedCountry = country
        search = ""
        loading = true
        status = "در حال دریافت شبکه‌های ${country.name}..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    downloadChannels(
                        country.code,
                        country.isLanguage
                    )
                } catch (e: Exception) {
                    emptyList()
                }
            }

            channels = result
            loading = false
            selectedChannel = null

            status = if (result.isEmpty()) {
                "شبکه‌ای دریافت نشد؛ اتصال اینترنت را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun refreshChannels() {
        loadCountry(selectedCountry)
    }

    fun loadCustomPlaylist() {
        if (!isValidHttpUrl(playlistUrl)) {
            status = "آدرس معتبر HTTP یا HTTPS وارد کنید"
            return
        }

        loading = true
        status = "در حال دریافت فهرست اختصاصی..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(playlistUrl.trim())
                } catch (e: Exception) {
                    emptyList()
                }
            }

            channels = result
            loading = false
            selectedChannel = null
            showSettings = false

            status = if (result.isEmpty()) {
                "فهرست دریافت نشد؛ آدرس یا فرمت M3U را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun loadAdultPlaylist() {
        if (!isValidHttpUrl(adultPlaylistUrl)) {
            status = "آدرس معتبر HTTP یا HTTPS وارد کنید"
            return
        }

        loading = true
        status = "در حال دریافت فهرست..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(adultPlaylistUrl.trim())
                } catch (e: Exception) {
                    emptyList()
                }
            }

            adultChannels = result
            loading = false

            status = if (result.isEmpty()) {
                "فهرست دریافت نشد؛ آدرس را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun playChannel(channel: TVChannel) {
        try {
            selectedChannel = channel
            retryCount = 0

            val mediaItem = MediaItem.Builder()
                .setUri(channel.url)
                .apply {
                    if (
                        channel.url.substringBefore("?")
                            .endsWith(".m3u8", ignoreCase = true)
                    ) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                }
                .build()

            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.volume = playerVolume
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true

            status = "در حال اتصال به ${channel.name}..."
        } catch (e: Exception) {
            status = "خطا در شروع پخش: ${e.message}"
        }
    }

    fun testGemini() {
        if (geminiKey.isBlank()) {
            status = "ابتدا کلید Gemini را وارد کنید"
            return
        }

        testingGemini = true
        geminiConnected = false

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    callWorkerTranslate(
                        "فقط کلمه OK را بنویس.",
                        geminiKey
                    )
                } catch (e: Exception) {
                    "ERROR: ${e.message ?: "ارتباط ناموفق"}"
                }
            }

            testingGemini = false
            geminiConnected = !result.startsWith("ERROR:")

            status = if (geminiConnected) {
                "اتصال Gemini از طریق سرور تأیید شد"
            } else {
                "خطای Gemini: ${result.removePrefix("ERROR: ")}"
            }
        }
    }

    fun translateWithGemini() {
        if (geminiKey.isBlank()) {
            status = "ابتدا کلید Gemini را در تنظیمات وارد کنید"
            showAI = false
            showSettings = true
            return
        }

        if (aiText.isBlank()) {
            status = "متنی برای ترجمه وارد کنید"
            return
        }

        aiLoading = true
        translatedText = ""

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    callWorkerTranslate(aiText, geminiKey)
                } catch (e: Exception) {
                    "خطا در Gemini: ${e.message}"
                }
            }

            translatedText = result
            aiLoading = false

            if (!result.startsWith("خطا")) {
                geminiConnected = true
                status = "ترجمه با موفقیت انجام شد"
            } else {
                geminiConnected = false
                status = result
            }
        }
    }

    fun playGeminiSpeech() {
        if (geminiKey.isBlank()) {
            status = "ابتدا کلید Gemini را ذخیره کنید"
            return
        }

        if (translatedText.isBlank()) {
            status = "ابتدا متن را ترجمه کنید"
            return
        }

        aiLoading = true
        status = "در حال تولید صدای فارسی با Gemini..."

        scope.launch {
            try {
                val audioFile = withContext(Dispatchers.IO) {
                    val bytes = callWorkerSpeech(
                        translatedText,
                        geminiKey
                    )

                    val file = File(
                        context.cacheDir,
                        "safa_gemini_voice.wav"
                    )

                    file.writeBytes(bytes)
                    file
                }

                val item = MediaItem.fromUri(
                    Uri.fromFile(audioFile)
                )

                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.setMediaItem(item)
                exoPlayer.prepare()
                exoPlayer.play()

                aiLoading = false
                geminiConnected = true
                status = "صدای دوبله Gemini در حال پخش است"

            } catch (e: Exception) {
                aiLoading = false
                geminiConnected = false
                status = "خطای تولید صدا: ${e.message}"
            }
        }
    }

    fun lockAdultSection() {
        adultUnlocked = false
        adultPassword = ""
        showAdultSection = false
        adultChannels = emptyList()
    }

    LaunchedEffect(Unit) {
        loadCountry(countries.first())
    }

    BackHandler(enabled = fullScreen) {
        fullScreen = false
    }

    val filteredChannels = channels.filter {
        it.name.contains(search, ignoreCase = true) ||
            it.group.contains(search, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(10.dp)
    ) {

        // سربرگ
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "SAFA TV",
                    color = Crystal,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "تلویزیون جهانی با هوش مصنوعی",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            when {
                                testingGemini -> Gold
                                geminiConnected -> Color(0xFF35D07F)
                                else -> Color(0xFFEF5350)
                            },
                            RoundedCornerShape(50)
                        )
                )

                Text(
                    when {
                        testingGemini -> "آزمایش"
                        geminiConnected -> "متصل"
                        else -> "قطع"
                    },
                    color = Muted,
                    fontSize = 9.sp
                )
            }

            IconButton(onClick = { showAI = true }) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "هوش مصنوعی",
                    tint = Blue
                )
            }

            IconButton(onClick = {
                temporaryKey = geminiKey
                showSettings = true
            }) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "تنظیمات",
                    tint = Crystal
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "کشورها و زبان‌ها",
                color = Crystal,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )

            // بروزرسانی فهرست شبکه‌های کشور انتخاب‌شده
            TextButton(
                onClick = { refreshChannels() },
                enabled = !loading
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("بروزرسانی", fontSize = 11.sp)
            }
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(countries) { country ->
                Column(
                    modifier = Modifier
                        .padding(end = 7.dp)
                        .width(68.dp)
                        .background(
                            if (selectedCountry == country) {
                                Color(0xFF15527A)
                            } else {
                                Panel
                            },
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            loadCountry(country)
                        }
                        .padding(vertical = 6.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(country.flag, fontSize = 22.sp)

                    Text(
                        country.name,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .width(68.dp)
                        .background(
                            Color(0xFF43243D),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            adultPassword = ""
                            showAdultPin = true
                        }
                        .padding(vertical = 6.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🔒", fontSize = 22.sp)
                    Text(
                        "+۱۸",
                        color = Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (!fullScreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
                    .background(Color.Black, RoundedCornerShape(12.dp))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = exoPlayer
                            useController = true
                            resizeMode =
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShowBuffering(
                                PlayerView.SHOW_BUFFERING_ALWAYS
                            )
                        }
                    },
                    update = { it.player = exoPlayer }
                )

                IconButton(
                    onClick = { fullScreen = true },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "تمام صفحه",
                        tint = Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            selectedChannel?.name ?: "شبکه‌ای انتخاب نشده است",
            color = Crystal,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )

        Text(
            status,
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2
        )

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = Blue
            )
        }

        // کنترل صدای کوچک‌تر
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.VolumeDown,
                contentDescription = "صدا",
                tint = Crystal,
                modifier = Modifier.size(17.dp)
            )

            Slider(
                value = playerVolume,
                onValueChange = {
                    playerVolume = it
                    exoPlayer.volume = it
                },
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
                valueRange = 0f..1f
            )

            Text(
                "${(playerVolume * 100).toInt()}٪",
                color = Muted,
                fontSize = 9.sp,
                modifier = Modifier.width(30.dp)
            )
        }

        // جست‌وجوی جمع‌وجور کانال
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            label = {
                Text("جست‌وجوی کانال", fontSize = 11.sp)
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
            },
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(
                        onClick = { search = "" }
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "پاک کردن",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        )

        Spacer(Modifier.height(4.dp))

        Text(
            "شبکه‌ها: ${filteredChannels.size}",
            color = Crystal,
            fontSize = 12.sp
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(
                items = filteredChannels,
                key = { it.url }
            ) { channel ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(Panel, RoundedCornerShape(10.dp))
                        .clickable { playChannel(channel) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = Blue
                    )

                    Spacer(Modifier.width(10.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            channel.name,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )

                        if (channel.group.isNotBlank()) {
                            Text(
                                channel.group,
                                color = Muted,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Icon(
                        Icons.Default.PlayCircle,
                        contentDescription = "پخش",
                        tint = Crystal
                    )
                }
            }
        }
    }

    // تمام صفحه
    if (fullScreen) {
        Dialog(
            onDismissRequest = { fullScreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = exoPlayer
                            useController = true
                            resizeMode =
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShowBuffering(
                                PlayerView.SHOW_BUFFERING_ALWAYS
                            )
                        }
                    },
                    update = { it.player = exoPlayer }
                )

                IconButton(
                    onClick = { fullScreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .background(Panel, RoundedCornerShape(50))
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "خروج",
                        tint = Color.White
                    )
                }

                Text(
                    selectedChannel?.name ?: "SAFA TV",
                    color = Crystal,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                )
            }
        }
    }

    // تنظیمات
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Panel,
            title = {
                Text("تنظیمات SAFA TV", color = Crystal)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "اتصال Google Gemini از طریق سرور SAFA",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = temporaryKey,
                        onValueChange = {
                            temporaryKey = it
                            geminiConnected = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Gemini API Key") },
                        visualTransformation =
                            PasswordVisualTransformation()
                    )

                    Button(
                        onClick = {
                            geminiKey = temporaryKey.trim()
                            preferences.edit()
                                .putString("gemini_key", geminiKey)
                                .apply()

                            geminiConnected = false
                            status = "کلید Gemini ذخیره شد"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ذخیره کلید")
                    }

                    OutlinedButton(
                        onClick = {
                            geminiKey = temporaryKey.trim()
                            preferences.edit()
                                .putString("gemini_key", geminiKey)
                                .apply()
                            testGemini()
                        },
                        enabled = !testingGemini,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (testingGemini) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                        }

                        Text("آزمایش اتصال Gemini")
                    }

                    Text(
                        if (geminiConnected) {
                            "وضعیت: متصل"
                        } else {
                            "وضعیت: اتصال هنوز تأیید نشده"
                        },
                        color = if (geminiConnected) {
                            Color(0xFF35D07F)
                        } else {
                            Muted
                        },
                        fontSize = 12.sp
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = Muted
                    )

                    Text(
                        "فهرست شبکه اختصاصی M3U",
                        color = Crystal,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("آدرس M3U") }
                    )

                    Button(
                        onClick = { loadCustomPlaylist() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("دریافت فهرست اختصاصی")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("بستن", color = Crystal)
                }
            }
        )
    }

    // دستیار هوشمند
    if (showAI) {
        AlertDialog(
            onDismissRequest = { showAI = false },
            containerColor = Panel,
            title = {
                Text("دستیار هوشمند SAFA", color = Crystal)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = aiText,
                        onValueChange = { aiText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("متن برای ترجمه") },
                        minLines = 3
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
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
                                }

                                try {
                                    speechLauncher.launch(intent)
                                } catch (e: Exception) {
                                    status =
                                        "تشخیص گفتار در گوشی در دسترس نیست"
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Mic,
                                contentDescription = null
                            )
                            Text(" گفتار")
                        }

                        Spacer(Modifier.width(6.dp))

                        Button(
                            onClick = { translateWithGemini() },
                            enabled = !aiLoading
                        ) {
                            Text("ترجمه با Gemini")
                        }
                    }

                    if (aiLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(8.dp)
                        )
                    }

                    if (translatedText.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))

                        Text(
                            "نتیجه ترجمه:",
                            color = Crystal,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            translatedText,
                            color = Color.White,
                            modifier = Modifier.padding(top = 5.dp)
                        )

                        Button(
                            onClick = { playGeminiSpeech() },
                            enabled = !aiLoading,
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = null
                            )
                            Text(" پخش صدای دوبله Gemini")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAI = false }) {
                    Text("بستن", color = Crystal)
                }
            }
        )
    }

    // قفل بخش +۱۸
    if (showAdultPin) {
        AlertDialog(
            onDismissRequest = {
                showAdultPin = false
                adultPassword = ""
            },
            containerColor = Panel,
            title = {
                Text("ورود به بخش قفل‌شده", color = Crystal)
            },
            text = {
                OutlinedTextField(
                    value = adultPassword,
                    onValueChange = { adultPassword = it },
                    label = { Text("رمز ورود") },
                    singleLine = true,
                    visualTransformation =
                        PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (adultPassword == ADULT_PASSWORD) {
                            adultUnlocked = true
                            showAdultPin = false
                            showAdultSection = true
                        } else {
                            status = "رمز ورود اشتباه است"
                            adultPassword = ""
                        }
                    }
                ) {
                    Text("ورود", color = Crystal)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAdultPin = false
                        adultPassword = ""
                    }
                ) {
                    Text("لغو", color = Muted)
                }
            }
        )
    }

    // بخش قفل‌شده
    if (showAdultSection && adultUnlocked) {
        Dialog(
            onDismissRequest = { lockAdultSection() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Night)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "بخش قفل‌شده +۱۸",
                        color = Crystal,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(onClick = { lockAdultSection() }) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "قفل مجدد",
                            tint = Gold
                        )
                    }
                }

                Text(
                    "فقط آدرس فهرست قانونی و مجاز خودت را وارد کن.",
                    color = Muted,
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = adultPlaylistUrl,
                    onValueChange = { adultPlaylistUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("آدرس فهرست M3U") },
                    singleLine = true
                )

                Button(
                    onClick = { loadAdultPlaylist() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text("دریافت فهرست")
                }

                LazyColumn(
                    modifier = Modifier.weight(1f)
                ) {
                    items(
                        items = adultChannels,
                        key = { it.url }
                    ) { channel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(Panel, RoundedCornerShape(10.dp))
                                .clickable {
                                    playChannel(channel)
                                    lockAdultSection()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = Blue
                            )

                            Spacer(Modifier.width(10.dp))

                            Text(
                                channel.name,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )

                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Crystal
                            )
                        }
                    }
                }

                Button(
                    onClick = { lockAdultSection() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null
                    )
                    Text("قفل مجدد و خروج")
                }
            }
        }
    }
}

// اعتبارسنجی آدرس
private fun isValidHttpUrl(value: String): Boolean {
    return try {
        val url = URL(value.trim())
        url.protocol.equals("http", true) ||
            url.protocol.equals("https", true)
    } catch (e: Exception) {
        false
    }
}

// دریافت شبکه از Worker
private fun downloadChannels(
    code: String,
    isLanguage: Boolean
): List<TVChannel> {

    val type = if (isLanguage) "languages" else "countries"

    val address =
        "$WORKER_URL/channels?type=$type&code=$code"

    return downloadM3u(address)
}

// دانلود و پردازش M3U
private fun downloadM3u(address: String): List<TVChannel> {

    require(isValidHttpUrl(address)) {
        "آدرس فهرست معتبر نیست"
    }

    val connection =
        URL(address).openConnection() as HttpURLConnection

    connection.connectTimeout = 20000
    connection.readTimeout = 30000
    connection.requestMethod = "GET"
    connection.instanceFollowRedirects = true

    connection.setRequestProperty(
        "User-Agent",
        "SAFA-TV-Android/2.0"
    )

    try {
        val responseCode = connection.responseCode

        if (responseCode !in 200..299) {
            throw Exception("HTTP $responseCode")
        }

        val result = mutableListOf<TVChannel>()
        var channelName = ""
        var groupName = ""

        connection.inputStream
            .bufferedReader(Charsets.UTF_8)
            .use { reader ->

                reader.forEachLine { rawLine ->
                    val line = rawLine.trim()

                    if (line.startsWith("#EXTINF", true)) {
                        val commaIndex = line.lastIndexOf(",")

                        channelName = if (commaIndex >= 0) {
                            line.substring(commaIndex + 1).trim()
                        } else {
                            "شبکه ${result.size + 1}"
                        }

                        groupName = Regex(
                            "group-title=\"([^\"]*)\""
                        )
                            .find(line)
                            ?.groupValues
                            ?.getOrNull(1)
                            .orEmpty()

                    } else if (
                        line.startsWith("http://", true) ||
                        line.startsWith("https://", true)
                    ) {
                        result.add(
                            TVChannel(
                                name = channelName.ifBlank {
                                    "شبکه ${result.size + 1}"
                                },
                                url = line,
                                group = groupName
                            )
                        )

                        channelName = ""
                        groupName = ""
                    }
                }
            }

        return result

    } finally {
        connection.disconnect()
    }
}

// درخواست ترجمه به Worker
private fun callWorkerTranslate(
    input: String,
    apiKey: String
): String {

    val connection =
        URL("$WORKER_URL/translate")
            .openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 90000
    connection.doOutput = true

    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=UTF-8"
    )

    val body = JSONObject()
        .put("text", input)
        .put("api_key", apiKey)
        .toString()

    try {
        connection.outputStream.use {
            it.write(body.toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode

        val stream = if (responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val responseText = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()

        val json = JSONObject(responseText)

        if (responseCode !in 200..299) {
            throw Exception(
                json.optString(
                    "message",
                    "Worker HTTP $responseCode"
                )
            )
        }

        if (json.optString("status") != "success") {
            throw Exception(
                json.optString("message", "ترجمه ناموفق بود")
            )
        }

        return json.optString("translated_text")
            .ifBlank {
                throw Exception("پاسخ ترجمه خالی است")
            }

    } finally {
        connection.disconnect()
    }
}

// دریافت صدای تولیدشده از Gemini Worker
private fun callWorkerSpeech(
    input: String,
    apiKey: String
): ByteArray {

    val connection =
        URL("$WORKER_URL/speech")
            .openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 120000
    connection.doOutput = true

    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=UTF-8"
    )

    val body = JSONObject()
        .put("text", input)
        .put("api_key", apiKey)
        .toString()

    try {
        connection.outputStream.use {
            it.write(body.toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode

        if (responseCode !in 200..299) {
            val errorText = connection.errorStream
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            val message = try {
                JSONObject(errorText).optString(
                    "message",
                    "Speech HTTP $responseCode"
                )
            } catch (e: Exception) {
                "Speech HTTP $responseCode"
            }

            throw Exception(message)
        }

        val bytes = connection.inputStream.use {
            it.readBytes()
        }

        if (bytes.isEmpty()) {
            throw Exception("فایل صوتی خالی دریافت شد")
        }

        return bytes

    } finally {
        connection.disconnect()
    }
}
