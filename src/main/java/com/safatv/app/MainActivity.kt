package com.safatv.app

import android.app.Activity
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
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
import coil.compose.AsyncImage
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

private val Navy = Color(0xFF041722)
private val Panel = Color(0xCC082A3A)
private val Blue = Color(0xFF28E7E0)
private val Crystal = Color(0xFFE6FFFF)
private val Gold = Color(0xFFFFD36E)

private const val WORKER_URL =
    "https://safa-tv.reza1400sho1400.workers.dev"

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val logoUrl: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF26DCD6),
                    secondary = Gold,
                    background = Navy,
                    surface = Panel,
                    surfaceVariant = Color(0xFF123C4B)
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

    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var playlistName by remember { mutableStateOf("فهرست ذخیره‌شده") }
    var savedPlaylists by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var draftPlaylistName by remember { mutableStateOf("") }
    var playlistsLoaded by remember { mutableStateOf(false) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("فهرست پخش خود را از فایل، پوشه یا لینک M3U اضافه کنید") }
    var loading by remember { mutableStateOf(false) }

    var showAi by remember { mutableStateOf(false) }
    var showChannelList by remember { mutableStateOf(true) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showToolsDialog by remember { mutableStateOf(false) }
    var showGeminiKeyDialog by remember { mutableStateOf(false) }
    // کلید Gemini در حافظه رمزگذاری‌شده Android Keystore ذخیره می‌شود.
    var geminiApiKey by remember { mutableStateOf(loadSavedGeminiKey(context)) }
    var favoriteChannels by remember { mutableStateOf<Set<String>>(emptySet()) }

    var playlistUrl by remember { mutableStateOf("") }
    var aiInput by remember { mutableStateOf("") }
    var aiOutput by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var geminiConnected by remember { mutableStateOf<Boolean?>(null) }

    var channelVolume by remember { mutableFloatStateOf(context.getSharedPreferences("safa_audio", Context.MODE_PRIVATE).getFloat("channel", 1f)) }
    var dubVolume by remember { mutableFloatStateOf(context.getSharedPreferences("safa_audio", Context.MODE_PRIVATE).getFloat("dub", 1f)) }
    var reduceOriginalDuringDub by remember { mutableStateOf(true) }
    var liveDubEnabled by remember { mutableStateOf(true) }
    var dubVoice by remember { mutableStateOf("Kore") }
    var fullscreen by remember { mutableStateOf(false) }
    var ttsLanguageReady by remember { mutableStateOf(false) }
    var showTranslatedSubtitle by remember { mutableStateOf(true) }
    var showOriginalSubtitle by remember { mutableStateOf(true) }
    var liveOriginalSubtitle by remember { mutableStateOf("") }

    // هر افزونه/فهرست M3U در پوشه‌ای مستقل با نام خودش نگهداری می‌شود.
    val playlistRoot = remember { java.io.File(context.filesDir, "safa_m3u") }
    val legacyPlaylistStore = remember { java.io.File(context.filesDir, "safa_playlist_store.json") }
    val playlistIndexFile = remember { java.io.File(context.filesDir, "safa_playlists_index.json") }
    fun playlistDirectory(name: String): java.io.File {
        val safeName = name.trim().replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
            .replace(Regex("\\s+"), "_").take(70).ifBlank { "M3U" }
        return java.io.File(playlistRoot, safeName)
    }
    LaunchedEffect(Unit) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                val entries = mutableListOf<Pair<String, String>>()
                var active = "فهرست ذخیره‌شده"
                if (playlistIndexFile.exists()) {
                    val index = JSONObject(playlistIndexFile.readText(Charsets.UTF_8))
                    active = index.optString("active", active)
                    val items = index.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        val row = items.optJSONObject(i) ?: continue
                        entries.add(row.optString("name") to row.optString("url"))
                    }
                }
                if (entries.isEmpty()) {
                    val legacy = if (legacyPlaylistStore.exists()) legacyPlaylistStore.readText(Charsets.UTF_8) else ""
                    val legacyFile = java.io.File(playlistDirectory("فهرست ذخیره‌شده"), "channels.json")
                    val old = if (legacy.isNotBlank()) legacy else if (legacyFile.exists()) legacyFile.readText(Charsets.UTF_8) else ""
                    if (old.isNotBlank()) {
                        val root = JSONObject(old); active = root.optString("name", active)
                        entries.add(active to "")
                    }
                }
                if (entries.isEmpty()) {
                    playlistRoot.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
                        val file = java.io.File(dir, "channels.json")
                        if (file.exists()) runCatching { entries.add(JSONObject(file.readText(Charsets.UTF_8)).optString("name", dir.name) to "") }
                    }
                }
                Triple(entries.distinctBy { it.first }, active, entries.firstOrNull { it.first == active }?.first ?: entries.firstOrNull()?.first)
            }
            savedPlaylists = loaded.first
            playlistName = loaded.third ?: loaded.second
            val activeFile = java.io.File(playlistDirectory(playlistName), "channels.json")
            val saved = withContext(Dispatchers.IO) {
                if (activeFile.exists()) activeFile.readText(Charsets.UTF_8)
                else if (legacyPlaylistStore.exists()) legacyPlaylistStore.readText(Charsets.UTF_8) else ""
            }
            if (saved.isNotBlank()) {
                val root = JSONObject(saved)
                val array = root.optJSONArray("channels") ?: JSONArray()
                channels = buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val url = item.optString("url")
                        if (url.isNotBlank()) add(TVChannel(item.optString("name", url), url, item.optString("group"), item.optString("logo")))
                    }
                }
            }
        } catch (_: Exception) { status = "فهرست ذخیره‌شده قابل خواندن نبود" }
        playlistsLoaded = true
    }

    LaunchedEffect(channels, playlistName, playlistsLoaded, loading) {
        if (playlistsLoaded && !loading) {
            val array = JSONArray()
            channels.forEach { channel ->
                array.put(JSONObject().put("name", channel.name).put("url", channel.url)
                    .put("group", channel.group).put("logo", channel.logoUrl))
            }
            val json = JSONObject().put("name", playlistName).put("channels", array).toString()
            withContext(Dispatchers.IO) {
                runCatching {
                    val directory = playlistDirectory(playlistName)
                    directory.mkdirs()
                    val playlistFile = java.io.File(directory, "channels.json")
                    val temp = java.io.File(directory, "channels.tmp")
                    temp.writeText(json, Charsets.UTF_8)
                    temp.renameTo(playlistFile).also {
                        if (!it) { playlistFile.writeText(json, Charsets.UTF_8); temp.delete() }
                    }
                    val indexRows = JSONArray()
                    (savedPlaylists + (playlistName to "")).distinctBy { it.first }.forEach { (name, url) ->
                        indexRows.put(JSONObject().put("name", name).put("url", url))
                    }
                    val indexTmp = java.io.File(context.filesDir, "safa_playlists_index.tmp")
                    indexTmp.writeText(JSONObject().put("active", playlistName).put("items", indexRows).toString(), Charsets.UTF_8)
                    val indexFile = java.io.File(context.filesDir, "safa_playlists_index.json")
                    if (!indexTmp.renameTo(indexFile)) { indexFile.writeText(indexTmp.readText(Charsets.UTF_8), Charsets.UTF_8); indexTmp.delete() }
                }
            }
        }
    }

    LaunchedEffect(channelVolume, dubVolume) {
        context.getSharedPreferences("safa_audio", Context.MODE_PRIVATE).edit()
            .putFloat("channel", channelVolume).putFloat("dub", dubVolume).apply()
    }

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
            ttsLanguageReady = result == TextToSpeech.SUCCESS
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
        liveOriginalSubtitle = ""
        aiOutput = ""
        selectedChannel = channel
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
        if (!enabled && selectedChannel != null) {
            // پس از خروج از بزرگنمایی، پنل کانال‌ها همیشه دوباره نمایش داده شود.
            showChannelList = true
        }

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
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            }
        if (!enabled && selectedChannel != null) {
            activity?.window?.decorView?.post { showChannelList = true }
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
            showChannelList ||
            showPlaylist ||
            showSoundDialog
    ) {
        when {
            fullscreen -> setFullscreen(false)
            showChannelList -> showChannelList = false
            showAi -> showAi = false
            selectedChannel != null -> closePlayer()
            showPlaylist -> showPlaylist = false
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
            val fallback = tts.setLanguage(Locale.getDefault())
            if (fallback == TextToSpeech.LANG_MISSING_DATA ||
                fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                ttsLanguageReady = false
                status = "زبان فارسی در موتور گفتار دستگاه نصب نیست؛ از تولید صدای Gemini استفاده کنید"
                return
            }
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
        if (aiBusy) return
        aiBusy = true
        geminiConnected = null
        status = "در حال آزمایش تولید متن، ترجمه، تشخیص گفتار و دوبله Gemini..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    callWorkerText("/health", "", geminiApiKey)
                }
                geminiConnected = true
                status = "اتصال موفق؛ هر چهار موتور Gemini با موفقیت آزمایش شدند."
            } catch (e: Exception) {
                geminiConnected = false
                status = "آزمایش Gemini ناموفق: ${e.message ?: "خطای نامشخص"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun addCustomPlaylist(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            status = "آدرس باید با http یا https شروع شود"
            return
        }
        val newName = draftPlaylistName.trim().ifBlank { playlistName.takeIf { it != "فهرست ذخیره‌شده" } ?: (runCatching { URL(clean).host }.getOrNull()?.let { "فهرست $it" } ?: "فهرست آنلاین") }
        playlistName = newName
        savedPlaylists = (savedPlaylists.filterNot { it.first == newName } + (newName to clean))
        loading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try { downloadM3u(clean) } catch (e: Exception) { status = "خطا در دریافت M3U: ${e.message}"; emptyList() }
            }
            channels = result.distinctBy { it.url }
            draftPlaylistName = ""
            loading = false
            status = if (result.isEmpty()) "فهرست خالی است یا قابل دریافت نیست" else "${result.size} شبکه از فهرست $newName دریافت و ذخیره شد"
            showPlaylist = false
        }
    }

    val m3uFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            playlistName = uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "فهرست فایل M3U"
            loading = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { parseM3uText(it.readText()) } ?: emptyList()
                    } catch (_: Exception) { emptyList() }
                }
                channels = imported.distinctBy { it.url }
                savedPlaylists = (savedPlaylists.filterNot { it.first == playlistName } + (playlistName to ""))
                loading = false
                status = if (imported.isEmpty()) "فایل M3U خالی یا نامعتبر است" else "${imported.size} شبکه در فهرست $playlistName ذخیره شد"
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            playlistName = "پوشه M3U: " + (uri.lastPathSegment?.substringAfterLast('/') ?: "انتخاب‌شده")
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            loading = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        val folder = DocumentFile.fromTreeUri(context, uri)
                        folder?.listFiles()?.filter { file ->
                            val ext = file.name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
                            file.isFile && (ext == "m3u" || ext == "m3u8" || ext == "txt")
                        }
                            ?.flatMap { file ->
                                try { context.contentResolver.openInputStream(file.uri)?.bufferedReader(Charsets.UTF_8)?.use { parseM3uText(it.readText()) } ?: emptyList() }
                                catch (_: Exception) { emptyList() }
                            } ?: emptyList()
                    } catch (_: Exception) { emptyList() }
                }
                channels = imported.distinctBy { it.url }
                savedPlaylists = (savedPlaylists.filterNot { it.first == playlistName } + (playlistName to ""))
                loading = false
                status = if (imported.isEmpty()) "در پوشه فایل M3U معتبری پیدا نشد" else "${imported.size} شبکه در فهرست $playlistName ذخیره شد"
            }
        }
    }

    fun askGemini() {
        if (aiInput.isBlank()) { status = "ابتدا متن را وارد کنید"; return }
        aiBusy = true
        aiOutput = ""
        scope.launch {
            try {
                aiOutput = withContext(Dispatchers.IO) { callWorkerText("/generate", aiInput, geminiApiKey) }
                geminiConnected = true
                status = "پاسخ از Gemini دریافت شد"
            } catch (e: Exception) {
                geminiConnected = false
                aiOutput = "خطای Gemini: ${e.message ?: "نامشخص"}"
                status = aiOutput
            } finally { aiBusy = false }
        }
    }

    fun translateWithWorker() {
        if (aiInput.isBlank()) { status = "ابتدا متن را وارد کنید"; return }
        aiBusy = true
        scope.launch {
            try {
                aiOutput = withContext(Dispatchers.IO) { callWorkerText("/translate", aiInput, geminiApiKey) }
                geminiConnected = true
                status = "ترجمه فارسی با Gemini انجام شد"
            } catch (e: Exception) {
                geminiConnected = false
                aiOutput = "خطای ترجمه Gemini: ${e.message ?: "نامشخص"}"
                status = aiOutput
            } finally { aiBusy = false }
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
                    callWorkerSpeech(aiOutput, dubVoice, geminiApiKey)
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
        dubVoice,
        geminiApiKey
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
                        audioCapture.takeWavIfReady(5) ?: continue

                    try {
                        // مرحله ۱: صدای شبکه به متن اصلی تبدیل می‌شود.
                        status = "مرحله ۱/۳ · تبدیل صدای ${active.name} به زیرنویس"
                        val originalText = withContext(Dispatchers.IO) {
                            callWorkerTranscribe(chunk, geminiApiKey)
                        }
                        if (originalText.isBlank()) continue
                        liveOriginalSubtitle = originalText

                        // مرحله ۲: پس از نمایش زیرنویس اصلی، ترجمه فارسی انجام می‌شود.
                        status = "مرحله ۲/۳ · ترجمه زیرنویس به فارسی"
                        val translatedText = withContext(Dispatchers.IO) {
                            callWorkerText("/translate", originalText, geminiApiKey)
                        }
                        if (translatedText.isBlank()) continue
                        aiOutput = translatedText

                        // مرحله ۳: فقط متن ترجمه‌شده به موتور گفتار فرستاده می‌شود.
                        status = "مرحله ۳/۳ · ساخت صدای دوبله فارسی"
                        val dubbedAudio = withContext(Dispatchers.IO) {
                            callWorkerSpeech(translatedText, dubVoice, geminiApiKey)
                        }
                        geminiConnected = true

                        if (dubbedAudio.isNotEmpty()) {
                            val playable = ensureWav(
                                dubbedAudio,
                                "audio/L16;rate=24000"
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

    val visibleChannels = channels.filter { it.name.contains(search, ignoreCase = true) || it.group.contains(search, ignoreCase = true) }
    val exoPlayer = player

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF061B29),
                        Color(0xFF0A4050),
                        Color(0xFF062A3B),
                        Color(0xFF03131F)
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
                            Color(0xFF082B3A),
                            Color(0xFF0B4350),
                            Color(0xFF062C3B),
                            Color(0xFF041923)
                        )
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {

            // نوار آیکون بالایی حذف شد تا فضای پخش بزرگ‌تر شود.
            // Main stage: channel list is permanently docked on the LEFT; player stays on the RIGHT.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showChannelList) {
                        Card(
                            Modifier.width(190.dp).fillMaxHeight()
                                .border(1.4.dp, Gold, RoundedCornerShape(18.dp))
                                .shadow(30.dp, RoundedCornerShape(18.dp), ambientColor = Blue, spotColor = Blue),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xB820718A))
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Column(Modifier.fillMaxSize().padding(8.dp)) {
                                    Text(
                                        if (loading) "در حال دریافت کانال‌ها..." else "${visibleChannels.size} کانال · $playlistName",
                                        color = Blue,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp)
                                    )
                                    OutlinedTextField(
                                        value = search,
                                        onValueChange = { search = it },
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelSmall,
                                        placeholder = { Text("جستجوی شبکه...", style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = { Text("⌕", style = MaterialTheme.typography.titleMedium, color = Blue) },
                                        shape = RoundedCornerShape(10.dp)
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
                                                color = if (selectedChannel?.url == channel.url && channel.url.isNotBlank()) Color(0xDD13AEBB) else Color(0xAA087E98),
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(
                                                    0.8.dp,
                                                    if (selectedChannel?.url == channel.url && channel.url.isNotBlank()) Gold else Color(0xFF247C88)
                                                )
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (channel.logoUrl.isNotBlank()) {
                                                        AsyncImage(channel.logoUrl, "لوگوی ${channel.name}", Modifier.size(50.dp))
                                                    } else {
                                                        Box(Modifier.size(50.dp).background(Color(0xFF0D5965), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                                            Text("📺", style = MaterialTheme.typography.headlineSmall)
                                                        }
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(channel.name, color = Color.White, maxLines = 1,
                                                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                                        if (channel.group.isNotBlank()) Text(channel.group, color = Crystal,
                                                            maxLines = 1, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Text("▶", color = Blue, modifier = Modifier.padding(start = 5.dp))
                                                }
                                            }
                                        }
                                        if (visibleChannels.isEmpty()) item {
                                            Text(
                                                if (loading) "در حال خواندن فایل..." else "هنوز فهرستی اضافه نشده؛ از فایل، پوشه یا لینک M3U استفاده کنید.",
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
                            .shadow(31.dp, RoundedCornerShape(20.dp), ambientColor = Color(0xFF13CFFF), spotColor = Gold),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0x9927C8D8)),
                        elevation = CardDefaults.cardElevation(12.dp)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            if (selectedChannel != null && !fullscreen) {
                                AndroidView(
                                    factory = { ctx -> PlayerView(ctx).apply {
                                        this.player = exoPlayer
                                        useController = true
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } },
                                    modifier = Modifier.fillMaxSize(),
                                    update = { view ->
                                        if (view.player !== exoPlayer) view.player = exoPlayer
                                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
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
                            if (selectedChannel != null && (showTranslatedSubtitle && aiOutput.isNotBlank() || showOriginalSubtitle && liveOriginalSubtitle.isNotBlank())) {
                                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (showOriginalSubtitle && liveOriginalSubtitle.isNotBlank())
                                        Text(liveOriginalSubtitle, color = Color.White,
                                            modifier = Modifier.background(Color(0xB8000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp))
                                    if (showTranslatedSubtitle && aiOutput.isNotBlank())
                                        Text(aiOutput, color = Color(0xFFFFF2A8), fontWeight = FontWeight.Bold,
                                            modifier = Modifier.background(Color(0xD9000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 7.dp))
                                }
                            }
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

            // نوار آیکون پایینی حذف شد؛ ابزارها از دکمه شناور در دسترس‌اند.

        }

        if (!fullscreen) {
            if (!showChannelList) {
                OutlinedButton(onClick = { showChannelList = true },
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    Text("نمایش فهرست کانال‌ها")
                }
            }
            Row(Modifier.align(Alignment.TopEnd).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GeminiAntenna(connected = geminiConnected == true, checking = aiBusy, onClick = { checkGemini() })
                Surface(
                    onClick = { showToolsDialog = true },
                    color = Color(0xCC075B78),
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8AF7FF)),
                    modifier = Modifier.shadow(12.dp, RoundedCornerShape(18.dp))
                ) {
                    Text("☰ ابزارها", color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                }
            }
        }

        if (showToolsDialog) {
            AlertDialog(
                onDismissRequest = { showToolsDialog = false },
                title = { Text("ابزارهای SAFA TV") },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                            Box(Modifier.size(13.dp).background(
                                when { aiBusy -> Gold; geminiConnected == true -> Color(0xFF35D07F); geminiConnected == false -> Color(0xFFFF5252); else -> Color.Gray },
                                RoundedCornerShape(50)))
                            Text(when { aiBusy -> "در حال بررسی Gemini…"; geminiConnected == true -> "چراغ سبز · Gemini متصل"; geminiConnected == false -> "چراغ قرمز · اتصال ناموفق"; else -> "چراغ خاکستری · وضعیت نامشخص" }, color = Crystal, modifier = Modifier.weight(1f))
                            TextButton(onClick = { checkGemini() }, enabled = !aiBusy) { Text("بررسی") }
                        }
                        OutlinedButton(onClick = { showGeminiKeyDialog = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("🔑 اتصال Gemini و ذخیره امن کد API") }
                        OutlinedButton(onClick = { showAi = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("🎙 گفتار، تشخیص گفتار و ترجمه فارسی") }
                        OutlinedButton(onClick = { showAi = true; showToolsDialog = false; status = "از پنجره ترجمه، ترجمه فارسی و پخش گفتار را انتخاب کنید" }, modifier = Modifier.fillMaxWidth()) { Text("文 ترجمه متن و تبدیل ترجمه به گفتار") }
                        OutlinedButton(onClick = { liveDubEnabled = true; showTranslatedSubtitle = true; showOriginalSubtitle = true; showAi = false; showToolsDialog = false; status = "ترجمه صدای شبکه، زیرنویس و دوبله فارسی فعال شد" }, modifier = Modifier.fillMaxWidth(), enabled = selectedChannel != null) { Text("▶ زیرنویس زنده شبکه + دوبله فارسی") }
                        OutlinedButton(onClick = { liveDubEnabled = false; voicePlayer.stop(); player.volume = channelVolume; status = "دوبله زنده متوقف شد" }, modifier = Modifier.fillMaxWidth()) { Text("■ توقف دوبله زنده") }
                        OutlinedButton(onClick = { showSoundDialog = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("🔊 تنظیم صدای شبکه و صدای دوبله") }
                        OutlinedButton(onClick = { showChannelList = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("📺 نمایش دوباره فهرست شبکه‌ها") }
                        HorizontalDivider()
                        Text("ارتباط", color = Gold, fontWeight = FontWeight.Bold)
                        Text("آیدی تلگرام: @Tnhabrayto", color = Crystal)
                        HorizontalDivider()
                        Text("فهرست‌های ذخیره‌شده", color = Gold, fontWeight = FontWeight.Bold)
                        savedPlaylists.forEach { (name, sourceUrl) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        val file = java.io.File(playlistDirectory(name), "channels.json")
                                        val raw = withContext(Dispatchers.IO) { if (file.exists()) file.readText(Charsets.UTF_8) else "" }
                                        if (raw.isNotBlank()) {
                                            val arr = JSONObject(raw).optJSONArray("channels") ?: JSONArray()
                                            channels = buildList { for (i in 0 until arr.length()) { val row = arr.optJSONObject(i) ?: continue; val u = row.optString("url"); if (u.isNotBlank()) add(TVChannel(row.optString("name", u), u, row.optString("group"), row.optString("logo"))) } }
                                            playlistName = name
                                            status = "فهرست $name بارگذاری شد"
                                        } else status = "فایل فهرست $name پیدا نشد"
                                    }
                                }, modifier = Modifier.weight(1f)) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(if (name == playlistName) "✓ $name" else name)
                                        if (sourceUrl.isNotBlank()) Text(sourceUrl, color = Crystal.copy(alpha = .72f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { playlistDirectory(name).deleteRecursively() }
                                        savedPlaylists = savedPlaylists.filterNot { it.first == name }
                                        if (playlistName == name) {
                                            playlistName = "فهرست ذخیره‌شده"
                                            channels = emptyList()
                                            selectedChannel = null
                                            player.stop()
                                            status = "فهرست $name حذف شد؛ فهرست فعلی خالی شد"
                                        } else {
                                            status = "فهرست $name حذف شد"
                                        }
                                    }
                                }) { Text("حذف", color = Color(0xFFFF7777)) }
                            }
                        }
                        OutlinedButton(onClick = { draftPlaylistName = ""; playlistUrl = ""; showPlaylist = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("＋ ایجاد فهرست جدید با نام و آدرس") }
                        OutlinedButton(onClick = { m3uFilePicker.launch(arrayOf("*/*")); showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("📄 انتخاب و ذخیره فایل M3U") }
                        OutlinedButton(onClick = { folderPicker.launch(null); showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("📁 افزودن چندین فایل از پوشه M3U") }
                        OutlinedButton(onClick = { showPlaylist = true; showToolsDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("＋ افزودن لینک M3U و نام‌گذاری فهرست") }
                        Text("فهرست کانال‌ها و نام آن پس از خروج از برنامه در حافظه داخلی ذخیره می‌شود.", color = Crystal, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { showToolsDialog = false }) { Text("بستن") } }
            )
        }

        if (showGeminiKeyDialog) {
            AlertDialog(
                onDismissRequest = { showGeminiKeyDialog = false },
                title = { Text("افزودن کلید Gemini") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = geminiApiKey,
                            onValueChange = { geminiApiKey = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Gemini API Key") },
                            placeholder = { Text("کلید API را وارد کنید") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Text("کلید به‌صورت رمزگذاری‌شده روی همین دستگاه ذخیره می‌شود. اگر کلید روی Worker تنظیم شده باشد، این فیلد اختیاری است.",
                            color = Color(0xFFB9F8FF), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        saveGeminiKey(context, geminiApiKey)
                        showGeminiKeyDialog = false
                        geminiConnected = null
                        status = if (geminiApiKey.isBlank()) "کلید اختصاصی پاک شد؛ از کلید Worker استفاده می‌شود" else "کلید Gemini به‌صورت امن ذخیره شد"
                    }) { Text("اعمال کلید") }
                },
                dismissButton = {
                    TextButton(onClick = { geminiApiKey = ""; saveGeminiKey(context, ""); showGeminiKeyDialog = false; status = "کلید اختصاصی پاک شد" }) { Text("پاک کردن") }
                }
            )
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
                if ((showTranslatedSubtitle && aiOutput.isNotBlank()) || (showOriginalSubtitle && liveOriginalSubtitle.isNotBlank())) {
                    Column(Modifier.align(Alignment.BottomCenter).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (showOriginalSubtitle && liveOriginalSubtitle.isNotBlank())
                            Text(liveOriginalSubtitle, color = Color.White,
                                modifier = Modifier.background(Color(0xB8000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp))
                        if (showTranslatedSubtitle && aiOutput.isNotBlank())
                            Text(aiOutput, color = Color(0xFFFFF2A8), fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(Color(0xD9000000), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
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


        if (showAi) {
            AlertDialog(
                onDismissRequest = { showAi = false },
                title = { Text("اتصال و ترجمه Gemini") },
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { liveDubEnabled = true; showTranslatedSubtitle = true; showOriginalSubtitle = true; status = "ترجمه و دوبله زنده شبکه فعال شد" }, enabled = selectedChannel != null) { Text("شروع دوبله زنده شبکه") }
                            OutlinedButton(onClick = { liveDubEnabled = false; voicePlayer.stop(); player.volume = channelVolume; status = "دوبله زنده متوقف شد" }) { Text("توقف") }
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("نمایش زیرنویس ترجمه فارسی")
                            Switch(checked = showTranslatedSubtitle, onCheckedChange = { showTranslatedSubtitle = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("نمایش متن گفتار اصلی")
                            Switch(checked = showOriginalSubtitle, onCheckedChange = { showOriginalSubtitle = it })
                        }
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
                        OutlinedTextField(value = draftPlaylistName, onValueChange = { draftPlaylistName = it },
                            modifier = Modifier.fillMaxWidth(), label = { Text("نام فهرست (مثلاً ایران، ترکیه، اروپا)") }, singleLine = true)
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
                            addCustomPlaylist(playlistUrl)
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
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = Color(0xFF0B3442),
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
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B4050)),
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

private fun encryptedGeminiPrefs(context: Context): android.content.SharedPreferences {
    val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    return EncryptedSharedPreferences.create(
        context, "safa_secure_settings", masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}

private fun loadSavedGeminiKey(context: Context): String = try {
    encryptedGeminiPrefs(context).getString("gemini_api_key", "") ?: ""
} catch (_: Exception) { "" }

private fun saveGeminiKey(context: Context, key: String) {
    try { encryptedGeminiPrefs(context).edit().putString("gemini_api_key", key.trim()).apply() }
    catch (_: Exception) { }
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
            line.startsWith("http://", true) || line.startsWith("https://", true) -> {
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

        val buffered = bytes.toByteArray()
        bytes.reset()
        val maxChunkBytes = sampleRate * channels * 2 * minSeconds
        // If a network/model request took longer than one chunk, discard stale
        // audio and keep the newest window so dubbing does not drift further behind.
        val start = (buffered.size - maxChunkBytes).coerceAtLeast(0)
        val pcm = buffered.copyOfRange(start, buffered.size)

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

        // Capture the PCM bytes without changing the playback audio.
        val copy = ByteArray(size)
        inputBuffer.get(copy)
        capture.append(copy)

        // Forward the captured bytes to ExoPlayer's audio output.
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

private class WorkerHttpException(
    message: String,
    val retryAfterSeconds: Int = 0
) : Exception(message)

private fun callWorkerTranscribe(
    wavBytes: ByteArray,
    apiKey: String = ""
): String {
    require(wavBytes.isNotEmpty()) { "صدای شبکه برای تشخیص گفتار خالی است" }

    val connection = (URL("$WORKER_URL/transcribe").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 120000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) setRequestProperty("x-gemini-api-key", apiKey)
    }

    try {
        val payload = JSONObject()
            .put("audio_base64", android.util.Base64.encodeToString(wavBytes, android.util.Base64.NO_WRAP))
            .put("mime_type", "audio/wav")

        connection.outputStream.use {
            it.write(payload.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode
        val raw = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw WorkerHttpException("پاسخ خالی از موتور تشخیص گفتار (HTTP $code)")

        val result = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw WorkerHttpException("پاسخ نامعتبر از موتور تشخیص گفتار (HTTP $code)")
        }

        if (code !in 200..299 || !result.optBoolean("success", false)) {
            throw WorkerHttpException(
                result.optString("error", "تشخیص گفتار ناموفق بود (HTTP $code)"),
                result.optInt("retry_after", 0)
            )
        }

        return result.optString("original_text").trim().ifBlank {
            throw WorkerHttpException("موتور تشخیص گفتار متن قابل استفاده‌ای برنگرداند")
        }
    } finally {
        connection.disconnect()
    }
}

private fun callWorkerSpeech(
    input: String,
    voice: String = "Kore",
    apiKey: String = ""
): ByteArray {

    val connection =
        (URL("$WORKER_URL/speech").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 150000
            doOutput = true
            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )
            if (apiKey.isNotBlank()) setRequestProperty("x-gemini-api-key", apiKey)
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
            throw WorkerHttpException(
                result.optString("error", "تولید صدا ناموفق بود"),
                result.optInt("retry_after", 0)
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

private fun callWorkerText(path: String, input: String, apiKey: String = ""): String {
    val connection = (URL("$WORKER_URL$path").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 8000
        readTimeout = if (path == "/health") 300000 else 120000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) setRequestProperty("x-gemini-api-key", apiKey)
    }
    try {
        val payload = JSONObject()
        if (input.isNotBlank()) payload.put("text", input)
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val raw = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("پاسخ خالی از سرور SAFA (HTTP $code)")
        val result = JSONObject(raw)
        if (code !in 200..299 || !result.optBoolean("success", false)) {
            val retry = result.optInt("retry_after", 0)
            val message = result.optString("error", "درخواست Gemini ناموفق بود (HTTP $code)")
            throw WorkerHttpException(if (retry > 0) "$message · تلاش دوباره پس از $retry ثانیه" else message, retry)
        }
        if (path == "/health") {
            val engines = result.optJSONObject("engines")
                ?: throw IllegalStateException("گزارش آزمایش موتورهای هوش مصنوعی در پاسخ سرور وجود ندارد")
            val required = listOf("text_generation", "translation", "speech_recognition", "speech_synthesis")
            val failed = required.filter { !engines.optJSONObject(it).let { engine -> engine?.optBoolean("success", false) == true } }
            if (failed.isNotEmpty()) {
                val names = failed.joinToString("، ")
                throw IllegalStateException("آزمایش این موتورها ناموفق بود: $names")
            }
        }
        val answer = result.optString("text").ifBlank { result.optString("translated_text") }
        if (answer.isBlank() && path != "/health") throw IllegalStateException("پاسخ متنی Gemini خالی است")
        return answer.ifBlank { "Gemini connected" }
    } finally { connection.disconnect() }
}

@Composable
private fun GeminiAntenna(connected: Boolean, checking: Boolean, onClick: () -> Unit) {
    val tint = if (connected) Color(0xFF52F59A) else if (checking) Gold else Color(0xFFFF5252)
    Surface(onClick = onClick, color = Color(0xAA082D3B), shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, tint),
        modifier = Modifier.size(width = 64.dp, height = 46.dp).shadow(15.dp, RoundedCornerShape(16.dp), ambientColor = tint, spotColor = tint)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(width = 30.dp, height = 23.dp)) {
                val cx = size.width / 2f
                val cy = size.height * .78f
                val radius = size.width * .42f
                drawArc(tint.copy(alpha = .45f), 225f, 90f, false,
                    topLeft = androidx.compose.ui.geometry.Offset(cx - radius, cy - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                drawArc(tint.copy(alpha = .72f), 225f, 90f, false,
                    topLeft = androidx.compose.ui.geometry.Offset(cx - radius * .68f, cy - radius * .68f),
                    size = androidx.compose.ui.geometry.Size(radius * 1.36f, radius * 1.36f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(tint, radius = 2.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy))
            }
            Text("GEMINI", color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}
