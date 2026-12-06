package com.safatv.app

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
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

private val Navy = Color(0xFF071A2C)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val WhiteBlue = Color(0xFFBDEFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    secondary = WhiteBlue,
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
fun SafaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf(emptyList<TVChannel>()) }
    var filtered by remember { mutableStateOf(emptyList<TVChannel>()) }
    var selectedCountry by remember { mutableStateOf(countries.first()) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }

    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("در حال آماده‌سازی SAFA TV") }
    var busy by remember { mutableStateOf(false) }

    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }

    var aiKey by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiResponse by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    var playlistUrl by remember { mutableStateOf("") }
    var spokenText by remember { mutableStateOf("") }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                ttsReady = true
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
            tts.shutdown()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val words = result.data?.getStringArrayListExtra(
            RecognizerIntent.EXTRA_RESULTS
        )

        if (!words.isNullOrEmpty()) {
            spokenText = words[0]
            aiPrompt = words[0]
            status = "گفتار دریافت شد"
        }
    }

    fun startSpeechRecognition() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "صحبت کنید")
            }
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            status = "تشخیص گفتار در این دستگاه در دسترس نیست"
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

    suspend fun loadPlaylist(url: String, country: String) {
        busy = true
        status = "در حال دریافت شبکه‌ها..."

        try {
            val result = withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 25000
                connection.setRequestProperty("User-Agent", "SAFA-TV/1.1")

                try {
                    val text = connection.inputStream
                        .bufferedReader()
                        .use { it.readText() }

                    parseM3u(text, country)
                } finally {
                    connection.disconnect()
                }
            }

            channels = (channels.filterNot {
                it.country == country
            } + result).distinctBy { it.url }

            filtered = result
            selectedChannel = null

            status = if (result.isEmpty()) {
                "شبکه‌ای در این فهرست پیدا نشد"
            } else {
                "${result.size} شبکه دریافت شد"
            }

        } catch (e: Exception) {
            status = "خطا در دریافت فهرست؛ اینترنت یا لینک را بررسی کنید"
        } finally {
            busy = false
        }
    }

    fun playChannel(channel: TVChannel) {
        try {
            selectedChannel = channel
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
            status = "در حال پخش: ${channel.name}"
        } catch (_: Exception) {
            status = "پخش این شبکه ممکن نیست"
        }
    }

    fun filterChannels(text: String) {
        query = text
        filtered = channels.filter {
            it.name.contains(text, ignoreCase = true) ||
                it.country.contains(text, ignoreCase = true)
        }
    }

    fun selectCountry(country: Country) {
        selectedCountry = country
        query = ""
        selectedChannel = null

        val url = if (country.code == "fas") {
            "https://iptv-org.github.io/iptv/languages/fas.m3u"
        } else {
            "https://iptv-org.github.io/iptv/countries/${country.code}.m3u"
        }

        scope.launch {
            loadPlaylist(url, country.code)
        }
    }

    suspend fun askGemini(prompt: String, key: String): String {
        return withContext(Dispatchers.IO) {
            val model = "gemini-2.5-flash"
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    "$model:generateContent?key=" +
                    URLEncoder.encode(key, "UTF-8")

            val connection =
                URL(endpoint).openConnection() as HttpURLConnection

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
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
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
                    throw Exception("خطای سرویس Gemini: $responseCode")
                }

                val json = JSONObject(responseText)
                json.getJSONArray("candidates")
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
            android.content.Context.MODE_PRIVATE
        ).getString("gemini_key", "") ?: ""

        loadPlaylist(
            "https://iptv-org.github.io/iptv/languages/fas.m3u",
            "fas"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Navy)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "SAFA TV",
                    color = WhiteBlue,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "تلویزیون جهانی و دوبله هوشمند",
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(onClick = { showAi = !showAi }) {
                Text("هوش مصنوعی")
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showPlaylist = true },
                modifier = Modifier.weight
