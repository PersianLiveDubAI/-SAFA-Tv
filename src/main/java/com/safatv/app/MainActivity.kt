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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Navy = Color(0xFF041321)
private val Panel = Color(0xFF102B43)
private val Blue = Color(0xFF55C8FF)
private val Crystal = Color(0xFFBDEFFF)
private val Gold = Color(0xFFFFD978)
private const val WORKER_URL = "https://safa-tv.reza1400sho1400.workers.dev"

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val adult: Boolean = false
)

data class Country(val name: String, val code: String)

// فهرست اولیه شبکه‌های بزرگسال؛ لینک پخش رسمی باید جداگانه تهیه شود.
private val adultCatalog = listOf(
    TVChannel("XXL", "", "فرانسه · +۱۸", adult = true),
    TVChannel("Redlight HD", "", "اروپا · +۱۸", adult = true),
    TVChannel("Русская Ночь (شب روسی)", "", "روسیه · +۱۸", adult = true),
    TVChannel("Dorcel TV", "", "فرانسه · +۱۸", adult = true),
    TVChannel("Brazzers TV Europe", "", "اروپا · +۱۸", adult = true),
    TVChannel("Hustler HD", "", "اروپا · +۱۸", adult = true),
    TVChannel("Blue Hustler", "", "اروپا · +۱۸", adult = true),
    TVChannel("Private TV", "", "اروپا · +۱۸", adult = true),
    TVChannel("Playboy TV Europe", "", "اروپا · +۱۸", adult = true),
    TVChannel("Vivid TV Europe", "", "اروپا · +۱۸", adult = true)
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
    Country("اردن", "jo")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
private fun SafaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember {
        context.getSharedPreferences("safa_settings", Context.MODE_PRIVATE)
    }

    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var selectedCountry by remember { mutableStateOf(countries.first()) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }
    var search by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("به SAFA TV خوش آمدید") }
    var loading by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showAdult by remember { mutableStateOf(false) }
    var adultConfirmed by remember { mutableStateOf(false) }
    var showAdultConfirm by remember { mutableStateOf(false) }
    var playlistUrl by remember { mutableStateOf("") }
    var aiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
    var aiInput by remember { mutableStateOf("") }
    var aiOutput by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    var ttsLanguageReady by remember { mutableStateOf(false) }
    val player = remember { ExoPlayer.Builder(context).build() }
    // پلیر مستقل برای صدای ترجمه؛ پخش تصویر شبکه را متوقف نمی‌کند.
    val voicePlayer = remember { ExoPlayer.Builder(context).build() }
    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) ttsLanguageReady = true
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
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            voicePlayer.release()
            tts.shutdown()
        }
    }

    fun play(channel: TVChannel) {
        selectedChannel = channel
        playerStatus = "در حال اتصال به ${channel.name}"
        try {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            playerStatus = "آدرس شبکه معتبر نیست"
        }
    }

    fun closePlayer() {
        player.pause()
        player.stop()
        selectedChannel = null
    }

    BackHandler(enabled = selectedChannel != null || showAi || showPlaylist || showAdult) {
        when {
            selectedChannel != null -> closePlayer()
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
            showAdult -> showAdult = false
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!spoken.isNullOrEmpty()) aiInput = spoken[0]
    }

    fun startSpeechRecognition() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "صحبت کنید")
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
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.getDefault())
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "safa_tts")
    }

    fun loadCountry(country: Country) {
        selectedCountry = country
        showAdult = false
        loading = true
        status = "در حال دریافت فهرست ${country.name}..."
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val url = if (country.code == "fas") {
                        "https://iptv-org.github.io/iptv/languages/fas.m3u"
                    } else {
                        "https://iptv-org.github.io/iptv/countries/${country.code}.m3u"
                    }
                    downloadM3u(url)
                } catch (e: Exception) {
                    emptyList()
                }
            }
            channels = result
            loading = false
            status = if (result.isEmpty()) "شبکه‌ای دریافت نشد؛ اتصال اینترنت یا منبع را بررسی کنید"
            else "${result.size} شبکه دریافت شد"
        }
    }

    fun addCustomPlaylist(url: String, adult: Boolean = false) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            status = "آدرس باید با http یا https شروع شود"
            return
        }
        loading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try { downloadM3u(url).map { it.copy(adult = adult) } }
                catch (_: Exception) { emptyList() }
            }
            channels = (channels.filterNot { it.adult == adult } + result).distinctBy { it.url }
            loading = false
            status = if (result.isEmpty()) "فهرست خالی است یا قابل دریافت نیست"
            else "${result.size} شبکه اضافه شد"
            showPlaylist = false
        }
    }

    fun askGemini() {
        if (aiKey.isBlank()) {
            status = "ابتدا کلید Gemini را وارد و ذخیره کنید"
            return
        }
        if (aiInput.isBlank()) return
        aiBusy = true
        aiOutput = ""
        scope.launch {
            val answer = withContext(Dispatchers.IO) {
                try { callGemini(aiKey, aiInput) }
                catch (e: Exception) { "خطا در ارتباط با Gemini: ${e.message ?: "نامشخص"}" }
            }
            aiOutput = answer
            aiBusy = false
        }
    }

    fun translateWithWorker() {
        if (aiKey.isBlank()) {
            status = "ابتدا کلید Gemini را ذخیره کنید"
            return
        }
        if (aiInput.isBlank()) {
            status = "ابتدا متن را وارد کنید"
            return
        }
        aiBusy = true
        scope.launch {
            val answer = withContext(Dispatchers.IO) {
                try { callWorkerTranslate(aiInput, aiKey) }
                catch (e: Exception) { "خطا در ترجمه: ${e.message ?: "نامشخص"}" }
            }
            aiOutput = answer
            aiBusy = false
        }
    }

    fun speakWithWorker() {
        if (aiKey.isBlank()) {
            status = "ابتدا کلید Gemini را ذخیره کنید"
            return
        }
        if (aiOutput.isBlank()) {
            status = "ابتدا متن را ترجمه کنید"
            return
        }
        aiBusy = true
        scope.launch {
            try {
                val audio = withContext(Dispatchers.IO) {
                    callWorkerSpeech(aiOutput, aiKey)
                }
                val audioFile = java.io.File(context.cacheDir, "safa_voice.mp3")
                audioFile.writeBytes(audio)
                voicePlayer.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(audioFile)))
                voicePlayer.prepare()
                voicePlayer.volume = 1f
                voicePlayer.playWhenReady = true
                // پایین آوردن صدای کانال فقط هنگام پخش صدای ترجمه
                player.volume = 0.12f
                voicePlayer.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) {
                            player.volume = 1f
                            voicePlayer.removeListener(this)
                        }
                    }
                })
                status = "صدای ترجمه در حال پخش است"
            } catch (e: Exception) {
                player.volume = 1f
                status = "خطای تولید صدا: ${e.message ?: "نامشخص"}"
            } finally {
                aiBusy = false
            }
        }
    }

    val normalChannels = channels.filter { !it.adult }
    val adultChannels = channels.filter { it.adult }
    val visibleChannels = (if (showAdult) (adultCatalog + adultChannels).distinctBy { it.name } else normalChannels)
        .filter { it.name.contains(search, ignoreCase = true) }

    Box(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF061A2B), Navy, Color(0xFF020A12))))
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(
                Modifier.fillMaxWidth().background(GlassBrush(), RoundedCornerShape(18.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("SAFA TV", color = Crystal, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                    Text("GLOBAL TELEVISION", color = Gold, style = MaterialTheme.typography.labelSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showAi = true }) { Text("هوش مصنوعی") }
                    OutlinedButton(onClick = { showPlaylist = true }) { Text("افزودن لیست") }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showAdult, onClick = { showAdult = false }, label = { Text("شبکه‌ها") })
                FilterChip(selected = showAdult, onClick = {
                    if (adultConfirmed) showAdult = true else showAdultConfirm = true
                }, label = { Text("+۱۸") })
            }

            if (showAdultConfirm) {
                AlertDialog(
                    onDismissRequest = { showAdultConfirm = false },
                    title = { Text("بخش مخصوص بزرگسالان") },
                    text = { Text("این بخش فقط برای افراد ۱۸ سال به بالا و محتوای قانونی و دارای مجوز است. آیا بالای ۱۸ سال هستید؟") },
                    confirmButton = {
                        TextButton(onClick = {
                            adultConfirmed = true
                            showAdult = true
                            showAdultConfirm = false
                        }) { Text("بله، بالای ۱۸ سال هستم") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAdultConfirm = false }) { Text("بازگشت") }
                    }
                )
            }

            if (!showAdult) {
                Spacer(Modifier.height(8.dp))
                Text("کشورها", color = Gold, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(countries) { country ->
                        FilterChip(
                            selected = selectedCountry.code == country.code,
                            onClick = { loadCountry(country) },
                            label = { Text(country.name) }
                        )
                    }
                }
            } else {
                Text("فقط فهرست بزرگسالان قانونی که خودتان اضافه کرده‌اید نمایش داده می‌شود.", color = Crystal)
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("جست‌وجوی شبکه") },
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Text(status, color = Crystal, style = MaterialTheme.typography.bodySmall)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

            if (selectedChannel != null) {
                val current = selectedChannel!!
                val exoPlayer = player
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    colors = CardDefaults.cardColors(containerColor = Color.Black),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(current.name, color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { closePlayer() }) { Text("بستن") }
                        }
                        AndroidView(
                            factory = { viewContext ->
                                PlayerView(viewContext).apply {
                                    this.player = player
                                    useController = true
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                        Text(playerStatus, color = Crystal, modifier = Modifier.padding(10.dp))
                    }
                }
            } else {
                Text(if (showAdult) "شبکه‌های +۱۸" else "فهرست شبکه‌ها", color = Gold, fontWeight = FontWeight.Bold)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleChannels) { channel ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (channel.url.isNotBlank()) play(channel)
                                else status = "برای پخش ${channel.name} باید اشتراک یا لینک رسمی و مجاز تهیه شود."
                            },
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(channel.name, color = Gold, fontWeight = FontWeight.Bold)
                                    if (channel.group.isNotBlank()) Text(channel.group, color = Crystal, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    if (channel.url.isNotBlank()) "▶ پخش" else "نیازمند لینک رسمی",
                                    color = if (channel.url.isNotBlank()) Blue else Crystal,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (visibleChannels.isEmpty()) {
                        item {
                            Text(
                                if (showAdult) "فهرست شبکه‌های +۱۸ خالی است." else "برای دریافت شبکه‌ها یک کشور را انتخاب کنید یا فهرست M3U اضافه کنید.",
                                color = Crystal,
                                modifier = Modifier.padding(16.dp)
                            )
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
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = aiKey,
                            onValueChange = { aiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("کلید API گوگل Gemini") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Button(onClick = {
                            prefs.edit().putString("gemini_key", aiKey).apply()
                            status = "کلید Gemini روی این دستگاه ذخیره شد"
                        }, modifier = Modifier.fillMaxWidth()) { Text("ذخیره کلید") }
                        OutlinedTextField(
                            value = aiInput,
                            onValueChange = { aiInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("متن برای ترجمه یا پرسش") },
                            minLines = 2
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { startSpeechRecognition() }) { Text("🎙 گفتار") }
                            Button(onClick = { askGemini() }, enabled = !aiBusy) {
                                Text(if (aiBusy) "در حال پردازش..." else "ارسال به Gemini")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { translateWithWorker() }, enabled = !aiBusy) {
                                Text("ترجمه فارسی")
                            }
                            Button(onClick = { speakWithWorker() }, enabled = !aiBusy && aiOutput.isNotBlank()) {
                                Text("🔊 تولید و پخش صدا")
                            }
                        }
                        if (aiOutput.isNotBlank()) {
                            Text(aiOutput, color = Crystal)
                            OutlinedButton(onClick = { speak(aiOutput) }) { Text("خواندن با صدای دستگاه") }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showAi = false }) { Text("بستن") } }
            )
        }

        if (showPlaylist) {
            AlertDialog(
                onDismissRequest = { showPlaylist = false },
                title = { Text("افزودن فهرست M3U") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = playlistUrl,
                            onValueChange = { playlistUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("نشانی فایل M3U") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )
                        Text("برای فهرست +۱۸ ابتدا بخش +۱۸ را فعال کنید؛ این ورودی فقط فهرست‌های عادی را اضافه می‌کند.", color = Crystal, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { addCustomPlaylist(playlistUrl, false) }) { Text("دریافت") }
                },
                dismissButton = { TextButton(onClick = { showPlaylist = false }) { Text("لغو") } }
            )
        }
    }
}

@Composable
private fun GlassBrush() = Brush.horizontalGradient(listOf(Color(0xCC123B59), Color(0xCC0A2039)))

private suspend fun downloadM3u(address: String): List<TVChannel> = withContext(Dispatchers.IO) {
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 20000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "SAFA-TV/1.0")
    }
    try {
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val output = mutableListOf<TVChannel>()
            var name = ""
            var group = ""
            reader.forEachLine { line ->
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("#EXTINF", ignoreCase = true) -> {
                        group = Regex("""group-title="([^"]*)"""").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                        name = trimmed.substringAfterLast(",", "شبکه بدون نام").trim()
                    }
                    trimmed.isNotBlank() && !trimmed.startsWith("#") &&
                        (trimmed.startsWith("http://") || trimmed.startsWith("https://")) -> {
                        if (name.isBlank()) name = "شبکه"
                        output.add(TVChannel(name, trimmed, group))
                        name = ""
                    }
                }
            }
            output
        }
    } finally {
        connection.disconnect()
    }
}

private suspend fun callGemini(apiKey: String, prompt: String): String = withContext(Dispatchers.IO) {
    val endpoint = URL(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
    )
    val connection = (endpoint.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 30000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
    }
    try {
        val body = JSONObject()
            .put(
                "contents",
                org.json.JSONArray().put(
                    JSONObject().put(
                        "parts",
                        org.json.JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            .toString()
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (connection.responseCode !in 200..299) {
            val message = JSONObject(response).optJSONObject("error")?.optString("message")
            throw IllegalStateException(message ?: "HTTP ${connection.responseCode}")
        }
        val root = JSONObject(response)
        root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() }
            ?: "پاسخی از Gemini دریافت نشد"
    } finally {
        connection.disconnect()
    }
}


private fun callWorkerTranslate(input: String, apiKey: String): String {
    val connection = (URL("$WORKER_URL/translate").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 90000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
    }
    try {
        val body = JSONObject().put("text", input).put("api_key", apiKey)
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("پاسخ سرور خالی است")
        val result = JSONObject(response)
        if (code !in 200..299 || !result.optBoolean("success")) {
            throw IllegalStateException(result.optString("error", "ترجمه ناموفق بود"))
        }
        return result.getString("translated_text")
    } finally {
        connection.disconnect()
    }
}

private fun callWorkerSpeech(input: String, apiKey: String): ByteArray {
    val connection = (URL("$WORKER_URL/speech").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 120000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
    }
    try {
        val body = JSONObject().put("text", input).put("api_key", apiKey)
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("پاسخ صوتی سرور خالی است")
        val result = JSONObject(response)
        if (code !in 200..299 || !result.optBoolean("success")) {
            throw IllegalStateException(result.optString("error", "تولید صدا ناموفق بود"))
        }
        val audio = android.util.Base64.decode(
            result.getString("audio_base64"),
            android.util.Base64.DEFAULT
        )
        if (audio.isEmpty()) throw IllegalStateException("فایل صوتی خالی است")
        return audio
    } finally {
        connection.disconnect()
    }
}
