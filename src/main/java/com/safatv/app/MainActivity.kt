package com.safatv.app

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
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
import java.net.URLEncoder
import java.util.Locale

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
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

private val Navy = Color(0xFF041321)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val Crystal = Color(0xFFBDEFFF)
private val Glass = Color(0xCC123B59)

private fun countryFlag(code: String): String {
    if (code == "fas") return "🌐"

    val normalized = code.uppercase(Locale.ROOT)

    if (normalized.length != 2) return "🌍"

    val first = normalized[0].code - 'A'.code + 0x1F1E6
    val second = normalized[1].code - 'A'.code + 0x1F1E6

    return String(Character.toChars(first)) +
        String(Character.toChars(second))
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    secondary = Crystal,
                    background = Navy,
                    surface = Panel
                )
            ) {
                SafaScreen(
                    setLandscape = {
                        requestedOrientation =
                            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    },
                    setPortrait = {
                        requestedOrientation =
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                )
            }
        }
    }
}

@Composable
fun SafaScreen(
    setLandscape: () -> Unit,
    setPortrait: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var filtered by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var selectedCountry by remember {
        mutableStateOf(countries.first())
    }

    var selectedChannel by remember {
        mutableStateOf<TVChannel?>(null)
    }

    var query by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf("به SAFA TV خوش آمدید")
    }

    var busy by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var fullPlayer by remember { mutableStateOf(false) }

    var aiKey by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiResponse by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    var playlistUrl by remember { mutableStateOf("") }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    val tts = remember {
        TextToSpeech(context) { }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
            tts.shutdown()
        }
    }

    fun closePlayer() {
        fullPlayer = false
        player.pause()
        setPortrait()
    }

    BackHandler(enabled = fullPlayer) {
        closePlayer()
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->

        val words = result.data?.getStringArrayListExtra(
            RecognizerIntent.EXTRA_RESULTS
        )

        if (!words.isNullOrEmpty()) {
            aiPrompt = words[0]
            status = "گفتار دریافت شد"
        }
    }

    fun recognizeSpeech() {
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

        } catch (_: Exception) {
            status = "تشخیص گفتار در دسترس نیست"
        }
    }

    fun speakText(text: String) {
        if (text.isNotBlank()) {
            tts.language = Locale("fa", "IR")

            tts.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "safa-speech"
            )
        }
    }

    suspend fun loadPlaylist(
        url: String,
        country: String
    ) {
        busy = true
        status = "در حال دریافت فهرست شبکه‌ها..."

        try {
            val loaded: List<TVChannel> =
                withContext(Dispatchers.IO) {

                    val connection =
                        URL(url).openConnection()
                            as HttpURLConnection

                    connection.connectTimeout = 15000
                    connection.readTimeout = 25000

                    connection.setRequestProperty(
                        "User-Agent",
                        "SAFA-TV/1.1"
                    )

                    try {
                        val text = connection.inputStream
                            .bufferedReader()
                            .use { it.readText() }

                        parseM3u(text, country)

                    } finally {
                        connection.disconnect()
                    }
                }

            channels = (
                channels.filterNot {
                    it.country == country
                } + loaded
            ).distinctBy {
                it.url
            }

            filtered = loaded
            selectedChannel = null

            status = if (loaded.isEmpty()) {
                "شبکه‌ای در این فهرست پیدا نشد"
            } else {
                "${loaded.size} شبکه دریافت شد"
            }

        } catch (_: Exception) {
            status =
                "دریافت شبکه ناموفق بود؛ اینترنت یا لینک را بررسی کنید"

        } finally {
            busy = false
        }
    }

    fun selectCountry(country: Country) {
        selectedCountry = country
        query = ""

        val url = if (country.code == "fas") {
            "https://iptv-org.github.io/iptv/languages/fas.m3u"
        } else {
            "https://iptv-org.github.io/iptv/countries/${country.code}.m3u"
        }

        scope.launch {
            loadPlaylist(url, country.code)
        }
    }

    fun playChannel(channel: TVChannel) {
        try {
            selectedChannel = channel

            player.setMediaItem(
                MediaItem.fromUri(channel.url)
            )

            player.prepare()
            player.play()

            fullPlayer = true
            setLandscape()

            status = "در حال پخش: ${channel.name}"

        } catch (_: Exception) {
            status = "پخش این شبکه ممکن نیست"
        }
    }

    fun filterChannels(text: String) {
        query = text

        filtered = channels.filter {
            it.name.contains(
                text,
                ignoreCase = true
            )
        }
    }

    suspend fun askGemini(
        prompt: String,
        key: String
    ): String {

        return withContext(Dispatchers.IO) {

            val model = "gemini-2.5-flash"

            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    "$model:generateContent?key=" +
                    URLEncoder.encode(key, "UTF-8")

            val connection =
                URL(endpoint).openConnection()
                    as HttpURLConnection

            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 60000
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )

            try {
                val body = JSONObject().apply {

                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put(
                                "parts",
                                JSONArray().put(
                                    JSONObject().put(
                                        "text",
                                        "به فارسی پاسخ بده:\n$prompt"
                                    )
                                )
                            )
                        )
                    )
                }

                connection.outputStream.use {
                    it.write(
                        body.toString()
                            .toByteArray(Charsets.UTF_8)
                    )
                }

                val code = connection.responseCode

                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = stream
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: ""

                if (code !in 200..299) {
                    throw Exception(
                        "خطای Gemini: HTTP $code"
                    )
                }

                JSONObject(response)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

            } finally {
                connection.disconnect()
            }
        }
    }

    LaunchedEffect(Unit) {

        aiKey = context.getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        ).getString("gemini_key", "") ?: ""

        loadPlaylist(
            "https://iptv-org.github.io/iptv/languages/fas.m3u",
            "fas"
        )
    }

    // پخش تمام صفحه افقی

    if (fullPlayer) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Navy)
                    .padding(
                        horizontal = 12.dp,
                        vertical = 5.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    "SAFA TV",
                    color = Crystal,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.weight(1f))

                Text(
                    selectedChannel?.name ?: "پخش شبکه",
                    color = Color.White
                )

                Spacer(Modifier.width(12.dp))

                TextButton(
                    onClick = { closePlayer() }
                ) {
                    Text(
                        "بازگشت",
                        color = Crystal
                    )
                }
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),

                factory = { viewContext ->

                    PlayerView(viewContext).apply {
                        useController = true

                        resizeMode =
                            AspectRatioFrameLayout.RESIZE_MODE_FIT

                        this.player = player
                    }
                },

                update = { view ->
                    view.player = player
                }
            )
        }

        return
    }

    // صفحه اصلی عمودی

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0A2B47),
                        Navy,
                        Color(0xFF06101D)
                    )
                )
            )
            .padding(12.dp)
    ) {

        // سربرگ

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Column {

                Text(
                    "SAFA TV",
                    color = Crystal,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    "تلویزیون جهانی و دوبله هوشمند",
                    color = Color.LightGray
                )
            }

            Button(
                onClick = {
                    showAi = !showAi
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF17618A)
                )
            ) {
                Text("✧ هوش مصنوعی")
            }
        }

        Spacer(Modifier.height(10.dp))

        // دکمه‌ها

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Button(
                onClick = {
                    showPlaylist = true
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Glass
                )
            ) {
                Text("＋ افزودن فهرست")
            }

            Button(
                onClick = {
                    recognizeSpeech()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Glass
                )
            ) {
                Text("🎙 تشخیص گفتار")
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            status,
            color = Blue
        )

        // منوی هوش مصنوعی

        if (showAi) {

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Glass
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 8.dp
                )
            ) {

                Column(
                    modifier = Modifier.padding(12.dp)
                ) {

                    Text(
                        "✧ تنظیمات هوش مصنوعی Gemini",
                        color = Crystal,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = aiKey,
                        onValueChange = {
                            aiKey = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("کلید API گوگل Gemini")
                        },
                        singleLine = true
                    )

                    Button(
                        onClick = {

                            context.getSharedPreferences(
                                "safa_settings",
                                Context.MODE_PRIVATE
                            ).edit()
                                .putString(
                                    "gemini_key",
                                    aiKey
                                )
                                .apply()

                            status = "کلید Gemini ذخیره شد"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ذخیره کلید")
                    }

                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = {
                            aiPrompt = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("متن برای ترجمه یا پرسش")
                        }
                    )

                    Button(
                        enabled = !aiBusy &&
                            aiPrompt.isNotBlank() &&
                            aiKey.isNotBlank(),

                        onClick = {

                            scope.launch {

                                aiBusy = true
                                aiResponse = ""

                                try {
                                    aiResponse = askGemini(
                                        aiPrompt,
                                        aiKey
                                    )

                                    status =
                                        "پاسخ Gemini دریافت شد"

                                } catch (e: Exception) {

                                    aiResponse =
                                        "خطا در ارتباط با Gemini: ${e.message}"

                                    status =
                                        "ارتباط با هوش مصنوعی ناموفق بود"

                                } finally {
                                    aiBusy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (aiBusy) {
                                "در حال پردازش..."
                            } else {
                                "ارسال به Gemini"
                            }
                        )
                    }

                    if (aiResponse.isNotBlank()) {

                        Text(
                            aiResponse,
                            color = Crystal,
                            modifier = Modifier.padding(8.dp)
                        )

                        Button(
                            onClick = {
                                speakText(aiResponse)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🔊 خواندن پاسخ با صدای فارسی")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // انتخاب کشورها

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = Glass
            )
        ) {

            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                Text(
                    "🌍 انتخاب کشور و زبان",
                    color = Crystal,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    items(countries) { country ->

                        FilterChip(
                            selected =
                                selectedCountry.code == country.code,

                            onClick = {
                                selectCountry(country)
                            },

                            label = {
                                Text(
                                    "${countryFlag(country.code)}  ${country.name}"
                                )
                            },

                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor =
                                    Color(0xFF17618A),

                                selectedLabelColor =
                                    Color.White,

                                labelColor = Crystal
                            )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // جست‌وجو

        OutlinedTextField(
            value = query,
            onValueChange = {
                filterChannels(it)
            },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text("جست‌وجوی شبکه")
            },
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        // تعداد شبکه‌ها

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                selectedChannel?.name
                    ?: "شبکه‌ای انتخاب نشده",
                color = Crystal
            )

            Text(
                "${filtered.size} شبکه",
                color = Blue
            )
        }

        if (busy) {

            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )
        }

        // فهرست شبکه‌ها

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),

            verticalArrangement =
                Arrangement.spacedBy(7.dp)
        ) {

            items(filtered) { channel ->

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            playChannel(channel)
                        },

                    shape = RoundedCornerShape(14.dp),

                    colors = CardDefaults.cardColors(
                        containerColor =
                            if (selectedChannel?.url == channel.url) {
                                Color(0xFF17618A)
                            } else {
                                Glass
                            }
                    ),

                    elevation = CardDefaults.cardElevation(
                        defaultElevation = 4.dp
                    )
                ) {

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),

                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {

                        Text(
                            "📺",
                            modifier = Modifier.padding(end = 10.dp)
                        )

                        Text(
                            channel.name,
                            color = Crystal,
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            "▶ پخش",
                            color = Blue
                        )
                    }
                }
            }
        }
    }

    // افزودن فهرست اختصاصی M3U

    if (showPlaylist) {

        AlertDialog(
            onDismissRequest = {
                showPlaylist = false
            },

            title = {
                Text("افزودن فهرست شبکه‌ها")
            },

            text = {

                OutlinedTextField(
                    value = playlistUrl,
                    onValueChange = {
                        playlistUrl = it
                    },
                    label = {
                        Text("آدرس فایل M3U")
                    },
                    singleLine = true
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        showPlaylist = false

                        if (
                            playlistUrl.startsWith("http://") ||
                            playlistUrl.startsWith("https://")
                        ) {

                            scope.launch {
                                loadPlaylist(
                                    playlistUrl,
                                    "custom"
                                )
                            }

                        } else {
                            status = "آدرس معتبر وارد کنید"
                        }
                    }
                ) {
                    Text("دریافت شبکه‌ها")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showPlaylist = false
                    }
                ) {
                    Text("انصراف")
                }
            }
        )
    }
}

// پردازش فایل M3U

private fun parseM3u(
    text: String,
    country: String
): List<TVChannel> {

    val result = mutableListOf<TVChannel>()
    var channelName = ""

    text.lineSequence().forEach { rawLine ->

        val line = rawLine.trim()

        when {

            line.startsWith(
                "#EXTINF",
                ignoreCase = true
            ) -> {

                channelName = line
                    .substringAfterLast(",")
                    .trim()
                    .ifBlank {
                        "شبکه بدون نام"
                    }
            }

            line.startsWith("http://") ||
                line.startsWith("https://") -> {

                result.add(
                    TVChannel(
                        name = channelName.ifBlank {
                            "شبکه تلویزیونی"
                        },
                        url = line,
                        country = country
                    )
                )

                channelName = ""
            }
        }
    }

    return result
}
