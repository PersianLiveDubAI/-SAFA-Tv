package com.safatv.app

import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafaTVApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafaTVApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ExoPlayer.Builder(context).build() }

    var channels by remember { mutableStateOf(listOf<TVChannel>()) }
    var selectedCountry by remember { mutableStateOf("فارسی") }
    var selectedChannel by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf("شبکه‌ها") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("آماده") }

    val preferences = remember {
        context.getSharedPreferences("safa", 0)
    }

    var backend by remember {
        mutableStateOf(
            preferences.getString("backend", "") ?: ""
        )
    }

    var apiKey by remember {
        mutableStateOf(
            preferences.getString("apikey", "") ?: ""
        )
    }

    var provider by remember { mutableStateOf("openai") }
    var playlistUrl by remember { mutableStateOf("") }
    var aiText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }

    val countries = listOf(
        "فارسی" to "fas",
        "ایران" to "ir",
        "افغانستان" to "af",
        "تاجیکستان" to "tj",
        "آمریکا" to "us",
        "انگلستان" to "gb",
        "آلمان" to "de",
        "فرانسه" to "fr",
        "ترکیه" to "tr",
        "عراق" to "iq",
        "امارات" to "ae",
        "کانادا" to "ca",
        "استرالیا" to "au",
        "ایتالیا" to "it",
        "روسیه" to "ru",
        "ژاپن" to "jp",
        "کره جنوبی" to "kr",
        "پاکستان" to "pk",
        "هند" to "in",
        "چین" to "cn",
        "مالزی" to "my",
        "اسپانیا" to "es"
    )

    fun playChannel(channel: TVChannel) {
        try {
            player.setMediaItem(
                MediaItem.fromUri(channel.url)
            )
            player.prepare()
            player.play()

            selectedChannel = channel.name
            message = "در حال پخش: ${channel.name}"
        } catch (e: Exception) {
            message = "خطا در پخش شبکه"
        }
    }

    suspend fun loadPlaylist(
        url: String,
        country: String
    ) {
        val result = withContext(Dispatchers.IO) {
            val connection =
                URL(url).openConnection() as HttpURLConnection

            connection.connectTimeout = 15000
            connection.readTimeout = 20000

            try {
                connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }

        // اصلاح اول و دوم: دریافت و اتصال فهرست به صفحه
        channels = parseM3U(result, country)
    }

    fun loadCountry(name: String, code: String) {
        scope.launch {
            loading = true
            message = "در حال دریافت شبکه‌ها..."

            try {
                val url = if (code == "fas") {
                    "https://iptv-org.github.io/iptv/languages/fas.m3u"
                } else {
                    "https://iptv-org.github.io/iptv/countries/$code.m3u"
                }

                loadPlaylist(url, name)
                selectedCountry = name
                message = "${channels.size} شبکه دریافت شد"

            } catch (e: Exception) {
                message = "دریافت شبکه‌ها ناموفق بود"
            }

            loading = false
        }
    }

    fun addCustomPlaylist() {
        scope.launch {
            loading = true

            try {
                loadPlaylist(
                    playlistUrl.trim(),
                    "فهرست شخصی"
                )

                message = "فهرست اضافه شد"
                playlistUrl = ""

            } catch (e: Exception) {
                message = "لینک M3U معتبر یا در دسترس نیست"
            }

            loading = false
        }
    }

    suspend fun callBackend(
        path: String,
        body: JSONObject
    ): JSONObject {
        return withContext(Dispatchers.IO) {

            val base = backend.trim().trimEnd('/')

            require(
                base.startsWith("https://") ||
                base.startsWith("http://")
            ) {
                "آدرس Backend را در تنظیمات وارد کن"
            }

            val connection =
                URL("$base/$path")
                    .openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 60000
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json"
            )

            connection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode

            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream.bufferedReader().use {
                it.readText()
            }

            connection.disconnect()

            if (status !in 200..299) {
                throw Exception("خطای سرور: $response")
            }

            JSONObject(response)
        }
    }

    fun translateText() {
        scope.launch {
            try {
                val body = JSONObject()
                    .put("text", aiText)
                    .put("provider", provider)
                    .put("api_key", apiKey)

                val result = callBackend("translate", body)

                translatedText =
                    result.optString("translation")

                message = "ترجمه انجام شد"

            } catch (e: Exception) {
                message = e.message ?: "خطا در ترجمه"
            }
        }
    }

    fun speakText() {
        scope.launch {
            try {
                val text = translatedText.ifBlank { aiText }

                val body = JSONObject()
                    .put("text", text)
                    .put("api_key", apiKey)

                val result = callBackend("speech", body)

                val audio = Base64.decode(
                    result.getString("audio_base64"),
                    Base64.DEFAULT
                )

                val file = File(
                    context.cacheDir,
                    "safa_voice.mp3"
                )

                file.writeBytes(audio)

                player.setMediaItem(
                    MediaItem.fromUri(Uri.fromFile(file))
                )

                player.prepare()
                player.play()

                message = "صدای تولیدشده در حال پخش است"

            } catch (e: Exception) {
                message = e.message ?: "خطا در تولید صدا"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        loadCountry("فارسی", "fas")
    }

    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("SAFA TV | تلویزیون جهانی")
                    }
                )
            }
        ) { padding ->

            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        "شبکه‌ها",
                        "هوش مصنوعی",
                        "تنظیمات"
                    ).forEach { item ->

                        TextButton(
                            onClick = { menu = item }
                        ) {
                            Text(item)
                        }
                    }
                }

                Text(
                    text = message,
                    modifier = Modifier.padding(10.dp),
                    color = MaterialTheme.colorScheme.primary
                )

                when (menu) {

                    "شبکه‌ها" -> {

                        AndroidView(
                            factory = {
                                PlayerView(it).apply {
                                    this.player = player
                                    useController = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )

                        Text(
                            "در حال پخش: $selectedChannel",
                            modifier = Modifier.padding(8.dp)
                        )

                        Text(
                            "انتخاب کشور: $selectedCountry",
                            modifier = Modifier.padding(8.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(
                                    rememberScrollState()
                                )
                        ) {
                            countries.forEach { (name, code) ->

                                TextButton(
                                    onClick = {
                                        loadCountry(name, code)
                                    }
                                ) {
                                    Text(name)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = playlistUrl,
                            onValueChange = {
                                playlistUrl = it
                            },
                            label = {
                                Text("لینک فهرست M3U")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        )

                        Button(
                            onClick = {
                                addCustomPlaylist()
                            },
                            modifier = Modifier.padding(8.dp),
                            enabled = playlistUrl.isNotBlank() &&
                                !loading
                        ) {
                            Text("افزودن فهرست شبکه‌ها")
                        }

                        if (loading) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f)
                        ) {
                            items(channels) { channel ->

                                ListItem(
                                    headlineContent = {
                                        Text(channel.name)
                                    },
                                    supportingContent = {
                                        Text(channel.country)
                                    },
                                    modifier = Modifier.clickable {
                                        playChannel(channel)
                                    }
                                )

                                HorizontalDivider()
                            }
                        }
                    }

                    "هوش مصنوعی" -> {

                        Column(
                            modifier = Modifier
                                .verticalScroll(
                                    rememberScrollState()
                                )
                                .padding(12.dp)
                        ) {

                            Text("موتور ترجمه و گفتار")

                            Row {
                                FilterChip(
                                    selected = provider == "openai",
                                    onClick = {
                                        provider = "openai"
                                    },
                                    label = {
                                        Text("OpenAI")
                                    }
                                )

                                Spacer(Modifier.width(8.dp))

                                FilterChip(
                                    selected = provider == "gemini",
                                    onClick = {
                                        provider = "gemini"
                                    },
                                    label = {
                                        Text("Gemini")
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = aiText,
                                onValueChange = {
                                    aiText = it
                                },
                                label = {
                                    Text("متن برای ترجمه یا گفتار")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3
                            )

                            Button(
                                onClick = {
                                    translateText()
                                },
                                enabled = aiText.isNotBlank() &&
                                    apiKey.isNotBlank()
                            ) {
                                Text("ترجمه به فارسی")
                            }

                            Text(translatedText)

                            Button(
                                onClick = {
                                    speakText()
                                },
                                enabled = (
                                    translatedText.isNotBlank() ||
                                    aiText.isNotBlank()
                                ) && apiKey.isNotBlank()
                            ) {
                                Text("تولید و پخش گفتار")
                            }

                            Text(
                                "دوبله زنده هنوز نیازمند اتصال " +
                                "ورودی صدای پلیر و تشخیص گفتار پیوسته است."
                            )
                        }
                    }

                    "تنظیمات" -> {

                        Column(
                            modifier = Modifier
                                .verticalScroll(
                                    rememberScrollState()
                                )
                                .padding(12.dp)
                        ) {

                            Text("تنظیمات سرور و هوش مصنوعی")

                            OutlinedTextField(
                                value = backend,
                                onValueChange = {
                                    backend = it
                                },
                                label = {
                                    Text("آدرس Backend")
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                },
                                label = {
                                    Text("API Key")
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    preferences.edit()
                                        .putString("backend", backend)
                                        .putString("apikey", apiKey)
                                        .apply()

                                    message = "تنظیمات ذخیره شد"
                                }
                            ) {
                                Text("ذخیره تنظیمات")
                            }

                            Text(
                                "کلید API را محرمانه نگه دار. " +
                                "برای استفاده واقعی از HTTPS استفاده کن."
                            )
                        }
                    }
                }
            }
        }
    }
}

// اصلاح سوم: تابع کامل تبدیل M3U به فهرست شبکه‌ها
fun parseM3U(
    content: String,
    country: String
): List<TVChannel> {

    val parsed = mutableListOf<TVChannel>()
    var name = "بدون نام"

    content.lineSequence().forEach { line ->

        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                name = line.substringAfterLast(",")
                    .trim()
                    .ifBlank { "بدون نام" }
            }

            line.startsWith("http://") ||
            line.startsWith("https://") -> {

                parsed.add(
                    TVChannel(
                        name = name,
                        url = line.trim(),
                        country = country
                    )
                )
            }
        }
    }

    return parsed
}
