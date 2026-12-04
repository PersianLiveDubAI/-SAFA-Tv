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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

data class TVCountry(
    val name: String,
    val code: String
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

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    var channels by remember {
        mutableStateOf(listOf<TVChannel>())
    }

    var countries by remember {
        mutableStateOf(
            listOf(TVCountry("فارسی", "fas"))
        )
    }

    var selectedCountry by remember {
        mutableStateOf("فارسی")
    }

    var selectedChannel by remember {
        mutableStateOf("")
    }

    var menu by remember {
        mutableStateOf("شبکه‌ها")
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf("آماده")
    }

    var channelSearch by remember {
        mutableStateOf("")
    }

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

    var provider by remember {
        mutableStateOf("openai")
    }

    var playlistUrl by remember {
        mutableStateOf("")
    }

    var aiText by remember {
        mutableStateOf("")
    }

    var translatedText by remember {
        mutableStateOf("")
    }

    suspend fun downloadText(url: String): String {
        return withContext(Dispatchers.IO) {
            val connection =
                URL(url).openConnection() as HttpURLConnection

            connection.connectTimeout = 20000
            connection.readTimeout = 30000

            connection.setRequestProperty(
                "User-Agent",
                "SAFA-TV-Android"
            )

            try {
                if (connection.responseCode !in 200..299) {
                    throw Exception(
                        "خطای دریافت اطلاعات: ${connection.responseCode}"
                    )
                }

                connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun loadCountries() {
        val result = downloadText(
            "https://iptv-org.github.io/api/countries.json"
        )

        val json = JSONArray(result)
        val list = mutableListOf<TVCountry>()

        list.add(TVCountry("فارسی", "fas"))

        for (i in 0 until json.length()) {
            val item = json.getJSONObject(i)

            val code = item.optString("code")
            val name = item.optString("name")

            if (code.isNotBlank() && name.isNotBlank()) {
                list.add(
                    TVCountry(
                        name = name,
                        code = code.lowercase()
                    )
                )
            }
        }

        countries = list
            .distinctBy { it.code }
            .sortedBy { it.name }
    }

    suspend fun loadPlaylist(
        url: String,
        country: String
    ) {
        require(
            url.startsWith("https://") ||
            url.startsWith("http://")
        ) {
            "لینک باید HTTP یا HTTPS باشد"
        }

        val result = downloadText(url)
        val parsed = parseM3U(result, country)

        channels = parsed
    }

    fun loadCountry(name: String, code: String) {
        scope.launch {
            loading = true
            message = "در حال دریافت شبکه‌های $name..."

            try {
                val url = if (code == "fas") {
                    "https://iptv-org.github.io/iptv/languages/fas.m3u"
                } else {
                    "https://iptv-org.github.io/iptv/countries/$code.m3u"
                }

                loadPlaylist(url, name)

                selectedCountry = name
                channelSearch = ""

                message = "${channels.size} شبکه دریافت شد"

            } catch (e: Exception) {
                message = e.message ?: "دریافت شبکه‌ها ناموفق بود"
            }

            loading = false
        }
    }

    fun addCustomPlaylist() {
        scope.launch {
            loading = true
            message = "در حال دریافت فهرست شخصی..."

            try {
                loadPlaylist(
                    playlistUrl.trim(),
                    "فهرست شخصی"
                )

                selectedCountry = "فهرست شخصی"
                playlistUrl = ""

                message = "${channels.size} شبکه اضافه شد"

            } catch (e: Exception) {
                message = e.message ?: "لینک M3U نامعتبر است"
            }

            loading = false
        }
    }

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

    suspend fun callBackend(
        path: String,
        body: JSONObject
    ): JSONObject {
        return withContext(Dispatchers.IO) {

            val base = backend.trim().trimEnd('/')

            require(base.startsWith("https://")) {
                "آدرس امن Backend را در تنظیمات وارد کن"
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

            try {
                connection.outputStream.use {
                    it.write(
                        body.toString().toByteArray(Charsets.UTF_8)
                    )
                }

                val status = connection.responseCode

                val stream = if (status in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = stream?.bufferedReader()?.use {
                    it.readText()
                } ?: ""

                if (status !in 200..299) {
                    throw Exception("خطای سرور: $response")
                }

                JSONObject(response)

            } finally {
                connection.disconnect()
            }
        }
    }

    fun translateText() {
        scope.launch {
            loading = true

            try {
                val body = JSONObject()
                    .put("text", aiText)
                    .put("provider", provider)
                    .put("api_key", apiKey)

                val result = callBackend(
                    "translate",
                    body
                )

                translatedText =
                    result.optString("translation")

                message = "ترجمه انجام شد"

            } catch (e: Exception) {
                message = e.message ?: "خطا در ترجمه"
            }

            loading = false
        }
    }

    fun speakText() {
        scope.launch {
            loading = true

            try {
                val text = translatedText.ifBlank {
                    aiText
                }

                val body = JSONObject()
                    .put("text", text)
                    .put("api_key", apiKey)

                val result = callBackend(
                    "speech",
                    body
                )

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

            loading = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        loading = true

        try {
            loadCountries()
            loadCountry("فارسی", "fas")
        } catch (e: Exception) {
            message = e.message ?: "خطا در دریافت اطلاعات"
        }

        loading = false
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
                            onClick = {
                                menu = item
                            }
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

                if (loading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                when (menu) {

                    "شبکه‌ها" -> {

                        AndroidView(
                            factory = { viewContext ->
                                PlayerView(viewContext).also { view ->
                                    view.player = player
                                    view.useController = true
                                }
                            },
                            update = { view ->
                                view.player = player
                                view.useController = true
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
                            "کشور انتخاب‌شده: $selectedCountry",
                            modifier = Modifier.padding(8.dp)
                        )

                        OutlinedTextField(
                            value = channelSearch,
                            onValueChange = {
                                channelSearch = it
                            },
                            label = {
                                Text("جست‌وجوی شبکه")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            singleLine = true
                        )

                        Text(
                            "کشورها",
                            modifier = Modifier.padding(8.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(
                                    rememberScrollState()
                                )
                        ) {
                            countries.forEach { country ->

                                TextButton(
                                    onClick = {
                                        loadCountry(
                                            country.name,
                                            country.code
                                        )
                                    }
                                ) {
                                    Text(country.name)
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

                        val filteredChannels = channels.filter {
                            it.name.contains(
                                channelSearch,
                                ignoreCase = true
                            )
                        }

                        Text(
                            "تعداد شبکه‌ها: ${filteredChannels.size}",
                            modifier = Modifier.padding(8.dp)
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredChannels) { channel ->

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

                            Text("مرکز هوش مصنوعی SAFA")

                            Spacer(Modifier.height(12.dp))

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
                                    Text("متن برای ترجمه")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3
                            )

                            Button(
                                onClick = {
                                    translateText()
                                },
                                enabled = aiText.isNotBlank() &&
                                    apiKey.isNotBlank() &&
                                    !loading
                            ) {
                                Text("ترجمه به فارسی")
                            }

                            Spacer(Modifier.height(12.dp))

                            Text("متن ترجمه‌شده:")

                            Text(
                                translatedText,
                                modifier = Modifier.padding(8.dp)
                            )

                            Button(
                                onClick = {
                                    speakText()
                                },
                                enabled = (
                                    translatedText.isNotBlank() ||
                                    aiText.isNotBlank()
                                ) && apiKey.isNotBlank() &&
                                    !loading
                            ) {
                                Text("تبدیل متن به گفتار")
                            }

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "دوبله زنده هنوز پیاده‌سازی نشده است. " +
                                "برای آن باید تشخیص گفتار پیوسته، " +
                                "ترجمه و پخش صدای هم‌زمان ساخته شود."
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

                            Text("تنظیمات SAFA TV")

                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = backend,
                                onValueChange = {
                                    backend = it
                                },
                                label = {
                                    Text("آدرس HTTPS Backend")
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                },
                                label = {
                                    Text("کلید API")
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(12.dp))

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
                                "در این نسخه کلید روی دستگاه ذخیره می‌شود."
                            )
                        }
                    }
                }
            }
        }
    }
}

fun parseM3U(
    content: String,
    country: String
): List<TVChannel> {

    val parsed = mutableListOf<TVChannel>()
    var name = "بدون نام"

    content.lineSequence().forEach { rawLine ->

        val line = rawLine.trim()

        when {
            line.startsWith(
                "#EXTINF",
                ignoreCase = true
            ) -> {
                name = line.substringAfterLast(",")
                    .trim()
                    .ifBlank { "بدون نام" }
            }

            line.startsWith("http://") ||
            line.startsWith("https://") -> {

                parsed.add(
                    TVChannel(
                        name = name,
                        url = line,
                        country = country
                    )
                )

                name = "بدون نام"
            }
        }
    }

    return parsed.distinctBy { it.url }
}
