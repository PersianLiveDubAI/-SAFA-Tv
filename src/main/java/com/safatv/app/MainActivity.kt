package com.safatv.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Night = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFFA9C9DF)
private val Gold = Color(0xFF8FE8FF)
private const val ADULT_PASSWORD = "2027"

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
            .setUserAgent("SAFA-TV-Android/1.4")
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
                    Player.STATE_BUFFERING -> {
                        status = "در حال بارگذاری شبکه..."
                    }

                    Player.STATE_READY -> {
                        status = "پخش آماده است"
                    }

                    Player.STATE_ENDED -> {
                        status = "پخش شبکه پایان یافت"
                    }
                }
            }
        }

        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                ttsLanguageReady = true
            }
        }
    }

    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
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
                    downloadChannels(country.code, country.isLanguage)
                } catch (e: Exception) {
                    emptyList()
                }
            }

            channels = result
            loading = false
            selectedChannel = null

            status = if (result.isEmpty()) {
                "شبکه‌ای دریافت نشد؛ اینترنت یا فهرست را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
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

            // انتخاب شبکه باعث چرخش گوشی یا تمام‌صفحه شدن نمی‌شود.
            status = "در حال اتصال به ${channel.name}..."
        } catch (e: Exception) {
            status = "خطا در شروع پخش: ${e.message ?: "نامشخص"}"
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
                    callGemini("فقط کلمه OK را بنویس.", geminiKey)
                } catch (e: Exception) {
                    "ERROR: ${e.message ?: "ارتباط ناموفق"}"
                }
            }

            testingGemini = false
            geminiConnected = !result.startsWith("ERROR:")

            status = if (geminiConnected) {
                "اتصال Gemini با موفقیت آزمایش شد"
            } else {
                "اتصال Gemini ناموفق بود: ${result.removePrefix("ERROR: ")}"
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
                    callGemini(aiText, geminiKey)
                } catch (e: Exception) {
                    "خطا در ارتباط با Gemini: ${e.message}"
                }
            }

            translatedText = result
            aiLoading = false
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
            .padding(12.dp)
    ) {

        // سربرگ
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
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

            // چراغ وضعیت واقعی Gemini
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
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

        Spacer(Modifier.height(10.dp))

        Text(
            "کشورها و زبان‌ها",
            color = Crystal,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(6.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp),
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
                        .padding(vertical = 7.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        country.flag,
                        fontSize = 23.sp
                    )

                    Text(
                        country.name,
                        color = Color.White,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            // بخش قفل‌دار در انتهای فهرست کشورها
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
                        .padding(vertical = 7.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🔒", fontSize = 23.sp)
                    Text(
                        "+۱۸",
                        color = Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // پخش‌کننده داخل صفحه
        if (!fullScreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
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

        Spacer(Modifier.height(5.dp))

        Text(
            selectedChannel?.name ?: "شبکه‌ای انتخاب نشده است",
            color = Crystal,
            fontWeight = FontWeight.Bold
        )

        Text(
            status,
            color = Muted,
            fontSize = 11.sp,
            maxLines = 2
        )

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = Blue
            )
        }

        // کنترل صدای جمع‌وجور
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.VolumeDown,
                contentDescription = "کم کردن صدا",
                tint = Crystal,
                modifier = Modifier.size(19.dp)
            )

            Slider(
                value = playerVolume,
                onValueChange = {
                    playerVolume = it
                    exoPlayer.volume = it
                },
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
                valueRange = 0f..1f
            )

            Text(
                "${(playerVolume * 100).toInt()}٪",
                color = Muted,
                fontSize = 10.sp,
                modifier = Modifier.width(34.dp)
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("جست‌وجوی شبکه") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null)
            }
        )

        Spacer(Modifier.height(5.dp))

        Text(
            "شبکه‌ها: ${filteredChannels.size}",
            color = Crystal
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
                        .padding(12.dp),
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
                            fontWeight = FontWeight.Medium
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

    // نمایش تمام‌صفحه بدون تغییر جهت گوشی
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

    // تنظیمات Gemini و فهرست M3U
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
                        "اتصال هوش مصنوعی Google Gemini",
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
                            "وضعیت: هنوز اتصال تأیید نشده"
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

    // هوش مصنوعی و ترجمه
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
                            onClick = { translateWithGemini() }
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
                            onClick = {
                                val languageResult =
                                    tts.setLanguage(Locale("fa", "IR"))

                                if (
                                    languageResult ==
                                    TextToSpeech.LANG_MISSING_DATA ||
                                    languageResult ==
                                    TextToSpeech.LANG_NOT_SUPPORTED
                                ) {
                                    status =
                                        "صدای فارسی در موتور گفتار گوشی موجود نیست"
                                } else {
                                    tts.speak(
                                        translatedText,
                                        TextToSpeech.QUEUE_FLUSH,
                                        null,
                                        "safa_translation"
                                    )
                                }
                            },
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = null
                            )
                            Text(" پخش صوتی ترجمه")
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

    // بخش قفل‌شده با فهرست مجاز کاربر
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

// وضعیت آماده بودن موتور گفتار
private var ttsLanguageReady = false

private fun isValidHttpUrl(value: String): Boolean {
    return try {
        val url = URL(value.trim())
        url.protocol.equals("http", true) ||
            url.protocol.equals("https", true)
    } catch (e: Exception) {
        false
    }
}

// دریافت شبکه‌های کشور یا زبان
private fun downloadChannels(
    code: String,
    isLanguage: Boolean
): List<TVChannel> {
    val address = if (isLanguage) {
        "https://iptv-org.github.io/iptv/languages/$code.m3u"
    } else {
        "https://iptv-org.github.io/iptv/countries/${code.lowercase()}.m3u"
    }

    return downloadM3u(address)
}

// دانلود و پردازش فهرست M3U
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
        "SAFA-TV-Android/1.4"
    )

    try {
        val responseCode = connection.responseCode

        if (responseCode !in 200..299) {
            throw Exception("HTTP $responseCode")
        }

        val result = mutableListOf<TVChannel>()
        var channelName = ""
        var groupName = ""

        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            reader.forEachLine { rawLine ->
                val line = rawLine.trim()

                if (line.startsWith("#EXTINF", ignoreCase = true)) {
                    val commaIndex = line.lastIndexOf(",")

                    channelName = if (commaIndex >= 0) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        "شبکه ${result.size + 1}"
                    }

                    groupName = Regex("""group-title="([^"]*)"""")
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

// ارتباط با Google Gemini
private fun callGemini(
    input: String,
    apiKey: String
): String {

    val address =
        "https://generativelanguage.googleapis.com/v1beta/models/" +
            "gemini-2.5-flash:generateContent"

    val connection =
        URL(address).openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 60000
    connection.doOutput = true

    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=UTF-8"
    )
    connection.setRequestProperty(
        "x-goog-api-key",
        apiKey
    )

    val prompt = """
        متن زیر را به فارسی روان ترجمه کن.
        اگر متن فارسی است، آن را روان و قابل فهم بازنویسی کن.
        فقط نتیجه را برگردان:

        $input
    """.trimIndent()

    val requestBody = JSONObject()
        .put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", prompt)
                    )
                )
            )
        )
        .toString()

    try {
        connection.outputStream.use { output ->
            output.write(requestBody.toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode

        val responseStream = if (responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val responseText = responseStream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()

        if (responseCode !in 200..299) {
            val message = try {
                JSONObject(responseText)
                    .optJSONObject("error")
                    ?.optString("message")
            } catch (e: Exception) {
                null
            }

            throw Exception(
                message?.takeIf { it.isNotBlank() }
                    ?: "Gemini HTTP $responseCode"
            )
        }

        val json = JSONObject(responseText)

        val parts = json
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return "پاسخی از Gemini دریافت نشد"

        val output = StringBuilder()

        for (i in 0 until parts.length()) {
            val text = parts
                .optJSONObject(i)
                ?.optString("text")
                .orEmpty()

            if (text.isNotBlank()) {
                output.append(text)
            }
        }

        return output.toString().ifBlank {
            "پاسخی از Gemini دریافت نشد"
        }

    } finally {
        connection.disconnect()
    }
}
