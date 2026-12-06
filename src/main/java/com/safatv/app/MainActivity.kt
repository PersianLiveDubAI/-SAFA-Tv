package com.safatv.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
private val Crystal = Color(0xFFBDEFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
fun SafaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var filtered by remember { mutableStateOf<List<TVChannel>>(emptyList()) }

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

    suspend fun loadPlaylist(url: String, country: String) {
        busy = true
        status = "در حال دریافت فهرست شبکه‌ها..."

        try {
            val loaded: List<TVChannel> = withContext(Dispatchers.IO) {
                val connection =
                    URL(url).openConnection() as HttpURLConnection

                connection.connectTimeout = 15000
                connection.readTimeout = 25000
                connection.setRequestProperty("User-Agent", "SAFA-TV/1.1")

                try {
                    val text = connection.inputStream
                        .bufferedReader()
                        .use { reader -> reader.readText() }

                    parseM3u(text, country)
                } finally {
                    connection.disconnect()
                }
            }

            channels = (
                channels.filterNot { channel ->
                    channel.country == country
                } + loaded
            ).distinctBy { channel ->
                channel.url
            }

            filtered = loaded
            selectedChannel = null

            status = if (loaded.isEmpty()) {
                "شبکه‌ای در این فهرست پیدا نشد"
            } else {
                "${loaded.size} شبکه دریافت شد"
            }

        } catch (e: Exception) {
            status = "دریافت شبکه ناموفق بود؛ اینترنت یا لینک را بررسی کنید"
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
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.play()
            status = "در حال پخش: ${channel.name}"
        } catch (_: Exception) {
            status = "پخش این شبکه ممکن نیست"
        }
    }

    fun filterChannels(text: String) {
        query = text
        filtered = channels.filter { channel ->
            channel.name.contains(text, ignoreCase = true)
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

                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val code = connection.responseCode
                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = stream?.bufferedReader()?.use {
                    reader -> reader.readText()
                } ?: ""

                if (code !in 200..299) {
                    throw Exception("خطای Gemini: HTTP $code")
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

    Column(
        modifier = Modifier
            .fillMaxSize()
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
                    color = Crystal,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "تلویزیون جهانی و دوبله هوشمند",
                    color = Color.LightGray
                )
            }

            Button(onClick = { showAi = !showAi }) {
                Text("هوش مصنوعی")
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showPlaylist = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("افزودن فهرست")
            }

            Button(
                onClick = { recognizeSpeech() },
                modifier = Modifier.weight(1f)
            ) {
                Text("تشخیص گفتار")
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(status, color = Blue)

        if (showAi) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text(
                        "تنظیمات هوش مصنوعی Gemini",
                        color = Crystal,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = aiKey,
                        onValueChange = { aiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("کلید API گوگل Gemini") },
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            context.getSharedPreferences(
                                "safa_settings",
                                Context.MODE_PRIVATE
                            ).edit()
                                .putString("gemini_key", aiKey)
                                .apply()

                            status = "کلید Gemini ذخیره شد"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ذخیره کلید")
                    }

                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("متن برای ترجمه یا پرسش") }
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
                                    aiResponse = askGemini(aiPrompt, aiKey)
                                    status = "پاسخ Gemini دریافت شد"
                                } catch (e: Exception) {
                                    aiResponse =
                                        "خطا در ارتباط با Gemini: ${e.message}"
                                    status = "ارتباط با هوش مصنوعی ناموفق بود"
                                } finally {
                                    aiBusy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (aiBusy) "در حال پردازش..."
                            else "ارسال به Gemini"
                        )
                    }

                    if (aiResponse.isNotBlank()) {
                        Text(
                            aiResponse,
                            color = Crystal,
                            modifier = Modifier.padding(8.dp)
                        )

                        Button(
                            onClick = { speakText(aiResponse) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("خواندن پاسخ با صدای فارسی")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            "انتخاب کشور و زبان",
            color = Crystal,
            fontWeight = FontWeight.Bold
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(countries) { country ->
                FilterChip(
                    selected = selectedCountry.code == country.code,
                    onClick = { selectCountry(country) },
                    label = { Text(country.name) }
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { filterChannels(it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("جست‌وجوی شبکه") },
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black
            )
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = true
                        resizeMode =
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { view ->
                    view.player = player
                }
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                selectedChannel?.name ?: "شبکه‌ای انتخاب نشده",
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

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(filtered) { channel ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            playChannel(channel)
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (
                            selectedChannel?.url == channel.url
                        ) {
                            Color(0xFF174B70)
                        } else {
                            Panel
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            channel.name,
                            color = Crystal,
                            modifier = Modifier.weight(1f)
                        )
                        Text("▶ پخش", color = Blue)
                    }
                }
            }
        }
    }

    if (showPlaylist) {
        AlertDialog(
            onDismissRequest = { showPlaylist = false },
            title = { Text("افزودن فهرست شبکه‌ها") },
            text = {
                OutlinedTextField(
                    value = playlistUrl,
                    onValueChange = { playlistUrl = it },
                    label = { Text("آدرس فایل M3U") },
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
                                loadPlaylist(playlistUrl, "custom")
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
                TextButton(onClick = { showPlaylist = false }) {
                    Text("انصراف")
                }
            }
        )
    }
}

private fun parseM3u(
    text: String,
    country: String
): List<TVChannel> {
    val result = mutableListOf<TVChannel>()
    var channelName = ""

    text.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()

        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                channelName = line.substringAfterLast(",")
                    .trim()
                    .ifBlank { "شبکه بدون نام" }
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
