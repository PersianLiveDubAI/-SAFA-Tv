package com.safatv.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.ViewGroup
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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

private const val WORKER_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

private val Navy = Color(0xFF041321)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val Crystal = Color(0xFFBDEFFF)
private val Gold = Color(0xFFFFD978)
private val Green = Color(0xFF35D07F)
private val Red = Color(0xFFFF5252)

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
    Country("اسپانیا", "es"),
    Country("هلند", "nl"),
    Country("بلژیک", "be"),
    Country("سوئیس", "ch"),
    Country("اتریش", "at"),
    Country("سوئد", "se"),
    Country("نروژ", "no"),
    Country("دانمارک", "dk"),
    Country("فنلاند", "fi"),
    Country("یونان", "gr"),
    Country("پرتغال", "pt"),
    Country("لهستان", "pl"),
    Country("اوکراین", "ua"),
    Country("مصر", "eg"),
    Country("مراکش", "ma"),
    Country("آفریقای جنوبی", "za"),
    Country("برزیل", "br"),
    Country("مکزیک", "mx"),
    Country("اندونزی", "id"),
    Country("تایلند", "th"),
    Country("سنگاپور", "sg"),
    Country("عربستان", "sa"),
    Country("قطر", "qa"),
    Country("کویت", "kw"),
    Country("لبنان", "lb")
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
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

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
    var status by remember { mutableStateOf("به SAFA TV خوش آمدید") }
    var playerStatus by remember { mutableStateOf("آماده پخش") }

    var loading by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }

    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }

    var playlistUrl by remember { mutableStateOf("") }

    var aiKey by remember {
        mutableStateOf(
            prefs.getString("gemini_key", "") ?: ""
        )
    }

    var aiInput by remember { mutableStateOf("") }
    var aiOutput by remember { mutableStateOf("") }

    var geminiConnected by remember {
        mutableStateOf<Boolean?>(null)
    }

    var channelVolume by remember {
        mutableFloatStateOf(1f)
    }

    var dubVolume by remember {
        mutableFloatStateOf(1f)
    }

    var reduceOriginalDuringDub by remember {
        mutableStateOf(true)
    }

    var ttsReady by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    val voicePlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            mainHandler.post {
                ttsReady = result == TextToSpeech.SUCCESS
            }
        }
    }

    DisposableEffect(Unit) {

        val listener = object : Player.Listener {

            override fun onPlayerError(error: PlaybackException) {
                playerStatus =
                    "خطای پخش: ${error.errorCodeName}"
            }

            override fun onPlaybackStateChanged(state: Int) {
                playerStatus = when (state) {
                    Player.STATE_BUFFERING -> "در حال بارگذاری..."
                    Player.STATE_READY -> "پخش آماده است"
                    Player.STATE_ENDED -> "پخش پایان یافت"
                    else -> playerStatus
                }
            }
        }

        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            player.release()
            voicePlayer.release()
            tts.shutdown()
        }
    }

    fun play(channel: TVChannel) {

        if (channel.url.isBlank()) {
            status = "آدرس شبکه معتبر نیست"
            return
        }

        selectedChannel = channel
        playerStatus = "در حال اتصال به ${channel.name}"

        try {
            player.setMediaItem(
                MediaItem.fromUri(channel.url)
            )
            player.prepare()
            player.playWhenReady = true
            player.volume = channelVolume
        } catch (e: Exception) {
            playerStatus = "خطا در شروع پخش"
        }
    }

    fun closePlayer() {
        player.pause()
        player.stop()
        voicePlayer.stop()
        player.volume = channelVolume
        selectedChannel = null
    }

    BackHandler(
        enabled = selectedChannel != null ||
                showAi || showPlaylist
    ) {
        when {
            selectedChannel != null -> closePlayer()
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->

        val spoken = result.data?.getStringArrayListExtra(
            RecognizerIntent.EXTRA_RESULTS
        )

        if (!spoken.isNullOrEmpty()) {
            aiInput = spoken[0]
        }
    }

    fun startSpeechRecognition() {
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
            status = "تشخیص گفتار در دسترس نیست"
        }
    }

    fun speak(text: String) {

        if (text.isBlank()) return

        if (!ttsReady) {
            status = "موتور گفتار هنوز آماده نیست"
            return
        }

        try {
            var languageResult = tts.setLanguage(
                Locale("fa", "IR")
            )

            if (
                languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                languageResult = tts.setLanguage(
                    Locale.getDefault()
                )
            }

            if (
                languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                status = "صدای فارسی روی دستگاه نصب نیست"
                return
            }

            tts.setSpeechRate(1.0f)
            tts.setPitch(1.0f)

            if (reduceOriginalDuringDub) {
                player.volume = channelVolume * 0.12f
            }

            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {

                    override fun onStart(utteranceId: String?) {
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            player.volume = channelVolume
                        }
                    }

                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            player.volume = channelVolume
                        }
                    }
                }
            )

            tts.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "safa_voice"
            )

            status = "صدای فارسی در حال پخش است"

        } catch (e: Exception) {
            player.volume = channelVolume
            status = "خطای موتور گفتار"
        }
    }

    fun checkGemini() {

        if (aiKey.isBlank()) {
            geminiConnected = false
            status = "ابتدا کلید Gemini را وارد کنید"
            return
        }

        aiBusy = true
        status = "در حال آزمایش اتصال Gemini..."

        scope.launch {

            try {

                val result = withContext(Dispatchers.IO) {
                    callWorkerTranslate(
                        "فقط بنویس: متصل",
                        aiKey
                    )
                }

                geminiConnected = result.isNotBlank()

                status = if (geminiConnected == true) {
                    "اتصال Gemini برقرار است"
                } else {
                    "پاسخ Gemini خالی است"
                }

            } catch (e: Exception) {

                geminiConnected = false
                status =
                    "اتصال Gemini ناموفق: ${e.message ?: "خطا"}"

            } finally {
                aiBusy = false
            }
        }
    }

    fun loadCountry(country: Country) {

        selectedCountry = country
        loading = true
        status = "در حال دریافت شبکه‌های ${country.name}..."

        scope.launch {

            try {

                val result = withContext(Dispatchers.IO) {

                    val url = if (country.code == "fas") {
                        "$WORKER_URL/channels?type=languages&code=fas"
                    } else {
                        "$WORKER_URL/channels?type=countries&code=${country.code}"
                    }

                    downloadM3u(url)
                }

                channels = result

                status = if (result.isEmpty()) {
                    "شبکه‌ای دریافت نشد"
                } else {
                    "${result.size} شبکه دریافت شد"
                }

            } catch (e: Exception) {

                channels = emptyList()
                status =
                    "خطا در دریافت شبکه‌ها: ${e.message ?: "نامشخص"}"

            } finally {
                loading = false
            }
        }
    }

    fun refreshChannels() {
        loadCountry(selectedCountry)
    }

    fun addCustomPlaylist(url: String) {

        if (
            !url.startsWith("https://") &&
            !url.startsWith("http://")
        ) {
            status = "آدرس باید با http یا https شروع شود"
            return
        }

        loading = true

        scope.launch {

            try {

                val result = withContext(Dispatchers.IO) {
                    downloadM3u(url)
                }

                channels = (
                    channels + result
                ).distinctBy { it.url }

                status = "${result.size} شبکه اضافه شد"
                showPlaylist = false

            } catch (e: Exception) {

                status =
                    "دریافت فهرست ناموفق بود: ${e.message ?: "خطا"}"

            } finally {
                loading = false
            }
        }
    }

    fun translateText() {

        if (aiKey.isBlank()) {
            status = "ابتدا کلید Gemini را ذخیره کنید"
            return
        }

        if (aiInput.isBlank()) {
            status = "متنی برای ترجمه وارد کنید"
            return
        }

        aiBusy = true
        aiOutput = ""
        status = "در حال ترجمه با Gemini..."

        scope.launch {

            try {

                val translated = withContext(Dispatchers.IO) {
                    callWorkerTranslate(
                        aiInput,
                        aiKey
                    )
                }

                aiOutput = translated
                geminiConnected = true
                status = "ترجمه با موفقیت انجام شد"

            } catch (e: Exception) {

                geminiConnected = false
                status =
                    "خطای ترجمه: ${e.message ?: "نامشخص"}"

            } finally {
                aiBusy = false
            }
        }
    }

    fun saveGeminiKey() {

        prefs.edit()
            .putString("gemini_key", aiKey.trim())
            .apply()

        aiKey = aiKey.trim()
        geminiConnected = null

        checkGemini()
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

            // سربرگ کریستالی

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        GlassBrush(),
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

                Column(
                    horizontalAlignment = Alignment.End
                ) {

                    Button(
                        onClick = { showAi = true }
                    ) {
                        Text("هوش مصنوعی")
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        val lightColor = when (geminiConnected) {
                            true -> Green
                            false -> Red
                            null -> Gold
                        }

                        Box(
                            Modifier
                                .size(10.dp)
                                .background(
                                    lightColor,
                                    CircleShape
                                )
                        )

                        Spacer(Modifier.width(5.dp))

                        Text(
                            when (geminiConnected) {
                                true -> "Gemini متصل"
                                false -> "Gemini قطع"
                                null -> "بررسی‌نشده"
                            },
                            color = Crystal,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // انتخاب کشورها

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    "شبکه‌های کشورها",
                    color = Gold,
                    fontWeight = FontWeight.Bold
                )

                OutlinedButton(
                    onClick = { refreshChannels() },
                    enabled = !loading
                ) {
                    Text("⟳ به‌روزرسانی شبکه‌ها")
                }
            }

            Spacer(Modifier.height(6.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {

                items(countries) { country ->

                    val selected =
                        selectedCountry.code == country.code

                    FilterChip(
                        selected = selected,
                        onClick = {
                            loadCountry(country)
                        },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Text(
                                    flagFor(country.code),
                                    style = MaterialTheme.typography.titleLarge
                                )

                                Spacer(Modifier.width(5.dp))

                                Text(country.name)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor =
                                Color(0xFF244B65),
                            selectedLabelColor = Gold,
                            labelColor = Crystal
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // جست‌وجوی شبکه

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("جست‌وجوی شبکه") },
                singleLine = true
            )

            Spacer(Modifier.height(7.dp))

            Text(
                status,
                color = Crystal,
                style = MaterialTheme.typography.bodySmall
            )

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Blue
                )
            }

            Spacer(Modifier.height(6.dp))

            // پخش‌کننده

            if (selectedChannel != null) {

                val current = selectedChannel!!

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
                            horizontalArrangement =
                                Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Text(
                                current.name,
                                color = Gold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )

                            TextButton(
                                onClick = { closePlayer() }
                            ) {
                                Text("بستن")
                            }
                        }

                        AndroidView(
                            factory = { viewContext ->

                                PlayerView(viewContext).apply {
                                    this.player = player
                                    useController = true
                                    resizeMode =
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )

                        Text(
                            playerStatus,
                            color = Crystal,
                            modifier = Modifier.padding(8.dp)
                        )

                        Text(
                            "صدای شبکه: ${(channelVolume * 100).toInt()}٪",
                            color = Gold,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )

                        Slider(
                            value = channelVolume,
                            onValueChange = {
                                channelVolume = it
                                player.volume = it
                            },
                            valueRange = 0f..1f
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Checkbox(
                                checked = reduceOriginalDuringDub,
                                onCheckedChange = {
                                    reduceOriginalDuringDub = it
                                }
                            )

                            Text(
                                "کاهش صدای شبکه هنگام دوبله",
                                color = Crystal
                            )
                        }

                        Text(
                            "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                            color = Gold,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )

                        Slider(
                            value = dubVolume,
                            onValueChange = {
                                dubVolume = it
                                tts.setSpeechRate(1.0f)
                            },
                            valueRange = 0f..1f
                        )

                        Button(
                            onClick = {
                                if (aiOutput.isNotBlank()) {
                                    speak(aiOutput)
                                } else {
                                    status = "ابتدا متن ترجمه‌شده را آماده کنید"
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                        ) {
                            Text("🔊 پخش صدای دوبله")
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
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {

                    items(visibleChannels) { channel ->

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    play(channel)
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = Panel
                            ),
                            shape = RoundedCornerShape(13.dp)
                        ) {

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(13.dp),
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
                                "برای دریافت شبکه‌ها کشور موردنظر را انتخاب کنید.",
                                color = Crystal,
                                modifier = Modifier.padding(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // پنجره هوش مصنوعی

        if (showAi) {

            AlertDialog(
                onDismissRequest = {
                    showAi = false
                },
                title = {
                    Text(
                        "هوش مصنوعی Google Gemini",
                        color = Gold
                    )
                },
                text = {

                    Column(
                        verticalArrangement = Arrangement.spacedBy(9.dp)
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
                                saveGeminiKey()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !aiBusy
                        ) {
                            Text("ذخیره کلید و بررسی اتصال")
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Box(
                                Modifier
                                    .size(11.dp)
                                    .background(
                                        when (geminiConnected) {
                                            true -> Green
                                            false -> Red
                                            null -> Gold
                                        },
                                        CircleShape
                                    )
                            )

                            Spacer(Modifier.width(7.dp))

                            Text(
                                when (geminiConnected) {
                                    true -> "Gemini متصل است"
                                    false -> "Gemini قطع است"
                                    null -> "وضعیت بررسی نشده"
                                },
                                color = Crystal
                            )

                            Spacer(Modifier.weight(1f))

                            TextButton(
                                onClick = { checkGemini() },
                                enabled = !aiBusy
                            ) {
                                Text("آزمایش")
                            }
                        }

                        OutlinedTextField(
                            value = aiInput,
                            onValueChange = {
                                aiInput = it
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text("متن برای ترجمه")
                            },
                            minLines = 3
                        )

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(7.dp)
                        ) {

                            OutlinedButton(
                                onClick = {
                                    startSpeechRecognition()
                                }
                            ) {
                                Text("🎙 گفتار")
                            }

                            Button(
                                onClick = {
                                    translateText()
                                },
                                enabled = !aiBusy
                            ) {
                                Text(
                                    if (aiBusy) {
                                        "در حال پردازش..."
                                    } else {
                                        "ترجمه فارسی"
                                    }
                                )
                            }
                        }

                        if (aiOutput.isNotBlank()) {

                            Text(
                                "نتیجه ترجمه:",
                                color = Gold,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                aiOutput,
                                color = Crystal
                            )

                            Button(
                                onClick = {
                                    speak(aiOutput)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("🔊 پخش صدای فارسی")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showAi = false
                        }
                    ) {
                        Text("بستن")
                    }
                },
                containerColor = Panel
            )
        }

        // افزودن فهرست شبکه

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
                            Text("آدرس فایل M3U")
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            addCustomPlaylist(playlistUrl)
                        }
                    ) {
                        Text("دریافت")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showPlaylist = false
                        }
                    ) {
                        Text("لغو")
                    }
                },
                containerColor = Panel
            )
        }
    }
}

// پرچم کشورهای جهان

private fun flagFor(code: String): String {

    if (code == "fas") return "🌐"

    val normalized = code.lowercase(Locale.ROOT)

    if (normalized.length != 2) return "🌐"

    return normalized.uppercase(Locale.ROOT)
        .map { character ->
            String(
                Character.toChars(
                    0x1F1E6 + character.code - 65
                )
            )
        }
        .joinToString("")
}

// پس‌زمینه شیشه‌ای کریستالی

@Composable
private fun GlassBrush(): Brush {

    return Brush.horizontalGradient(
        listOf(
            Color(0xEE17435C),
            Color(0xDD315C78),
            Color(0xDD6C5527),
            Color(0xEE0A2039)
        )
    )
}

// دریافت و تبدیل فهرست M3U

private fun downloadM3u(address: String): List<TVChannel> {

    val connection =
        (URL(address).openConnection() as HttpURLConnection).apply {

            connectTimeout = 20000
            readTimeout = 30000
            requestMethod = "GET"

            setRequestProperty(
                "User-Agent",
                "SAFA-TV/4.2.0"
            )
        }

    try {

        val code = connection.responseCode

        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }

        val output = mutableListOf<TVChannel>()

        var name = ""
        var group = ""

        connection.inputStream
            .bufferedReader(Charsets.UTF_8)
            .use { reader ->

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
                                .substringAfterLast(",", "شبکه بدون نام")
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
            }

        return output

    } finally {
        connection.disconnect()
    }
}

// ترجمه از طریق سرور SAFA و Gemini

private fun callWorkerTranslate(
    input: String,
    apiKey: String
): String {

    val connection =
        (URL("$WORKER_URL/translate").openConnection()
                as HttpURLConnection).apply {

            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 90000
            doOutput = true

            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )
        }

    try {

        val body = JSONObject()
            .put("text", input)
            .put("api_key", apiKey)

        connection.outputStream.use {
            it.write(
                body.toString().toByteArray(Charsets.UTF_8)
            )
        }

        val code = connection.responseCode

        val stream = if (code in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val response = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: throw IllegalStateException("پاسخ سرور خالی است")

        val result = JSONObject(response)

        if (code !in 200..299) {

            val message = result.optString(
                "error",
                "خطای سرور: HTTP $code"
            )

            throw IllegalStateException(message)
        }

        if (!result.optBoolean("success", false)) {

            throw IllegalStateException(
                result.optString(
                    "error",
                    "ترجمه ناموفق بود"
                )
            )
        }

        return result.optString(
            "translated_text",
            ""
        ).ifBlank {
            throw IllegalStateException("متن ترجمه‌شده خالی است")
        }

    } finally {
        connection.disconnect()
    }
}
