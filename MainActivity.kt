package com.safatv.app

import android.net.Uri
import android.os.Bundle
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
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val DEFAULT_BACKEND =
    "https://safa-tv.reza1400sho1400.workers.dev"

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

    val preferences = remember {
        context.getSharedPreferences("safa", 0)
    }

    // پخش‌کننده اصلی شبکه تلویزیونی
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            val attributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

            setAudioAttributes(attributes, false)
        }
    }

    // پخش‌کننده جداگانه برای صدای تولیدشده
    val speechPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            val attributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build()

            setAudioAttributes(attributes, false)
        }
    }

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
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
        mutableStateOf("SAFA TV آماده است")
    }

    var channelSearch by remember {
        mutableStateOf("")
    }

    var playlistUrl by remember {
        mutableStateOf("")
    }

    var backend by remember {
        mutableStateOf(
            preferences.getString(
                "backend",
                DEFAULT_BACKEND
            ) ?: DEFAULT_BACKEND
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

    var aiText by remember {
        mutableStateOf("")
    }

    var translatedText by remember {
        mutableStateOf("")
    }

    // دریافت اطلاعات اینترنتی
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

                val status = connection.responseCode

                if (status !in 200..299) {
                    throw Exception(
                        "خطای اینترنت: $status"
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

    // دریافت فهرست کشورها
    suspend fun loadCountries() {

        val result = downloadText(
            "https://iptv-org.github.io/api/countries.json"
        )

        val json = JSONArray(result)
        val list = mutableListOf<TVCountry>()

        list.add(
            TVCountry("شبکه‌های فارسی", "fas")
        )

        for (i in 0 until json.length()) {

            val item = json.getJSONObject(i)

            val code = item.optString("code")
            val name = item.optString("name")

            if (
                code.isNotBlank() &&
                name.isNotBlank()
            ) {
                list.add(
                    TVCountry(
                        name,
                        code.lowercase()
                    )
                )
            }
        }

        countries = list
            .distinctBy { it.code }
            .sortedBy { it.name }
    }

    // دریافت فهرست شبکه‌ها
    suspend fun loadPlaylist(
        url: String,
        country: String
    ) {

        require(
            url.startsWith("https://") ||
            url.startsWith("http://")
        ) {
            "آدرس فهرست معتبر نیست"
        }

        val result = downloadText(url)

        channels = parseM3U(
            result,
            country
        )
    }

    // انتخاب کشور
    fun loadCountry(
        name: String,
        code: String
    ) {

        scope.launch {

            loading = true
            message = "در حال دریافت شبکه‌های $name"

            try {

                val url = if (code == "fas") {

                    "https://iptv-org.github.io/iptv/languages/fas.m3u"

                } else {

                    "https://iptv-org.github.io/iptv/countries/$code.m3u"
                }

                loadPlaylist(url, name)

                selectedCountry = name
                channelSearch = ""

                message =
                    "${channels.size} شبکه دریافت شد"

            } catch (e: Exception) {

                message =
                    e.message ?: "خطا در دریافت شبکه‌ها"
            }

            loading = false
        }
    }

    // افزودن فهرست شخصی
    fun addCustomPlaylist() {

        scope.launch {

            loading = true
            message = "در حال دریافت فهرست شخصی"

            try {

                loadPlaylist(
                    playlistUrl.trim(),
                    "فهرست شخصی"
                )

                selectedCountry = "فهرست شخصی"

                playlistUrl = ""

                message =
                    "${channels.size} شبکه اضافه شد"

            } catch (e: Exception) {

                message =
                    e.message ?: "فهرست نامعتبر است"
            }

            loading = false
        }
    }

    // پخش شبکه
    fun playChannel(channel: TVChannel) {

        try {

            speechPlayer.stop()

            player.setMediaItem(
                MediaItem.fromUri(channel.url)
            )

            player.prepare()
            player.play()

            selectedChannel = channel.name

            message =
                "در حال پخش: ${channel.name}"

        } catch (e: Exception) {

            message = "خطا در پخش شبکه"
        }
    }

    // ارتباط با سرور SAFA
    suspend fun callBackend(
        path: String,
        body: JSONObject
    ): JSONObject {

        return withContext(Dispatchers.IO) {

            val base =
                backend.trim().trimEnd('/')

            require(
                base.startsWith("https://")
            ) {
                "آدرس HTTPS سرور معتبر نیست"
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
                        body.toString()
                            .toByteArray(Charsets.UTF_8)
                    )
                }

                val status = connection.responseCode

                val stream =
                    if (status in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val response =
                    stream?.bufferedReader()?.use {
                        it.readText()
                    } ?: ""

                if (status !in 200..299) {
                    throw Exception(
                        "خطای سرور: $response"
                    )
                }

                JSONObject(response)

            } finally {
                connection.disconnect()
            }
        }
    }

    // ترجمه متن
    fun translateText() {

        if (aiText.isBlank()) {
            message = "متن ترجمه خالی است"
            return
        }

        if (apiKey.isBlank()) {
            message = "ابتدا کلید API را وارد کن"
            menu = "تنظیمات"
            return
        }

        scope.launch {

            loading = true
            message = "در حال ترجمه"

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

                if (translatedText.isBlank()) {
                    throw Exception(
                        "متنی از سرویس ترجمه دریافت نشد"
                    )
                }

                message = "ترجمه با موفقیت انجام شد"

            } catch (e: Exception) {

                message =
                    e.message ?: "خطا در ترجمه"
            }

            loading = false
        }
    }

    // تبدیل متن به گفتار
    fun speakText() {

        val text = translatedText.ifBlank {
            aiText
        }

        if (text.isBlank()) {
            message = "متنی برای خواندن وجود ندارد"
            return
        }

        if (apiKey.isBlank()) {
            message = "کلید OpenAI را وارد کن"
            menu = "تنظیمات"
            return
        }

        scope.launch {

            loading = true
            message = "در حال تولید صدای فارسی"

            try {

                val body = JSONObject()
                    .put("text", text)
                    .put("api_key", apiKey)

                val result = callBackend(
                    "speech",
                    body
                )

                val encoded =
                    result.getString("audio_base64")

                val audio = android.util.Base64.decode(
                    encoded,
                    android.util.Base64.DEFAULT
                )

                val file = File(
                    context.cacheDir,
                    "safa_voice.mp3"
                )

                file.writeBytes(audio)

                // پخش صدای دوبله با پخش‌کننده جداگانه
                speechPlayer.stop()

                speechPlayer.setMediaItem(
                    MediaItem.fromUri(
                        Uri.fromFile(file)
                    )
                )

                speechPlayer.prepare()
                speechPlayer.play()

                message =
                    "صدای تولیدشده در حال پخش است"

            } catch (e: Exception) {

                message =
                    e.message ?: "خطا در تولید صدا"
            }

            loading = false
        }
    }

    // توقف صدای تولیدشده
    fun stopSpeech() {

        speechPlayer.stop()

        message = "صدای تولیدشده متوقف شد"
    }

    // ذخیره تنظیمات
    fun saveSettings() {

        preferences.edit()
            .putString(
                "backend",
                backend.trim()
            )
            .putString(
                "apikey",
                apiKey
            )
            .apply()

        message = "تنظیمات ذخیره شد"
    }

    // آزادسازی پخش‌کننده‌ها
    DisposableEffect(Unit) {

        onDispose {

            player.release()
            speechPlayer.release()
        }
    }

    // بارگذاری اولیه
    LaunchedEffect(Unit) {

        loading = true

        try {

            loadCountries()

            loadCountry(
                "شبکه‌های فارسی",
                "fas"
            )

        } catch (e: Exception) {

            message =
                e.message ?: "خطا در راه‌اندازی"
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

                // منوی اصلی
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(
                            rememberScrollState()
                        ),
                    horizontalArrangement =
                        Arrangement.SpaceEvenly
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

                // وضعیت برنامه
                Text(
                    text = message,
                    modifier = Modifier.padding(10.dp),
                    color = MaterialTheme
                        .colorScheme.primary
                )

                if (loading) {

                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                when (menu) {

                    // صفحه شبکه‌ها
                    "شبکه‌ها" -> {

                        AndroidView(

                            factory = { viewContext ->

                                PlayerView(viewContext).also {
                                    it.player = player
                                    it.useController = true
                                }
                            },

                            update = {
                                it.player = player
                            },

                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )

                        Text(
                            "شبکه در حال پخش: $selectedChannel",
                            modifier = Modifier.padding(8.dp)
                        )

                        Text(
                            "کشور: $selectedCountry",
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
                            "انتخاب کشور",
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
                                .padding(horizontal = 8.dp),

                            singleLine = true
                        )

                        Button(

                            onClick = {
                                addCustomPlaylist()
                            },

                            enabled =
                                playlistUrl.isNotBlank() &&
                                !loading,

                            modifier = Modifier.padding(8.dp)

                        ) {
                            Text("افزودن فهرست شبکه‌ها")
                        }

                        val filteredChannels =
                            channels.filter {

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

                    // صفحه هوش مصنوعی
                    "هوش مصنوعی" -> {

                        Column(

                            modifier = Modifier
                                .verticalScroll(
                                    rememberScrollState()
                                )
                                .padding(12.dp)

                        ) {

                            Text(
                                "مرکز هوش مصنوعی SAFA",
                                style = MaterialTheme
                                    .typography.titleLarge
                            )

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            Text("انتخاب سرویس هوش مصنوعی")

                            Row {

                                FilterChip(

                                    selected =
                                        provider == "openai",

                                    onClick = {
                                        provider = "openai"
                                    },

                                    label = {
                                        Text("OpenAI")
                                    }
                                )

                                Spacer(
                                    Modifier.width(8.dp)
                                )

                                FilterChip(

                                    selected =
                                        provider == "gemini",

                                    onClick = {
                                        provider = "gemini"
                                    },

                                    label = {
                                        Text("Gemini")
                                    }
                                )
                            }

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            OutlinedTextField(

                                value = aiText,

                                onValueChange = {
                                    aiText = it
                                },

                                label = {
                                    Text("متن برای ترجمه")
                                },

                                modifier = Modifier.fillMaxWidth(),

                                minLines = 4
                            )

                            Spacer(
                                Modifier.height(8.dp)
                            )

                            Button(

                                onClick = {
                                    translateText()
                                },

                                enabled =
                                    aiText.isNotBlank() &&
                                    apiKey.isNotBlank() &&
                                    !loading

                            ) {
                                Text("ترجمه به فارسی")
                            }

                            Spacer(
                                Modifier.height(16.dp)
                            )

                            Text(
                                "متن ترجمه‌شده:",
                                style = MaterialTheme
                                    .typography.titleMedium
                            )

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                tonalElevation = 2.dp
                            ) {

                                Text(
                                    translatedText.ifBlank {
                                        "ترجمه اینجا نمایش داده می‌شود"
                                    },
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            Button(

                                onClick = {
                                    speakText()
                                },

                                enabled =
                                    (
                                        translatedText.isNotBlank() ||
                                        aiText.isNotBlank()
                                    ) &&
                                    apiKey.isNotBlank() &&
                                    !loading

                            ) {
                                Text("تبدیل متن به گفتار")
                            }

                            OutlinedButton(
                                onClick = {
                                    stopSpeech()
                                }
                            ) {
                                Text("توقف صدای تولیدشده")
                            }

                            Spacer(
                                Modifier.height(16.dp)
                            )

                            Text(
                                "صدای تولیدشده از پخش‌کننده جداگانه " +
                                "استفاده می‌کند تا پخش شبکه متوقف نشود."
                            )

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            Text(
                                "دوبله زنده خودکار هنوز فعال نیست. " +
                                "برای این قابلیت باید صدای شبکه به‌صورت " +
                                "پیوسته دریافت، تشخیص، ترجمه و با صدای " +
                                "اصلی ترکیب شود."
                            )
                        }
                    }

                    // صفحه تنظیمات
                    "تنظیمات" -> {

                        Column(

                            modifier = Modifier
                                .verticalScroll(
                                    rememberScrollState()
                                )
                                .padding(12.dp)

                        ) {

                            Text(
                                "تنظیمات SAFA TV",
                                style = MaterialTheme
                                    .typography.titleLarge
                            )

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            OutlinedTextField(

                                value = backend,

                                onValueChange = {
                                    backend = it
                                },

                                label = {
                                    Text("آدرس Backend")
                                },

                                modifier = Modifier.fillMaxWidth(),

                                singleLine = true
                            )

                            OutlinedTextField(

                                value = apiKey,

                                onValueChange = {
                                    apiKey = it
                                },

                                label = {
                                    Text("کلید API")
                                },

                                modifier = Modifier.fillMaxWidth(),

                                singleLine = true
                            )

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            Button(
                                onClick = {
                                    saveSettings()
                                }
                            ) {
                                Text("ذخیره تنظیمات")
                            }

                            Spacer(
                                Modifier.height(12.dp)
                            )

                            Text(
                                "آدرس پیش‌فرض سرور SAFA TV تنظیم شده است."
                            )

                            Text(
                                "برای ترجمه با Gemini از کلید Gemini " +
                                "و برای ترجمه و تولید گفتار OpenAI از " +
                                "کلید OpenAI استفاده کن."
                            )

                            Spacer(
                                Modifier.height(8.dp)
                            )

                            Text(
                                "هشدار امنیتی: در این نسخه کلید API " +
                                "در حافظه عادی برنامه ذخیره می‌شود. " +
                                "برای انتشار عمومی باید ذخیره‌سازی " +
                                "امن و مدیریت کلید سمت سرور اضافه شود."
                            )
                        }
                    }
                }
            }
        }
    }
}

// پردازش فهرست M3U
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

                val tvgName = Regex(
                    """tvg-name="([^"]+)""""
                ).find(line)?.groupValues?.get(1)

                val displayName =
                    line.substringAfterLast(",")
                        .trim()

                name = (
                    tvgName
                        ?: displayName
                ).ifBlank {
                    "بدون نام"
                }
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

    return parsed.distinctBy {
        it.url
    }
}
