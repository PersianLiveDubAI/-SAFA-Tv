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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.delay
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
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    val isTV = remember {
        context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_LEANBACK
        )
    }

    val countries = remember {
        listOf(
            Country("فارسی", "fas", true),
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

    var aiText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }

    var playerVolume by remember { mutableFloatStateOf(1f) }
    var retryCount by remember { mutableIntStateOf(0) }

    val exoPlayer = remember {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("SAFA-TV-Android/1.3")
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
                if (retryCount < 2) {
                    retryCount++

                    scope.launch {
                        delay(1500)
                        exoPlayer.prepare()
                        exoPlayer.play()
                    }
                } else {
                    status = "این شبکه قابل پخش نیست یا اتصال آن قطع شده است"
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    status = "پخش آماده است"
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
        TextToSpeech(context) { }
    }

    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    LaunchedEffect(fullScreen, isTV) {
        activity?.requestedOrientation = when {
            isTV -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            fullScreen -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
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
        loading = true
        status = "در حال دریافت شبکه‌های ${country.name}..."

        scope.launch {

            val result: List<TVChannel> =
                withContext(Dispatchers.IO) {
                    try {
                        downloadChannels(
                            country.code,
                            country.isLanguage
                        )
                    } catch (e: Exception) {
                        emptyList<TVChannel>()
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

    fun loadCustomPlaylist() {

        if (playlistUrl.isBlank()) {
            status = "آدرس M3U را وارد کنید"
            return
        }

        loading = true
        status = "در حال دریافت فهرست اختصاصی..."

        scope.launch {

            val result: List<TVChannel> =
                withContext(Dispatchers.IO) {
                    try {
                        downloadM3u(playlistUrl.trim())
                    } catch (e: Exception) {
                        emptyList<TVChannel>()
                    }
                }

            channels = result
            loading = false

            status = if (result.isEmpty()) {
                "فهرست دریافت نشد؛ آدرس را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun loadAdultPlaylist() {

        if (adultPlaylistUrl.isBlank()) {
            status = "آدرس فهرست را وارد کنید"
            return
        }

        loading = true

        scope.launch {

            val result: List<TVChannel> =
                withContext(Dispatchers.IO) {
                    try {
                        downloadM3u(adultPlaylistUrl.trim())
                    } catch (e: Exception) {
                        emptyList<TVChannel>()
                    }
                }

            adultChannels = result
            loading = false

            status = if (result.isEmpty()) {
                "فهرست دریافت نشد"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun playChannel(channel: TVChannel) {

        try {
            selectedChannel = channel
            retryCount = 0

            val mediaBuilder = MediaItem.Builder()
                .setUri(channel.url)

            if (channel.url.contains(".m3u8", ignoreCase = true)) {
                mediaBuilder.setMimeType(
                    MimeTypes.APPLICATION_M3U8
                )
            }

            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaItem(mediaBuilder.build())
            exoPlayer.prepare()
            exoPlayer.volume = playerVolume
            exoPlayer.playWhenReady = true

            fullScreen = true
            status = "در حال پخش: ${channel.name}"

        } catch (e: Exception) {
            status = "خطا در پخش شبکه"
        }
    }

    fun translateWithGemini() {

        if (geminiKey.isBlank()) {
            status = "ابتدا کلید Gemini را در تنظیمات وارد کنید"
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
        adultChannels = emptyList()
        showAdultSection = false
    }

    LaunchedEffect(Unit) {
        loadCountry(countries.first())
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
                .padding(14.dp),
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
                    fontSize = 12.sp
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
                .height(48.dp)
        ) {
            items(countries) { country ->

                Surface(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clickable {
                            search = ""
                            loadCountry(country)
                        },
                    color = if (selectedCountry == country) {
                        Blue
                    } else {
                        Panel
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        country.name,
                        color = Color.White,
                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 10.dp
                        ),
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // پخش‌کننده اصلی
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
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShowBuffering(
                                PlayerView.SHOW_BUFFERING_ALWAYS
                            )
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                    }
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

        Spacer(Modifier.height(6.dp))

        Text(
            selectedChannel?.name ?: "شبکه‌ای انتخاب نشده است",
            color = Crystal,
            fontWeight = FontWeight.Bold
        )

        Text(
            status,
            color = Muted,
            fontSize = 12.sp
        )

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = Blue
            )
        }

        // کنترل صدای پخش
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                Icons.Default.VolumeUp,
                contentDescription = "صدا",
                tint = Crystal
            )

            Slider(
                value = playerVolume,
                onValueChange = {
                    playerVolume = it
                    exoPlayer.volume = it
                },
                modifier = Modifier.weight(1f),
                valueRange = 0f..1f
            )
        }

        // جست‌وجو
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("جست‌وجوی شبکه") },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null
                )
            }
        )

        Spacer(Modifier.height(5.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                "شبکه‌ها: ${filteredChannels.size}",
                color = Crystal,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = {
                    showAdultPin = true
                    adultPassword = ""
                }
            ) {
                Text(
                    "بخش +۱۸ 🔒",
                    color = Gold
                )
            }
        }

        // فهرست شبکه‌ها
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
                        .background(
                            Panel,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            playChannel(channel)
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

        // ورود فهرست M3U
        OutlinedTextField(
            value = playlistUrl,
            onValueChange = { playlistUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("آدرس فهرست M3U اختصاصی") }
        )

        Button(
            onClick = { loadCustomPlaylist() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
        ) {
            Icon(
                Icons.Default.Download,
                contentDescription = null
            )
            Text(" دریافت فهرست اختصاصی")
        }
    }

    // تمام صفحه
    if (fullScreen) {

        Dialog(
            onDismissRequest = {
                fullScreen = false
            },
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
                    update = { view ->
                        view.player = exoPlayer
                    }
                )

                IconButton(
                    onClick = { fullScreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .background(
                            Panel,
                            RoundedCornerShape(50)
                        )
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "خروج از تمام صفحه",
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

    // تنظیمات Gemini
    if (showSettings) {

        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Panel,
            title = {
                Text(
                    "تنظیمات هوش مصنوعی",
                    color = Crystal
                )
            },
            text = {
                Column {

                    Text(
                        "کلید API گوگل Gemini را وارد کنید:",
                        color = Color.White
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = temporaryKey,
                        onValueChange = {
                            temporaryKey = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Gemini API Key") },
                        visualTransformation =
                            PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {

                TextButton(
                    onClick = {

                        geminiKey = temporaryKey.trim()

                        preferences.edit()
                            .putString("gemini_key", geminiKey)
                            .apply()

                        showSettings = false
                        status = "کلید Gemini ذخیره شد"
                    }
                ) {
                    Text("ذخیره", color = Crystal)
                }
            },
            dismissButton = {

                TextButton(
                    onClick = { showSettings = false }
                ) {
                    Text("بستن", color = Muted)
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
                Text(
                    "دستیار هوشمند SAFA",
                    color = Crystal
                )
            },
            text = {

                Column {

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
                            onClick = {
                                translateWithGemini()
                            }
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

                                tts.language = Locale("fa", "IR")

                                tts.speak(
                                    translatedText,
                                    TextToSpeech.QUEUE_FLUSH,
                                    null,
                                    "safa_translation"
                                )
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
                TextButton(
                    onClick = { showAI = false }
                ) {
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
                Text(
                    "ورود به بخش قفل‌شده",
                    color = Crystal
                )
            },
            text = {

                OutlinedTextField(
                    value = adultPassword,
                    onValueChange = {
                        adultPassword = it
                    },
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

    // بخش +۱۸ با فهرست قانونی و ورودی اختصاصی کاربر
    if (showAdultSection && adultUnlocked) {

        Dialog(
            onDismissRequest = {
                lockAdultSection()
            },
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

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        "بخش قفل‌شده +۱۸",
                        color = Crystal,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = {
                            lockAdultSection()
                        }
                    ) {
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
                    onValueChange = {
                        adultPlaylistUrl = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("آدرس فهرست M3U") },
                    singleLine = true
                )

                Button(
                    onClick = {
                        loadAdultPlaylist()
                    },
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
                                .background(
                                    Panel,
                                    RoundedCornerShape(10.dp)
                                )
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
                    onClick = {
                        lockAdultSection()
                    },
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
private fun downloadM3u(
    address: String
): List<TVChannel> {

    val connection =
        URL(address).openConnection() as HttpURLConnection

    connection.connectTimeout = 20000
    connection.readTimeout = 30000
    connection.requestMethod = "GET"
    connection.instanceFollowRedirects = true

    connection.setRequestProperty(
        "User-Agent",
        "SAFA-TV-Android/1.3"
    )

    try {

        val result = mutableListOf<TVChannel>()

        var channelName = ""
        var groupName = ""

        connection.inputStream.bufferedReader().use { reader ->

            reader.forEachLine { rawLine ->

                val line = rawLine.trim()

                if (line.startsWith("#EXTINF", ignoreCase = true)) {

                    val commaIndex = line.lastIndexOf(",")

                    channelName = if (commaIndex >= 0) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        "شبکه ${result.size + 1}"
                    }

                    groupName = Regex(
                        """group-title="([^"]*)""""
                    )
                        .find(line)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?: ""

                } else if (
                    line.startsWith("http", ignoreCase = true) &&
                    !line.startsWith("#")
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
                "gemini-2.5-flash:generateContent?key=$apiKey"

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
            output.write(
                requestBody.toByteArray(Charsets.UTF_8)
            )
        }

        val responseCode = connection.responseCode

        val responseStream = if (responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val responseText = responseStream
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: ""

        if (responseCode !in 200..299) {
            throw Exception("Gemini HTTP $responseCode")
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
