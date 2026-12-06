package com.safatv.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val WORKER_URL = "https://safa-tv.reza1400sho1400.workers.dev"
private const val MAX_DUB_FILE_BYTES = 20 * 1024 * 1024

// تم کریستال هوش مصنوعی
private val DeepSpace = Color(0xFF020914)
private val Navy = Color(0xFF06182B)
private val Glass = Color(0xCC102D48)
private val GlassLight = Color(0xAA1A4965)
private val IceBlue = Color(0xFF69D8FF)
private val Crystal = Color(0xFFC8F5FF)
private val Aqua = Color(0xFF39F0D0)
private val Gold = Color(0xFFFFD978)
private val Good = Color(0xFF4DE3A1)
private val Bad = Color(0xFFFF6B78)

data class TVChannel(
    val name: String,
    val url: String,
    val group: String = ""
)

data class Country(
    val name: String,
    val code: String
)

private enum class PlayerSize(val title: String, val height: Int) {
    SMALL("کوچک", 145),
    MEDIUM("متوسط", 230),
    LARGE("بزرگ", 320),
    FULL("تمام‌صفحه", 0)
}

private data class DubResult(
    val translatedText: String,
    val audioFile: File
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
    Country("مصر", "eg"),
    Country("مراکش", "ma"),
    Country("آفریقای جنوبی", "za"),
    Country("برزیل", "br"),
    Country("مکزیک", "mx"),
    Country("اندونزی", "id"),
    Country("تایلند", "th"),
    Country("سنگاپور", "sg"),
    Country("عربستان", "sa"),
    Country("قطر", "qa"),
    Country("کویت", "kw"),
    Country("لبنان", "lb")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = IceBlue,
                    secondary = Aqua,
                    tertiary = Gold,
                    background = DeepSpace,
                    surface = Navy,
                    onPrimary = DeepSpace,
                    onSurface = Crystal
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
    var status by remember { mutableStateOf("به دنیای کریستالی SAFA TV خوش آمدید") }
    var playerStatus by remember { mutableStateOf("آماده پخش") }
    var loading by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var playlistUrl by remember { mutableStateOf("") }
    var aiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
    var aiInput by remember { mutableStateOf("") }
    var aiOutput by remember { mutableStateOf("") }
    var geminiConnected by remember { mutableStateOf<Boolean?>(null) }
    var channelVolume by remember { mutableFloatStateOf(1f) }
    var dubVolume by remember { mutableFloatStateOf(1f) }
    var reduceOriginalDuringDub by remember { mutableStateOf(true) }
    var playerSize by remember { mutableStateOf(PlayerSize.MEDIUM) }
    var isDubbingFile by remember { mutableStateOf(false) }

    val player = remember { ExoPlayer.Builder(context).build() }
    val voicePlayer = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(player, voicePlayer) {
        val channelListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerStatus = "خطای پخش شبکه: ${error.errorCodeName}"
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) playerStatus = "در حال بارگذاری شبکه..."
                if (state == Player.STATE_READY) playerStatus = "شبکه آماده پخش است"
                if (state == Player.STATE_ENDED) playerStatus = "پخش شبکه پایان یافت"
            }
        }
        val voiceListener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED || state == Player.STATE_IDLE) {
                    player.volume = channelVolume
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                player.volume = channelVolume
                status = "خطای پخش صدای دوبله: ${error.errorCodeName}"
            }
        }
        player.addListener(channelListener)
        voicePlayer.addListener(voiceListener)
        onDispose {
            player.removeListener(channelListener)
            voicePlayer.removeListener(voiceListener)
            player.release()
            voicePlayer.release()
        }
    }

    fun restoreChannelVolume() {
        player.volume = channelVolume
    }

    fun playGeneratedAudio(file: File) {
        try {
            voicePlayer.stop()
            voicePlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            voicePlayer.volume = dubVolume
            if (reduceOriginalDuringDub) player.volume = channelVolume * 0.12f
            voicePlayer.prepare()
            voicePlayer.playWhenReady = true
            status = "صدای دوبله Gemini در حال پخش است"
        } catch (e: Exception) {
            restoreChannelVolume()
            status = "پخش صدای تولیدشده ناموفق بود: ${e.message ?: "خطا"}"
        }
    }

    fun play(channel: TVChannel) {
        if (channel.url.isBlank()) {
            status = "آدرس شبکه معتبر نیست"
            return
        }
        selectedChannel = channel
        playerStatus = "در حال اتصال به ${channel.name}"
        try {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
            player.volume = channelVolume
        } catch (e: Exception) {
            playerStatus = "شروع پخش ناموفق بود"
        }
    }

    fun closePlayer() {
        player.pause()
        player.stop()
        voicePlayer.stop()
        restoreChannelVolume()
        selectedChannel = null
        if (playerSize == PlayerSize.FULL) playerSize = PlayerSize.MEDIUM
    }

    fun loadCountry(country: Country) {
        selectedCountry = country
        loading = true
        status = "در حال دریافت شبکه‌های ${country.name}..."
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val address = if (country.code == "fas") {
                        "$WORKER_URL/channels?type=languages&code=fas"
                    } else {
                        "$WORKER_URL/channels?type=countries&code=${country.code}"
                    }
                    downloadM3u(address)
                }
                channels = result
                status = if (result.isEmpty()) "برای این منطقه شبکه‌ای پیدا نشد" else "${result.size} شبکه دریافت شد"
            } catch (e: Exception) {
                channels = emptyList()
                status = "خطا در دریافت شبکه‌ها: ${e.message ?: "نامشخص"}"
            } finally {
                loading = false
            }
        }
    }

    fun addCustomPlaylist(address: String) {
        if (!address.startsWith("https://") && !address.startsWith("http://")) {
            status = "آدرس باید با http:// یا https:// شروع شود"
            return
        }
        loading = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { downloadM3u(address) }
                channels = (channels + result).distinctBy { it.url }
                status = "${result.size} شبکه از فهرست شخصی اضافه شد"
                showPlaylist = false
                playlistUrl = ""
            } catch (e: Exception) {
                status = "دریافت فهرست ناموفق بود: ${e.message ?: "خطا"}"
            } finally {
                loading = false
            }
        }
    }

    fun translateText() {
        if (aiKey.isBlank()) {
            status = "ابتدا کلید API گوگل Gemini را وارد و ذخیره کنید"
            showAi = true
            return
        }
        if (aiInput.isBlank()) {
            status = "متنی برای ترجمه وارد کنید"
            return
        }
        aiBusy = true
        scope.launch {
            try {
                val translated = withContext(Dispatchers.IO) {
                    callWorkerTranslate(aiInput, aiKey)
                }
                aiOutput = translated
                geminiConnected = true
                status = "ترجمه با Gemini انجام شد"
            } catch (e: Exception) {
                geminiConnected = false
                status = "خطای ترجمه: ${e.message ?: "نامشخص"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun generateGeminiSpeech() {
        if (aiKey.isBlank()) {
            status = "ابتدا کلید Gemini را ذخیره کنید"
            showAi = true
            return
        }
        if (aiOutput.isBlank()) {
            status = "ابتدا یک متن را ترجمه کنید"
            return
        }
        aiBusy = true
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    callWorkerSpeech(context, aiOutput, aiKey)
                }
                playGeneratedAudio(file)
                geminiConnected = true
            } catch (e: Exception) {
                restoreChannelVolume()
                status = "تولید صدای Gemini ناموفق بود: ${e.message ?: "خطا"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun checkGemini() {
        if (aiKey.isBlank()) {
            geminiConnected = false
            status = "ابتدا کلید Gemini را وارد کنید"
            return
        }
        aiBusy = true
        status = "در حال آزمایش اتصال Gemini..."
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    callWorkerTranslate("فقط بنویس: متصل", aiKey)
                }
                geminiConnected = result.isNotBlank()
                status = if (geminiConnected == true) "اتصال Gemini برقرار است" else "پاسخ Gemini خالی است"
            } catch (e: Exception) {
                geminiConnected = false
                status = "اتصال Gemini ناموفق: ${e.message ?: "خطا"}"
            } finally {
                aiBusy = false
            }
        }
    }

    fun saveGeminiKey() {
        aiKey = aiKey.trim()
        prefs.edit().putString("gemini_key", aiKey).apply()
        geminiConnected = null
        checkGemini()
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            if (aiKey.isBlank()) {
                status = "برای دوبله فایل، ابتدا کلید Gemini را ذخیره کنید"
                showAi = true
            } else {
                isDubbingFile = true
                status = "در حال ارسال فایل صوتی برای دوبله..."
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            callWorkerDub(context, uri, aiKey)
                        }
                        aiOutput = result.translatedText
                        playGeneratedAudio(result.audioFile)
                        geminiConnected = true
                        status = "دوبله فایل با Gemini آماده شد"
                    } catch (e: Exception) {
                        restoreChannelVolume()
                        status = "دوبله فایل ناموفق بود: ${e.message ?: "خطا"}"
                    } finally {
                        isDubbingFile = false
                    }
                }
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
        if (!spoken.isNullOrEmpty()) aiInput = spoken[0]
    }

    fun startSpeechRecognition() {
        try {
            val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "صحبت کنید")
            }
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            status = "تشخیص گفتار روی این دستگاه در دسترس نیست"
        }
    }

    val visibleChannels = channels.filter {
        it.name.contains(search, ignoreCase = true) || it.group.contains(search, ignoreCase = true)
    }

    BackHandler(enabled = selectedChannel != null || showAi || showPlaylist || showTools) {
        when {
            showAi -> showAi = false
            showPlaylist -> showPlaylist = false
            showTools -> showTools = false
            selectedChannel != null -> closePlayer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF102F49), DeepSpace, Color(0xFF01050D))
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp)
        ) {
            // سربرگ شیشه‌ای با نور کریستالی
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(22.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF174D6B), Color(0xDD102B49), Color(0xFF183B52))),
                        RoundedCornerShape(22.dp)
                    )
                    .border(1.dp, Color(0x887BE7FF), RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("SAFA TV", color = Crystal, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                    Text("CRYSTAL AI • GLOBAL TELEVISION", color = Aqua, style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        IconButton(onClick = { showTools = true }) {
                            Icon(Icons.Default.Tune, "ابزارها", tint = Crystal)
                        }
                        IconButton(onClick = { showAi = true }) {
                            Icon(Icons.Default.Settings, "هوش مصنوعی", tint = Gold)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(
                            when (geminiConnected) { true -> Good; false -> Bad; null -> Gold },
                            CircleShape
                        ))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            when (geminiConnected) { true -> "Gemini متصل"; false -> "Gemini قطع"; null -> "بررسی‌نشده" },
                            color = Crystal,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(Modifier.height(9.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("شبکه‌های جهان", color = Gold, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(
                        onClick = { showPlaylist = true },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("افزودن M3U")
                    }
                    OutlinedButton(
                        onClick = { loadCountry(selectedCountry) },
                        enabled = !loading,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("تازه‌سازی")
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(countries) { country ->
                    FilterChip(
                        selected = selectedCountry.code == country.code,
                        onClick = { loadCountry(country) },
                        label = {
                            Text("${flagFor(country.code)} ${country.name}")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF20516C),
                            selectedLabelColor = Gold,
                            labelColor = Crystal
                        )
                    )
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("جست‌وجوی شبکه") },
                singleLine = true,
                shape = RoundedCornerShape(15.dp)
            )

            Spacer(Modifier.height(5.dp))
            Text(status, color = Crystal, style = MaterialTheme.typography.bodySmall)
            if (loading || aiBusy || isDubbingFile) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = Aqua,
                    trackColor = GlassLight
                )
            }

            Spacer(Modifier.height(7.dp))

            if (selectedChannel != null && playerSize != PlayerSize.FULL) {
                ChannelPlayerCard(
                    channel = selectedChannel!!,
                    player = player,
                    playerStatus = playerStatus,
                    channelVolume = channelVolume,
                    dubVolume = dubVolume,
                    reduceOriginalDuringDub = reduceOriginalDuringDub,
                    playerSize = playerSize,
                    onClose = { closePlayer() },
                    onSizeChange = { playerSize = it },
                    onChannelVolume = {
                        channelVolume = it
                        player.volume = it
                    },
                    onDubVolume = {
                        dubVolume = it
                        voicePlayer.volume = it
                    },
                    onReduceOriginal = { reduceOriginalDuringDub = it },
                    onPlayDub = {
                        if (aiOutput.isBlank()) status = "ابتدا متن دوبله را از بخش هوش مصنوعی آماده کنید"
                        else generateGeminiSpeech()
                    }
                )
            } else if (selectedChannel != null && playerSize == PlayerSize.FULL) {
                // در حالت تمام‌صفحه، فهرست به‌طور موقت پنهان می‌شود.
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                this.player = SafaScreenPlayer(player)
                                useController = true
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                            .background(Color(0x99020A12)).padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedChannel!!.name, color = Gold, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { playerSize = PlayerSize.MEDIUM }) { Text("خروج از تمام‌صفحه") }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("فهرست شبکه‌ها", color = Gold, fontWeight = FontWeight.Bold)
                    Text("${visibleChannels.size} شبکه", color = Aqua, style = MaterialTheme.typography.labelSmall)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(visibleChannels) { channel ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { play(channel) },
                            colors = CardDefaults.cardColors(containerColor = Glass),
                            shape = RoundedCornerShape(15.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x554BC9F2))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(channel.name, color = Gold, fontWeight = FontWeight.Bold)
                                    if (channel.group.isNotBlank()) {
                                        Text(channel.group, color = Crystal, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Text("▶ پخش", color = IceBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (visibleChannels.isEmpty()) {
                        item {
                            Text(
                                if (loading) "در حال دریافت فهرست..." else "برای نمایش شبکه‌ها یک کشور را انتخاب کنید یا M3U اضافه کنید.",
                                color = Crystal,
                                modifier = Modifier.padding(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // پنجره تنظیمات هوش مصنوعی
        if (showAi) {
            AlertDialog(
                onDismissRequest = { showAi = false },
                title = { Text("هسته هوش مصنوعی Gemini", color = Gold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("اتصال امن به سرور SAFA", color = Aqua, style = MaterialTheme.typography.labelMedium)
                        OutlinedTextField(
                            value = aiKey,
                            onValueChange = { aiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("کلید API گوگل Gemini") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Button(
                            onClick = { saveGeminiKey() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !aiBusy
                        ) { Text("ذخیره کلید و آزمایش اتصال") }

                        OutlinedTextField(
                            value = aiInput,
                            onValueChange = { aiInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("متن برای ترجمه به فارسی") },
                            minLines = 3
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            OutlinedButton(onClick = { startSpeechRecognition() }) { Text("🎙 گفتار") }
                            Button(onClick = { translateText() }, enabled = !aiBusy) { Text("ترجمه متن") }
                        }
                        if (aiOutput.isNotBlank()) {
                            Text("متن ترجمه‌شده:", color = Gold, fontWeight = FontWeight.Bold)
                            Text(aiOutput, color = Crystal)
                            Button(
                                onClick = { generateGeminiSpeech() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !aiBusy
                            ) { Text("🔊 تولید و پخش صدای واقعی Gemini") }
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isDubbingFile && !aiBusy
                        ) {
                            Text(if (isDubbingFile) "در حال دوبله فایل..." else "🎧 انتخاب فایل صوتی برای دوبله")
                        }
                        Text(
                            "دوبله فایل از مسیر /dub انجام می‌شود. دوبله زنده شبکه هنوز در این نسخه فعال نیست.",
                            color = Crystal,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAi = false }) { Text("بستن") }
                },
                containerColor = Glass,
                titleContentColor = Gold,
                textContentColor = Crystal
            )
        }

        // منوی ابزارها
        if (showTools) {
            AlertDialog(
                onDismissRequest = { showTools = false },
                title = { Text("ابزارهای SAFA TV", color = Gold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showTools = false; showPlaylist = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("افزودن فهرست شبکه M3U") }
                        OutlinedButton(
                            onClick = { showTools = false; loadCountry(selectedCountry) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !loading
                        ) { Text("به‌روزرسانی شبکه‌های انتخاب‌شده") }
                        OutlinedButton(
                            onClick = { showTools = false; showAi = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تنظیمات هوش مصنوعی Gemini") }
                    }
                },
                confirmButton = { TextButton(onClick = { showTools = false }) { Text("بستن") } },
                containerColor = Glass
            )
        }

        // افزودن فهرست M3U
        if (showPlaylist) {
            AlertDialog(
                onDismissRequest = { showPlaylist = false },
                title = { Text("افزودن فهرست M3U", color = Gold) },
                text = {
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("آدرس فایل M3U") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = { addCustomPlaylist(playlistUrl) }, enabled = !loading) {
                        Text("دریافت شبکه‌ها")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPlaylist = false }) { Text("لغو") }
                },
                containerColor = Glass
            )
        }
    }
}

@Composable
private fun ChannelPlayerCard(
    channel: TVChannel,
    player: ExoPlayer,
    playerStatus: String,
    channelVolume: Float,
    dubVolume: Float,
    reduceOriginalDuringDub: Boolean,
    playerSize: PlayerSize,
    onClose: () -> Unit,
    onSizeChange: (PlayerSize) -> Unit,
    onChannelVolume: (Float) -> Unit,
    onDubVolume: (Float) -> Unit,
    onReduceOriginal: (Boolean) -> Unit,
    onPlayDub: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xEE020912)),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xAA55C8FF))
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp).verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(channel.name, color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("بستن") }
            }
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(playerSize.height.dp)
            )
            Text(playerStatus, color = Crystal, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("اندازه تصویر", color = Aqua, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(5.dp))
                PlayerSize.values().forEach { size ->
                    TextButton(
                        onClick = { onSizeChange(size) },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)
                    ) {
                        Text(
                            size.title,
                            color = if (playerSize == size) Gold else Crystal,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            CompactVolumeControl("صدای شبکه", channelVolume, onChannelVolume)
            CompactVolumeControl("صدای دوبله", dubVolume, onDubVolume)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = reduceOriginalDuringDub,
                    onCheckedChange = onReduceOriginal,
                    modifier = Modifier.size(30.dp)
                )
                Text("کاهش صدای شبکه هنگام دوبله", color = Crystal, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onPlayDub) { Text("پخش صدای Gemini") }
            }
        }
    }
}

@Composable
private fun CompactVolumeControl(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Crystal, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(86.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f).height(27.dp)
        )
        Text("${(value * 100).toInt()}٪", color = Gold, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
    }
}

private fun flagFor(code: String): String {
    if (code == "fas") return "🌐"
    val normalized = code.lowercase(Locale.ROOT)
    if (normalized.length != 2) return "🌐"
    return normalized.uppercase(Locale.ROOT).map { character ->
        String(Character.toChars(0x1F1E6 + character.code - 65))
    }.joinToString("")
}

private fun downloadM3u(address: String): List<TVChannel> {
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 30000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "SAFA-TV/5.0.0")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP $code")
        val output = mutableListOf<TVChannel>()
        var name = ""
        var group = ""
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            reader.forEachLine { line ->
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("#EXTINF", ignoreCase = true) -> {
                        group = Regex("group-title=\"([^\"]*)\"").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                        name = trimmed.substringAfterLast(",", "شبکه بدون نام").trim()
                    }
                    trimmed.startsWith("http://") || trimmed.startsWith("https://") -> {
                        output.add(TVChannel(name.ifBlank { "شبکه بدون نام" }, trimmed, group))
                        name = ""
                        group = ""
                    }
                }
            }
        }
        return output
    } finally {
        connection.disconnect()
    }
}

private fun callWorkerTranslate(input: String, apiKey: String): String {
    val response = postJson(
        "$WORKER_URL/translate",
        JSONObject().put("text", input).put("api_key", apiKey),
        timeoutMs = 90000
    )
    return response.optString("translated_text").ifBlank {
        throw IllegalStateException("متن ترجمه‌شده در پاسخ سرور وجود ندارد")
    }
}

private fun callWorkerSpeech(context: Context, text: String, apiKey: String): File {
    val response = postJson(
        "$WORKER_URL/speech",
        JSONObject().put("text", text).put("api_key", apiKey),
        timeoutMs = 120000
    )
    return saveAudioResponse(context, response, "safa_gemini_speech")
}

private fun callWorkerDub(context: Context, uri: Uri, apiKey: String): DubResult {
    val inputBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IllegalStateException("خواندن فایل صوتی ممکن نشد")
    if (inputBytes.isEmpty()) throw IllegalStateException("فایل صوتی خالی است")
    if (inputBytes.size > MAX_DUB_FILE_BYTES) {
        throw IllegalStateException("حجم فایل بیشتر از ۲۰ مگابایت است")
    }
    val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
    val response = postJson(
        "$WORKER_URL/dub",
        JSONObject()
            .put("audio_base64", Base64.encodeToString(inputBytes, Base64.NO_WRAP))
            .put("mime_type", mime)
            .put("api_key", apiKey),
        timeoutMs = 180000
    )
    val translated = response.optString("translated_text")
    if (translated.isBlank()) throw IllegalStateException("متن دوبله‌شده در پاسخ سرور نیست")
    val audio = saveAudioResponse(context, response, "safa_dubbed_audio")
    return DubResult(translated, audio)
}

private fun saveAudioResponse(context: Context, response: JSONObject, baseName: String): File {
    val encoded = response.optString("audio_base64")
    if (encoded.isBlank()) throw IllegalStateException("فایل صوتی در پاسخ سرور وجود ندارد")
    val bytes = try {
        Base64.decode(encoded, Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        throw IllegalStateException("داده صوتی دریافتی معتبر نیست")
    }
    if (bytes.isEmpty()) throw IllegalStateException("صدای دریافتی خالی است")
    val mime = response.optString("audio_mime_type", "audio/wav").lowercase(Locale.ROOT)
    val extension = when {
        mime.contains("wav") -> "wav"
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        mime.contains("ogg") -> "ogg"
        else -> "wav"
    }
    val file = File(context.cacheDir, "$baseName.$extension")
    file.writeBytes(bytes)
    return file
}

private fun postJson(address: String, body: JSONObject, timeoutMs: Int): JSONObject {
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 25000
        readTimeout = timeoutMs
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("Accept", "application/json")
    }
    try {
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("پاسخ سرور خالی است (HTTP $code)")
        val json = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw IllegalStateException("پاسخ سرور JSON معتبر نیست (HTTP $code)")
        }
        if (code !in 200..299 || !json.optBoolean("success", false)) {
            throw IllegalStateException(json.optString("error").ifBlank { "خطای سرور HTTP $code" })
        }
        return json
    } finally {
        connection.disconnect()
    }
}

// فقط برای سازگاری با ساختار PlayerView در حالت تمام‌صفحه
private fun SafaScreenPlayer(player: ExoPlayer): ExoPlayer = player
