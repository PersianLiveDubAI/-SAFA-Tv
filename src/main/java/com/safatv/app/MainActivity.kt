package com.safatv.app

import android.app.Activity
import android.graphics.BitmapFactory
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

private val Navy = Color(0xFF07091D)
private val Panel = Color(0xFF10132B)
private val Blue = Color(0xFF20D9FF)
private val Crystal = Color(0xFFE6E9FF)
private val Gold = Color(0xFFFFD978)

private const val WORKER_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val adult: Boolean = false,
    val logoUrl: String = ""
)

data class Country(val name: String, val code: String)

private val adultCatalog = listOf(
    TVChannel("XXL", "", "فرانسه · +۱۸", true),
    TVChannel("Redlight HD", "", "اروپا · +۱۸", true),
    TVChannel("Русская Ночь (شب روسی)", "", "روسیه · +۱۸", true),
    TVChannel("Dorcel TV", "", "فرانسه · +۱۸", true),
    TVChannel("Brazzers TV Europe", "", "اروپا · +۱۸", true),
    TVChannel("Hustler HD", "", "اروپا · +۱۸", true),
    TVChannel("Blue Hustler", "", "اروپا · +۱۸", true),
    TVChannel("Private TV", "", "اروپا · +۱۸", true),
    TVChannel("Playboy TV Europe", "", "اروپا · +۱۸", true),
    TVChannel("Vivid TV Europe", "", "اروپا · +۱۸", true)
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
    Country("اسپانیا", "es"),
    Country("هلند", "nl"),
    Country("بلژیک", "be"),
    Country("سوئیس", "ch"),
    Country("اتریش", "at"),
    Country("سوئد", "se"),
    Country("نروژ", "no"),
    Country("دانمارک", "dk"),
    Country("فنلاند", "fi"),
    Country("یونان", "gr"),
    Country("پرتغال", "pt"),
    Country("لهستان", "pl"),
    Country("اوکراین", "ua"),
    Country("رومانی", "ro"),
    Country("بلغارستان", "bg"),
    Country("مصر", "eg"),
    Country("مراکش", "ma"),
    Country("آفریقای جنوبی", "za"),
    Country("نیجریه", "ng"),
    Country("کنیا", "ke"),
    Country("برزیل", "br"),
    Country("مکزیک", "mx"),
    Country("آرژانتین", "ar"),
    Country("اندونزی", "id"),
    Country("تایلند", "th"),
    Country("ویتنام", "vn"),
    Country("سنگاپور", "sg"),
    Country("بنگلادش", "bd"),
    Country("نپال", "np"),
    Country("عربستان", "sa"),
    Country("قطر", "qa"),
    Country("کویت", "kw"),
    Country("لبنان", "lb"),
    Country("اردن", "jo"),
    Country("اسرائیل", "il")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF8A35FF),
                    secondary = Blue,
                    background = Color(0xFF050719),
                    surface = Color(0xFF0B1028),
                    surfaceVariant = Color(0xFF151632)
                ),
                shapes = Shapes(
                    extraSmall = RoundedCornerShape(8.dp),
                    small = RoundedCornerShape(12.dp),
                    medium = RoundedCornerShape(18.dp),
                    large = RoundedCornerShape(24.dp),
                    extraLarge = RoundedCornerShape(28.dp)
                )
            ) {
                SafaScreen()
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SafaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val previewBitmap = remember {
        context.assets.open("safa_preview_bg.png").use { stream ->
            BitmapFactory.decodeStream(stream).asImageBitmap()
        }
    }

    val secureAiPrefs = remember {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "safa_ai_secure_settings",
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var selectedCountry by remember { mutableStateOf(countries.first()) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("به SAFA TV خوش آمدید") }
    var loading by remember { mutableStateOf(false) }

    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showTelegram by remember { mutableStateOf(false) }
    var telegramUrl by remember {
        mutableStateOf("https://t.me/s/Cinema_ekran")
    }
    var showAdult by remember { mutableStateOf(false) }
    var favoriteChannels by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showFavorites by remember { mutableStateOf(false) }
    var showRecent by remember { mutableStateOf(false) }
    var recentChannels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }

    var playlistUrl by remember { mutableStateOf("") }
    var aiInput by remember { mutableStateOf("") }
    var aiApiKey by remember {
        mutableStateOf(
            secureAiPrefs.getString("gemini_api_key", "").orEmpty()
        )
    }
    var aiKeySaved by remember { mutableStateOf(false) }
    var aiOutput by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var geminiConnected by remember { mutableStateOf<Boolean?>(null) }

    var channelVolume by remember { mutableFloatStateOf(1f) }
    var dubVolume by remember { mutableFloatStateOf(1f) }
    var reduceOriginalDuringDub by remember { mutableStateOf(true) }
    var liveDubEnabled by remember { mutableStateOf(true) }
    var dubVoice by remember { mutableStateOf("Kore") }
    var fullscreen by remember { mutableStateOf(false) }
    var ttsLanguageReady by remember { mutableStateOf(false) }

    val currentChannelVolume by rememberUpdatedState(channelVolume)

    val audioCapture = remember { PcmCaptureBuffer() }

    val player = remember {
        val processor = CaptureAudioProcessor(audioCapture)

        val factory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(
                        enableAudioTrackPlaybackParams
                    )
                    .setAudioProcessors(arrayOf(processor))
                    .build()
            }
        }

        ExoPlayer.Builder(context, factory).build()
    }

    val voicePlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                ttsLanguageReady = true
            }
        }
    }

    var playerStatus by remember { mutableStateOf("آماده پخش") }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerStatus = "خطای پخش: ${error.errorCodeName}"
            }

            override fun onPlaybackStateChanged(state: Int) {
                playerStatus = when (state) {
                    Player.STATE_BUFFERING -> "در حال بارگذاری..."
                    Player.STATE_READY -> "در حال پخش / آماده"
                    Player.STATE_ENDED -> "پخش پایان یافت"
                    else -> playerStatus
                }
            }
        }

        val voiceListener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED ||
                    state == Player.STATE_IDLE
                ) {
                    player.volume = currentChannelVolume
                }
            }
        }

        player.addListener(listener)
        voicePlayer.addListener(voiceListener)

        onDispose {
            player.removeListener(listener)
            voicePlayer.removeListener(voiceListener)
            player.release()
            voicePlayer.release()
            tts.shutdown()
        }
    }

    fun play(channel: TVChannel) {
        audioCapture.clear()
        selectedChannel = channel
        recentChannels = (listOf(channel) + recentChannels.filterNot { it.name == channel.name }).take(20)
        showFavorites = false
        showRecent = false
        playerStatus = "در حال اتصال به ${channel.name}"

        try {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
        } catch (_: Exception) {
            playerStatus = "آدرس شبکه معتبر نیست"
        }
    }

    fun setFullscreen(enabled: Boolean) {
        fullscreen = enabled

        val activity = context as? Activity
        activity?.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        activity?.window?.decorView?.systemUiVisibility =
            if (enabled) {
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            } else {
                0
            }
    }

    fun closePlayer() {
        setFullscreen(false)
        voicePlayer.stop()
        voicePlayer.clearMediaItems()
        audioCapture.clear()
        player.volume = channelVolume
        player.pause()
        player.stop()
        selectedChannel = null
    }

    BackHandler(
        enabled = selectedChannel != null ||
            showAi ||
            showPlaylist ||
            showTelegram ||
            showSoundDialog
    ) {
        when {
            fullscreen -> setFullscreen(false)
            selectedChannel != null -> closePlayer()
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
            showTelegram -> showTelegram = false
            showSoundDialog -> showSoundDialog = false
        }
    }

    val speechLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val spoken = result.data?.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS
            )

            if (!spoken.isNullOrEmpty()) {
                aiInput = spoken[0]
            }
        }

    fun startSpeechRecognition() {
        try {
            val intent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "صحبت کنید"
                )
            }

            speechLauncher.launch(intent)
        } catch (_: Exception) {
            status = "تشخیص گفتار در این دستگاه در دسترس نیست"
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return

        if (!ttsLanguageReady) {
            status = "موتور گفتار هنوز آماده نیست"
            return
        }

        val result = tts.setLanguage(Locale("fa", "IR"))

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts.setLanguage(Locale.getDefault())
        }

        tts.setSpeechRate(1f)
        tts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "safa_tts"
        )
    }

    fun checkGemini() {
        if (aiApiKey.isBlank()) {
            geminiConnected = false
            status = "ابتدا کلید Gemini API را وارد و ذخیره کنید"
            return
        }

        aiBusy = true

        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    callGeminiDirect(
                        aiApiKey,
                        "فقط بنویس: متصل"
                    )
                }

                geminiConnected = result.isNotBlank()

                status = if (geminiConnected == true) {
                    "اتصال Gemini برقرار است"
                } else {
                    "پاسخ Gemini خالی است"
                }
            } catch (e: Exception) {
                geminiConnected = false
                status = "اتصال Gemini ناموفق: ${e.message ?: "خطای نامشخص"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun loadCountry(country: Country) {
        selectedCountry = country
        showAdult = false
        loading = true
        status = "در حال دریافت فهرست ${country.name}..."

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val address =
                        if (country.code == "fas") {
                            "https://iptv-org.github.io/iptv/languages/fas.m3u"
                        } else {
                            "https://iptv-org.github.io/iptv/countries/${country.code}.m3u"
                        }

                    downloadM3u(address)
                } catch (_: Exception) {
                    emptyList()
                }
            }

            channels = result
            loading = false

            status = if (result.isEmpty()) {
                "شبکه‌ای دریافت نشد؛ اتصال اینترنت یا منبع را بررسی کنید"
            } else {
                "${result.size} شبکه دریافت شد"
            }
        }
    }

    fun addCustomPlaylist(url: String, adult: Boolean = false) {
        if (!url.startsWith("http://") &&
            !url.startsWith("https://")
        ) {
            status = "آدرس باید با http یا https شروع شود"
            return
        }

        loading = true

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    downloadM3u(url).map {
                        it.copy(adult = adult)
                    }
                } catch (_: Exception) {
                    emptyList()
                }
            }

            channels = (
                channels.filterNot { it.adult == adult } + result
            ).distinctBy { it.url }

            loading = false

            status = if (result.isEmpty()) {
                "فهرست خالی است یا قابل دریافت نیست"
            } else {
                "${result.size} شبکه اضافه شد"
            }

            showPlaylist = false
        }
    }

    fun askGemini() {
        if (aiInput.isBlank()) return

        if (aiApiKey.isBlank()) {
            aiOutput = "ابتدا کلید Gemini API را وارد و ذخیره کنید."
            return
        }

        aiBusy = true
        aiOutput = ""

        scope.launch {
            aiOutput = withContext(Dispatchers.IO) {
                try {
                    callGeminiDirect(aiApiKey, aiInput)
                } catch (e: Exception) {
                    "خطا در ارتباط با Gemini: ${e.message ?: "نامشخص"}"
                }
            }

            geminiConnected = !aiOutput.startsWith("خطا")
            aiBusy = false
        }
    }

    fun translateWithWorker() {
        if (aiInput.isBlank()) {
            status = "ابتدا متن را وارد کنید"
            return
        }

        if (aiApiKey.isBlank()) {
            aiOutput = "ابتدا کلید Gemini API را وارد و ذخیره کنید."
            return
        }

        aiBusy = true

        scope.launch {
            try {
                aiOutput = withContext(Dispatchers.IO) {
                    callGeminiDirect(
                        aiApiKey,
                        "متن زیر را به فارسی روان ترجمه کن. فقط ترجمه را برگردان:\n\n$aiInput"
                    )
                }

                geminiConnected = true
                status = "ترجمه با Gemini انجام شد"
            } catch (e: Exception) {
                geminiConnected = false
                status = "خطای ترجمه Gemini: ${e.message ?: "نامشخص"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun speakWithWorker() {
        if (aiOutput.isBlank()) {
            status = "ابتدا متن را ترجمه کنید"
            return
        }

        aiBusy = true

        scope.launch {
            try {
                val audio = withContext(Dispatchers.IO) {
                    callWorkerSpeech(aiOutput, dubVoice)
                }

                val file = java.io.File(
                    context.cacheDir,
                    "safa_voice.wav"
                )

                file.writeBytes(
                    ensureWav(audio, "audio/L16;rate=24000")
                )

                voicePlayer.setMediaItem(
                    MediaItem.fromUri(
                        android.net.Uri.fromFile(file)
                    )
                )

                voicePlayer.prepare()
                voicePlayer.volume = dubVolume
                voicePlayer.playWhenReady = true

                if (reduceOriginalDuringDub) {
                    player.volume = channelVolume * 0.12f
                }

                voicePlayer.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) {
                                player.volume = channelVolume
                                voicePlayer.removeListener(this)
                            }
                        }
                    }
                )

                status = "صدای ترجمه در حال پخش است"
            } catch (_: Exception) {
                player.volume = channelVolume
                speak(aiOutput)
                status =
                    "پخش با موتور گفتار دستگاه انجام شد؛ سرویس صوتی Worker در دسترس نیست"
            } finally {
                aiBusy = false
            }
        }
    }

    LaunchedEffect(
        selectedChannel?.url,
        liveDubEnabled,
        dubVoice
    ) {
        val active = selectedChannel

        if (active != null && liveDubEnabled) {
            voicePlayer.stop()
            voicePlayer.clearMediaItems()
            audioCapture.clear()

            try {
                while (
                    isActive &&
                    selectedChannel?.url == active.url
                ) {
                    delay(1200)

                    val chunk =
                        audioCapture.takeWavIfReady(45) ?: continue

                    try {
                        status =
                            "در حال ترجمه و دوبله فارسی: ${active.name}"

                        val result = withContext(Dispatchers.IO) {
                            callWorkerDub(chunk, dubVoice)
                        }

                        if (result.translatedText.isNotBlank()) {
                            aiOutput = result.translatedText
                        }

                        if (result.audioBytes.isNotEmpty()) {
                            val playable = ensureWav(
                                result.audioBytes,
                                result.audioMimeType
                            )

                            val file = java.io.File(
                                context.cacheDir,
                                "safa_live_${System.currentTimeMillis()}.wav"
                            )

                            file.writeBytes(playable)

                            val item = MediaItem.fromUri(
                                android.net.Uri.fromFile(file)
                            )

                            val idle =
                                voicePlayer.playbackState == Player.STATE_IDLE ||
                                    voicePlayer.playbackState == Player.STATE_ENDED

                            voicePlayer.addMediaItem(item)
                            voicePlayer.volume = dubVolume

                            if (idle) {
                                voicePlayer.seekToDefaultPosition(
                                    voicePlayer.mediaItemCount - 1
                                )
                                voicePlayer.prepare()
                                voicePlayer.playWhenReady = true
                            }

                            if (reduceOriginalDuringDub) {
                                player.volume = channelVolume * 0.16f
                            }
                        }

                        status = "دوبله فارسی فعال · ${active.name}"
                    } catch (e: WorkerHttpException) {
                        status = "خطای دوبله: ${e.message}"

                        delay(
                            if (e.retryAfterSeconds > 0) {
                                e.retryAfterSeconds.coerceIn(1, 180) * 1000L
                            } else {
                                3000
                            }
                        )
                    } catch (e: Exception) {
                        status =
                            "خطای دوبله زنده: ${e.message ?: "اتصال Gemini را بررسی کنید"}"
                        delay(3000)
                    }
                }
            } finally {
                voicePlayer.stop()
                voicePlayer.clearMediaItems()
                player.volume = channelVolume
            }
        }
    }

    val baseChannels = when {
        showFavorites -> channels.filter { it.name in favoriteChannels }
        showRecent -> recentChannels
        showAdult -> (adultCatalog + channels.filter { it.adult }).distinctBy { it.name }
        else -> channels.filter { !it.adult }
    }
    val visibleChannels = baseChannels.filter { it.name.contains(search, ignoreCase = true) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF08002B),
                        Color(0xFF07143A),
                        Color(0xFF02051B)
                    )
                )
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF08051F),
                            Color(0xFF10102F),
                            Color(0xFF030817)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {

            // SAFA TV neon header
            Card(
                Modifier.fillMaxWidth().height(68.dp)
                    .border(1.5.dp, Color(0xFF8B35FF), RoundedCornerShape(20.dp))
                    .shadow(12.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF2080B29))
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text("▶", color = Color(0xFF20D9FF), fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.displaySmall)
                                Column {
                                    Text("SAFA TV", color = Color.White, fontWeight = FontWeight.Black,
                                        style = MaterialTheme.typography.headlineMedium)
                                    Text("WATCH  •  DUB  •  ENJOY", color = Blue, fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            NeonHeaderButton("⌂  خانه", Color(0xFFB02CFF)) {
                                showFavorites = false; showRecent = false; showAdult = false; search = ""
                                if (fullscreen) setFullscreen(false)
                            }
                            NeonHeaderButton("⚙  تنظیمات", Blue) { showSoundDialog = true }
                            NeonHeaderButton("⌕  جستجو", Color(0xFF00CFFF)) {
                                status = "نام کانال را در کادر جستجوی فهرست وارد کنید"
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("SAFA", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("● آنلاین", color = Color(0xFF39F56A), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(9.dp))

            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    Card(
                        Modifier
                            .weight(3.45f)
                            .fillMaxHeight()
                            .border(2.dp, Color(0xFF1A9EFF), RoundedCornerShape(22.dp))
                            .shadow(12.dp, RoundedCornerShape(22.dp)),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color.Black
                        ),
                        elevation = CardDefaults.cardElevation(8.dp)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            if (selectedChannel != null && !fullscreen) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            this.player = player
                                            useController = true
                                            resizeMode =
                                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    update = { view ->
                                        if (view.player !== player) {
                                            view.player = player
                                        }
                                        view.resizeMode =
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    },
                                    onRelease = { view ->
                                        view.player = null
                                    }
                                )
                            } else if (selectedChannel == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Image(
                                        bitmap = previewBitmap,
                                        contentDescription = "پیش‌نمایش SAFA TV",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    Box(Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(listOf(Color(0x22000000), Color(0x66000000)))))
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "SAFA TV",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            style = MaterialTheme.typography.displaySmall
                                        )

                                        Text(
                                            "GLOBAL TELEVISION",
                                            color = Gold,
                                            style = MaterialTheme.typography.titleSmall
                                        )

                                        Spacer(Modifier.height(12.dp))

                                        Text(
                                            "یک شبکه را از فهرست کنار صفحه انتخاب کنید",
                                            color = Crystal
                                        )
                                    }
                                }
                            }

                            Text(
                                "● LIVE",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .background(
                                        Color(0xFFE51C35),
                                        RoundedCornerShape(9.dp)
                                    )
                                    .padding(
                                        horizontal = 10.dp,
                                        vertical = 5.dp
                                    )
                            )

                            if (selectedChannel != null) {
                                Row(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        selectedChannel!!.name,
                                        color = Color.White,
                                        modifier = Modifier
                                            .background(
                                                Color(0x9905091C),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .padding(
                                                horizontal = 10.dp,
                                                vertical = 6.dp
                                            )
                                    )

                                    TextButton(onClick = {
                                        val name = selectedChannel!!.name
                                        val alreadySaved = name in favoriteChannels
                                        favoriteChannels = if (alreadySaved) favoriteChannels - name else favoriteChannels + name
                                        status = if (alreadySaved) "از علاقه‌مندی‌ها حذف شد" else "به علاقه‌مندی‌ها اضافه شد"
                                    }) { Text(if (selectedChannel!!.name in favoriteChannels) "★" else "☆", color = Gold) }
                                    TextButton(
                                        onClick = {
                                            setFullscreen(true)
                                        }
                                    ) {
                                        Text(
                                            "⛶ تمام‌صفحه",
                                            color = Color.White
                                        )
                                    }

                                    TextButton(
                                        onClick = { closePlayer() }
                                    ) {
                                        Text("بستن", color = Color.White)
                                    }
                                }
                            } else {
                                Text(
                                    "پخش زنده",
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(14.dp)
                                        .background(
                                            Color(0x9905091C),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(
                                            horizontal = 10.dp,
                                            vertical = 6.dp
                                        )
                                )
                            }
                        }
                    }

                    Card(
                        Modifier
                            .weight(1.25f)
                            .fillMaxHeight()
                            .border(1.5.dp, Color(0xFFB32BFF), RoundedCornerShape(20.dp))
                            .shadow(10.dp, RoundedCornerShape(20.dp)),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xE9091028)
                        ),
                        elevation = CardDefaults.cardElevation(6.dp)
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("لیست کانال‌ها  ▣", color = Color.White, fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = { loadCountry(selectedCountry) }, enabled = !loading,
                                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("↻", color = Blue) }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                OutlinedTextField(
                                    value = search, onValueChange = { search = it },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    placeholder = { Text("جستجوی کانال...", style = MaterialTheme.typography.labelMedium) },
                                    singleLine = true, textStyle = MaterialTheme.typography.bodySmall,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFFB52CFF),
                                        unfocusedBorderColor = Color(0xFF5540B8),
                                        focusedTextColor = Color.White, unfocusedTextColor = Color.White
                                    )
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    items(countries) { country ->
                                        FilterChip(selected = selectedCountry.code == country.code,
                                            onClick = { showFavorites = false; showRecent = false; loadCountry(country) },
                                            label = { Text(flagFor(country.code), style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFF6415C5),
                                                selectedLabelColor = Color.White, labelColor = Crystal))
                                    }
                                }
                            }
                            Text(if (loading) "در حال دریافت کانال‌ها..." else "${visibleChannels.size} کانال",
                                color = Gold, style = MaterialTheme.typography.labelSmall)

                            if (loading) {
                                LinearProgressIndicator(
                                    Modifier.fillMaxWidth(),
                                    color = Color(0xFF9B42FF)
                                )
                            }

                            LazyColumn(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(5.dp)
                            ) {
                                items(visibleChannels) { channel ->
                                    val selected =
                                        selectedChannel?.url == channel.url

                                    Card(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (channel.url.isNotBlank()) {
                                                    play(channel)
                                                } else {
                                                    status =
                                                        "برای پخش ${channel.name} لینک رسمی و مجاز لازم است."
                                                }
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor =
                                                if (selected) {
                                                    Color(0xFF45139A)
                                                } else {
                                                    Color(0xFF0D142A)
                                                }
                                        )
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    horizontal = 8.dp,
                                                    vertical = 6.dp
                                                ),
                                            verticalAlignment =
                                                Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (channel.url.isNotBlank()) {
                                                    "▶"
                                                } else {
                                                    "HD"
                                                },
                                                color = Blue,
                                                style = MaterialTheme.typography.labelSmall
                                            )

                                            Spacer(Modifier.width(7.dp))

                                            Column(
                                                Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    channel.name,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.bodySmall
                                                )

                                                if (channel.group.isNotBlank()) {
                                                    Text(
                                                        channel.group,
                                                        color = Crystal,
                                                        maxLines = 1,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }

                                            if (channel.logoUrl.isNotBlank()) {
                                                AsyncImage(
                                                    channel.logoUrl,
                                                    "لوگوی ${channel.name}",
                                                    Modifier.size(34.dp)
                                                )
                                            } else {
                                                Box(
                                                    Modifier
                                                        .size(34.dp)
                                                        .background(
                                                            Brush.linearGradient(
                                                                listOf(
                                                                    Color(0xFF1D8BFF),
                                                                    Color(0xFF7C35FF)
                                                                )
                                                            ),
                                                            RoundedCornerShape(8.dp)
                                                        ),
                                                    contentAlignment =
                                                        Alignment.Center
                                                ) {
                                                    Text(
                                                        channel.name.take(1),
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (visibleChannels.isEmpty()) {
                                    item {
                                        Text(
                                            "کانالی پیدا نشد؛ کشور دیگری انتخاب کنید یا فهرست M3U اضافه کنید.",
                                            color = Crystal,
                                            modifier = Modifier.padding(8.dp),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(9.dp))

            Row(
                Modifier.fillMaxWidth().height(82.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeonBottomTile("▣", "دوبله", Color(0xFF9C22FF), Modifier.weight(1f)) {
                    liveDubEnabled = !liveDubEnabled
                    status = if (liveDubEnabled) "دوبله زنده فعال شد" else "دوبله زنده غیرفعال شد"
                }
                NeonBottomTile("⌁", "دوبله روان", Color(0xFF35F52D), Modifier.weight(1.25f)) {
                    liveDubEnabled = true; reduceOriginalDuringDub = true
                    status = "حالت دوبله روان فعال شد"
                }
                NeonBottomTile("▦", "شبکه", Color(0xFFB02CFF), Modifier.weight(1f)) {
                    showFavorites = false; showRecent = false; showAdult = false
                    loadCountry(selectedCountry)
                }
                NeonBottomTile("★", "علاقه‌مندی‌ها", Color(0xFFFFB51B), Modifier.weight(1f)) {
                    showFavorites = true; showRecent = false; showAdult = false
                }
                NeonBottomTile("◴", "پخش اخیر", Color(0xFF17D9FF), Modifier.weight(1f)) {
                    showRecent = true; showFavorites = false; showAdult = false
                }
                NeonBottomTile("☰", "فهرست M3U", Color(0xFF8D39FF), Modifier.weight(1f)) {
                    showPlaylist = true
                }
            }
        }

        // پنجره تمام‌صفحه؛ پلیر با پنجره اصلی مشترک نیست.
        if (selectedChannel != null && fullscreen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                            resizeMode =
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        if (view.player !== player) {
                            view.player = player
                        }
                        view.resizeMode =
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    },
                    onRelease = { view ->
                        // هنگام خروج، پلیر از PlayerView تمام‌صفحه جدا می‌شود.
                        view.player = null
                    }
                )

                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { setFullscreen(false) }
                    ) {
                        Text(
                            "⛶ خروج از تمام‌صفحه",
                            color = Color.White
                        )
                    }

                    TextButton(
                        onClick = { closePlayer() }
                    ) {
                        Text("بستن", color = Color.White)
                    }
                }
            }
        }

        if (showTelegram) {
            Dialog(
                onDismissRequest = { showTelegram = false }
            ) {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF080D25)
                    )
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    ) {
                        Text(
                            "فیلم و سریال تلگرام",
                            color = Color(0xFFE7D7FF),
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "سینما اکران" to
                                    "https://t.me/s/Cinema_ekran",
                                "سریال خارجی" to
                                    "https://t.me/s/Serieskhareji",
                                "کانال سوم" to
                                    "https://t.me/+vPcQZoroefw5YzE8"
                            ).forEach { (label, link) ->
                                TextButton(
                                    onClick = { telegramUrl = link }
                                ) {
                                    Text(
                                        label,
                                        color = Color(0xFF55DFFF)
                                    )
                                }
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadsImagesAutomatically = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.javaScriptCanOpenWindowsAutomatically =
                                        false
                                    webViewClient = WebViewClient()
                                    loadUrl(telegramUrl)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            update = { view ->
                                if (view.url != telegramUrl) {
                                    view.loadUrl(telegramUrl)
                                }
                            }
                        )

                        Text(
                            "اگر تلگرام نمایش محتوا را در مرورگر داخلی محدود کند، ممکن است ورود به حساب یا بازکردن لینک در تلگرام لازم باشد.",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.labelSmall
                        )

                        TextButton(
                            onClick = { showTelegram = false }
                        ) {
                            Text("بستن", color = Gold)
                        }
                    }
                }
            }
        }

        if (showAi) {
            AlertDialog(
                onDismissRequest = { showAi = false },
                title = { Text("هوش مصنوعی Gemini") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(11.dp)
                                    .background(
                                        if (geminiConnected == true) {
                                            Color(0xFF35D07F)
                                        } else if (geminiConnected == false) {
                                            Color(0xFFFF5252)
                                        } else {
                                            Gold
                                        },
                                        RoundedCornerShape(50)
                                    )
                            )

                            Spacer(Modifier.width(8.dp))

                            Text(
                                when (geminiConnected) {
                                    true -> "اتصال Gemini برقرار است"
                                    false -> "اتصال Gemini ناموفق است"
                                    null -> "وضعیت اتصال بررسی نشده"
                                },
                                color = Crystal
                            )

                            Spacer(Modifier.weight(1f))

                            TextButton(
                                onClick = { checkGemini() },
                                enabled = !aiBusy
                            ) {
                                Text("آزمایش اتصال")
                            }
                        }

                        OutlinedTextField(
                            value = aiApiKey,
                            onValueChange = {
                                aiApiKey = it
                                aiKeySaved = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(
                                    "Gemini API Key · ذخیره رمزنگاری‌شده روی دستگاه"
                                )
                            },
                            placeholder = {
                                Text("کلید API را وارد کنید")
                            },
                            singleLine = true,
                            visualTransformation =
                                PasswordVisualTransformation()
                        )

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    secureAiPrefs.edit()
                                        .putString(
                                            "gemini_api_key",
                                            aiApiKey.trim()
                                        )
                                        .apply()

                                    aiKeySaved = true
                                },
                                enabled = aiApiKey.isNotBlank()
                            ) {
                                Text("ذخیره کلید")
                            }

                            OutlinedButton(
                                onClick = {
                                    aiApiKey = ""
                                    secureAiPrefs.edit()
                                        .remove("gemini_api_key")
                                        .apply()
                                    aiKeySaved = false
                                    geminiConnected = null
                                }
                            ) {
                                Text("حذف کلید")
                            }

                            if (aiKeySaved) {
                                Text(
                                    "ذخیره شد",
                                    color = Color(0xFF35D07F)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = aiInput,
                            onValueChange = { aiInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text("متن برای ترجمه یا پرسش")
                            },
                            minLines = 2
                        )

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    startSpeechRecognition()
                                }
                            ) {
                                Text("🎙 گفتار")
                            }

                            Button(
                                onClick = { askGemini() },
                                enabled = !aiBusy
                            ) {
                                Text(
                                    if (aiBusy) {
                                        "در حال پردازش..."
                                    } else {
                                        "ارسال به Gemini"
                                    }
                                )
                            }
                        }

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    translateWithWorker()
                                },
                                enabled = !aiBusy
                            ) {
                                Text("ترجمه فارسی")
                            }

                            Button(
                                onClick = { speakWithWorker() },
                                enabled = !aiBusy &&
                                    aiOutput.isNotBlank()
                            ) {
                                Text("🔊 تولید و پخش صدا")
                            }
                        }

                        if (aiOutput.isNotBlank()) {
                            Text(aiOutput, color = Crystal)

                            OutlinedButton(
                                onClick = { speak(aiOutput) }
                            ) {
                                Text("خواندن با صدای دستگاه")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { showAi = false }
                    ) {
                        Text("بستن")
                    }
                }
            )
        }

        if (showSoundDialog) {
            AlertDialog(
                onDismissRequest = {
                    showSoundDialog = false
                },
                title = { Text("تنظیمات صدا") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("صدای شبکه", color = Crystal)

                        Slider(
                            value = channelVolume,
                            onValueChange = {
                                channelVolume = it
                                player.volume = it
                            },
                            valueRange = 0f..1f
                        )

                        Text("صدای دوبله فارسی", color = Crystal)

                        Slider(
                            value = dubVolume,
                            onValueChange = {
                                dubVolume = it
                                voicePlayer.volume = it
                            },
                            valueRange = 0f..1f
                        )

                        HorizontalDivider()

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.SpaceBetween
                        ) {
                            Text("فعال بودن دوبله زنده")

                            Switch(
                                checked = liveDubEnabled,
                                onCheckedChange = {
                                    liveDubEnabled = it
                                }
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.SpaceBetween
                        ) {
                            Text("کاهش صدای اصلی هنگام دوبله")

                            Switch(
                                checked = reduceOriginalDuringDub,
                                onCheckedChange = {
                                    reduceOriginalDuringDub = it
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            player.volume = channelVolume
                            showSoundDialog = false
                        }
                    ) {
                        Text("ذخیره")
                    }
                }
            )
        }

        if (showPlaylist) {
            AlertDialog(
                onDismissRequest = {
                    showPlaylist = false
                },
                title = {
                    Text("افزودن فهرست M3U")
                },
                text = {
                    Column {
                        OutlinedTextField(
                            value = playlistUrl,
                            onValueChange = {
                                playlistUrl = it
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text("نشانی فایل M3U")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri
                            )
                        )

                        Text(
                            "این ورودی فهرست‌های عادی را اضافه می‌کند.",
                            color = Crystal,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            addCustomPlaylist(playlistUrl, false)
                        }
                    ) {
                        Text("دریافت")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showPlaylist = false }
                    ) {
                        Text("لغو")
                    }
                }
            )
        }
    }
}

@Composable
private fun NeonHeaderButton(label: String, glow: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = Color(0xFF101331),
        border = androidx.compose.foundation.BorderStroke(1.4.dp, glow),
        modifier = Modifier.shadow(7.dp, RoundedCornerShape(24.dp))) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NeonBottomTile(icon: String, label: String, glow: Color,
                           modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(modifier.fillMaxHeight().border(1.5.dp, glow, RoundedCornerShape(20.dp))
        .shadow(10.dp, RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF10102D)),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)) {
        Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(icon, color = glow, fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.headlineMedium)
            Text(label, color = Color.White, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

private fun flagFor(code: String): String {
    if (code == "fas") return "🌐"

    return code.uppercase(Locale.ROOT).map { ch ->
        String(
            Character.toChars(
                0x1F1E6 + ch.code - 65
            )
        )
    }.joinToString("")
}

private suspend fun downloadM3u(
    address: String
): List<TVChannel> = withContext(Dispatchers.IO) {

    val connection =
        (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "SAFA-TV/1.0")
        }

    try {
        connection.inputStream
            .bufferedReader(Charsets.UTF_8)
            .use { reader ->

                val output = mutableListOf<TVChannel>()

                var name = ""
                var group = ""
                var logo = ""

                reader.forEachLine { line ->
                    val trimmed = line.trim()

                    when {
                        trimmed.startsWith("#EXTINF", true) -> {
                            group = Regex(
                                "group-title=\"([^\"]*)\""
                            ).find(trimmed)
                                ?.groupValues
                                ?.getOrNull(1)
                                .orEmpty()

                            logo = Regex(
                                """tvg-logo="([^"]*)""""
                            ).find(trimmed)
                                ?.groupValues
                                ?.getOrNull(1)
                                .orEmpty()

                            name = trimmed.substringAfterLast(
                                ",",
                                "شبکه بدون نام"
                            ).trim()
                        }

                        trimmed.isNotBlank() &&
                            !trimmed.startsWith("#") &&
                            (
                                trimmed.startsWith("http://") ||
                                    trimmed.startsWith("https://")
                                ) -> {

                            if (name.isBlank()) {
                                name = "شبکه"
                            }

                            output.add(
                                TVChannel(
                                    name,
                                    trimmed,
                                    group,
                                    logoUrl = logo
                                )
                            )

                            name = ""
                            logo = ""
                        }
                    }
                }

                output
            }
    } finally {
        connection.disconnect()
    }
}

private data class LiveDubResult(
    val translatedText: String,
    val audioBytes: ByteArray,
    val audioMimeType: String
)

private class WorkerHttpException(
    message: String,
    val retryAfterSeconds: Int = 0
) : Exception(message)

private fun callWorkerDub(
    wavBytes: ByteArray,
    voice: String
): LiveDubResult {

    val connection =
        (URL("$WORKER_URL/dub").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 180000
            doOutput = true
            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )
        }

    try {
        val body = JSONObject()
            .put(
                "audio_base64",
                android.util.Base64.encodeToString(
                    wavBytes,
                    android.util.Base64.NO_WRAP
                )
            )
            .put("mime_type", "audio/wav")
            .put("voice", voice)

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode

        val stream =
            if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val raw = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: throw IllegalStateException(
                "پاسخ سرور دوبله خالی است"
            )

        val result = JSONObject(raw)

        if (code !in 200..299 ||
            !result.optBoolean("success")
        ) {
            throw WorkerHttpException(
                result.optString(
                    "error",
                    "دوبله ناموفق بود"
                ),
                result.optInt("retry_after", 0)
            )
        }

        return LiveDubResult(
            result.optString("translated_text"),
            android.util.Base64.decode(
                result.optString("audio_base64"),
                android.util.Base64.DEFAULT
            ),
            result.optString(
                "audio_mime_type",
                "audio/L16;rate=24000"
            )
        )
    } finally {
        connection.disconnect()
    }
}

private class PcmCaptureBuffer {
    private val lock = Any()
    private val bytes = ByteArrayOutputStream()

    private var sampleRate = 44100
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT

    fun configure(
        sampleRateHz: Int,
        channelCount: Int,
        pcmEncoding: Int
    ) {
        synchronized(lock) {
            if (
                sampleRate != sampleRateHz ||
                channels != channelCount ||
                encoding != pcmEncoding
            ) {
                bytes.reset()
            }

            sampleRate = sampleRateHz
            channels = channelCount
            encoding = pcmEncoding
        }
    }

    fun append(pcm: ByteArray) {
        synchronized(lock) {
            if (encoding != C.ENCODING_PCM_16BIT) return

            if (bytes.size() + pcm.size > 8 * 1024 * 1024) {
                bytes.reset()
            }

            bytes.write(pcm, 0, pcm.size)
        }
    }

    fun clear() = synchronized(lock) {
        bytes.reset()
    }

    fun takeWavIfReady(
        minSeconds: Int
    ): ByteArray? = synchronized(lock) {

        if (
            encoding != C.ENCODING_PCM_16BIT ||
            sampleRate <= 0 ||
            channels !in 1..2
        ) {
            return null
        }

        val minimum =
            sampleRate * channels * 2 * minSeconds

        if (bytes.size() < minimum) {
            return null
        }

        val pcm = bytes.toByteArray()
        bytes.reset()

        pcmToWav(pcm, sampleRate, channels)
    }
}

@OptIn(UnstableApi::class)
private class CaptureAudioProcessor(
    private val capture: PcmCaptureBuffer
) : BaseAudioProcessor() {

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {

        capture.configure(
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            inputAudioFormat.encoding
        )

        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size <= 0) return

        val copy = ByteArray(size)
        inputBuffer.get(copy)

        capture.append(copy)

        val output = replaceOutputBuffer(size)
        output.put(copy)
        output.flip()
    }
}

private fun pcmToWav(
    pcm: ByteArray,
    sampleRate: Int,
    channels: Int
): ByteArray {

    val dataSize = pcm.size

    val header = ByteBuffer.allocate(44)
        .order(ByteOrder.LITTLE_ENDIAN)

    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(36 + dataSize)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16)
    header.putShort(1)
    header.putShort(channels.toShort())
    header.putInt(sampleRate)
    header.putInt(sampleRate * channels * 2)
    header.putShort((channels * 2).toShort())
    header.putShort(16)
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(dataSize)

    return header.array() + pcm
}

private fun ensureWav(
    audio: ByteArray,
    mimeType: String
): ByteArray {

    if (
        audio.size >= 12 &&
        audio.copyOfRange(0, 4)
            .toString(Charsets.US_ASCII) == "RIFF"
    ) {
        return audio
    }

    val rate = Regex(
        "rate=(\\d+)",
        RegexOption.IGNORE_CASE
    ).find(mimeType)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: 24000

    return pcmToWav(audio, rate, 1)
}

private fun callWorkerSpeech(
    input: String,
    voice: String = "Kore"
): ByteArray {

    val connection =
        (URL("$WORKER_URL/speech").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 120000
            doOutput = true
            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )
        }

    try {
        val body = JSONObject()
            .put("text", input)
            .put("voice", voice)

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode

        val stream =
            if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val response = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: throw IllegalStateException(
                "پاسخ صوتی سرور خالی است"
            )

        val result = JSONObject(response)

        if (
            code !in 200..299 ||
            !result.optBoolean("success")
        ) {
            throw IllegalStateException(
                result.optString(
                    "error",
                    "تولید صدا ناموفق بود"
                )
            )
        }

        val audio = android.util.Base64.decode(
            result.getString("audio_base64"),
            android.util.Base64.DEFAULT
        )

        if (audio.isEmpty()) {
            throw IllegalStateException("فایل صوتی خالی است")
        }

        return audio
    } finally {
        connection.disconnect()
    }
}

private fun callGeminiDirect(
    apiKey: String,
    input: String
): String {

    if (apiKey.isBlank()) {
        throw IllegalStateException(
            "کلید Gemini API وارد نشده است."
        )
    }

    if (input.isBlank()) {
        throw IllegalArgumentException(
            "متنی برای ارسال وارد نشده است."
        )
    }

    val endpoint =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

    val connection =
        (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 90000
            doOutput = true

            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )

            setRequestProperty(
                "x-goog-api-key",
                apiKey.trim()
            )
        }

    try {
        val body = JSONObject().put(
            "contents",
            org.json.JSONArray().put(
                JSONObject().put(
                    "parts",
                    org.json.JSONArray().put(
                        JSONObject().put("text", input)
                    )
                )
            )
        )

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode

        val stream =
            if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val raw = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: throw IllegalStateException(
                "پاسخ خالی از Gemini (HTTP $code)"
            )

        val result = JSONObject(raw)

        if (code !in 200..299) {
            val message =
                result.optJSONObject("error")
                    ?.optString("message")
                    ?: "درخواست Gemini ناموفق بود (HTTP $code)"

            throw IllegalStateException(message)
        }

        val parts = result
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")

        val answer = buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val text = parts
                        .optJSONObject(i)
                        ?.optString("text")
                        .orEmpty()

                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(text)
                    }
                }
            }
        }.trim()

        if (answer.isBlank()) {
            throw IllegalStateException(
                "پاسخ متنی از Gemini دریافت نشد."
            )
        }

        return answer
    } finally {
        connection.disconnect()
    }
}
