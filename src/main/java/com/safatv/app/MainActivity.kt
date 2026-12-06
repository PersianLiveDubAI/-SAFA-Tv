package com.safatv.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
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

private val Navy = Color(0xFF041321)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val Crystal = Color(0xFFBDEFFF)
private val Gold = Color(0xFFFFD978)
private val Glass = Color(0xCC123B59)

private fun countryFlag(code: String): String {
    if (code == "fas") return "🌐"

    val normalized = code.uppercase(Locale.ROOT)

    if (normalized.length != 2) return "🌍"

    val first = normalized[0].code - 'A'.code + 0x1F1E6
    val second = normalized[1].code - 'A'.code + 0x1F1E6

    return String(Character.toChars(first)) +
        String(Character.toChars(second))
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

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

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var filtered by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var selectedCountry by remember {
        mutableStateOf(countries.first())
    }

    var selectedChannel by remember {
        mutableStateOf<TVChannel?>(null)
    }

    var query by remember {
        mutableStateOf("")
    }

    var status by remember {
        mutableStateOf("به SAFA TV خوش آمدید")
    }

    var busy by remember {
        mutableStateOf(false)
    }

    var showAi by remember {
        mutableStateOf(false)
    }

    var showPlaylist by remember {
        mutableStateOf(false)
    }

    var fullPlayer by remember {
        mutableStateOf(false)
    }

    var adultMode by remember {
        mutableStateOf(false)
    }

    var showAdultWarning by remember {
        mutableStateOf(false)
    }

    var playlistCountry by remember {
        mutableStateOf("custom")
    }

    var aiKey by remember {
        mutableStateOf("")
    }

    var aiPrompt by remember {
        mutableStateOf("")
    }

    var aiResponse by remember {
        mutableStateOf("")
    }

    var aiBusy by remember {
        mutableStateOf(false)
    }

    var playlistUrl by remember {
        mutableStateOf("")
    }

    val player = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    val tts = remember(context) {
        TextToSpeech(context) { }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {

            override fun onPlayerError(error: PlaybackException) {
                status = "خطای پخش: ${error.errorCodeName}"
            }

            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        status = "در حال بارگذاری شبکه..."
                    }

                    Player.STATE_READY -> {
                        status = "شبکه آماده پخش است"
                    }

                    Player.STATE_ENDED -> {
                        status = "پخش شبکه پایان یافت"
                    }
                }
            }
        }

        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            player.release()
            tts.shutdown()
        }
    }

    fun closePlayer() {
        fullPlayer = false
        player.pause()
        player.stop()
    }

    BackHandler(enabled = fullPlayer) {
        closePlayer()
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
            val intent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    "fa-IR"
                )

                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "صحبت کنید"
                )
            }

            speechLauncher.launch(intent)

        } catch (_: Exception) {
            status = "تشخیص گفتار در دسترس نیست"
        }
    }

    fun speakText(text: String) {
        if
