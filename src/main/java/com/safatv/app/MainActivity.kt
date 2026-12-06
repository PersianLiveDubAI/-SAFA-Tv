package com.safatv.app

import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Bundle
import android.util.Base64
import android.view.View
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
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

enum class GeminiStatus {
    UNKNOWN,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class TVChannel(
    val name: String,
    val url: String,
    val country: String
)

data class Country(
    val name: String,
    val code: String,
    val flag: String,
    val type: String = "countries"
)

private val countries = listOf(
    Country("فارسی", "fas", "🌐", "languages"),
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
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var audioPlayer: android.media.MediaPlayer? = null

    private fun request(
        address: String,
        method: String = "GET",
        body: String? = null,
        timeout: Int = 45000
    ): ByteArray {

        val connection =
            URL(address).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 20000
            connection.readTimeout = timeout
            connection.setRequestProperty("Accept", "*/*")
            connection.setRequestProperty(
                "User-Agent",
                "SAFA-TV-Android"
            )

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=utf-8"
                )

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }
            }

            val code = connection.responseCode

            val stream =
                if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val bytes =
                stream?.use { it.readBytes() } ?: ByteArray(0)

            if (code !in 200..299) {
                val message = try {
                    JSONObject(
                        String(bytes, Charsets.UTF_8)
                    ).optString("error", "HTTP $code")
                } catch (_: Exception) {
                    "HTTP $code"
                }

                throw Exception(message)
            }

            return bytes

        } finally {
            connection.disconnect()
        }
    }

    private fun backendAddress(
        base: String,
        path: String
    ): String {
        return base.trimEnd('/') + "/" + path.trimStart('/')
    }

    private fun parseM3u(
        content: String,
        country: String
    ): List<TVChannel> {

        val result = mutableListOf<TVChannel>()
        var name = ""

        content.lineSequence().forEach { raw ->

            val line = raw.trim()

            if (line.startsWith("#EXTINF", ignoreCase = true)) {

                val afterComma =
                    line.substringAfterLast(",", "").trim()

                val tvgName =
                    Regex("""tvg-name="([^"]*)"""")
                        .find(line)
                        ?.groupValues
                        ?.getOrNull(1)

                name = tvgName
                    ?.takeIf { it.isNotBlank() }
                    ?: afterComma.takeIf { it.isNotBlank() }
                    ?: "شبکه بدون نام"

            } else if (
                line.isNotBlank() &&
                !line.startsWith("#") &&
                (
                    line.startsWith("http://") ||
                    line.startsWith("https://")
                )
            ) {

                result.add(
                    TVChannel(
                        name = name.ifBlank {
                            "شبکه ${result.size + 1}"
                        },
                        url = line,
                        country = country
                    )
                )

                name = ""
            }
        }

        return result
    }

    private fun loadChannels(
        base: String,
        country: Country
    ): List<TVChannel> {

        val address = backendAddress(
            base,
            "channels?type=${country.type}&code=${country.code}"
        )

        var lastError: Exception? = null

        repeat(3) { attempt ->

            try {
                val bytes = request(
                    address,
                    timeout = 60000
                )

                val text = String(
                    bytes,
                    Charsets.UTF_8
                )

                val channels = parseM3u(
                    text,
                    country.name
                )

                if (channels.isEmpty()) {
                    throw Exception("فهرست شبکه خالی است.")
                }

                return channels

            } catch (e: Exception) {

                lastError = e

                if (attempt < 2) {
                    Thread.sleep(1000L * (attempt + 1))
                }
            }
        }

        throw lastError
            ?: Exception("دریافت شبکه‌ها ناموفق بود.")
    }

    private fun translateText(
        base: String,
        text: String,
        key: String
    ): String {

        val payload = JSONObject()
            .put("text", text)
            .put("api_key", key)

        val response = request(
            backendAddress(base, "translate"),
            "POST",
            payload.toString()
        )

        val result = JSONObject(
            String(response, Charsets.UTF_8)
        )

        return result.optString("translated_text")
            .takeIf { it.isNotBlank() }
            ?: throw Exception("ترجمه خالی برگشت.")
    }

    private fun generateSpeech(
        base: String,
        text: String,
        key: String
    ): File {

        val payload = JSONObject()
            .put("text", text)
            .put("api_key", key)

        val audio = request(
            backendAddress(base, "speech"),
            "POST",
            payload.toString(),
            90000
        )

        if (audio.isEmpty()) {
            throw Exception("فایل صوتی خالی است.")
        }

        val file = File(
            cacheDir,
            "safa_voice.wav"
        )

        file.writeBytes(audio)

        return file
    }

    private fun dubAudio(
        base: String,
        file: File,
        key: String
    ): JSONObject {

        val encoded = Base64.encodeToString(
            file.readBytes(),
            Base64.NO_WRAP
        )

        val payload = JSONObject()
            .put("audio_base64", encoded)
            .put("mime_type", "audio/mp4")
            .put("api_key", key)

        val response = request(
            backendAddress(base, "dub"),
            "POST",
            payload.toString(),
            120000
        )

        return JSONObject(
            String(response, Charsets.UTF_8)
        )
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun playChannel(
        url: String,
        volume: Float
    ): ExoPlayer {

        releaseChannelPlayer()

        val loadControl =
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    30000,
                    90000,
                    2500,
                    6000
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()

        val player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build()

        player.volume = volume
        player.setMediaItem(
            MediaItem.fromUri(url)
        )

        player.prepare()
        player.playWhenReady = true

        channelPlayer = player

        return player
    }

    private fun releaseChannelPlayer() {
        channelPlayer?.release()
        channelPlayer = null
    }

    private fun releaseAudioPlayer() {
        try {
            audioPlayer?.stop()
        } catch (_: Exception) {
        }

        audioPlayer?.release()
        audioPlayer = null
    }

    private fun playAudioFile(file: File) {

        releaseAudioPlayer()

        val player = android.media.MediaPlayer()
        audioPlayer = player

        player.setDataSource(file.absolutePath)

        player.setOnPreparedListener {
            it.start()
        }

        player.setOnCompletionListener {
            it.release()

            if (audioPlayer === it) {
                audioPlayer = null
            }
        }

        player.setOnErrorListener { mp, _, _ ->

            mp.release()

            if (audioPlayer === mp) {
                audioPlayer = null
            }

            runOnUiThread {
                Toast.makeText(
                    this,
                    "خطا در پخش صدای دوبله",
                    Toast.LENGTH_LONG
                ).show()
            }

            true
        }

        player.prepareAsync()
    }

    private fun startRecording() {

        if (recorder != null) return

        val output = File(
            cacheDir,
            "safa_recording.m4a"
        )

        recordingFile = output

        val mediaRecorder =
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

        try {

            mediaRecorder.setAudioSource(
                MediaRecorder.AudioSource.MIC
            )

            mediaRecorder.setOutputFormat(
                MediaRecorder.OutputFormat.MPEG_4
            )

            mediaRecorder.setAudioEncoder(
                MediaRecorder.AudioEncoder.AAC
            )

            mediaRecorder.setAudioSamplingRate(44100)
            mediaRecorder.setAudioEncodingBitRate(96000)
            mediaRecorder.setOutputFile(output.absolutePath)

            mediaRecorder.prepare()
            mediaRecorder.start()

            recorder = mediaRecorder

        } catch (e: Exception) {

            mediaRecorder.release()
            recorder = null

            throw e
        }
    }

    private fun stopRecording(): File {

        val active = recorder
            ?: throw Exception("ضبطی در حال انجام نیست.")

        val output = recordingFile
            ?: throw Exception("فایل ضبط پیدا نشد.")

        try {
            active.stop()
        } catch (_: Exception) {

            active.release()
            recorder = null

            throw Exception(
                "مدت ضبط کافی نبود؛ دوباره ضبط کن."
            )
        }

        active.release()
        recorder = null

        if (!output.exists() || output.length() < 1000) {
            throw Exception("فایل ضبط‌شده معتبر نیست.")
        }

        return output
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // تشخیص خودکار جهت گوشی و تلویزیون
        val isAndroidTV =
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_LEANBACK
            ) ||
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_TELEVISION
            )

        requestedOrientation =
            if (isAndroidTV) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }

        val prefs = getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        )

        setContent {

            var tab by remember {
                mutableIntStateOf(0)
            }

            var backend by remember {
                mutableStateOf(
                    prefs.getString(
                        "backend",
                        DEFAULT_BACKEND
                    ) ?: DEFAULT_BACKEND
                )
            }

            var apiKey by remember {
                mutableStateOf(
                    prefs.getString("gemini_key", "") ?: ""
                )
            }

            var inputText by remember {
                mutableStateOf("")
            }

            var translatedText by remember {
                mutableStateOf("")
            }

            var originalText by remember {
                mutableStateOf("")
            }

            var channels by remember {
                mutableStateOf<List<TVChannel>>(emptyList())
            }

            var selectedCountry by remember {
                mutableStateOf(countries.first())
            }

            var selectedChannel by remember {
                mutableStateOf<TVChannel?>(null)
            }

            var playerInstance by remember {
                mutableStateOf<ExoPlayer?>(null)
            }

            var loading by remember {
                mutableStateOf(false)
            }

            var recording by remember {
                mutableStateOf(false)
            }

            var status by remember {
                mutableStateOf("به SAFA TV خوش آمدید")
            }

            var channelVolume by remember {
                mutableFloatStateOf(0.8f)
            }

            var customM3u by remember {
                mutableStateOf("")
            }

            var geminiStatus by remember {
                mutableStateOf(GeminiStatus.UNKNOWN)
            }

            val permissionLauncher =
                rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->

                    if (granted) {

                        try {
                            startRecording()
                            recording = true
                            status = "ضبط صدا شروع شد"

                        } catch (e: Exception) {
                            status = e.message ?: "خطای ضبط"
                        }

                    } else {
                        status = "اجازه میکروفون داده نشد"
                    }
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
                    Modifier
                        .fillMaxSize()
                        .background(Navy)
                        .padding(12.dp)
                ) {

                    // سربرگ
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column(
                            Modifier.weight(1f)
                        ) {

                            Text(
                                "SAFA TV",
                                color = Crystal,
                                fontSize = 28.sp
                            )

                            Text(
                                "GLOBAL CRYSTAL TELEVISION",
                                color = Cyan,
                                fontSize = 10.sp
                            )
                        }

                        Text(
                            "◆ LIVE",
                            color = Cyan
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // منوی اصلی
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {

                        listOf(
                            "شبکه‌ها",
                            "هوش مصنوعی",
                            "تنظیمات"
                        ).forEachIndexed { index, title ->

                            Card(
                                Modifier
                                    .weight(1f)
                                    .clickable {
                                        tab = index
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor =
                                        if (tab == index) {
                                            Color(0xFF24618B)
                                        } else {
                                            Panel
                                        }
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

                        // ---------------- شبکه‌ها ----------------

                        0 -> {

                            Text(
                                "شبکه‌های تلویزیونی جهان",
                                color = Crystal,
                                fontSize = 19.sp
                            )

                            LazyRow(
                                horizontalArrangement =
                                    Arrangement.spacedBy(7.dp)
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
                                                                    country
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
                                                .padding(8.dp),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {

                                            Text(
                                                country.flag,
                                                fontSize = 25.sp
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

                            // صفحه پخش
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
                                                    AspectRatioFrameLayout
                                                        .RESIZE_MODE_FIT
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
                                            "برای پخش، یک شبکه انتخاب کن",
                                            color = Crystal
                                        )
                                    }
                                }
                            }

                            Text(
                                selectedChannel?.name
                                    ?: "شبکه‌ای انتخاب نشده",
                                color = Crystal
                            )

                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(5.dp)
                            ) {

                                Button(
                                    onClick = {
                                        channelPlayer?.pause()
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

                                        window.decorView.systemUiVisibility =
                                            (
                                                View.SYSTEM_UI_FLAG_FULLSCREEN or
                                                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                                                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                            )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("تمام‌صفحه")
                                }

                                Button(
                                    onClick = {

                                        releaseChannelPlayer()
                                        playerInstance = null
                                        selectedChannel = null

                                        window.decorView.systemUiVisibility =
                                            View.SYSTEM_UI_FLAG_VISIBLE
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("بستن")
                                }
                            }

                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {

                                Text(
                                    "صدا",
                                    color = Cyan
                                )

                                Slider(
                                    value = channelVolume,

                                    onValueChange = {
                                        channelVolume = it
                                        channelPlayer?.volume = it
                                    },

                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {

                                Text(
                                    "${selectedCountry.flag} ${selectedCountry.name} | ${channels.size} شبکه",
                                    color = Cyan,
                                    modifier = Modifier.weight(1f),
                                    fontSize = 12.sp
                                )

                                Button(
                                    enabled = !loading,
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
                                                            selectedCountry
                                                        )
                                                    }

                                                status =
                                                    "فهرست شبکه‌ها به‌روزرسانی شد"

                                            } catch (e: Exception) {

                                                status =
                                                    e.message
                                                        ?: "خطای به‌روزرسانی"
                                            }

                                            loading = false
                                        }
                                    }
                                ) {
                                    Text("به‌روزرسانی")
                                }
                            }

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

                                    Card(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {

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
                                                        e.message
                                                            ?: "خطای پخش"
                                                }
                                            },
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {

                                        Row(
                                            Modifier.padding(12.dp),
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
                        }

                        // ---------------- هوش مصنوعی ----------------

                        1 -> {

                            LazyColumn(
                                Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {

                                item {

                                    Text(
                                        "موتور هوش مصنوعی Gemini",
                                        color = Crystal,
                                        fontSize = 20.sp
                                    )

                                    Text(
                                        "ترجمه متن و دوبله صوتی",
                                        color = Cyan
                                    )
                                }

                                // چراغ وضعیت واقعی Gemini
                                item {

                                    val lightColor =
                                        when (geminiStatus) {

                                            GeminiStatus.UNKNOWN ->
                                                Color.Gray

                                            GeminiStatus.CONNECTING ->
                                                Color.Yellow

                                            GeminiStatus.CONNECTED ->
                                                Color.Green

                                            GeminiStatus.ERROR ->
                                                Color.Red
                                        }

                                    val lightText =
                                        when (geminiStatus) {

                                            GeminiStatus.UNKNOWN ->
                                                "اتصال هنوز آزمایش نشده"

                                            GeminiStatus.CONNECTING ->
                                                "در حال اتصال به Gemini..."

                                            GeminiStatus.CONNECTED ->
                                                "اتصال Gemini برقرار است"

                                            GeminiStatus.ERROR ->
                                                "اتصال Gemini ناموفق است"
                                        }

                                    Card(
                                        Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {

                                        Row(
                                            Modifier.padding(14.dp),
                                            verticalAlignment =
                                                Alignment.CenterVertically
                                        ) {

                                            Box(
                                                Modifier
                                                    .size(16.dp)
                                                    .background(
                                                        lightColor,
                                                        CircleShape
                                                    )
                                            )

                                            Spacer(Modifier.width(12.dp))

                                            Text(
                                                lightText,
                                                color = lightColor,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                }

                                // آزمایش اتصال
                                item {

                                    Button(
                                        enabled =
                                            geminiStatus !=
                                                GeminiStatus.CONNECTING,

                                        onClick = {

                                            geminiStatus =
                                                GeminiStatus.CONNECTING

                                            status =
                                                "در حال آزمایش اتصال Gemini..."

                                            lifecycleScope.launch {

                                                try {

                                                    val result =
                                                        withContext(
                                                            Dispatchers.IO
                                                        ) {
                                                            translateText(
                                                                backend,
                                                                "سلام. لطفاً اتصال را تأیید کن.",
                                                                apiKey
                                                            )
                                                        }

                                                    if (result.isNotBlank()) {

                                                        geminiStatus =
                                                            GeminiStatus.CONNECTED

                                                        status =
                                                            "اتصال Gemini موفق بود"

                                                    } else {

                                                        throw Exception(
                                                            "پاسخ Gemini خالی است."
                                                        )
                                                    }

                                                } catch (e: Exception) {

                                                    geminiStatus =
                                                        GeminiStatus.ERROR

                                                    status =
                                                        e.message
                                                            ?: "خطای اتصال Gemini"
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text("آزمایش اتصال Gemini")
                                    }
                                }

                                item {

                                    OutlinedTextField(
                                        value = inputText,
                                        onValueChange = {
                                            inputText = it
                                        },
                                        label = {
                                            Text("متن برای ترجمه")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 3
                                    )
                                }

                                // ترجمه
                                item {

                                    Button(
                                        enabled =
                                            !loading &&
                                            inputText.isNotBlank(),

                                        onClick = {

                                            loading = true

                                            geminiStatus =
                                                GeminiStatus.CONNECTING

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

                                                    geminiStatus =
                                                        GeminiStatus.CONNECTED

                                                    status =
                                                        "ترجمه انجام شد"

                                                } catch (e: Exception) {

                                                    geminiStatus =
                                                        GeminiStatus.ERROR

                                                    status =
                                                        e.message
                                                            ?: "خطای ترجمه"
                                                }

                                                loading = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text("ترجمه به فارسی")
                                    }
                                }

                                item {

                                    OutlinedTextField(
                                        value = translatedText,
                                        onValueChange = {
                                            translatedText = it
                                        },
                                        label = {
                                            Text("متن ترجمه‌شده")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 3
                                    )
                                }

                                // تولید صدا
                                item {

                                    Button(
                                        enabled =
                                            !loading &&
                                            translatedText.isNotBlank(),

                                        onClick = {

                                            loading = true

                                            geminiStatus =
                                                GeminiStatus.CONNECTING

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

                                                    geminiStatus =
                                                        GeminiStatus.CONNECTED

                                                    status =
                                                        "صدای دوبله ساخته شد"

                                                } catch (e: Exception) {

                                                    geminiStatus =
                                                        GeminiStatus.ERROR

                                                    status =
                                                        e.message
                                                            ?: "خطای تولید صدا"
                                                }

                                                loading = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text("ساخت و پخش صدای فارسی")
                                    }
                                }

                                item {

                                    HorizontalDivider(
                                        color = Cyan
                                    )

                                    Text(
                                        "دوبله صوتی با میکروفون",
                                        color = Crystal,
                                        fontSize = 18.sp
                                    )

                                    Text(
                                        "یک قطعه صدا ضبط می‌شود، برای تشخیص و ترجمه به سرور می‌رود و صدای فارسی برمی‌گردد.",
                                        color = Cyan,
                                        fontSize = 12.sp
                                    )
                                }

                                // شروع ضبط
                                item {

                                    Button(
                                        enabled =
                                            !recording && !loading,

                                        onClick = {

                                            val allowed =
                                                ContextCompat.checkSelfPermission(
                                                    this@MainActivity,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED

                                            if (allowed) {

                                                try {

                                                    startRecording()
                                                    recording = true

                                                    status =
                                                        "ضبط شروع شد"

                                                } catch (e: Exception) {

                                                    status =
                                                        e.message
                                                            ?: "خطای ضبط"
                                                }

                                            } else {

                                                permissionLauncher.launch(
                                                    Manifest.permission.RECORD_AUDIO
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text("🎙 شروع ضبط")
                                    }
                                }

                                // پایان ضبط و دوبله
                                item {

                                    Button(
                                        enabled =
                                            recording && !loading,

                                        onClick = {

                                            try {

                                                val file =
                                                    stopRecording()

                                                recording = false
                                                loading = true

                                                geminiStatus =
                                                    GeminiStatus.CONNECTING

                                                status =
                                                    "در حال ارسال صدا..."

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

                                                        originalText =
                                                            result.optString(
                                                                "original_text"
                                                            )

                                                        translatedText =
                                                            result.optString(
                                                                "translated_text"
                                                            )

                                                        val encoded =
                                                            result.optString(
                                                                "audio_base64"
                                                            )

                                                        if (encoded.isBlank()) {
                                                            throw Exception(
                                                                "صدای دوبله در پاسخ سرور نیست."
                                                            )
                                                        }

                                                        val bytes =
                                                            Base64.decode(
                                                                encoded,
                                                                Base64.DEFAULT
                                                            )

                                                        if (bytes.isEmpty()) {
                                                            throw Exception(
                                                                "فایل صوتی خالی است."
                                                            )
                                                        }

                                                        val audioFile =
                                                            File(
                                                                cacheDir,
                                                                "safa_dub.wav"
                                                            )

                                                        audioFile.writeBytes(bytes)

                                                        playAudioFile(audioFile)

                                                        geminiStatus =
                                                            GeminiStatus.CONNECTED

                                                        status =
                                                            "دوبله آماده پخش است"

                                                    } catch (e: Exception) {

                                                        geminiStatus =
                                                            GeminiStatus.ERROR

                                                        status =
                                                            e.message
                                                                ?: "خطای دوبله"
                                                    }

                                                    loading = false
                                                }

                                            } catch (e: Exception) {

                                                recording = false
                                                loading = false

                                                geminiStatus =
                                                    GeminiStatus.ERROR

                                                status =
                                                    e.message
                                                        ?: "خطای توقف ضبط"
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text(
                                            "⏹ پایان ضبط و شروع دوبله"
                                        )
                                    }
                                }

                                item {

                                    if (recording) {

                                        Text(
                                            "● در حال ضبط صدا...",
                                            color = Color.Red
                                        )
                                    }

                                    if (originalText.isNotBlank()) {

                                        Text(
                                            "متن تشخیص‌داده‌شده:",
                                            color = Crystal
                                        )

                                        Text(
                                            originalText,
                                            color = White
                                        )
                                    }

                                    if (translatedText.isNotBlank()) {

                                        Text(
                                            "ترجمه فارسی:",
                                            color = Crystal
                                        )

                                        Text(
                                            translatedText,
                                            color = White
                                        )
                                    }
                                }
                            }
                        }

                        // ---------------- تنظیمات ----------------

                        2 -> {

                            LazyColumn(
                                Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {

                                item {

                                    Text(
                                        "تنظیمات SAFA TV",
                                        color = Crystal,
                                        fontSize = 20.sp
                                    )
                                }

                                item {

                                    OutlinedTextField(
                                        value = backend,
                                        onValueChange = {
                                            backend = it
                                            geminiStatus =
                                                GeminiStatus.UNKNOWN
                                        },
                                        label = {
                                            Text("آدرس سرور")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }

                                item {

                                    OutlinedTextField(
                                        value = apiKey,
                                        onValueChange = {
                                            apiKey = it
                                            geminiStatus =
                                                GeminiStatus.UNKNOWN
                                        },
                                        label = {
                                            Text("کلید Gemini (اختیاری)")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        visualTransformation =
                                            PasswordVisualTransformation()
                                    )
                                }

                                item {

                                    Button(
                                        onClick = {

                                            prefs.edit()
                                                .putString(
                                                    "backend",
                                                    backend.trim()
                                                )
                                                .putString(
                                                    "gemini_key",
                                                    apiKey.trim()
                                                )
                                                .apply()

                                            geminiStatus =
                                                GeminiStatus.UNKNOWN

                                            status =
                                                "تنظیمات ذخیره شد"
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text("ذخیره تنظیمات")
                                    }
                                }

                                item {

                                    OutlinedTextField(
                                        value = customM3u,
                                        onValueChange = {
                                            customM3u = it
                                        },
                                        label = {
                                            Text(
                                                "آدرس فهرست M3U دلخواه"
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }

                                item {

                                    Button(
                                        enabled =
                                            customM3u.startsWith("http"),

                                        onClick = {

                                            loading = true

                                            lifecycleScope.launch {

                                                try {

                                                    val text =
                                                        withContext(
                                                            Dispatchers.IO
                                                        ) {
                                                            String(
                                                                request(
                                                                    customM3u.trim(),
                                                                    timeout = 60000
                                                                ),
                                                                Charsets.UTF_8
                                                            )
                                                        }

                                                    channels =
                                                        parseM3u(
                                                            text,
                                                            "فهرست دلخواه"
                                                        )

                                                    selectedCountry =
                                                        Country(
                                                            "فهرست دلخواه",
                                                            "custom",
                                                            "📺"
                                                        )

                                                    selectedChannel = null
                                                    tab = 0

                                                    status =
                                                        "${channels.size} شبکه بارگذاری شد"

                                                } catch (e: Exception) {

                                                    status =
                                                        e.message
                                                            ?: "خطای فهرست دلخواه"
                                                }

                                                loading = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {

                                        Text(
                                            "بارگذاری فهرست دلخواه"
                                        )
                                    }
                                }

                                item {

                                    Text(
                                        "سرور SAFA TV:",
                                        color = Cyan,
                                        fontSize = 12.sp
                                    )

                                    Text(
                                        DEFAULT_BACKEND,
                                        color = Crystal,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        status,
                        color = Cyan,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (loading) {

                        LinearProgressIndicator(
                            Modifier.fillMaxWidth(),
                            color = Cyan
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {

        try {
            recorder?.stop()
        } catch (_: Exception) {
        }

        recorder?.release()
        recorder = null

        releaseChannelPlayer()
        releaseAudioPlayer()

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_VISIBLE

        super.onDestroy()
    }
}
