package com.safatv.app

import android.media.MediaPlayer
import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val BACKEND =
    "https://safa-tv.reza1400sho1400.workers.dev"

private val Navy = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Cyan = Color(0xFF8FE8FF)
private val White = Color.White

private val Glass = Brush.linearGradient(
    listOf(
        Color(0xFF173F62),
        Color(0xFF102B49),
        Color(0xFF07192E)
    )
)

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

data class Country(
    val name: String,
    val code: String,
    val flag: String
)

private val countries = listOf(
    Country("فارسی", "fas", "🌐"),
    Country("ایران", "ir", "🇮🇷"),
    Country("افغانستان", "af", "🇦🇫"),
    Country("تاجیکستان", "tj", "🇹🇯"),
    Country("آمریکا", "us", "🇺🇸"),
    Country("انگلستان", "gb", "🇬🇧"),
    Country("آلمان", "de", "🇩🇪"),
    Country("فرانسه", "fr", "🇫🇷"),
    Country("ترکیه", "tr", "🇹🇷"),
    Country("عراق", "iq", "🇮🇶"),
    Country("امارات", "ae", "🇦🇪"),
    Country("کانادا", "ca", "🇨🇦"),
    Country("استرالیا", "au", "🇦🇺"),
    Country("ایتالیا", "it", "🇮🇹"),
    Country("روسیه", "ru", "🇷🇺"),
    Country("ژاپن", "jp", "🇯🇵"),
    Country("کره جنوبی", "kr", "🇰🇷"),
    Country("پاکستان", "pk", "🇵🇰"),
    Country("هند", "in", "🇮🇳"),
    Country("چین", "cn", "🇨🇳"),
    Country("مالزی", "my", "🇲🇾"),
    Country("اسپانیا", "es", "🇪🇸")
)

class MainActivity : ComponentActivity() {

    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        )

        setContent {

            var tab by remember { mutableIntStateOf(0) }

            var apiKey by remember {
                mutableStateOf(
                    prefs.getString("gemini_key", "") ?: ""
                )
            }

            var backend by remember {
                mutableStateOf(
                    prefs.getString("backend", BACKEND) ?: BACKEND
                )
            }

            var inputText by remember { mutableStateOf("") }
            var translatedText by remember { mutableStateOf("") }

            var channels by remember {
                mutableStateOf(listOf<TVChannel>())
            }

            var selectedChannel by remember {
                mutableStateOf<TVChannel?>(null)
            }

            var selectedCountry by remember {
                mutableStateOf(countries[0])
            }

            var channelLimit by remember {
                mutableIntStateOf(20)
            }

            var loading by remember {
                mutableStateOf(false)
            }

            var status by remember {
                mutableStateOf("به SAFA TV خوش آمدید")
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan,
                    secondary = Crystal,
                    background = Navy,
                    surface = Panel
                )
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Navy)
                        .padding(12.dp)
                ) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {

                            Text(
                                "SAFA TV",
                                color = Crystal,
                                fontSize = 29.sp
                            )

                            Text(
                                "GLOBAL CRYSTAL TELEVISION",
                                color = Cyan,
                                fontSize = 10.sp
                            )
                        }

                        Text(
                            "◆ LIVE",
                            color = Cyan,
                            fontSize = 13.sp
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {

                        listOf(
                            "شبکه‌ها",
                            "هوش مصنوعی",
                            "تنظیمات"
                        ).forEachIndexed { index, title ->

                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        tab = index
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor =
                                        if (tab == index)
                                            Color(0xFF24618B)
                                        else
                                            Panel
                                )
                            ) {

                                Text(
                                    title,
                                    color = Crystal,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .padding(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    when (tab) {

                        0 -> {

                            Text(
                                "شبکه‌های جهانی",
                                color = Crystal,
                                fontSize = 19.sp
                            )

                            Spacer(Modifier.height(8.dp))

                            Text(
                                "انتخاب کشور",
                                color = Cyan,
                                fontSize = 13.sp
                            )

                            LazyRow(
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {

                                items(countries) { country ->

                                    Card(
                                        modifier = Modifier
                                            .width(100.dp)
                                            .clickable {

                                                selectedCountry = country
                                                loading = true
                                                status =
                                                    "در حال دریافت شبکه‌ها..."

                                                lifecycleScope.launch {

                                                    try {

                                                        val result =
                                                            withContext(
                                                                Dispatchers.IO
                                                            ) {
                                                                loadChannels(
                                                                    backend,
                                                                    country.code
                                                                )
                                                            }

                                                        channels = result
                                                        selectedChannel = null

                                                        status =
                                                            "${result.size} شبکه دریافت شد"

                                                    } catch (e: Exception) {

                                                        status =
                                                            e.message
                                                                ?: "خطا در دریافت شبکه‌ها"
                                                    }

                                                    loading = false
                                                }
                                            },
                                        shape = RoundedCornerShape(15.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {

                                            Text(
                                                country.flag,
                                                fontSize = 27.sp
                                            )

                                            Text(
                                                country.name,
                                                color = Crystal,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Panel
                                )
                            ) {

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                    horizontalArrangement =
                                        Arrangement.SpaceBetween
                                ) {

                                    Column {

                                        Text(
                                            "تعداد شبکه‌های نمایشی",
                                            color = Crystal,
                                            fontSize = 12.sp
                                        )

                                        Text(
                                            "$channelLimit شبکه",
                                            color = Cyan,
                                            fontSize = 17.sp
                                        )
                                    }

                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp)
                                    ) {

                                        Button(
                                            onClick = {
                                                channelLimit =
                                                    (channelLimit - 10)
                                                        .coerceAtLeast(10)
                                            }
                                        ) {
                                            Text("−")
                                        }

                                        Button(
                                            onClick = {
                                                channelLimit =
                                                    (channelLimit + 10)
                                                        .coerceAtMost(500)
                                            }
                                        ) {
                                            Text("+")
                                        }

                                        Button(
                                            onClick = {
                                                loading = true

                                                lifecycleScope.launch {
                                                    try {
                                                        channels =
                                                            withContext(
                                                                Dispatchers.IO
                                                            ) {
                                                                loadChannels(
                                                                    backend,
                                                                    selectedCountry.code
                                                                )
                                                            }

                                                        status =
                                                            "فهرست شبکه‌ها به‌روز شد"

                                                    } catch (e: Exception) {
                                                        status =
                                                            e.message ?: "خطا"
                                                    }

                                                    loading = false
                                                }
                                            }
                                        ) {
                                            Text("↻")
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                "${selectedCountry.flag} ${selectedCountry.name} | ${channels.size} شبکه",
                                color = Cyan,
                                fontSize = 13.sp
                            )

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {

                                items(channels.take(channelLimit)) { channel ->

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {

                                                selectedChannel = channel

                                                playChannel(channel.url)

                                                status =
                                                    "در حال پخش ${channel.name}"
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor =
                                                if (selectedChannel == channel)
                                                    Color(0xFF245B80)
                                                else
                                                    Panel
                                        )
                                    ) {

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment =
                                                Alignment.CenterVertically
                                        ) {

                                            Text(
                                                "▶",
                                                color = Cyan
                                            )

                                            Spacer(Modifier.width(10.dp))

                                            Text(
                                                channel.name,
                                                color = White,
                                                modifier = Modifier.weight(1f)
                                            )

                                            Text(
                                                "LIVE",
                                                color = Cyan,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {

                                Button(
                                    onClick = {
                                        player?.pause()
                                        status = "پخش متوقف شد"
                                    }
                                ) {
                                    Text("توقف")
                                }

                                Button(
                                    onClick = {
                                        player?.start()
                                        status = "ادامه پخش"
                                    }
                                ) {
                                    Text("ادامه")
                                }

                                Button(
                                    onClick = {
                                        player?.release()
                                        player = null
                                        selectedChannel = null
                                        status = "پخش بسته شد"
                                    }
                                ) {
                                    Text("بستن")
                                }
                            }
                        }

                        1 -> {

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Glass,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp)
                            ) {

                                Text(
                                    "هوش مصنوعی و دوبله",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    "متن مورد نظر برای ترجمه فارسی:",
                                    color = White
                                )

                                BasicTextField(
                                    value = inputText,
                                    onValueChange = {
                                        inputText = it
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp),
                                    textStyle =
                                        androidx.compose.ui.text.TextStyle(
                                            color = White,
                                            fontSize = 16.sp
                                        )
                                )

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    enabled = !loading &&
                                        inputText.isNotBlank(),
                                    onClick = {

                                        loading = true

                                        lifecycleScope.launch {

                                            try {

                                                translatedText =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        translate(
                                                            backend,
                                                            inputText,
                                                            apiKey
                                                        )
                                                    }

                                                status = "ترجمه موفق بود"

                                            } catch (e: Exception) {

                                                status =
                                                    e.message ?: "خطای ترجمه"
                                            }

                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ترجمه با Gemini")
                                }

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    "متن ترجمه‌شده:",
                                    color = Crystal
                                )

                                Text(
                                    translatedText.ifBlank {
                                        "نتیجه ترجمه اینجا نمایش داده می‌شود"
                                    },
                                    color = White,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp)
                                )

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    enabled = !loading &&
                                        translatedText.isNotBlank(),
                                    onClick = {

                                        loading = true

                                        lifecycleScope.launch {

                                            try {

                                                val audio =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        generateSpeech(
                                                            backend,
                                                            translatedText
                                                        )
                                                    }

                                                playAudio(audio)

                                                status =
                                                    "صدای دوبله در حال پخش است"

                                            } catch (e: Exception) {

                                                status =
                                                    e.message ?: "خطای تولید صدا"
                                            }

                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("🔊 تولید صدای دوبله فارسی")
                                }

                                Spacer(Modifier.height(12.dp))

                                if (loading) {
                                    CircularProgressIndicator(
                                        color = Cyan
                                    )
                                }

                                Text(
                                    status,
                                    color = Cyan
                                )
                            }
                        }

                        2 -> {

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Glass,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp)
                            ) {

                                Text(
                                    "تنظیمات SAFA TV",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(18.dp))

                                Text(
                                    "کلید اختصاصی Gemini",
                                    color = White
                                )

                                BasicTextField(
                                    value = apiKey,
                                    onValueChange = {
                                        apiKey = it
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(14.dp),
                                    textStyle =
                                        androidx.compose.ui.text.TextStyle(
                                            color = White
                                        )
                                )

                                Spacer(Modifier.height(18.dp))

                                Text(
                                    "آدرس سرور",
                                    color = White
                                )

                                BasicTextField(
                                    value = backend,
                                    onValueChange = {
                                        backend = it
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(14.dp),
                                    textStyle =
                                        androidx.compose.ui.text.TextStyle(
                                            color = White
                                        )
                                )

                                Spacer(Modifier.height(20.dp))

                                Button(
                                    onClick = {

                                        prefs.edit()
                                            .putString(
                                                "gemini_key",
                                                apiKey
                                            )
                                            .putString(
                                                "backend",
                                                backend
                                            )
                                            .apply()

                                        status = "تنظیمات ذخیره شدند"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ذخیره تنظیمات")
                                }

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    status,
                                    color = Cyan
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(5.dp))

                    Text(
                        "SAFA TV • CRYSTAL BLUE",
                        color = Color(0xFF679AB9),
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }

    private fun loadChannels(
        backend: String,
        code: String
    ): List<TVChannel> {

        val type =
            if (code == "fas") "languages" else "countries"

        val connection = URL(
            "${backend.trimEnd('/')}/channels?type=$type&code=$code"
        ).openConnection() as HttpURLConnection

        connection.connectTimeout = 20000
        connection.readTimeout = 30000

        try {

            val responseCode = connection.responseCode

            if (responseCode !in 200..299) {
                throw Exception("خطای دریافت شبکه: $responseCode")
            }

            val content = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            val result = mutableListOf<TVChannel>()

            var name = "TV Channel"

            content.lines().forEach { line ->

                when {

                    line.startsWith("#EXTINF") -> {
                        name = line.substringAfterLast(",")
                            .trim()
                            .ifBlank { "TV Channel" }
                    }

                    line.startsWith("http://") ||
                    line.startsWith("https://") -> {

                        result.add(
                            TVChannel(
                                name = name,
                                url = line.trim(),
                                country = code
                            )
                        )

                        name = "TV Channel"
                    }
                }
            }

            return result

        } finally {
            connection.disconnect()
        }
    }

    private fun translate(
        backend: String,
        text: String,
        key: String
    ): String {

        val connection = URL(
            "${backend.trimEnd('/')}/translate"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 60000

        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        try {

            val body = JSONObject()
                .put("text", text)
                .put("provider", "gemini")
                .put("api_key", key)

            connection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val stream =
                if (connection.responseCode in 200..299)
                    connection.inputStream
                else
                    connection.errorStream

            val result = stream.bufferedReader()
                .use { it.readText() }

            if (connection.responseCode !in 200..299) {
                throw Exception(result)
            }

            val json = JSONObject(result)

            if (!json.optBoolean("success", false)) {
                throw Exception(
                    json.optString("error", "خطای ترجمه")
                )
            }

            return json.optString("translated_text")

        } finally {
            connection.disconnect()
        }
    }

    private fun generateSpeech(
        backend: String,
        text: String
    ): ByteArray {

        val connection = URL(
            "${backend.trimEnd('/')}/speech"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 120000

        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        try {

            val body = JSONObject()
                .put("text", text)

            connection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            if (connection.responseCode !in 200..299) {

                val error = connection.errorStream
                    ?.bufferedReader()
                    ?.use { it.readText() }

                throw Exception(
                    error ?: "خطای تولید صدای دوبله"
                )
            }

            return connection.inputStream.use {
                it.readBytes()
            }

        } finally {
            connection.disconnect()
        }
    }

    private fun playAudio(audio: ByteArray) {

        val file = java.io.File(
            cacheDir,
            "safa_voice.mp3"
        )

        file.writeBytes(audio)

        player?.release()

        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnPreparedListener {
                it.start()
            }
            setOnErrorListener { _, _, _ ->
                true
            }
            prepareAsync()
        }
    }

    private fun playChannel(url: String) {

        player?.release()

        player = MediaPlayer().apply {

            setDataSource(url)

            setOnPreparedListener {
                it.start()
            }

            setOnErrorListener { _, _, _ ->
                true
            }

            prepareAsync()
        }
    }

    override fun onDestroy() {

        player?.release()
        player = null

        super.onDestroy()
    }
}
