package com.safatv.app

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

data class Country(
    val name: String,
    val code: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = androidx.compose.ui.graphics.Color(0xFF55C8FF),
                    background = androidx.compose.ui.graphics.Color(0xFF071A2C),
                    surface = androidx.compose.ui.graphics.Color(0xFF102B43)
                )
            ) {
                SafaScreen()
            }
        }
    }
}

private val countries = listOf(
    Country("همه شبکه‌های فارسی", "fas"),
    Country("ایران", "ir"),
    Country("افغانستان", "af"),
    Country("تاجیکستان", "tj"),
    Country("آمریکا", "us"),
    Country("اسپانیا", "es"),
    Country("ژاپن", "jp"),
    Country("چین", "cn"),
    Country("مالزی", "my"),
    Country("هند", "in"),
    Country("آلمان", "de"),
    Country("انگلستان", "gb"),
    Country("فرانسه", "fr"),
    Country("ترکیه", "tr"),
    Country("عراق", "iq"),
    Country("امارات", "ae"),
    Country("کانادا", "ca"),
    Country("استرالیا", "au"),
    Country("ایتالیا", "it"),
    Country("روسیه", "ru"),
    Country("کره جنوبی", "kr"),
    Country("پاکستان", "pk")
)

@Composable
fun SafaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf(emptyList<TVChannel>()) }
    var filtered by remember { mutableStateOf(emptyList<TVChannel>()) }

    var selectedCountry by remember { mutableStateOf(countries.first()) }
    var selected by remember { mutableStateOf<TVChannel?>(null) }

    var query by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf("برای دریافت شبکه‌ها یک کشور را انتخاب کنید")
    }

    var busy by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showM3u by remember { mutableStateOf(false) }

    var aiKey by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiResponse by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    var m3uUrl by remember { mutableStateOf("") }
    var spokenText by remember { mutableStateOf("") }

    val exoPlayer = remember {
        ExoPlayer.Builder(ctx).build()
    }

    val tts = remember {
        TextToSpeech(ctx) { result ->
            if (result == TextToSpeech.SUCCESS) {
                ttsLanguage = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
            tts.shutdown()
        }
    }

    val speechLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val words = result.data?.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS
            )

            if (!words.isNullOrEmpty()) {
                spokenText = words[0]
                status = "گفتار به متن: ${words[0]}"
                tts.language = Locale("fa", "IR")
            }
        }

    fun speak() {
        if (spokenText.isNotBlank()) {
            tts.language = Locale("fa", "IR")
            tts.speak(
                spokenText,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "safa-tts"
            )
        }
    }

    suspend fun load(url: String, country: String) {
        busy = true
        status = "در حال دریافت فهرست شبکه‌ها…"

        try {
            val loaded = withContext(Dispatchers.IO) {
                val connection =
                    URL(url).openConnection() as HttpURLConnection

                connection.connectTimeout = 15000
                connection.readTimeout = 25000
                connection.setRequestProperty(
                    "User-Agent",
                    "SAFA-TV/1.0"
                )

                try {
                    parseM3u(
                        connection.inputStream
                            .bufferedReader()
                            .use { it.readText() },
                        country
                    )
                } finally {
                    connection.disconnect()
                }
            }

            channels = (
                channels.filterNot { it.country == country } + loaded
            ).distinctBy { it.url }

            filtered = loaded

            status = if (loaded.isEmpty()) {
                "در این فهرست شبکه‌ای پیدا نشد."
            } else {
                "${loaded.size} شبکه دریافت شد. لینک‌ها ممکن است تغییر کنند."
            }

        } catch (_: Exception) {
            status = "دریافت ناموفق بود؛ اینترنت یا فهرست را بررسی کنید."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        aiKey = readGeminiKey(ctx)

        load(
            "https://iptv-org.github.io/iptv/languages/fas.m3u",
            "fas"
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {

        Row(
            Modifier.fillMax
