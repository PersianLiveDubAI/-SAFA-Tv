package com.safatv.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import android.util.Base64

private const val WORKER_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

private val Night = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Gold = Color(0xFF8FE8FF)
private val Muted = Color(0xFFA9C9DF)

data class SafaCountry(
    val name: String,
    val flag: String,
    val code: String,
    val type: String = "countries"
)

data class SafaChannel(
    val name: String,
    val url: String,
    val logo: String = "",
    val group: String = ""
)

private val countries = listOf(
    SafaCountry("شبکه‌های فارسی", "🇮🇷", "fas", "languages"),
    SafaCountry("ایران", "🇮🇷", "IR"),
    SafaCountry("افغانستان", "🇦🇫", "AF"),
    SafaCountry("تاجیکستان", "🇹🇯", "TJ"),
    SafaCountry("آمریکا", "🇺🇸", "US"),
    SafaCountry("بریتانیا", "🇬🇧", "GB"),
    SafaCountry("آلمان", "🇩🇪", "DE"),
    SafaCountry("فرانسه", "🇫🇷", "FR"),
    SafaCountry("ترکیه", "🇹🇷", "TR"),
    SafaCountry("عراق", "🇮🇶", "IQ"),
    SafaCountry("امارات", "🇦🇪", "AE"),
    SafaCountry("کانادا", "🇨🇦", "CA"),
    SafaCountry("استرالیا", "🇦🇺", "AU"),
    SafaCountry("ایتالیا", "🇮🇹", "IT"),
    SafaCountry("روسیه", "🇷🇺", "RU"),
    SafaCountry("ژاپن", "🇯🇵", "JP"),
    SafaCountry("کره جنوبی", "🇰🇷", "KR"),
    SafaCountry("پاکستان", "🇵🇰", "PK"),
    SafaCountry("هند", "🇮🇳", "IN"),
    SafaCountry("چین", "🇨🇳", "CN"),
    SafaCountry("مالزی", "🇲🇾", "MY"),
    SafaCountry("اسپانیا", "🇪🇸", "ES")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafaTvApp()
        }
    }
}

@Composable
fun SafaTvApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val preferences = remember {
        context.getSharedPreferences("safa_settings", 0)
    }

    var apiKey by remember {
        mutableStateOf(preferences.getString("gemini_key", "") ?: "")
    }

    var selectedCountry by remember {
        mutableStateOf(countries.first())
    }

    var channels by remember { mutableStateOf<List<SafaChannel>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf<SafaChannel?>(null) }
    var search by remember { mutableStateOf("") }
    var customPlaylist by remember { mutableStateOf("") }
    var inputText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("آماده اتصال") }
    var loading by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    suspend fun loadPlaylist(url: String) {
        loading = true
        status = "در حال دریافت فهرست شبکه‌ها..."

        try {
            val result = withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 20000
                connection.readTimeout = 30000
                connection.setRequestProperty("User-Agent", "SAFA-TV-Android")
                try {
                    connection.inputStream.bufferedReader().use {
                        it.readText()
                    }
                } finally {
                    connection.disconnect()
                }
            }

            val parsed = parseM3u(result)
            channels = parsed
            status = if (parsed.isEmpty()) {
                "شبکه‌ای در فهرست پیدا نشد."
            } else {
                "${parsed.size} شبکه دریافت شد."
            }
        } catch (e: Exception) {
            status = "خطا در دریافت شبکه‌ها: ${e.message ?: "اتصال ناموفق"}"
        } finally {
            loading = false
        }
    }

    suspend fun loadCountry(country: SafaCountry) {
        selectedCountry = country
        val url = "$WORKER_URL/channels?type=${country.type}&code=${country.code}"
        loadPlaylist(url)
    }

    suspend fun loadCustomPlaylist(url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            status = "آدرس فهرست معتبر نیست."
            return
        }
        loadPlaylist(url)
    }

    suspend fun translateText() {
        if (apiKey.isBlank()) {
            status = "ابتدا کلید Gemini را در تنظیمات وارد کن."
            return
        }
        if (inputText.isBlank()) {
            status = "متن برای ترجمه وارد نشده است."
            return
        }

        loading = true
        status = "در حال ترجمه با Gemini..."

        try {
            val response = postJson(
                "$WORKER_URL/translate",
                JSONObject().apply {
                    put("text", inputText)
                    put("api_key", apiKey.trim())
                }
            )

            translatedText = response.optString("translated_text")
                .ifBlank { response.optString("text") }

            status = if (translatedText.isNotBlank()) {
                "ترجمه با موفقیت انجام شد."
            } else {
                "پاسخ ترجمه خالی است."
            }
        } catch (e: Exception) {
            status = "خطای ترجمه: ${e.message}"
        } finally {
            loading = false
        }
    }

    suspend fun speakText() {
        if (apiKey.isBlank()) {
            status = "ابتدا کلید Gemini را وارد کن."
            return
        }

        val textToSpeak = translatedText.ifBlank { inputText }
        if (textToSpeak.isBlank()) {
            status = "ابتدا متنی برای خواندن وارد کن."
            return
        }

        loading = true
        status = "در حال ساخت صدای دوبله..."

        try {
            val response = postJson(
                "$WORKER_URL/speech",
                JSONObject().apply {
                    put("text", textToSpeak)
                    put("api_key", apiKey.trim())
                }
            )

            val audioBase64 = response.optString("audio_base64")
            if (audioBase64.isBlank()) {
                throw Exception(
                    response.optString("error", "فایل صوتی دریافت نشد")
                )
            }

            val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
            val audioFile = File(context.cacheDir, "safa_voice.wav")
            audioFile.writeBytes(audioBytes)

            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(audioFile)))
            player.prepare()
            player.play()

            status = "صدای دوبله ساخته و پخش شد."
        } catch (e: Exception) {
            status = "خطای تولید صدا: ${e.message}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadCountry(countries.first())
    }

    val filteredChannels = channels.filter {
        it.name.contains(search, ignoreCase = true) ||
            it.group.contains(search, ignoreCase = true)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold,
            secondary = Crystal,
            background = Night,
            surface = Panel
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Night
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Header()

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("شبکه‌ها", "هوش مصنوعی", "تنظیمات").forEachIndexed { index, title ->
                        Button(
                            onClick = { selectedTab = index },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedTab == index) Gold else Panel,
                                contentColor = if (selectedTab == index) Night else Crystal
                            )
                        ) {
                            Text(title, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                StatusCard(status, loading)

                Spacer(Modifier.height(16.dp))

                when (selectedTab) {
                    0 -> {
                        Text(
                            "کشورها و شبکه‌های تلویزیونی",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(10.dp))

                        countries.forEach { country ->
                            CountryRow(country) {
                                scope.launch {
                                    search = ""
                                    loadCountry(country)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = customPlaylist,
                            onValueChange = { customPlaylist = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("آدرس فهرست M3U") }
                        )

                        Button(
                            onClick = {
                                scope.launch {
                                    loadCustomPlaylist(customPlaylist.trim())
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("بارگذاری فهرست دلخواه")
                        }

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("جست‌وجوی شبکه") }
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "شبکه‌های ${selectedCountry.name} (${filteredChannels.size})",
                            color = Crystal,
                            fontWeight = FontWeight.Bold
                        )

                        filteredChannels.forEach { channel ->
                            ChannelRow(channel) {
                                selectedChannel = channel
                                player.setMediaItem(MediaItem.fromUri(channel.url))
                                player.prepare()
                                player.play()
                                status = "در حال پخش: ${channel.name}"
                            }
                        }

                        selectedChannel?.let { channel ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "در حال پخش: ${channel.name}",
                                color = Gold,
                                fontWeight = FontWeight.Bold
                            )

                            AndroidView(
                                factory = { viewContext ->
                                    PlayerView(viewContext).apply {
                                        this.player = player
                                        useController = true
                                    }
                                },
                                update = { it.player = player },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                                    .background(Color.Black)
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(onClick = { player.play() }) {
                                    Text("پخش")
                                }
                                Button(onClick = { player.pause() }) {
                                    Text("توقف")
                                }
                                OutlinedButton(onClick = {
                                    player.stop()
                                    selectedChannel = null
                                }) {
                                    Text("بستن")
                                }
                            }
                        }
                    }

                    1 -> {
                        Text(
                            "هوش مصنوعی و دوبله فارسی",
                            color = Gold,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp),
                            label = { Text("متن برای ترجمه و دوبله") }
                        )

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = {
                                scope.launch { translateText() }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ترجمه به فارسی با Gemini")
                        }

                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = translatedText,
                            onValueChange = { translatedText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp),
                            label = { Text("متن ترجمه‌شده") }
                        )

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = {
                                scope.launch { speakText() }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ساخت و پخش صدای دوبله")
                        }

                        Spacer(Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                player.pause()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("توقف صدای دوبله")
                        }

                        Text(
                            "توجه: این بخش ترجمه متن و تولید صدای آن را انجام می‌دهد. دوبله زنده و هم‌زمان صدای شبکه هنوز در این نسخه پیاده‌سازی نشده است.",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }

                    2 -> {
                        Text(
                            "تنظیمات SAFA TV",
                            color = Gold,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("کلید API گوگل Gemini") },
                            placeholder = { Text("کلید Gemini را وارد کن") }
                        )

                        Spacer(Modifier.height(10.dp))

                        Button(
                            onClick = {
                                preferences.edit()
                                    .putString("gemini_key", apiKey.trim())
                                    .apply()
                                status = "کلید Gemini در تنظیمات گوشی ذخیره شد."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("ذخیره کلید Gemini")
                        }

                        Spacer(Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = {
                                apiKey = ""
                                preferences.edit().remove("gemini_key").apply()
                                status = "کلید ذخیره‌شده پاک شد."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("پاک کردن کلید")
                        }

                        Spacer(Modifier.height(20.dp))

                        Text("نشانی سرور:", color = Muted)
                        Text(WORKER_URL, color = Crystal, fontSize = 12.sp)

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "نسخه رابط: SAFA TV 1.0.0",
                            color = Muted
                        )
                    }
                }

                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

private fun parseM3u(content: String): List<SafaChannel> {
    val result = mutableListOf<SafaChannel>()
    var name = ""
    var logo = ""
    var group = ""

    content.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()

        when {
            line.startsWith("#EXTINF", true) -> {
                name = line.substringAfterLast(",").trim()
                logo = Regex("""tvg-logo=["']([^"']*)["']""")
                    .find(line)?.groupValues?.getOrNull(1) ?: ""
                group = Regex("""group-title=["']([^"']*)["']""")
                    .find(line)?.groupValues?.getOrNull(1) ?: ""
            }

            line.startsWith("http://", true) ||
                line.startsWith("https://", true) -> {
                result.add(
                    SafaChannel(
                        name = name.ifBlank { "شبکه بدون نام" },
                        url = line,
                        logo = logo,
                        group = group
                    )
                )
                name = ""
                logo = ""
                group = ""
            }
        }
    }

    return result
}

private suspend fun postJson(
    endpoint: String,
    body: JSONObject
): JSONObject = withContext(Dispatchers.IO) {
    val connection = URL(endpoint).openConnection() as HttpURLConnection

    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 30000
        connection.readTimeout = 120000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val responseText = stream?.bufferedReader()?.use {
            it.readText()
        } ?: ""

        val json = JSONObject(responseText)

        if (code !in 200..299 || json.optBoolean("success") == false) {
            throw Exception(
                json.optString("error")
                    .ifBlank { "خطای سرور ($code)" }
            )
        }

        json
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun Header() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color.White, Crystal, Color(0xFF4AAED6))
                    ),
                    RoundedCornerShape(15.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "S",
                color = Night,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(Modifier.width(12.dp))

        Column {
            Text(
                "SAFA TV",
                color = Gold,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "WORLD TELEVISION • AI",
                color = Muted,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun StatusCard(status: String, loading: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (loading) "در حال انجام..." else "وضعیت سیستم",
                    color = Gold,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(status, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CountryRow(
    country: SafaCountry,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(13.dp)
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(country.flag, fontSize = 25.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                country.name,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text("مشاهده ←", color = Gold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ChannelRow(
    channel: SafaChannel,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    channel.name,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                if (channel.group.isNotBlank()) {
                    Text(
                        channel.group,
                        color = Muted,
                        fontSize = 11.sp
                                        )
            }
        }

        Text(
            "▶ پخش",
            color = Gold,
            fontWeight = FontWeight.Bold
        )
    }
}
}
