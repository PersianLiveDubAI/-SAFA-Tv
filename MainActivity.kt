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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    val country: String,
    val category: String = "",
    val logo: String = ""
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

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            val attributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            setAudioAttributes(attributes, false)
        }
    }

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
            listOf(TVCountry("شبکه‌های فارسی", "fas"))
        )
    }

    var selectedCountry by remember {
        mutableStateOf("شبکه‌های فارسی")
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
            preferences.getString("backend", DEFAULT_BACKEND)
                ?: DEFAULT_BACKEND
        )
    }

    var geminiApiKey by remember {
        mutableStateOf(
            preferences.getString("gemini_key", "") ?: ""
        )
    }

    var openAiApiKey by remember {
        mutableStateOf(
            preferences.getString("openai_key", "") ?: ""
        )
    }

    var aiText by remember {
        mutableStateOf("")
    }

    var translatedText by remember {
        mutableStateOf("")
    }

    // دریافت متن از اینترنت
    suspend fun downloadText(address: String): String {
        return withContext(Dispatchers.IO) {
            val connection =
                URL(address).openConnection() as HttpURLConnection

            connection.connectTimeout = 20000
            connection.readTimeout = 40000
            connection.setRequestProperty(
                "User-Agent",
                "SAFA-TV-Android"
            )

            try {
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
                    throw Exception("خطای اینترنت: $status")
                }

                response
            } finally {
                connection.disconnect()
            }
        }
    }

    // دریافت فهرست کشورها
    suspend fun loadCountries() {
        try {
            val response = downloadText(
                "https://iptv-org.github.io/api/countries.json"
            )

            val json = JSONArray(response)
            val result = mutableListOf<TVCountry>()

            result.add(
                TVCountry("شبکه‌های فارسی", "fas")
            )

            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                val code = item.optString("code")
                val name = item.optString("name")

                if (code.isNotBlank() && name.isNotBlank()) {
                    result.add(
                        TVCountry(name, code.lowercase())
                    )
                }
            }

            countries = result.distinctBy { it.code }
                .sortedBy {
                    if (it.code == "fas") "" else it.name
                }

        } catch (e: Exception) {
            message = "دریافت فهرست کشورها ناموفق بود"
        }
    }

    // دریافت شبکه‌ها مستقیماً از Worker سرور SAFA
    suspend fun loadChannelsFromBackend(
        countryCode: String?,
        countryName: String
    ) {
        val base = backend.trim().trimEnd('/')

        require(base.startsWith("https://")) {
            "آدرس سرور باید با HTTPS شروع شود"
        }

        val address = if (
            countryCode.isNullOrBlank() ||
            countryCode == "fas"
        ) {
            "$base/channels"
        } else {
            "$base/channels?country=$countryCode"
        }

        val response = downloadText(address)
        val json = JSONObject(response)

        if (json.optString("status") != "ok") {
            throw Exception("سرور فهرست شبکه‌ها را برنگرداند")
        }

        val array = json.optJSONArray("channels")
            ?: JSONArray()

        val result = mutableListOf<TVChannel>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue

            val name = item.optString("name")
            val url = item.optString("url")
            val category = item.optString("category")
            val logo = item.optString("logo")

            if (
                name.isNotBlank() &&
                (
                    url.startsWith("https://") ||
                    url.startsWith("http://")
                )
            ) {
                result.add(
                    TVChannel(
                        name = name,
                        url = url,
                        country = countryName,
                        category = category,
                        logo = logo
                    )
                )
            }
        }

        channels = result.distinctBy { it.url }
    }

    // بارگذاری شبکه‌های یک کشور
    fun loadCountry(
        name: String,
        code: String
    ) {
        scope.launch {
            loading = true
            message = "در حال دریافت شبکه‌های $name ..."

            try {
                loadChannelsFromBackend(code, name)

                selectedCountry = name
                selectedChannel = ""
                channelSearch = ""

                message = "${channels.size} شبکه از سرور SAFA دریافت شد"

            } catch (e: Exception) {
                message = e.message ?: "خطا در دریافت شبکه‌ها"
            }

            loading = false
        }
    }

    // افزودن فهرست شخصی M3U
    fun addCustomPlaylist() {
        scope.launch {
            loading = true
            message = "در حال دریافت فهرست شخصی ..."

            try {
                val address = playlistUrl.trim()

                require(
                    address.startsWith("https://") ||
                    address.startsWith("http://")
                ) {
                    "لینک فهرست معتبر نیست"
                }

                val content = downloadText(address)

                channels = parseM3U(
                    content,
                    "فهرست شخصی"
                )

                selectedCountry = "فهرست شخصی"
                selectedChannel = ""
                playlistUrl = ""

                message = "${channels.size} شبکه به فهرست اضافه شد"

            } catch (e: Exception) {
                message = e.message ?: "خطا در دریافت فهرست"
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
            message = "در حال پخش: ${channel.name}"

        } catch (e: Exception) {
            message = "خطا در شروع پخش شبکه"
        }
    }

    // ارسال درخواست به Backend
    suspend fun callBackend(
        path: String,
        body: JSONObject
    ): JSONObject {
        return withContext(Dispatchers.IO) {
            val base = backend.trim().trimEnd('/')

            require(base.startsWith("https://")) {
                "آدرس HTTPS سرور معتبر نیست"
            }

            val connection =
                URL("$base/$path")
                    .openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 90000
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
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

    // ترجمه با Gemini
    fun translateText() {
        if (aiText.isBlank()) {
            message = "متنی برای ترجمه وارد کن"
            return
        }

        if (geminiApiKey.isBlank()) {
            message = "ابتدا کلید Gemini را در تنظیمات وارد کن"
            menu = "تنظیمات"
            return
        }

        scope.launch {
            loading = true
            message = "در حال ترجمه با Gemini ..."

            try {
                val body = JSONObject()
                    .put("text", aiText)
                    .put("provider", "gemini")
                    .put("api_key", geminiApiKey)

                val result = callBackend("translate", body)

                translatedText = result.optString("translation")

                if (translatedText.isBlank()) {
                    throw Exception("پاسخ ترجمه خالی است")
                }

                message = "ترجمه با موفقیت انجام شد"

            } catch (e: Exception) {
                message = e.message ?: "خطا در ترجمه"
            }

            loading = false
        }
    }

    // تولید گفتار با سرویس OpenAI TTS
    fun speakText() {
        val textToSpeak = translatedText.ifBlank {
            aiText
        }

        if (textToSpeak.isBlank()) {
            message = "متنی برای تبدیل به گفتار وجود ندارد"
            return
        }

        if (openAiApiKey.isBlank()) {
            message = "برای تولید صدا، کلید OpenAI را وارد کن"
            menu = "تنظیمات"
            return
        }

        scope.launch {
            loading = true
            message = "در حال تولید فایل صوتی ..."

            try {
                val body = JSONObject()
                    .put("text", textToSpeak)
                    .put("api_key", openAiApiKey)

                val result = callBackend("speech", body)

                val encoded = result.optString("audio_base64")

                if (encoded.isBlank()) {
                    throw Exception("فایل صوتی از سرور دریافت نشد")
                }

                val audio = Base64.decode(
                    encoded,
                    Base64.DEFAULT
                )

                val file = File(
                    context.cacheDir,
                    "safa_voice.mp3"
                )

                file.writeBytes(audio)

                speechPlayer.stop()
                speechPlayer.setMediaItem(
                    MediaItem.fromUri(Uri.fromFile(file))
                )
                speechPlayer.prepare()
                speechPlayer.play()

                message = "صدای تولیدشده در حال پخش است"

            } catch (e: Exception) {
                message = e.message ?: "خطا در تولید صدا"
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
            .putString("backend", backend.trim())
            .putString("gemini_key", geminiApiKey.trim())
            .putString("openai_key", openAiApiKey.trim())
            .apply()

        message = "تنظیمات ذخیره شد"
    }

    // آزادسازی منابع پخش
    DisposableEffect(Unit) {
        onDispose {
            player.release()
            speechPlayer.release()
        }
    }

    // بارگذاری اولیه برنامه
    LaunchedEffect(Unit) {
        loading = true
        loadCountries()

        try {
            loadChannelsFromBackend(
                countryCode = "fas",
                countryName = "شبکه‌های فارسی"
            )

            selectedCountry = "شبکه‌های فارسی"
            message = "${channels.size} شبکه فارسی دریافت شد"

        } catch (e: Exception) {
            message = e.message ?: "اتصال به سرور شبکه‌ها ناموفق بود"
        }

        loading = false
    }

    val darkColors = darkColorScheme(
        primary = Color(0xFF8FE8FF),
        onPrimary = Color(0xFF062039),
        secondary = Color(0xFFBDEFFF),
        background = Color(0xFF061426),
        surface = Color(0xFF102B49),
        onBackground = Color(0xFFEAF8FF),
        onSurface = Color(0xFFEAF8FF)
    )

    MaterialTheme(colorScheme = darkColors) {
        Scaffold(
            containerColor = Color(0xFF061426),

            topBar = {
                TopAppBar(
                    title = {
                        Text("SAFA TV | تلویزیون جهانی")
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF102B49),
                        titleContentColor = Color(0xFFBDEFFF)
                    )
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
                        .horizontalScroll(rememberScrollState()),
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

                // پیام وضعیت
                Text(
                    text = message,
                    modifier = Modifier.padding(
                        horizontal = 12.dp,
                        vertical = 6.dp
                    ),
                    color = MaterialTheme.colorScheme.primary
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
                            text = "شبکه در حال پخش: $selectedChannel",
                            modifier = Modifier.padding(8.dp)
                        )

                        Text(
                            text = "فهرست انتخاب‌شده: $selectedCountry",
                            modifier = Modifier.padding(8.dp)
                        )

                        OutlinedTextField(
                            value = channelSearch,
                            onValueChange = {
                                channelSearch = it
                            },
                            label = {
                                Text("جست‌وجوی نام شبکه")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            singleLine = true
                        )

                        Text(
                            "انتخاب کشور یا زبان",
                            modifier = Modifier.padding(8.dp),
                            color = MaterialTheme.colorScheme.secondary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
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
                                Text("لینک فهرست M3U شخصی")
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
                            enabled = playlistUrl.isNotBlank() && !loading,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Text("افزودن فهرست شخصی")
                        }

                        val filteredChannels = channels.filter {
                            it.name.contains(
                                channelSearch,
                                ignoreCase = true
                            )
                        }

                        Text(
                            "تعداد شبکه‌ها: ${filteredChannels.size}",
                            modifier = Modifier.padding(8.dp),
                            color = MaterialTheme.colorScheme.secondary
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                items = filteredChannels,
                                key = { it.url }
                            ) { channel ->

                                ListItem(
                                    headlineContent = {
                                        Text(channel.name)
                                    },
                                    supportingContent = {
                                        Text(
                                            if (channel.category.isNotBlank()) {
                                                "${channel.country} | ${channel.category}"
                                            } else {
                                                channel.country
                                            }
                                        )
                                    },
                                    modifier = Modifier.clickable {
                                        playChannel(channel)
                                    },
                                    colors = ListItemDefaults.colors(
                                        containerColor = Color(0xFF102B49)
                                    )
                                )

                                HorizontalDivider(
                                    color = Color(0xFF244765)
                                )
                            }
                        }
                    }

                    // صفحه هوش مصنوعی
                    "هوش مصنوعی" -> {

                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {

                            Text(
                                "مرکز هوش مصنوعی SAFA",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(Modifier.height(12.dp))

                            Text("سرویس ترجمه: Google Gemini")

                            Spacer(Modifier.height(12.dp))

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

                            Spacer(Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    translateText()
                                },
                                enabled = aiText.isNotBlank() &&
                                    geminiApiKey.isNotBlank() &&
                                    !loading
                            ) {
                                Text("ترجمه به فارسی با Gemini")
                            }

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "متن ترجمه‌شده:",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                tonalElevation = 3.dp
                            ) {
                                Text(
                                    text = translatedText.ifBlank {
                                        "متن ترجمه‌شده اینجا نمایش داده می‌شود"
                                    },
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            Button(
                                onClick = {
                                    speakText()
                                },
                                enabled = (
                                    translatedText.isNotBlank() ||
                                    aiText.isNotBlank()
                                ) && openAiApiKey.isNotBlank() && !loading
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

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "توجه: این بخش متن را ترجمه می‌کند و صدای تولیدشده را پخش می‌کند. " +
                                    "دوبله زنده و خودکار صدای شبکه هنوز در این نسخه پیاده‌سازی نشده است."
                            )
                        }
                    }

                    // صفحه تنظیمات
                    "تنظیمات" -> {

                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {

                            Text(
                                "تنظیمات SAFA TV",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(Modifier.height(14.dp))

                            OutlinedTextField(
                                value = backend,
                                onValueChange = {
                                    backend = it
                                },
                                label = {
                                    Text("آدرس سرور SAFA")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = geminiApiKey,
                                onValueChange = {
                                    geminiApiKey = it
                                },
                                label = {
                                    Text("کلید API گوگل Gemini")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )

                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = openAiApiKey,
                                onValueChange = {
                                    openAiApiKey = it
                                },
                                label = {
                                    Text("کلید API برای صدای OpenAI")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )

                            Spacer(Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    saveSettings()
                                }
                            ) {
                                Text("ذخیره تنظیمات")
                            }

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "سرور پیش‌فرض SAFA تنظیم شده است. " +
                                    "برای ترجمه، کلید Gemini و برای تولید گفتار، " +
                                    "کلید OpenAI لازم است."
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "کلیدهای واردشده در حافظه تنظیمات برنامه ذخیره می‌شوند. " +
                                    "برای انتشار عمومی، بهتر است مدیریت امن کلیدها در سمت سرور انجام شود."
                            )
                        }
                    }
                }
            }
        }
    }
}

// پردازش فهرست M3U شخصی
fun parseM3U(
    content: String,
    country: String
): List<TVChannel> {

    val parsed = mutableListOf<TVChannel>()
    var name = "بدون نام"
    var logo = ""
    var category = ""

    content.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()

        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {

                val tvgName = Regex(
                    "tvg-name=\"([^\"]+)\""
                ).find(line)?.groupValues?.getOrNull(1)

                logo = Regex(
                    "tvg-logo=\"([^\"]+)\""
                ).find(line)?.groupValues?.getOrNull(1) ?: ""

                category = Regex(
                    "group-title=\"([^\"]+)\""
                ).find(line)?.groupValues?.getOrNull(1) ?: ""

                val displayName = line.substringAfterLast(",").trim()

                name = (tvgName ?: displayName)
                    .ifBlank { "بدون نام" }
            }

            line.startsWith("http://") ||
                line.startsWith("https://") -> {

                parsed.add(
                    TVChannel(
                        name = name,
                        url = line,
                        country = country,
                        category = category,
                        logo = logo
                    )
                )

                name = "بدون نام"
                logo = ""
                category = ""
            }
        }
    }

    return parsed.distinctBy { it.url }
}
