package com.safatv.app

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Night = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFFA9C9DF)

data class Country(
    val name: String,
    val code: String,
    val isLanguage: Boolean = false
)

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue,
                    secondary = Crystal,
                    background = Night,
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

    val countries = remember {
        listOf(
            Country("فارسی", "fas", true),
            Country("ایران", "IR"),
            Country("افغانستان", "AF"),
            Country("تاجیکستان", "TJ"),
            Country("آمریکا", "US"),
            Country("انگلستان", "GB"),
            Country("آلمان", "DE"),
            Country("فرانسه", "FR"),
            Country("ترکیه", "TR"),
            Country("عراق", "IQ"),
            Country("امارات", "AE"),
            Country("کانادا", "CA"),
            Country("استرالیا", "AU"),
            Country("ایتالیا", "IT"),
            Country("روسیه", "RU"),
            Country("ژاپن", "JP"),
            Country("کره جنوبی", "KR"),
            Country("پاکستان", "PK"),
            Country("هند", "IN"),
            Country("چین", "CN"),
            Country("مالزی", "MY"),
            Country("اسپانیا", "ES")
        )
    }

    var selectedCountry by remember { mutableStateOf(countries[0]) }
    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }

    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("به SAFA TV خوش آمدید") }

    var searchText by remember { mutableStateOf("") }
    var playlistUrl by remember { mutableStateOf("") }

    var showSettings by remember { mutableStateOf(false) }
    var showAI by remember { mutableStateOf(false) }

    var geminiKey by remember {
        mutableStateOf(
            context.getSharedPreferences("safa_settings", 0)
                .getString("gemini_key", "") ?: ""
        )
    }

    var temporaryKey by remember { mutableStateOf(geminiKey) }
    var aiText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }

    val dataSourceFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent("SAFA-TV-Android/1.3")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(30000)
            .setReadTimeoutMs(45000)
    }

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSourceFactory)
            )
            .build()
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                // زبان فارسی در صورت پشتیبانی گوشی انتخاب می‌شود.
            }
        }
    }

    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()

            if (!spoken.isNullOrBlank()) {
                aiText = spoken
            }
        }
    }

    fun loadCountry(country: Country) {
        selectedCountry = country
        loading = true
        status = "در حال دریافت شبکه‌های ${country.name}..."

        scope.launch {
            val result: List<TVChannel> = withContext(Dispatchers.IO) {
                try {
                    downloadChannels(country.code, country.isLanguage)
                } catch (e: Exception) {
                    emptyList<TVChannel>()
                }
            }

            channels = result
            loading = false

            status = if (result.isEmpty()) {
                "شبکه‌ای دریافت نشد؛ اتصال اینترنت را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun loadCustomPlaylist() {
        if (playlistUrl.isBlank()) {
            status = "ابتدا آدرس فهرست M3U را وارد کنید"
            return
        }

        loading = true
        status = "در حال دریافت فهرست اختصاصی..."

        scope.launch {
            val result: List<TVChannel> = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(playlistUrl.trim())
                } catch (e: Exception) {
                    emptyList<TVChannel>()
                }
            }

            channels = result
            loading = false
            status = if (result.isEmpty()) {
                "فهرست دریافت نشد؛ آدرس را بررسی کنید"
            } else {
                "${result.size} شبکه از فهرست شما دریافت شد"
            }
        }
    }

    fun playChannel(channel: TVChannel) {
        try {
            selectedChannel = channel

            val mediaItemBuilder = MediaItem.Builder()
                .setUri(channel.url)

            if (channel.url.contains(".m3u8", ignoreCase = true)) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }

            player.stop()
            player.clearMediaItems()
            player.setMediaItem(mediaItemBuilder.build())
            player.prepare()
            player.playWhenReady = true

            status = "در حال پخش: ${channel.name}"
        } catch (e: Exception) {
            status = "خطا در پخش شبکه: ${e.message ?: "نامشخص"}"
        }
    }

    fun translateWithGemini() {
        if (geminiKey.isBlank()) {
            status = "ابتدا کلید Gemini را در تنظیمات وارد کنید"
            showSettings = true
            return
        }

        if (aiText.isBlank()) {
            status = "متنی برای ترجمه وارد کنید"
            return
        }

        aiLoading = true
        translatedText = ""
        status = "در حال ترجمه با هوش مصنوعی..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    callGemini(aiText, geminiKey)
                } catch (e: Exception) {
                    "خطا در ارتباط با Gemini: ${e.message}"
                }
            }

            translatedText = result
            aiLoading = false
            status = "ترجمه آماده شد"
        }
    }

    LaunchedEffect(Unit) {
        loadCountry(countries[0])
    }

    val filteredChannels = channels.filter {
        it.name.contains(searchText, ignoreCase = true) ||
                it.group.contains(searchText, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(12.dp)
    ) {

        // سربرگ برنامه
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Panel,
                    RoundedCornerShape(18.dp)
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "SAFA TV",
                    color = Crystal,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "تلویزیون جهانی با هوش مصنوعی",
                    color = Muted,
                    fontSize = 12.sp
                )
            }

            IconButton(onClick = { showSettings = true }) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "تنظیمات",
                    tint = Crystal
                )
            }

            IconButton(onClick = { showAI = !showAI }) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "هوش مصنوعی",
                    tint = Blue
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // انتخاب کشور
        Text(
            "انتخاب کشور و زبان",
            color = Crystal,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            horizontalAlignment = Alignment.Start
        ) {
            item {
                Row {
                    countries.forEach { country ->
                        Surface(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable {
