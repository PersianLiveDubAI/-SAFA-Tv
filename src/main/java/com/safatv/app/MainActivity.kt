package com.safatv.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Base64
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

private const val ADULT_PIN = "1800"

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

        var normalM3uInput by remember { mutableStateOf("") }
        var adultM3uInput by remember { mutableStateOf("") }

        var normalM3uUrls by remember {
            mutableStateOf(readSavedList(prefs, "m3u_urls"))
        }

        var adultM3uUrls by remember {
            mutableStateOf(readSavedList(prefs, "adult_m3u_urls"))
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
                        update = { it.player = playerInstance }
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
                                        fullscreen = false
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
                                                        e.message ?: "خطای پخش"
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

                            OutlinedButton(
                                onClick = {
                                    if (adultUnlocked) {
                                        adultUnlocked = false
                                        adultChannels = emptyList()
                                        status = "بخش +۱۸ قفل شد"
                                    } else {
                                        adultPassword = ""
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
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment =
                                            Alignment.CenterVertically
                                    ) {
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

                                        TextButton(
                                            onClick = {
                                                adultM3uUrls =
                                                    adultM3uUrls - address
                                                saveList(
                                                    prefs,
                                                    "adult_m3u_urls",
                                                    adultM3uUrls
                                                )
                                            }
                                        ) {
                                            Text("حذف")
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = adultM3uInput,
                                    onValueChange = {
                                        adultM3uInput = it
                                    },
                                    label = {
                                        Text("آدرس فهرست M3U")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        val address =
                                            adultM3uInput.trim()
                                        if (address.startsWith("https://") &&
                                            address !in adultM3uUrls
                                        ) {
                                            adultM3uUrls =
                                                adultM3uUrls + address
                                            saveList(
                                                prefs,
                                                "adult_m3u_urls",
                                                adultM3uUrls
                                            )
                                            adultM3uInput = ""
                                        } else {
                                            status =
                                                "آدرس HTTPS معتبر وارد کنید"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("افزودن فهرست +۱۸")
                                }

                                LazyColumn(
                                    Modifier.heightIn(max = 180.dp)
                                ) {
                                    items(adultChannels) { channel ->
                                        ChannelRow(channel) {
                                            try {
                                                playerInstance =
                                                    playChannel(
                                                        channel.url,
                                                        channelVolume
                                                    )
                                                selectedChannel = channel
                                            } catch (e: Exception) {
                                                status =
                                                    e.message ?: "خطای پخش"
                                            }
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

                            Spacer(Modifier.height(10.dp))

                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                label = { Text("متن برای ترجمه و دوبله") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp),
                                minLines = 3
                            )

                            Spacer(Modifier.height(8.dp))

                            Button(
                                enabled = !loading &&
                                    inputText.isNotBlank() &&
                                    apiKey.isNotBlank(),
                                onClick = {
                                    loading = true
                                    status = "در حال ترجمه..."

                                    lifecycleScope.launch {
                                        try {
                                            translatedText =
                                                withContext(Dispatchers.IO) {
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
                                label = { Text("متن ترجمه‌شده") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp),
                                minLines = 3
                            )

                            Button(
                                enabled = !loading &&
                                    translatedText.isNotBlank() &&
                                    apiKey.isNotBlank(),
                                onClick = {
                                    loading = true
                                    status = "در حال ساخت صدای دوبله..."

                                    lifecycleScope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                generateSpeech(
                                                    backend,
                                                    translatedText,
                                                    apiKey
                                                )
                                            }
                                            status =
                                                "صدای دوبله آماده شد"
                                            playDub()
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

                            Button(
                                onClick = {
                                    dubPlayer?.pause()
                                    status = "صدای دوبله متوقف شد"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("توقف صدای دوبله")
                            }
                        }

                        2 -> {
                            Text(
                                "تنظیمات SAFA TV",
                                color = Crystal,
                                fontSize = 20.sp
                            )

                            Spacer(Modifier.height(8.dp))

                            OutlinedTextField(
                                value = backend,
                                onValueChange = { backend = it },
                                label = { Text("آدرس Backend") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = { Text("کلید Gemini API") },
                                visualTransformation =
                                    PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    prefs.edit()
                                        .putString("backend", backend.trim())
                                        .putString("gemini_key", apiKey.trim())
                                        .apply()
                                    status = "تنظیمات ذخیره شد"
                                    Toast.makeText(
                                        this@MainActivity,
                                        "تنظیمات ذخیره شد",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ذخیره تنظیمات")
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "صدای شبکه: ${(channelVolume * 100).toInt()}٪",
                                color = Crystal
                            )

                            Slider(
                                value = channelVolume,
                                onValueChange = {
                                    channelVolume = it
                                },
                                valueRange = 0f..1f
                            )

                            Text(
                                "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                                color = Crystal
                            )

                            Slider(
                                value = dubVolume,
                                onValueChange = {
                                    dubVolume = it
                                },
                                valueRange = 0f..1f
                            )

                            Divider(color = Cyan)

                            Text(
                                "فهرست‌های شخصی M3U",
                                color = Crystal
                            )

                            OutlinedTextField(
                                value = normalM3uInput,
                                onValueChange = {
                                    normalM3uInput = it
                                },
                                label = { Text("آدرس فهرست M3U") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    val address =
                                        normalM3uInput.trim()

                                    if (address.startsWith("https://") &&
                                        address !in normalM3uUrls
                                    ) {
                                        normalM3uUrls =
                                            normalM3uUrls + address
                                        saveList(
                                            prefs,
                                            "m3u_urls",
                                            normalM3uUrls
                                        )
                                        normalM3uInput = ""
                                        status = "فهرست اضافه شد"
                                    } else {
                                        status =
                                            "آدرس HTTPS معتبر وارد کنید"
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("افزودن فهرست")
                            }

                            normalM3uUrls.forEach { address ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    Text(
                                        address,
                                        color = White,
                                        modifier = Modifier.weight(1f),
                                        fontSize = 10.sp
                                    )

                                    TextButton(
                                        onClick = {
                                            loading = true
                                            lifecycleScope.launch {
                                                try {
                                                    channels =
                                                        withContext(
                                                            Dispatchers.IO
                                                        ) {
                                                            loadCustomM3U(
                                                                address
                                                            )
                                                        }
                                                    selectedChannel = null
                                                    status =
                                                        "${channels.size} شبکه دریافت شد"
                                                    tab = 0
                                                } catch (e: Exception) {
                                                    status =
                                                        e.message ?: "خطا"
                                                }
                                                loading = false
                                            }
                                        }
                                    ) {
                                        Text("بازکردن")
                                    }

                                    TextButton(
                                        onClick = {
                                            normalM3uUrls =
                                                normalM3uUrls - address
                                            saveList(
                                                prefs,
                                                "m3u_urls",
                                                normalM3uUrls
                                            )
                                        }
                                    ) {
                                        Text("حذف")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(5.dp))

                    Text(
                        status,
                        color = Cyan,
                        fontSize = 11.sp
                    )
                }
            }

            if (showAdultDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showAdultDialog = false
                    },
                    title = {
                        Text("ورود به بخش +۱۸")
                    },
                    text = {
                        OutlinedTextField(
                            value = adultPassword,
                            onValueChange = {
                                adultPassword = it
                            },
                            label = { Text("رمز عبور") },
                            visualTransformation =
                                PasswordVisualTransformation()
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (adultPassword == ADULT_PIN) {
                                    adultUnlocked = true
                                    status = "بخش +۱۸ باز شد"
                                } else {
                                    status = "رمز عبور اشتباه است"
                                }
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
}

private fun readSavedList(
    prefs: android.content.SharedPreferences,
    key: String
): List<String> {
    val raw = prefs.getString(key, "[]") ?: "[]"
    return try {
        val array = org.json.JSONArray(raw)
        (0 until array.length()).mapNotNull {
            array.optString(it).takeIf { value ->
                value.isNotBlank()
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveList(
    prefs: android.content.SharedPreferences,
    key: String,
    values: List<String>
) {
    val array = org.json.JSONArray()
    values.forEach { array.put(it) }
    prefs.edit().putString(key, array.toString()).apply()
}

private fun loadChannels(
    backend: String,
    code: String
): List<TVChannel> {
    val type = if (code == "fas") "languages" else "countries"
    val endpoint =
        "${backend.trimEnd('/')}/channels?type=$type&code=$code"
    return loadM3UFromUrl(endpoint, code)
}

private fun loadCustomM3U(
    address: String
): List<TVChannel> {
    if (!address.startsWith("https://")) {
        throw Exception("فقط آدرس HTTPS پشتیبانی می‌شود")
    }
    return loadM3UFromUrl(address, "شخصی")
}

private fun loadM3UFromUrl(
    address: String,
    country: String
): List<TVChannel> {
    val connection =
        URL(address).openConnection() as HttpURLConnection

    connection.requestMethod = "GET"
    connection.connectTimeout = 20000
    connection.readTimeout = 30000
    connection.setRequestProperty(
        "User-Agent",
        "SAFA-TV-Android"
    )

    try {
        val code = connection.responseCode
        if (code !in 200..299) {
            throw Exception("خطای سرور: HTTP $code")
        }

        val content = connection.inputStream
            .bufferedReader()
            .use { it.readText() }

        if (content.trimStart().startsWith("{")) {
            val error = try {
                JSONObject(content).optString(
                    "error",
                    "پاسخ نامعتبر سرور"
                )
            } catch (_: Exception) {
                "پاسخ نامعتبر سرور"
            }
            throw Exception(error)
        }

        return parseM3U(content, country)
    } finally {
        connection.disconnect()
    }
}

private fun parseM3U(
    content: String,
    country: String
): List<TVChannel> {
    val result = mutableListOf<TVChannel>()
    var currentName = "شبکه تلویزیونی"

    content.lineSequence().forEach { original ->
        val line = original.trim()

        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            val commaIndex = line.lastIndexOf(',')
            currentName =
                if (commaIndex >= 0 &&
                    commaIndex < line.length - 1
                ) {
                    line.substring(commaIndex + 1).trim()
                } else {
                    Regex("""tvg-name="([^"]+)"""")
                        .find(line)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?: "شبکه تلویزیونی"
                }
        } else if (
            line.startsWith("http://") ||
            line.startsWith("https://")
        ) {
            result.add(
                TVChannel(
                    name = currentName.ifBlank {
                        "شبکه تلویزیونی"
                    },
                    url = line,
                    country = country
                )
            )
            currentName = "شبکه تلویزیونی"
        }
    }

    return result.distinctBy { it.url }
}

private fun playChannel(
    address: String,
    volume: Float
): ExoPlayer {
    releaseChannelPlayer()

    val player = ExoPlayer.Builder(this).build()
    player.volume = volume
    player.setMediaItem(MediaItem.fromUri(address))
    player.prepare()
    player.playWhenReady = true

    channelPlayer = player
    return player
}

private fun releaseChannelPlayer() {
    channelPlayer?.release()
    channelPlayer = null
}

private fun setImmersiveMode(enabled: Boolean) {
    if (enabled) {
        window.decorView.systemUiVisibility =
            (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    } else {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_VISIBLE
    }
}

private fun translateText(
    backend: String,
    text: String,
    apiKey: String
): String {
    val url = URL("${backend.trimEnd('/')}/translate")
    val connection =
        url.openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 30000
    connection.readTimeout = 60000
    connection.doOutput = true
    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=utf-8"
    )

    val body = JSONObject().apply {
        put("text", text)
        put("provider", "gemini")
        put("api_key", apiKey)
    }

    try {
        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode
        val stream =
            if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val response = stream?.bufferedReader()
            ?.use { it.readText() }
            ?: ""

        if (responseCode !in 200..299) {
            throw Exception("خطای ترجمه: $responseCode $response")
        }

        val json = JSONObject(response)
        return json.optString(
            "translated_text",
            json.optString(
                "translation",
                json.optString("text", "")
            )
        ).ifBlank {
            throw Exception("متن ترجمه در پاسخ سرور وجود ندارد")
        }
    } finally {
        connection.disconnect()
    }
}

private fun generateSpeech(
    backend: String,
    text: String,
    apiKey: String
) {
    val url = URL("${backend.trimEnd('/')}/speech")
    val connection =
        url.openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 30000
    connection.readTimeout = 90000
    connection.doOutput = true
    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=utf-8"
    )

    val body = JSONObject().apply {
        put("text", text)
        put("api_key", apiKey)
        put("provider", "gemini")
    }

    try {
        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode
        val contentType =
            connection.contentType ?: "audio/mpeg"

        val stream =
            if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

        val bytes = stream?.use { it.readBytes() }
            ?: throw Exception("پاسخ صوتی خالی است")

        if (responseCode !in 200..299) {
            throw Exception(
                "خطای تولید صدا: ${
                    String(bytes, Charsets.UTF_8)
                }"
            )
        }

        val audioBytes =
            if (contentType.contains("application/json")) {
                val json = JSONObject(
                    String(bytes, Charsets.UTF_8)
                )
                val encoded = json.optString(
                    "audio",
                    json.optString("audio_base64", "")
                )
                if (encoded.isBlank()) {
                    throw Exception("داده صوتی در پاسخ سرور نیست")
                }
                Base64.decode(encoded, Base64.DEFAULT)
            } else {
                bytes
            }

        if (audioBytes.isEmpty()) {
            throw Exception("فایل صوتی خالی است")
        }

        File(cacheDir, "safa_voice.mp3").writeBytes(audioBytes)
    } finally {
        connection.disconnect()
    }
}

private fun playDub() {
    val audioFile = File(cacheDir, "safa_voice.mp3")
    if (!audioFile.exists()) {
        throw Exception("فایل صدای دوبله پیدا نشد")
    }

    dubPlayer?.release()
    dubPlayer = MediaPlayer().apply {
        setDataSource(audioFile.absolutePath)
        setOnPreparedListener {
            it.start()
        }
        setOnErrorListener { _, _, _ ->
            Toast.makeText(
                this@MainActivity,
                "فرمت صدای دریافتی قابل پخش نیست",
                Toast.LENGTH_LONG
            ).show()
            true
        }
        prepareAsync()
    }
}

override fun onDestroy() {
    releaseChannelPlayer()
    dubPlayer?.release()
    dubPlayer = null
    super.onDestroy()
}

}

@Composable
private fun ChannelRow(
channel: TVChannel,
onClick: () -> Unit
) {
Card(
Modifier
.fillMaxWidth()
.padding(vertical = 3.dp)
.clickable(onClick = onClick),
colors = CardDefaults.cardColors(
containerColor = Panel
)
) {
Row(
Modifier.padding(12.dp),
verticalAlignment = Alignment.CenterVertically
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
