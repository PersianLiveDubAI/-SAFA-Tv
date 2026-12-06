package com.safatv.app

import android.media.MediaPlayer
import android.os.Bundle
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val BACKEND =
    "https://safa-tv.reza1400sho1400.workers.dev"

private val Navy = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Crystal = Color(0xFFBDEFFF)
private val Cyan = Color(0xFF8FE8FF)
private val White = Color.White

private val Glass = Brush.linearGradient(
    listOf(Color(0xFF245B80), Color(0xFF102B49), Navy)
)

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
    Country("مکزیک", "mx", "🇲🇽"),
    Country("برزیل", "br", "🇧🇷"),
    Country("انگلستان", "gb", "🇬🇧"),
    Country("آلمان", "de", "🇩🇪"),
    Country("فرانسه", "fr", "🇫🇷"),
    Country("اسپانیا", "es", "🇪🇸"),
    Country("ایتالیا", "it", "🇮🇹"),
    Country("هلند", "nl", "🇳🇱"),
    Country("بلژیک", "be", "🇧🇪"),
    Country("سوئیس", "ch", "🇨🇭"),
    Country("اتریش", "at", "🇦🇹"),
    Country("سوئد", "se", "🇸🇪"),
    Country("نروژ", "no", "🇳🇴"),
    Country("دانمارک", "dk", "🇩🇰"),
    Country("فنلاند", "fi", "🇫🇮"),
    Country("لهستان", "pl", "🇵🇱"),
    Country("اوکراین", "ua", "🇺🇦"),
    Country("روسیه", "ru", "🇷🇺"),
    Country("ترکیه", "tr", "🇹🇷"),
    Country("عراق", "iq", "🇮🇶"),
    Country("امارات", "ae", "🇦🇪"),
    Country("عربستان", "sa", "🇸🇦"),
    Country("قطر", "qa", "🇶🇦"),
    Country("کویت", "kw", "🇰🇼"),
    Country("مصر", "eg", "🇪🇬"),
    Country("مراکش", "ma", "🇲🇦"),
    Country("پاکستان", "pk", "🇵🇰"),
    Country("هند", "in", "🇮🇳"),
    Country("چین", "cn", "🇨🇳"),
    Country("ژاپن", "jp", "🇯🇵"),
    Country("کره جنوبی", "kr", "🇰🇷"),
    Country("تایلند", "th", "🇹🇭"),
    Country("مالزی", "my", "🇲🇾"),
    Country("اندونزی", "id", "🇮🇩"),
    Country("سنگاپور", "sg", "🇸🇬"),
    Country("استرالیا", "au", "🇦🇺"),
    Country("نیوزیلند", "nz", "🇳🇿"),
    Country("آفریقای جنوبی", "za", "🇿🇦")
)

class MainActivity : ComponentActivity() {

    private var channelPlayer: ExoPlayer? = null
    private var dubPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isAndroidTV =
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
            (
                resources.configuration.uiMode and
                    Configuration.UI_MODE_TYPE_MASK
            ) == Configuration.UI_MODE_TYPE_TELEVISION

        requestedOrientation = if (isAndroidTV) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        val prefs = getSharedPreferences(
            "safa_settings",
            Context.MODE_PRIVATE
        )

        setContent {

            var tab by remember { mutableIntStateOf(0) }

            var apiKey by remember {
                mutableStateOf(
                    prefs.getString("gemini_key", "") ?: ""
                )
            }

            var backend by remember {
                mutableStateOf(
                    prefs.getString("backend", BACKEND) ?: BACKEND
                )
            }

            var inputText by remember { mutableStateOf("") }
            var translatedText by remember { mutableStateOf("") }
            var m3uInput by remember { mutableStateOf("") }

            // نوع داده صریح برای جلوگیری از خطاهای plus و forEachIndexed
            var m3uUrls by remember {
                mutableStateOf<List<String>>(
                    try {
                        val json = JSONArray(
                            prefs.getString("m3u_urls", "[]") ?: "[]"
                        )
                        List(json.length()) { index ->
                            json.getString(index)
                        }
                    } catch (_: Exception) {
                        emptyList<String>()
                    }
                )
            }

            var channels by remember {
                mutableStateOf<List<TVChannel>>(emptyList())
            }

            var selectedChannel by remember {
                mutableStateOf<TVChannel?>(null)
            }

            var selectedCountry by remember {
                mutableStateOf(countries[0])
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

            var channelLimit by remember {
                mutableIntStateOf(100)
            }

            var loading by remember { mutableStateOf(false) }
            var adultUnlocked by remember { mutableStateOf(false) }
            var showAdultDialog by remember { mutableStateOf(false) }
            var adultPassword by remember { mutableStateOf("") }

            var status by remember {
                mutableStateOf("به SAFA TV خوش آمدید")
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

                    Spacer(Modifier.height(12.dp))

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
                                    .clickable { tab = index },
                                shape = RoundedCornerShape(14.dp),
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

                        // شبکه‌ها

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
                                                                ?: "خطای دریافت شبکه‌ها"
                                                    }

                                                    loading = false
                                                }
                                            },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .background(Glass)
                                                .padding(10.dp),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                country.flag,
                                                fontSize = 29.sp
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
                                    .height(205.dp),
                                shape = RoundedCornerShape(16.dp),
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
                                                setShowBuffering(
                                                    PlayerView.SHOW_BUFFERING_WHEN_PLAYING
                                                )
                                            }
                                        },
                                        update = { view ->
                                            view.player = playerInstance
                                        }
                                    )
                                } else {
                                    Box(
                                        Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "SAFA TV",
                                                color = Crystal,
                                                fontSize = 24.sp
                                            )
                                            Text(
                                                "برای پخش، یک شبکه انتخاب کنید",
                                                color = Cyan,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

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
                                items(channels.take(channelLimit)) { channel ->
                                    Card(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {
                                                try {
                                                    val newPlayer =
                                                        playChannel(
                                                            channel.url,
                                                            channelVolume
                                                        )

                                                    playerInstance = newPlayer
                                                    selectedChannel = channel
                                                    status =
                                                        "در حال پخش ${channel.name}"
                                                } catch (e: Exception) {
                                                    status =
                                                        e.message
                                                            ?: "خطای پخش شبکه"
                                                }
                                            },
                                        colors = CardDefaults.cardColors(
                                            containerColor =
                                                if (selectedChannel == channel)
                                                    Color(0xFF245B80)
                                                else Panel
                                        )
                                    ) {
                                        Row(
                                            Modifier.padding(12.dp),
                                            verticalAlignment =
                                                Alignment.CenterVertically
                                        ) {
                                            Text("▶", color = Cyan)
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

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {
                                Button(onClick = {
                                    channelPlayer?.pause()
                                    status = "پخش شبکه متوقف شد"
                                }) {
                                    Text("توقف")
                                }

                                Button(onClick = {
                                    channelPlayer?.play()
                                }) {
                                    Text("ادامه")
                                }

                                Button(onClick = {
                                    channelPlayer?.release()
                                    channelPlayer = null
                                    playerInstance = null
                                    selectedChannel = null
                                    status = "پخش بسته شد"
                                }) {
                                    Text("بستن")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (adultUnlocked) {
                                        adultUnlocked = false
                                        status = "بخش +۱۸ قفل شد"
                                    } else {
                                        showAdultDialog = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (adultUnlocked)
                                        "قفل‌کردن بخش +۱۸"
                                    else
                                        "🔞 ورود به بخش +۱۸",
                                    color = Crystal
                                )
                            }

                            if (adultUnlocked) {
                                Text(
                                    "بخش +۱۸ باز است. فقط فهرست‌های مجاز را از قسمت مدیریت M3U اضافه کنید.",
                                    color = Cyan,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // هوش مصنوعی و فهرست‌های M3U

                        1 -> {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Glass,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                Text(
                                    "هوش مصنوعی و دوبله",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    "کلید اختصاصی Gemini",
                                    color = White
                                )

                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    visualTransformation =
                                        PasswordVisualTransformation(),
                                    label = { Text("Gemini API Key") }
                                )

                                Spacer(Modifier.height(14.dp))

                                Text(
                                    "متن برای ترجمه فارسی:",
                                    color = White
                                )

                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    label = { Text("متن ورودی") }
                                )

                                Spacer(Modifier.height(10.dp))

                                Button(
                                    enabled = !loading &&
                                        inputText.isNotBlank(),
                                    onClick = {
                                        loading = true

                                        lifecycleScope.launch {
                                            try {
                                                translatedText =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        translate(
                                                            backend,
                                                            inputText,
                                                            apiKey
                                                        )
                                                    }

                                                status = "ترجمه موفق بود"

                                            } catch (e: Exception) {
                                                status =
                                                    e.message
                                                        ?: "خطای ترجمه"
                                            }

                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ترجمه با Gemini")
                                }

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    "متن ترجمه‌شده:",
                                    color = Crystal
                                )

                                Text(
                                    translatedText.ifBlank {
                                        "نتیجه ترجمه اینجا نمایش داده می‌شود"
                                    },
                                    color = White,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp)
                                )

                                Spacer(Modifier.height(12.dp))

                                Text(
                                    "صدای شبکه: ${(channelVolume * 100).toInt()}٪",
                                    color = Crystal
                                )

                                Slider(
                                    value = channelVolume,
                                    onValueChange = {
                                        channelVolume = it
                                    }
                                )

                                Text(
                                    "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                                    color = Cyan
                                )

                                Slider(
                                    value = dubVolume,
                                    onValueChange = {
                                        dubVolume = it
                                    }
                                )

                                Button(
                                    enabled = !loading &&
                                        translatedText.isNotBlank(),
                                    onClick = {
                                        loading = true

                                        lifecycleScope.launch {
                                            try {
                                                val audio =
                                                    withContext(
                                                        Dispatchers.IO
                                                    ) {
                                                        generateSpeech(
                                                            backend,
                                                            translatedText
                                                        )
                                                    }

                                                playDub(audio, dubVolume)
                                                status =
                                                    "صدای دوبله در حال پخش است"

                                            } catch (e: Exception) {
                                                status =
                                                    e.message
                                                        ?: "خطای تولید صدا"
                                            }

                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("🔊 پخش صدای دوبله")
                                }

                                Button(
                                    onClick = {
                                        dubPlayer?.pause()
                                        status = "دوبله متوقف شد"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("توقف دوبله")
                                }

                                HorizontalDivider(
                                    Modifier.padding(vertical = 18.dp),
                                    color = Cyan
                                )

                                Text(
                                    "مدیریت فهرست‌های M3U",
                                    color = Crystal,
                                    fontSize = 20.sp
                                )

                                Text(
                                    "آدرس کامل فهرست M3U را وارد و ذخیره کنید.",
                                    color = White,
                                    fontSize = 12.sp
                                )

                                Spacer(Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = m3uInput,
                                    onValueChange = {
                                        m3uInput = it
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = {
                                        Text("https://example.com/playlist.m3u")
                                    }
                                )

                                Button(
                                    enabled = (
                                        m3uInput.startsWith("https://") ||
                                        m3uInput.startsWith("http://")
                                    ),
                                    onClick = {
                                        val address = m3uInput.trim()

                                        if (address.isNotBlank()) {
                                            m3uUrls =
                                                (m3uUrls.toList() + address)
                                                    .distinct()

                                            prefs.edit()
                                                .putString(
                                                    "m3u_urls",
                                                    JSONArray(m3uUrls).toString()
                                                )
                                                .apply()

                                            m3uInput = ""
                                            status =
                                                "فهرست M3U ذخیره شد"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("＋ افزودن و ذخیره M3U")
                                }

                                Spacer(Modifier.height(8.dp))

                                if (m3uUrls.isEmpty()) {
                                    Text(
                                        "هنوز فهرست M3U اضافه نشده است.",
                                        color = Cyan
                                    )
                                }

                                m3uUrls.forEachIndexed { index, address ->
                                    Card(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = Panel
                                        )
                                    ) {
                                        Column(
                                            Modifier.padding(10.dp)
                                        ) {
                                            Text(
                                                address,
                                                color = White,
                                                fontSize = 11.sp
                                            )

                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement =
                                                    Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    enabled = !loading,
                                                    onClick = {
                                                        loading = true
                                                        status =
                                                            "در حال دریافت فهرست M3U..."

                                                        lifecycleScope.launch {
                                                            try {
                                                                val result =
                                                                    withContext(
                                                                        Dispatchers.IO
                                                                    ) {
                                                                        loadCustomM3U(
                                                                            address
                                                                        )
                                                                    }

                                                                channels = result
                                                                selectedChannel = null
                                                                selectedCountry =
                                                                    Country(
                                                                        "فهرست شخصی",
                                                                        "custom",
                                                                        "📡"
                                                                    )

                                                                tab = 0
                                                                status =
                                                                    "${result.size} شبکه از M3U دریافت شد"

                                                            } catch (e: Exception) {
                                                                status =
                                                                    e.message
                                                                        ?: "خطای دریافت M3U"
                                                            }

                                                            loading = false
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("بازکردن")
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        m3uUrls =
                                                            m3uUrls.filterIndexed {
                                                                i, _ ->
                                                                i != index
                                                            }

                                                        prefs.edit()
                                                            .putString(
                                                                "m3u_urls",
                                                                JSONArray(m3uUrls)
                                                                    .toString()
                                                            )
                                                            .apply()

                                                        status =
                                                            "فهرست حذف شد"
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("حذف")
                                                }
                                            }
                                        }
                                    }
                                }

                                if (loading) {
                                    CircularProgressIndicator(
                                        color = Cyan
                                    )
                                }

                                Text(
                                    status,
                                    color = Cyan
                                )
                            }
                        }

                        // تنظیمات

                        2 -> {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Glass,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                Text(
                                    "تنظیمات SAFA TV",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(18.dp))

                                Text(
                                    "آدرس سرور",
                                    color = White
                                )

                                OutlinedTextField(
                                    value = backend,
                                    onValueChange = { backend = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text("Backend URL") }
                                )

                                Spacer(Modifier.height(16.dp))

                                Button(
                                    onClick = {
                                        prefs.edit()
                                            .putString("gemini_key", apiKey)
                                            .putString("backend", backend)
                                            .putString(
                                                "m3u_urls",
                                                JSONArray(m3uUrls).toString()
                                            )
                                            .apply()

                                        status =
                                            "تنظیمات ذخیره شدند"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ذخیره تنظیمات")
                                }

                                Text(
                                    status,
                                    color = Cyan
                                )
                            }
                        }
                    }

                    Text(
                        "SAFA TV • CRYSTAL BLUE",
                        color = Color(0xFF679AB9),
                        fontSize = 10.sp,
                        modifier = Modifier.align(
                            Alignment.CenterHorizontally
                        )
                    )
                }
            }

            if (showAdultDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showAdultDialog = false
                    },
                    title = {
                        Text("بخش محدودیت سنی +۱۸")
                    },
                    text = {
                        Column {
                            Text(
                                "برای ورود، تأیید کن که سن قانونی را داری."
                            )

                            Spacer(Modifier.height(8.dp))

                            Text("رمز ورود:")

                            OutlinedTextField(
                                value = adultPassword,
                                onValueChange = {
                                    adultPassword = it
                                },
                                singleLine = true,
                                visualTransformation =
                                    PasswordVisualTransformation()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (adultPassword == "1800") {
                                    adultUnlocked = true
                                    status = "بخش +۱۸ باز شد"
                                } else {
                                    status = "رمز ورود اشتباه است"
                                }

                                adultPassword = ""
                                showAdultDialog = false
                            }
                        ) {
                            Text("ورود")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showAdultDialog = false
                            }
                        ) {
                            Text("انصراف")
                        }
                    }
                )
            }
        }
    }

    // دریافت شبکه‌ها

    private fun loadChannels(
        backend: String,
        code: String
    ): List<TVChannel> {

        val sources = if (code == "fas") {
            listOf(
                "languages" to "fas",
                "languages" to "prs",
                "languages" to "tgk",
                "countries" to "ir",
                "countries" to "af",
                "countries" to "tj"
            )
        } else {
            listOf("countries" to code)
        }

        val all = mutableListOf<TVChannel>()
        val errors = mutableListOf<String>()

        for ((type, sourceCode) in sources) {
            try {
                val url =
                    "${backend.trimEnd('/')}/channels?type=$type&code=$sourceCode"

                val connection =
                    URL(url).openConnection() as HttpURLConnection

                connection.connectTimeout = 20000
                connection.readTimeout = 30000

                try {
                    if (connection.responseCode !in 200..299) {
                        throw Exception(
                            "HTTP ${connection.responseCode}"
                        )
                    }

                    val content = connection.inputStream
                        .bufferedReader()
                        .use { it.readText() }

                    all.addAll(
                        parseM3U(content, sourceCode)
                    )
                } finally {
                    connection.disconnect()
                }

            } catch (e: Exception) {
                errors.add("$sourceCode: ${e.message}")
            }
        }

        val unique = all.distinctBy {
            it.url.trim()
        }

        if (unique.isEmpty() && errors.isNotEmpty()) {
            throw Exception(
                "دریافت فهرست‌ها ناموفق بود: ${errors.joinToString()}"
            )
        }

        return unique
    }

    // دریافت فهرست شخصی M3U

    private fun loadCustomM3U(
        address: String
    ): List<TVChannel> {

        val connection =
            URL(address).openConnection() as HttpURLConnection

        connection.connectTimeout = 20000
        connection.readTimeout = 40000

        try {
            if (connection.responseCode !in 200..299) {
                throw Exception(
                    "خطای دریافت M3U: ${connection.responseCode}"
                )
            }

            val content = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            val result = parseM3U(content, "custom")

            if (result.isEmpty()) {
                throw Exception(
                    "در این فهرست کانالی پیدا نشد."
                )
            }

            return result

        } finally {
            connection.disconnect()
        }
    }

    // تبدیل متن M3U به فهرست کانال‌ها

    private fun parseM3U(
        content: String,
        countryCode: String
    ): List<TVChannel> {

        val result = mutableListOf<TVChannel>()
        var name = "TV Channel"

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val tvgName = Regex(
                        "tvg-name=\"([^\"]+)\""
                    ).find(line)?.groupValues?.getOrNull(1)

                    name = tvgName
                        ?: line.substringAfterLast(",")
                            .trim()
                            .ifBlank { "TV Channel" }
                }

                line.startsWith("http://", true) ||
                line.startsWith("https://", true) -> {
                    result.add(
                        TVChannel(
                            name = name,
                            url = line,
                            country = countryCode
                        )
                    )

                    name = "TV Channel"
                }
            }
        }

        return result.distinctBy { it.url }
    }

    // ترجمه با Gemini

    private fun translate(
        backend: String,
        text: String,
        key: String
    ): String {

        if (key.isBlank()) {
            throw Exception("ابتدا کلید Gemini را وارد کنید.")
        }

        val connection = URL(
            "${backend.trimEnd('/')}/translate"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 60000

        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        try {
            val body = JSONObject()
                .put("text", text)
                .put("provider", "gemini")
                .put("api_key", key)

            connection.outputStream.use {
                it.write(
                    body.toString().toByteArray(Charsets.UTF_8)
                )
            }

            val code = connection.responseCode

            val stream =
                if (code in 200..299)
                    connection.inputStream
                else
                    connection.errorStream

            val result = stream?.bufferedReader()?.use {
                it.readText()
            } ?: ""

            if (code !in 200..299) {
                throw Exception("خطای سرور ترجمه: $result")
            }

            val json = JSONObject(result)

            if (!json.optBoolean("success", false)) {
                throw Exception(
                    json.optString("error", "خطای ترجمه")
                )
            }

            return json.optString("translated_text")

        } finally {
            connection.disconnect()
        }
    }

    // تولید صدای دوبله از سرور

    private fun generateSpeech(
        backend: String,
        text: String
    ): ByteArray {

        val connection = URL(
            "${backend.trimEnd('/')}/speech"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 120000

        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        try {
            val body = JSONObject()
                .put("text", text)

            connection.outputStream.use {
                it.write(
                    body.toString().toByteArray(Charsets.UTF_8)
                )
            }

            if (connection.responseCode !in 200..299) {
                val error = connection.errorStream
                    ?.bufferedReader()
                    ?.use { it.readText() }

                throw Exception(
                    error ?: "خطای تولید صدا"
                )
            }

            return connection.inputStream.use {
                it.readBytes()
            }

        } finally {
            connection.disconnect()
        }
    }

    // پخش صدای دوبله

    private fun playDub(
        audio: ByteArray,
        volume: Float
    ) {
        if (audio.isEmpty()) {
            throw Exception("فایل صوتی خالی دریافت شد.")
        }

        val file = java.io.File(
            cacheDir,
            "safa_voice.mp3"
        )

        file.writeBytes(audio)

        dubPlayer?.release()

        dubPlayer = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setVolume(volume, volume)

            setOnPreparedListener {
                it.start()
            }

            setOnErrorListener { _, _, _ ->
                true
            }

            prepareAsync()
        }
    }

    // پخش شبکه تلویزیونی

    private fun playChannel(
        url: String,
        volume: Float
    ): ExoPlayer {

        channelPlayer?.release()

        val player = ExoPlayer.Builder(this).build()

        player.volume = volume
        player.setMediaItem(
            MediaItem.fromUri(url)
        )

        player.prepare()
        player.playWhenReady = true

        player.addListener(
            object : Player.Listener {
                override fun onPlayerError(
                    error: androidx.media3.common.PlaybackException
                ) {
                    runOnUiThread {
                        android.widget.Toast.makeText(
                            this@MainActivity,
                            "خطای پخش: ${error.message}",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )

        channelPlayer = player

        return player
    }

    override fun onDestroy() {
        channelPlayer?.release()
        dubPlayer?.release()

        channelPlayer = null
        dubPlayer = null

        super.onDestroy()
    }
}
