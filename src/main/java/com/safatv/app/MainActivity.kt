package com.safatv.app

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.MediaPlayer
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val DEFAULT_BACKEND =
    "https://safa-tv.reza1400sho1400.workers.dev"

private const val ADULT_PIN = "1800"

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
    Country("اسرائیل", "il", "🇮🇱"),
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

        val isTV =
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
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

            var adultChannels by remember {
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
            var fullscreen by remember { mutableStateOf(false) }

            var status by remember {
                mutableStateOf("به SAFA TV خوش آمدید")
            }

            var showAdultDialog by remember {
                mutableStateOf(false)
            }

            var adultUnlocked by remember {
                mutableStateOf(false)
            }

            var adultPassword by remember {
                mutableStateOf("")
            }

            var normalM3uInput by remember {
                mutableStateOf("")
            }

            var adultM3uInput by remember {
                mutableStateOf("")
            }

            var normalM3uUrls by remember {
                mutableStateOf(
                    readSavedList(prefs, "m3u_urls")
                )
            }

            var adultM3uUrls by remember {
                mutableStateOf(
                    readSavedList(prefs, "adult_m3u_urls")
                )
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

                // حالت تمام صفحه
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
                                    setShowBuffering(
                                        PlayerView.SHOW_BUFFERING_WHEN_PLAYING
                                    )
                                }
                            },
                            update = {
                                it.player = playerInstance
                            }
                        )

                        Button(
                            onClick = {
                                fullscreen = false
                                setImmersiveMode(false)
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                        ) {
                            Text("خروج از تمام صفحه")
                        }
                    }

                } else {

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

                            Text(
                                "◆ LIVE",
                                color = Cyan
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // منوی اصلی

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

                            // ---------------- شبکه‌ها ----------------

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

                                // پنجره پخش

                                Card(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(210.dp),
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
                                            update = {
                                                it.player = playerInstance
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
                                                    fontSize = 25.sp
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

                                Spacer(Modifier.height(6.dp))

                                Text(
                                    selectedChannel?.name
                                        ?: "شبکه‌ای انتخاب نشده است",
                                    color = Crystal,
                                    fontSize = 13.sp
                                )

                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(6.dp)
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
                                            setImmersiveMode(true)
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

                                // فهرست کانال‌ها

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
                                                        val player =
                                                            playChannel(
                                                                channel.url,
                                                                channelVolume
                                                            )

                                                        playerInstance = player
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

                                // بخش بزرگسالان

                                OutlinedButton(
                                    onClick = {
                                        if (adultUnlocked) {
                                            adultUnlocked = false
                                            adultChannels = emptyList()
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
                                        "فهرست‌های +۱۸ مجاز",
                                        color = Cyan
                                    )

                                    adultM3uUrls.forEach { address ->

                                        TextButton(
                                            onClick = {
                                                loading = true

                                                lifecycleScope.launch {
                                                    try {
                                                        adultChannels =
                                                            withContext(
                                                                Dispatchers.IO
                                                            ) {
                                                                loadCustomM3U(
                                                                    address
                                                                )
                                                            }

                                                        status =
                                                            "${adultChannels.size} شبکه دریافت شد"

                                                    } catch (e: Exception) {
                                                        status =
                                                            e.message ?: "خطا"
                                                    }

                                                    loading = false
                                                }
                                            }
                                        ) {
                                            Text(
                                                "بازکردن فهرست +۱۸",
                                                color = Crystal
                                            )
                                        }
                                    }

                                    LazyColumn(
                                        Modifier.heightIn(max = 180.dp)
                                    ) {
                                        items(adultChannels) { channel ->
