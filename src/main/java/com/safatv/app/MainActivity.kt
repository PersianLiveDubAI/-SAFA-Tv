package com.safatv.app

import android.media.MediaPlayer
import android.os.Bundle
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

class MainActivity : ComponentActivity() {

    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("safa_settings", Context.MODE_PRIVATE)

        setContent {
            var tab by remember { mutableStateOf(0) }
            var apiKey by remember {
                mutableStateOf(prefs.getString("gemini_key", "") ?: "")
            }
            var countryCode by remember { mutableStateOf("fas") }
            var backend by remember { mutableStateOf(BACKEND) }
            var inputText by remember { mutableStateOf("") }
            var translatedText by remember { mutableStateOf("") }
            var status by remember { mutableStateOf("آماده به کار") }
            var channels by remember { mutableStateOf(listOf<TVChannel>()) }
            var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }
            var loading by remember { mutableStateOf(false) }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan,
                    background = Navy,
                    surface = Panel
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Navy)
                        .padding(14.dp)
                ) {

                    Text(
                        "SAFA TV",
                        color = Crystal,
                        fontSize = 30.sp
                    )

                    Text(
                        "GLOBAL TELEVISION & AI",
                        color = Cyan,
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(15.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("شبکه‌ها", "هوش مصنوعی", "تنظیمات").forEachIndexed {
                                index, title ->
                            Button(
                                onClick = { tab = index },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor =
                                        if (tab == index) Cyan else Panel,
                                    contentColor =
                                        if (tab == index) Navy else White
                                )
                            ) {
                                Text(title)
                            }
                        }
                    }

                    Spacer(Modifier.height(15.dp))

                    when (tab) {

                        0 -> {

                            Text(
                                "انتخاب کشور یا زبان",
                                color = Crystal,
                                fontSize = 19.sp
                            )

                            Spacer(Modifier.height(8.dp))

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

                            LazyColumn(
                                modifier = Modifier.weight(1f)
                            ) {
                                items(countries) { item ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {
                                                countryCode = item.second
                                                loading = true
                                                status = "در حال دریافت شبکه‌ها..."

                                                lifecycleScope.launch {
                                                    try {
                                                        val list = withContext(
                                                            Dispatchers.IO
                                                        ) {
                                                            loadChannels(
                                                                backend,
                                                                item.second
                                                            )
                                                        }

                                                        channels = list
                                                        status =
                                                            "${list.size} شبکه دریافت شد"

                                                    } catch (e: Exception) {
                                                        status = e.message
                                                            ?: "خطا در دریافت شبکه‌ها"
                                                    }

                                                    loading = false
                                                }
                                            },
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {
                                        Text(
                                            item.first,
                                            color = Crystal,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                "شبکه‌های دریافتی: ${channels.size}",
                                color = Cyan
                            )

                            LazyColumn(
                                modifier = Modifier.weight(1f)
                            ) {
                                items(channels) { channel ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {
                                                selectedChannel = channel
                                                playChannel(channel.url)
                                                status = "در حال پخش ${channel.name}"
                                            },
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {
                                        Text(
                                            channel.name,
                                            color = White,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }

                            selectedChannel?.let {
                                Text(
                                    "در حال پخش: ${it.name}",
                                    color = Cyan
                                )
                            }

                            Text(
                                status,
                                color = Crystal,
                                fontSize = 12.sp
                            )

                            if (loading) {
                                CircularProgressIndicator(
                                    color = Cyan
                                )
                            }
                        }

                        1 -> {

                            Text(
                                "هوش مصنوعی Gemini",
                                color = Crystal,
                                fontSize = 21.sp
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "متن یا گفتار برای ترجمه:",
                                color = White
                            )

                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .background(
                                        Panel,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(12.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = White,
                                    fontSize = 16.sp
                                )
                            )

                            Spacer(Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    if (inputText.isNotBlank()) {
                                        loading = true

                                        lifecycleScope.launch {
                                            try {
                                                translatedText =
                                                    withContext(Dispatchers.IO) {
                                                        translate(
                                                            backend,
                                                            inputText,
                                                            apiKey
                                                        )
                                                    }

                                                status = "ترجمه انجام شد"

                                            } catch (e: Exception) {
                                                status = e.message
                                                    ?: "خطا در ترجمه"
                                            }

                                            loading = false
                                        }
                                    }
                                },
                                enabled = !loading
                            ) {
                                Text("ترجمه فارسی با Gemini")
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "نتیجه ترجمه:",
                                color = Crystal
                            )

                            Text(
                                translatedText,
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
                                onClick = {
                                    if (translatedText.isNotBlank()) {
                                        loading = true

                                        lifecycleScope.launch {
                                            try {
                                                val audio = withContext(
                                                    Dispatchers.IO
                                                ) {
                                                    generateSpeech(
                                                        backend,
                                                        translatedText
                                                    )
                                                }

                                                playAudio(audio)
                                                status = "پخش صدای دوبله"

                                            } catch (e: Exception) {
                                                status = e.message
                                                    ?: "خطا در تولید صدا"
                                            }

                                            loading = false
                                        }
                                    }
                                }
                            ) {
                                Text("تولید و پخش صدای دوبله")
                            }

                            Text(
                                status,
                                color = Cyan
                            )
                        }

                        2 -> {

                            Text(
                                "تنظیمات SAFA TV",
                                color = Crystal,
                                fontSize = 22.sp
                            )

                            Spacer(Modifier.height(15.dp))

                            Text(
                                "کلید اختصاصی Gemini",
                                color = White
                            )

                            BasicTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Panel,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(14.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = White
                                )
                            )

                            Spacer(Modifier.height(15.dp))

                            Text(
                                "آدرس Backend",
                                color = White
                            )

                            BasicTextField(
                                value = backend,
                                onValueChange = { backend = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Panel,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(14.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = White
                                )
                            )

                            Spacer(Modifier.height(15.dp))

                            Button(
                                onClick = {
                                    prefs.edit()
                                        .putString("gemini_key", apiKey)
                                        .apply()

                                    status = "تنظیمات ذخیره شد"
                                }
                            ) {
                                Text("ذخیره تنظیمات")
                            }

                            Text(
                                status,
                                color = Cyan
                            )
                        }
                    }
                }
            }
        }
    }

    private fun loadChannels(
        backend: String,
        code: String
    ): List<TVChannel> {

        val type = if (code == "fas") "languages" else "countries"

        val connection = URL(
            "$backend/channels?type=$type&code=$code"
        ).openConnection() as HttpURLConnection

        connection.connectTimeout = 20000
        connection.readTimeout = 30000

        val content = connection.inputStream
            .bufferedReader()
            .use { it.readText() }

        connection.disconnect()

        val result = mutableListOf<TVChannel>()
        var name = "Unknown"

        content.lines().forEach { line ->
            when {
                line.startsWith("#EXTINF") -> {
                    name = line.substringAfterLast(",")
                        .trim()
                        .ifBlank { "TV Channel" }
                }

                line.startsWith("http") -> {
                    result.add(
                        TVChannel(
                            name = name,
                            url = line.trim(),
                            country = code
                        )
                    )
                }
            }
        }

        return result
    }

    private fun translate(
        backend: String,
        text: String,
        key: String
    ): String {

        val connection = URL(
            "$backend/translate"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 60000
        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        val body = JSONObject()
            .put("text", text)
            .put("provider", "gemini")
            .put("api_key", key)

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val result = connection.inputStream
            .bufferedReader()
            .use { it.readText() }

        connection.disconnect()

        val json = JSONObject(result)

        if (!json.optBoolean("success", false)) {
            throw Exception(json.optString("error", "Translation failed"))
        }

        return json.optString("translated_text")
    }

    private fun generateSpeech(
        backend: String,
        text: String
    ): ByteArray {

        val connection = URL(
            "$backend/speech"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 120000
        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        val body = JSONObject().put("text", text)

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        if (connection.responseCode !in 200..299) {
            val error = connection.errorStream
                ?.bufferedReader()
                ?.use { it.readText() }

            throw Exception(error ?: "Speech generation failed")
        }

        val audio = connection.inputStream.use {
            it.readBytes()
        }

        connection.disconnect()

        return audio
    }

    private fun playAudio(audio: ByteArray) {
        val file = java.io.File(cacheDir, "safa_voice.mp3")
        file.writeBytes(audio)

        player?.release()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            start()
        }
    }

    private fun playChannel(url: String) {
        player?.release()

        player = MediaPlayer().apply {
            setDataSource(url)
            setOnPreparedListener { it.start() }
            setOnErrorListener { _, _, _ -> true }
            prepareAsync()
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
