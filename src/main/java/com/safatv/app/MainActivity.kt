package com.safatv.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val DEFAULT_BACKEND =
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
    Country("کانادا", "ca", "🇨🇦"),
    Country("انگلستان", "gb", "🇬🇧"),
    Country("آلمان", "de", "🇩🇪"),
    Country("فرانسه", "fr", "🇫🇷"),
    Country("اسپانیا", "es", "🇪🇸"),
    Country("ایتالیا", "it", "🇮🇹"),
    Country("روسیه", "ru", "🇷🇺"),
    Country("ترکیه", "tr", "🇹🇷"),
    Country("عراق", "iq", "🇮🇶"),
    Country("امارات", "ae", "🇦🇪"),
    Country("عربستان", "sa", "🇸🇦"),
    Country("پاکستان", "pk", "🇵🇰"),
    Country("هند", "in", "🇮🇳"),
    Country("چین", "cn", "🇨🇳"),
    Country("ژاپن", "jp", "🇯🇵"),
    Country("کره جنوبی", "kr", "🇰🇷"),
    Country("مالزی", "my", "🇲🇾"),
    Country("استرالیا", "au", "🇦🇺"),
    Country("برزیل", "br", "🇧🇷"),
    Country("مکزیک", "mx", "🇲🇽"),
    Country("هلند", "nl", "🇳🇱"),
    Country("سوئیس", "ch", "🇨🇭"),
    Country("سوئد", "se", "🇸🇪"),
    Country("نروژ", "no", "🇳🇴"),
    Country("مصر", "eg", "🇪🇬"),
    Country("مراکش", "ma", "🇲🇦"),
    Country("سنگاپور", "sg", "🇸🇬"),
    Country("نیوزیلند", "nz", "🇳🇿"),
    Country("آفریقای جنوبی", "za", "🇿🇦")
)

class MainActivity : ComponentActivity() {

    private var channelPlayer: ExoPlayer? = null
    private var dubPlayer: MediaPlayer? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isTV =
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_LEANBACK
            ) ||
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_TELEVISION
            ) ||
            (resources.configuration.uiMode and
                Configuration.UI_MODE_TYPE_MASK) ==
                Configuration.UI_MODE_TYPE_TELEVISION

        requestedOrientation =
            if (isTV) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        val prefs = getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        )

        setContent {
            var tab by remember { mutableIntStateOf(0) }

            var backend by remember {
                mutableStateOf(
                    prefs.getString("backend", DEFAULT_BACKEND)
                        ?: DEFAULT_BACKEND
                )
            }

            var apiKey by remember {
                mutableStateOf(
                    prefs.getString("gemini_key", "") ?: ""
                )
            }

            var inputText by remember { mutableStateOf("") }
            var translatedText by remember { mutableStateOf("") }

            var channels by remember {
                mutableStateOf<List<TVChannel>>(emptyList())
            }

            var selectedChannel by remember {
                mutableStateOf<TVChannel?>(null)
            }

            var selectedCountry by remember {
                mutableStateOf(countries.first())
            }

            var playerInstance by remember {
                mutableStateOf<ExoPlayer?>(null)
            }

            var channelVolume by remember {
                mutableFloatStateOf(0.8f)
            }

            var dubVolume by remember {
                mutableFloatStateOf(1f)
            }

            var loading by remember { mutableStateOf(false) }
            var recording by remember { mutableStateOf(false) }
            var fullscreen by remember { mutableStateOf(false) }

            var status by remember {
                mutableStateOf("به SAFA TV خوش آمدید")
            }

            var originalDubText by remember {
                mutableStateOf("")
            }

            var normalM3uInput by remember { mutableStateOf("") }

            var normalM3uUrls by remember {
                mutableStateOf(
                    readSavedList(prefs, "m3u_urls")
                )
            }

            val micPermissionLauncher =
                rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        try {
                            startRecording()
                            recording = true
                            status = "ضبط صدا شروع شد"
                        } catch (e: Exception) {
                            recording = false
                            status = e.message ?: "خطای ضبط صدا"
                        }
                    } else {
                        status = "اجازه استفاده از میکروفون داده نشد"
                    }
                }

            LaunchedEffect(channelVolume) {
                channelPlayer?.volume = channelVolume
            }

            LaunchedEffect(dubVolume) {
                dubPlayer?.setVolume(dubVolume, dubVolume)
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan,
                    secondary = Crystal,
                    background = Navy,
                    surface = Panel
                )
            ) {
                if (fullscreen && playerInstance != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { context ->
                                PlayerView(context).apply {
                                    player = playerInstance
                                    useController = true
                                    resizeMode =
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            update = {
                                it.player = playerInstance
                            }
                        )

                        Button(
                            onClick = {
                                fullscreen = false
                                window.decorView.systemUiVisibility = 0
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Text("خروج")
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(Navy)
                            .padding(12.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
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
                            Text("◆ LIVE", color = Cyan)
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "شبکه‌ها",
                                "هوش مصنوعی",
                                "تنظیمات"
                            ).forEachIndexed { index, title ->
                                Card(
                                    Modifier
                                        .weight(1f)
                                        .clickable { tab = index },
                                    colors = CardDefaults.cardColors(
                                        containerColor =
                                            if (tab == index)
                                                Color(0xFF24618B)
                                            else Panel
                                    )
                                ) {
                                    Text(
                                        title,
                                        color = Crystal,
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .padding(12.dp),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        when (tab) {
                            0 -> {
                                Text(
                                    "شبکه‌های تلویزیونی جهان",
                                    color = Crystal,
                                    fontSize = 19.sp
                                )

                                Spacer(Modifier.height(8.dp))

                                LazyRow(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    items(countries) { country ->
                                        Card(
                                            Modifier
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
                                                                    ?: "خطای دریافت شبکه"
                                                        }
                                                        loading = false
                                                    }
                                                },
                                            colors = CardDefaults.cardColors(
                                                containerColor = Panel
                                            )
                                        ) {
                                            Column(
                                                Modifier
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

                                Spacer(Modifier.height(8.dp))

                                Card(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(210.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color.Black
                                    )
                                ) {
                                    if (playerInstance != null) {
                                        AndroidView(
                                            modifier = Modifier.fillMaxSize(),
                                            factory = { context ->
                                                PlayerView(context).apply {
                                                    player = playerInstance
                                                    useController = true
                                                    resizeMode =
                                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                }
                                            },
                                            update = {
                                                it.player = playerInstance
                                            }
                                        )
                                    } else {
                                        Box(
                                            Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "برای پخش، یک شبکه انتخاب کنید",
                                                color = Crystal
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(6.dp))

                                Text(
                                    selectedChannel?.name
                                        ?: "شبکه‌ای انتخاب نشده است",
                                    color = Crystal
                                )

                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(5.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            channelPlayer?.pause()
                                            status = "پخش متوقف شد"
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("توقف")
                                    }

                                    Button(
                                        onClick = {
                                            channelPlayer?.play()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("ادامه")
                                    }

                                    Button(
                                        enabled = playerInstance != null,
                                        onClick = {
                                            fullscreen = true
                                            window.decorView.systemUiVisibility =
                                                (
                                                    android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                                                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                                                    android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                                )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("تمام صفحه")
                                    }

                                    Button(
                                        onClick = {
                                            releaseChannelPlayer()
                                            playerInstance = null
                                            selectedChannel = null
                                            status = "پخش بسته شد"
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("بستن")
                                    }
                                }

                                Text(
                                    "${selectedCountry.flag} ${selectedCountry.name} | ${channels.size} شبکه",
                                    color = Cyan,
                                    fontSize = 12.sp
                                )

                                if (loading) {
                                    LinearProgressIndicator(
                                        Modifier.fillMaxWidth(),
                                        color = Cyan
                                    )
                                }

                                LazyColumn(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    items(channels) { channel ->
                                        ChannelRow(channel) {
                                            try {
                                                playerInstance =
                                                    playChannel(
                                                        channel.url,
                                                        channelVolume
                                                    )
                                                selectedChannel = channel
                                                status =
                                                    "در حال پخش ${channel.name}"
                                            } catch (e: Exception) {
                                                status =
                                                    e.message ?: "خطای پخش"
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> {
                                Text(
                                    "موتور هوش مصنوعی Gemini",
                                    color = Crystal,
                                    fontSize = 20.sp
                                )

                                Spacer(Modifier.height(8.dp))

                                Text(
                                    "ترجمه متن و ساخت صدای دوبله",
                                    color = Cyan,
                                    fontSize = 12.sp
                                )

                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    label = {
                                        Text("متن برای ترجمه")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 100.dp),
                                    minLines = 3
                                )

                                Button(
                                    enabled = !loading &&
                                        inputText.isNotBlank(),
                                    onClick = {
                                        loading = true
                                        status = "در حال ترجمه..."

                                        lifecycleScope.launch {
                                            try {
                                                translatedText =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        translateText(
                                                            backend,
                                                            inputText,
                                                            apiKey
                                                        )
                                                    }
                                                status = "ترجمه انجام شد"
                                            } catch (e: Exception) {
                                                status =
                                                    e.message ?: "خطای ترجمه"
                                            }
                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ترجمه به فارسی")
                                }

                                OutlinedTextField(
                                    value = translatedText,
                                    onValueChange = {
                                        translatedText = it
                                    },
                                    label = {
                                        Text("متن ترجمه‌شده")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 100.dp),
                                    minLines = 3
                                )

                                Button(
                                    enabled = !loading &&
                                        translatedText.isNotBlank(),
                                    onClick = {
                                        loading = true
                                        status = "در حال ساخت صدای دوبله..."

                                        lifecycleScope.launch {
                                            try {
                                                val file =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        generateSpeech(
                                                            backend,
                                                            translatedText,
                                                            apiKey
                                                        )
                                                    }

                                                playAudioFile(file)
                                                status =
                                                    "صدای دوبله آماده پخش است"
                                            } catch (e: Exception) {
                                                status =
                                                    e.message ?: "خطای تولید صدا"
                                            }
                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ساخت و پخش صدای دوبله")
                                }

                                Divider(color = Cyan)

                                Text(
                                    "دوبله صوتی با میکروفون",
                                    color = Crystal,
                                    fontSize = 18.sp
                                )

                                Text(
                                    "صدای خود را ضبط کن تا سرور آن را تبدیل به متن، ترجمه و دوبله کند.",
                                    color = Cyan,
                                    fontSize = 12.sp
                                )

                                Button(
                                    enabled = !recording && !loading,
                                    onClick = {
                                        val granted =
                                            ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED

                                        if (granted) {
                                            try {
                                                startRecording()
                                                recording = true
                                                status = "ضبط صدا شروع شد"
                                            } catch (e: Exception) {
                                                status =
                                                    e.message ?: "خطای ضبط"
                                            }
                                        } else {
                                            micPermissionLauncher.launch(
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("🎙 شروع ضبط صدا")
                                }

                                Button(
                                    enabled = recording && !loading,
                                    onClick = {
                                        try {
                                            val file = stopRecording()
                                            recording = false
                                            loading = true
                                            status =
                                                "در حال ارسال صدا برای دوبله..."

                                            lifecycleScope.launch {
                                                try {
                                                    val result =
                                                        withContext(
                                                            Dispatchers.IO
                                                        ) {
                                                            dubAudio(
                                                                backend,
                                                                file,
                                                                apiKey
                                                            )
                                                        }

                                                    originalDubText =
                                                        result.optString(
                                                            "original_text",
                                                            ""
                                                        )

                                                    translatedText =
                                                        result.optString(
                                                            "translated_text",
                                                            ""
                                                        )

                                                    val audioBase64 =
                                                        result.optString(
                                                            "audio_base64",
                                                            ""
                                                        )

                                                    if (audioBase64.isBlank()) {
                                                        throw Exception(
                                                            "صدای دوبله در پاسخ سرور وجود ندارد"
                                                        )
                                                    }

                                                    val audioBytes =
                                                        Base64.decode(
                                                            audioBase64,
                                                            Base64.DEFAULT
                                                        )

                                                    if (audioBytes.isEmpty()) {
                                                        throw Exception(
                                                            "فایل صوتی خالی است"
                                                        )
                                                    }

                                                    val audioFile =
                                                        File(
                                                            cacheDir,
                                                            "safa_dub.wav"
                                                        )

                                                    audioFile.writeBytes(
                                                        audioBytes
                                                    )

                                                    playAudioFile(audioFile)

                                                    status =
                                                        "دوبله آماده شد و در حال پخش است"
                                                } catch (e: Exception) {
                                                    status =
                                                        e.message
                                                            ?: "خطای دوبله"
                                                }
                                                loading = false
                                            }
                                        } catch (e: Exception) {
                                            recording = false
                                            loading = false
                                            status =
                                                e.message ?: "خطای توقف ضبط"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("⏹ پایان ضبط و شروع دوبله")
                                }

                                if (recording) {
                                    Text(
                                        "● در حال ضبط صدا...",
                                        color = Color.Red
                                    )
                                }

                                if (originalDubText.isNotBlank()) {
                                    Text(
                                        "متن تشخیص‌داده‌شده:",
                                        color = Crystal
                                    )
                                    Text(
                                        originalDubText,
                                        color = White
                                    )
                                }

                                Button
