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
        BitmapFactory.decodeResource(
            context.resources,
            R.drawable.safa_preview_bg
        ).asImageBitmap()
    }

    val appPrefs = remember {
        context.getSharedPreferences("safa_tv_preferences", Context.MODE_PRIVATE)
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
    var countryLoadToken by remember { mutableIntStateOf(0) }

    var showAi by remember { mutableStateOf(false) }
    var showChannelList by remember { mutableStateOf(true) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showTelegram by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var telegramUrl by remember {
        mutableStateOf("https://t.me/s/Cinema_ekran")
    }
    var showAdult by remember { mutableStateOf(false) }
    var favoriteChannels by remember {
        mutableStateOf(appPrefs.getStringSet("favorite_channels", emptySet()).orEmpty().toSet())
    }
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

    LaunchedEffect(favoriteChannels) {
        appPrefs.edit()
            .putStringSet("favorite_channels", favoriteChannels.toSet())
            .apply()
    }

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
                if (state == Player.STATE_ENDED) {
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
            showAi || showChannelList || showPlaylist || showTelegram ||
            showAbout || showSoundDialog
    ) {
        when {
            fullscreen -> setFullscreen(false)
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
            showTelegram -> showTelegram = false
            showAbout -> showAbout = false
            showSoundDialog -> showSoundDialog = false
            selectedChannel != null -> closePlayer()
            showChannelList -> showChannelList = false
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
        val requestToken = ++countryLoadToken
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

            if (requestToken != countryLoadToken) return@launch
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
        if (!isSafeHttpsUrl(url)) {
            status = "برای امنیت، آدرس فهرست باید HTTPS معتبر باشد"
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

    val m3uFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            loading = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { reader -> parseM3uText(reader.readText()) }
                            ?: emptyList()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                channels = (channels.filter { it.adult } + imported).distinctBy { it.url }
                loading = false
                status = if (imported.isEmpty()) "فایل M3U خالی یا نامعتبر است"
                    else "${imported.size} شبکه از فایل گوشی اضافه شد"
            }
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
                        audioCapture.takeWavIfReady(6) ?: continue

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
    val visibleChannels = baseChannels.filterNot { channel ->
        val metadata = "${channel.name} ${channel.group}"
        metadata.contains("تلگرام", ignoreCase = true) || metadata.contains("telegram", ignoreCase = true)
    }.filter { it.name.contains(search, ignoreCase = true) }
    val exoPlayer = player

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF182B72),
                        Color(0xFF30236F),
                        Color(0xFF123B70),
                        Color(0xFF102653)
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
                            Color(0xFF19366F),
                            Color(0xFF29245F),
                            Color(0xFF12365F),
                            Color(0xFF10264F)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {

            // Header: logo, country flags, search and red channel-search action
            Card(
                Modifier.fillMaxWidth().height(66.dp)
                    .border(1.dp, Color(0xFF62E9FF), RoundedCornerShape(18.dp))
                    .shadow(23.dp, RoundedCornerShape(18.dp), ambientColor = Color(0xFF5B39FF), spotColor = Color(0xFF18DFFF)),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF2050A24))
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Column(Modifier.width(170.dp), verticalArrangement = Arrangement.Center) {
                            Text("SAFA TV", color = Color.White, fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.headlineSmall)
                            Text("✈ @Tnhabrayto", color = Color(0xFF25BFFF), fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        LazyRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(countries) { country ->
                                Surface(
                                    onClick = {
                                        showFavorites = false; showRecent = false; showAdult = false
                                        loadCountry(country)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (selectedCountry.code == country.code) Color(0xFF6515C8) else Color(0xFF101A3A),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp, if (selectedCountry.code == country.code) Color(0xFFFF36F5) else Blue
                                    ),
                                    modifier = Modifier.shadow(7.dp, RoundedCornerShape(50))
                                ) {
                                    Text(flagFor(country.code), modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            OutlinedTextField(
                                value = search, onValueChange = { search = it },
                                modifier = Modifier.width(150.dp).height(46.dp),
                                placeholder = { Text("جستجو...", style = MaterialTheme.typography.labelMedium) },
                                singleLine = true, textStyle = MaterialTheme.typography.bodySmall,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF24DFFF), unfocusedBorderColor = Color(0xFF5143A8),
                                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                                )
                            )
                            Spacer(Modifier.width(5.dp))
                            NeonHeaderButton(
                                if (geminiConnected == true) "G ✓" else "G ○",
                                if (geminiConnected == true) Color(0xFF39FF86) else Color(0xFF22DFFF)
                            ) {
                                if (aiApiKey.isBlank()) {
                                    showAi = true
                                    status = "ابتدا کلید Gemini را در تنظیمات وارد کنید"
                                } else if (geminiConnected == true) {
                                    geminiConnected = false
                                    status = "نمایش اتصال Gemini خاموش شد"
                                } else checkGemini()
                            }
                            Spacer(Modifier.width(4.dp))
                            NeonHeaderButton("★", Gold) {
                                showFavorites = !showFavorites
                                showRecent = false
                                showAdult = false
                            }
                            NeonHeaderButton("↶", Blue) {
                                showRecent = !showRecent
                                showFavorites = false
                                showAdult = false
                            }
                            NeonHeaderButton("❯", Color(0xFFFF263D)) { showChannelList = !showChannelList }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Main stage: channel list is permanently docked on the LEFT; player stays on the RIGHT.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showChannelList) {
                        Card(
                            Modifier.width(238.dp).fillMaxHeight()
                                .border(1.4.dp, Color(0xFFD68BFF), RoundedCornerShape(18.dp))
                                .shadow(30.dp, RoundedCornerShape(18.dp), ambientColor = Color(0xFF9A35FF), spotColor = Color(0xFF9A35FF)),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xF2070D27))
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Column(Modifier.fillMaxSize().padding(8.dp)) {
                                    Text(
                                        when {
                                            loading -> "در حال دریافت کانال‌ها..."
                                            showFavorites -> "★ علاقه‌مندی‌ها · ${visibleChannels.size}"
                                            showRecent -> "↶ آخرین پخش‌ها · ${visibleChannels.size}"
                                            showAdult -> "فهرست ویژه · ${visibleChannels.size}"
                                            else -> "${visibleChannels.size} کانال"
                                        },
                                        color = Blue,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp)
                                    )
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        items(visibleChannels) { channel ->
                                            Surface(
                                                onClick = {
                                                    if (channel.url.isNotBlank()) {
                                                        play(channel)
                                                    } else {
                                                        status = "برای پخش ${channel.name} لینک پخش معتبر لازم است."
                                                    }
                                                },
                                                color = if (selectedChannel?.url == channel.url && channel.url.isNotBlank()) Color(0xFF5710B5) else Color(0xFF101A38),
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    0.8.dp,
                                                    if (selectedChannel?.url == channel.url && channel.url.isNotBlank()) Color(0xFFFF36F5) else Color(0xFF214F9B)
                                                )
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (channel.logoUrl.isNotBlank()) {
                                                        AsyncImage(channel.logoUrl, "لوگوی ${channel.name}", Modifier.size(30.dp))
                                                        Spacer(Modifier.width(7.dp))
                                                    }
                                                    Column(Modifier.weight(1f)) {
                                                        Text(channel.name, color = Color.White, maxLines = 1,
                                                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                        if (channel.group.isNotBlank()) Text(channel.group, color = Crystal,
                                                            maxLines = 1, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Text("▶", color = Color(0xFF25E7FF), modifier = Modifier.padding(start = 5.dp))
                                                }
                                            }
                                        }
                                        if (visibleChannels.isEmpty()) item {
                                            Text(
                                                if (loading) "در حال بارگذاری فهرست..." else "کانالی پیدا نشد؛ کشور دیگری انتخاب کنید یا فهرست M3U اضافه کنید.",
                                                color = Crystal,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }

                                }
                            }
                        }
                    }

                    Card(
                        Modifier.weight(1f).fillMaxHeight()
                            .border(1.6.dp, Color(0xFF70F2FF), RoundedCornerShape(20.dp))
                            .shadow(31.dp, RoundedCornerShape(20.dp), ambientColor = Color(0xFF13CFFF), spotColor = Color(0xFF7B38FF)),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF071B49)),
                        elevation = CardDefaults.cardElevation(12.dp)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            if (selectedChannel != null && !fullscreen) {
                                AndroidView(
                                    factory = { ctx -> PlayerView(ctx).apply {
                                        this.player = exoPlayer
                                        useController = true
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    } },
                                    modifier = Modifier.fillMaxSize(),
                                    update = { view ->
                                        if (view.player !== exoPlayer) view.player = exoPlayer
                                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    },
                                    onRelease = { view -> view.player = null }
                                )
                            } else if (selectedChannel == null) {
                                Image(bitmap = previewBitmap, contentDescription = "پیش‌نمایش SAFA TV",
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(listOf(Color(0x11000000), Color(0x66000000)))))
                                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("SAFA TV", color = Color.White, fontWeight = FontWeight.Black,
                                        style = MaterialTheme.typography.displaySmall)
                                    Text("WATCH  •  DUB  •  ENJOY", color = Gold, fontWeight = FontWeight.Bold)
                                    Text("برای پخش، یک کانال را از فهرست سمت چپ انتخاب کنید", color = Crystal)
                                }
                            }
                            Text("● LIVE", color = Color.White, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                                    .background(Color(0xFFE51C35), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp))
                            if (selectedChannel != null) {
                                Row(Modifier.align(Alignment.TopEnd).padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(selectedChannel!!.name, color = Color.White,
                                        modifier = Modifier.background(Color(0x9905091C), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 9.dp, vertical = 6.dp))
                                    TextButton(onClick = {
                                        val name = selectedChannel!!.name
                                        val saved = name in favoriteChannels
                                        favoriteChannels = if (saved) favoriteChannels - name else favoriteChannels + name
                                        status = if (saved) "از علاقه‌مندی‌ها حذف شد" else "به علاقه‌مندی‌ها اضافه شد"
                                    }) { Text(if (selectedChannel!!.name in favoriteChannels) "★" else "☆", color = Gold) }
                                    TextButton(onClick = { setFullscreen(true) }) { Text("⛶", color = Color.White) }
                                    TextButton(onClick = { closePlayer() }) { Text("✕", color = Color.White) }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Compact neon controls; each action is connected to the existing feature.
            Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NeonBottomTile("⚙", "تنظیمات", Blue, Modifier.weight(1f)) { showSoundDialog = true }
                NeonBottomTile("▣", "فایل M3U", Color(0xFFFF36F5), Modifier.weight(1f)) {
                    m3uFilePicker.launch(arrayOf("*/*"))
                }
                NeonBottomTile("🔗", "لینک M3U", Color(0xFF21DFFF), Modifier.weight(1f)) { showPlaylist = true }
                NeonBottomTile("🎙", "گفتار", Color(0xFFFF36F5), Modifier.weight(1f)) { startSpeechRecognition() }
                NeonBottomTile("◉", "دوبله", Color(0xFFB52CFF), Modifier.weight(1f)) {
                    liveDubEnabled = !liveDubEnabled
                    status = if (liveDubEnabled) "دوبله زنده فعال شد" else "دوبله زنده غیرفعال شد"
                }
                NeonBottomTile("文", "ترجمه", Color(0xFF21DFFF), Modifier.weight(1f)) { showAi = true }
                NeonBottomTile("G", if (geminiConnected == true) "Gemini متصل" else "Gemini",
                    if (geminiConnected == true) Color(0xFF35D07F) else Color(0xFF36E98B), Modifier.weight(1f)) {
                    showAi = true
                    if (aiApiKey.isNotBlank() && geminiConnected != true) checkGemini()
                }
                NeonBottomTile(")))", "دوبله Gemini", Color(0xFFFF36F5), Modifier.weight(1f)) {
                    showAi = true
                    status = if (aiApiKey.isBlank()) "برای Gemini ابتدا کلید API را در تنظیمات وارد کنید" else "برای شروع دوبله، اتصال Gemini را آزمایش کنید"
                }
                NeonBottomTile("ⓘ", "درباره", Color(0xFF25BFFF), Modifier.weight(1f)) {
                    showAbout = true
                }
                NeonBottomTile("⟳", "بروزرسانی شبکه", Color(0xFFFF36F5), Modifier.weight(0.72f)) {
                    showFavorites = false
                    showRecent = false
                    showAdult = false
                    loadCountry(selectedCountry)
                    status = "درخواست بروزرسانی شبکه‌های ${selectedCountry.name} ارسال شد"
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
                                "تلگرام فیلم سیما ۱" to
                                    "https://t.me/s/Cinema_ekran",
                                "تلگرام فیلم سیما ۲" to
                                    "https://t.me/s/Serieskhareji",
                                "تلگرام فیلم سیما ۳" to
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
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
                            },
                            onRelease = { view ->
                                view.stopLoading()
                                view.webChromeClient = null
                                view.webViewClient = WebViewClient()
                                view.loadUrl("about:blank")
                                view.removeAllViews()
                                view.destroy()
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


        if (showAbout) {
            AlertDialog(
                onDismissRequest = { showAbout = false },
                title = { Text("درباره SAFA TV", color = Crystal) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("SAFA TV", color = Color.White, fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleLarge)
                        Text("پخش شبکه‌های تلویزیونی، افزودن فهرست M3U، دوبله زنده و ترجمه گفتار با کمک هوش مصنوعی.",
                            color = Color.LightGray)
                        Text("نسخه برنامه: SAFA TV", color = Blue)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAbout = false }) { Text("بستن") }
                }
            )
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
                        Text("صدای شبکه: ${(channelVolume * 100).toInt()}٪", color = Crystal)

                        Slider(
                            value = channelVolume,
                            onValueChange = {
                                channelVolume = it
                                player.volume = it
                            },
                            valueRange = 0f..1f
                        )

                        Text("صدای دوبله فارسی: ${(dubVolume * 100).toInt()}٪", color = Crystal)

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
        border = androidx.compose.foundation.BorderStroke(1.8.dp, glow),
        modifier = Modifier.border(0.8.dp, glow, RoundedCornerShape(24.dp)).shadow(23.dp, RoundedCornerShape(24.dp), ambientColor = glow, spotColor = glow)) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NeonBottomTile(icon: String, label: String, glow: Color,
                           modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(modifier.fillMaxHeight().border(0.9.dp, glow, RoundedCornerShape(14.dp))
        .shadow(29.dp, RoundedCornerShape(14.dp), ambientColor = glow, spotColor = glow).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF15265B)),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)) {
        Column(Modifier.fillMaxSize().padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(icon, color = glow, fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleLarge)
            Text(label, color = Color.White, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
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

private fun isSafeHttpsUrl(raw: String): Boolean {
    return try {
        val parsed = URL(raw.trim())
        parsed.protocol.equals("https", ignoreCase = true) &&
            parsed.host.isNotBlank() && parsed.userInfo == null
    } catch (_: Exception) {
        false
    }
}

private fun parseM3uText(content: String): List<TVChannel> {
    val output = mutableListOf<TVChannel>()
    var name = ""
    var group = ""
    var logo = ""
    content.lineSequence().forEach { raw ->
        val line = raw.trim()
        when {
            line.startsWith("#EXTINF", true) -> {
                group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.getOrNull(1).orEmpty()
                logo = Regex("""tvg-logo="([^"]*)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
                name = line.substringAfterLast(",", "شبکه بدون نام").trim()
            }
            isSafeHttpsUrl(line) -> {
                output += TVChannel(name.ifBlank { "شبکه" }, line, group, logoUrl = logo)
                name = ""; group = ""; logo = ""
            }
        }
    }
    return output
}

private suspend fun downloadM3u(
    address: String
): List<TVChannel> = withContext(Dispatchers.IO) {

    require(isSafeHttpsUrl(address)) { "آدرس فهرست باید HTTPS معتبر باشد" }

    val connection =
        (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "SAFA-TV/1.0")
        }

    try {
        connection.connect()
        require(connection.url.protocol.equals("https", ignoreCase = true)) {
            "تغییرمسیر ناامن HTTP مجاز نیست"
        }
        require(connection.responseCode in 200..299) {
            "دریافت فهرست ناموفق بود: HTTP ${connection.responseCode}"
        }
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
                                isSafeHttpsUrl(trimmed)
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

    override fun onQueueInput(inputBuffer: ByteBuffer) {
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
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"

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
