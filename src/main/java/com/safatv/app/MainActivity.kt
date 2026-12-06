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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    private var channelPlayer: MediaPlayer? = null
    private var dubPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // تشخیص گوشی، تلویزیون و اندروید باکس
        val isAndroidTV =
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_LEANBACK
            ) ||
            packageManager.hasSystemFeature(
                PackageManager.FEATURE_TELEVISION
            ) ||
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
                mutableStateOf(prefs.getString("gemini_key", "") ?: "")
            }

            var backend by remember {
                mutableStateOf(prefs.getString("backend", BACKEND) ?: BACKEND)
            }

            var inputText by remember { mutableStateOf("") }
            var translatedText by remember { mutableStateOf("") }

            var channels by remember {
                mutableStateOf(listOf<TVChannel>())
            }

            var selectedChannel by remember {
                mutableStateOf<TVChannel?>(null)
            }

            var selectedCountry by remember {
                mutableStateOf(countries[0])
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
                channelPlayer?.setVolume(channelVolume, channelVolume)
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
                        listOf("شبکه‌ها", "هوش مصنوعی", "تنظیمات")
                            .forEachIndexed { index, title ->
                                Card(
                                    Modifier.weight(1f).clickable {
                                        tab = index
                                    },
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

                    Spacer(Modifier.height(12.dp))

                    when (tab) {

                        0 -> {
                            Text(
                                "شبکه‌های تلویزیونی جهان",
                                color = Crystal,
                                fontSize = 19.sp
                            )

                            Spacer(Modifier.height(8.dp))

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(countries) { country ->
                                    Card(
                                        Modifier
                                            .width(100.dp)
                                            .clickable {
                                                selectedCountry = country
                                                loading = true
                                                status = "در حال دریافت شبکه‌ها..."

                                                lifecycleScope.launch {
                                                    try {
                                                        val result = withContext(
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
                                                            e.message ?: "خطای دریافت"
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
                                            Text(country.flag, fontSize = 29.sp)
                                            Text(
                                                country.name,
                                                color = Crystal,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Card(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = Panel
                                )
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(
                                        "صدای شبکه: ${(channelVolume * 100).toInt()}٪",
                                        color = Crystal
                                    )
                                    Slider(
                                        value = channelVolume,
                                        onValueChange = { channelVolume = it }
                                    )

                                    Text(
                                        "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                                        color = Cyan
                                    )
                                    Slider(
                                        value = dubVolume,
                                        onValueChange = { dubVolume = it }
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${selectedCountry.flag} ${selectedCountry.name} | ${channels.size} شبکه",
                                    color = Cyan,
                                    fontSize = 12.sp
                                )

                                Row {
                                    TextButton(
                                        onClick = {
                                            channelLimit =
                                                (channelLimit - 20).coerceAtLeast(20)
                                        }
                                    ) { Text("−") }

                                    Text(
                                        "$channelLimit",
                                        color = White,
                                        modifier = Modifier.align(
                                            Alignment.CenterVertically
                                        )
                                    )

                                    TextButton(
                                        onClick = {
                                            channelLimit =
                                                (channelLimit + 20).coerceAtMost(500)
                                        }
                                    ) { Text("+") }
                                }
                            }

                            LazyColumn(
                                Modifier.weight(1f).fillMaxWidth()
                            ) {
                                items(channels.take(channelLimit)) { channel ->
                                    Card(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clickable {
                                                selectedChannel = channel
                                                playChannel(
                                                    channel.url,
                                                    channelVolume
                                                )
                                                status =
                                                    "در حال پخش ${channel.name}"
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
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Button(onClick = {
                                    channelPlayer?.pause()
                                    status = "پخش شبکه متوقف شد"
                                }) { Text("توقف شبکه") }

                                Button(onClick = {
                                    channelPlayer?.start()
                                }) { Text("ادامه") }

                                Button(onClick = {
                                    channelPlayer?.release()
                                    channelPlayer = null
                                    selectedChannel = null
                                    status = "پخش بسته شد"
                                }) { Text("بستن") }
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
                                    "بخش +۱۸ باز است. فقط محتوای مجاز و دارای محدودیت سنی قابل نمایش است.",
                                    color = Cyan,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        1 -> {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(Glass, RoundedCornerShape(18.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    "هوش مصنوعی و دوبله",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(12.dp))

                                Text("متن برای ترجمه فارسی:", color = White)

                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = White,
                                        fontSize = 16.sp
                                    )
                                )

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    enabled = !loading && inputText.isNotBlank(),
                                    onClick = {
                                        loading = true
                                        lifecycleScope.launch {
                                            try {
                                                translatedText = withContext(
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
                                                    e.message ?: "خطای ترجمه"
                                            }
                                            loading = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ترجمه با Gemini")
                                }

                                Spacer(Modifier.height(12.dp))

                                Text("متن ترجمه‌شده:", color = Crystal)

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
                                    "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                                    color = Cyan
                                )

                                Slider(
                                    value = dubVolume,
                                    onValueChange = { dubVolume = it }
                                )

                                Button(
                                    enabled = !loading &&
                                        translatedText.isNotBlank(),
                                    onClick = {
                                        loading = true
                                        lifecycleScope.launch {
                                            try {
                                                val audio = withContext(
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
                                                    e.message ?: "خطای تولید صدا"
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

                                if (loading) {
                                    CircularProgressIndicator(color = Cyan)
                                }

                                Text(status, color = Cyan)
                            }
                        }

                        2 -> {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(Glass, RoundedCornerShape(18.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    "تنظیمات SAFA TV",
                                    color = Crystal,
                                    fontSize = 22.sp
                                )

                                Spacer(Modifier.height(18.dp))

                                Text("کلید اختصاصی Gemini", color = White)

                                BasicTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    visualTransformation =
                                        PasswordVisualTransformation(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(14.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = White
                                    )
                                )

                                Spacer(Modifier.height(16.dp))

                                Text("آدرس سرور", color = White)

                                BasicTextField(
                                    value = backend,
                                    onValueChange = { backend = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(14.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = White
                                    )
                                )

                                Spacer(Modifier.height(16.dp))

                                Text(
                                    "صدای شبکه: ${(channelVolume * 100).toInt()}٪",
                                    color = Crystal
                                )
                                Slider(
                                    value = channelVolume,
                                    onValueChange = { channelVolume = it }
                                )

                                Text(
                                    "صدای دوبله: ${(dubVolume * 100).toInt()}٪",
                                    color = Cyan
                                )
                                Slider(
                                    value = dubVolume,
                                    onValueChange = { dubVolume = it }
                                )

                                Button(
                                    onClick = {
                                        prefs.edit()
                                            .putString("gemini_key", apiKey)
                                            .putString("backend", backend)
                                            .apply()
                                        status = "تنظیمات ذخیره شدند"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("ذخیره تنظیمات")
                                }

                                Text(status, color = Cyan)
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
                        Text("بخش محدودیت سنی")
                    },
                    text = {
                        Column {
                            Text("برای ورود، تأیید کن که سن قانونی را داری.")
                            Spacer(Modifier.height(8.dp))
                            Text("رمز ورود:")
                            BasicTextField(
                                value = adultPassword,
                                onValueChange = { adultPassword = it },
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

    private fun loadChannels(
        backend: String,
        code: String
    ): List<TVChannel> {

        val type =
            if (code == "fas") "languages" else "countries"

        val connection = URL(
            "${backend.trimEnd('/')}/channels?type=$type&code=$code"
        ).openConnection() as HttpURLConnection

        connection.connectTimeout = 20000
        connection.readTimeout = 30000

        try {
            val responseCode = connection.responseCode

            if (responseCode !in 200..299) {
                throw Exception("خطای دریافت شبکه: $responseCode")
            }

            val content = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            val result = mutableListOf<TVChannel>()
            var name = "TV Channel"

            content.lines().forEach { rawLine ->
                val line = rawLine.trim()

                when {
                    line.startsWith("#EXTINF") -> {
                        name = line.substringAfterLast(",")
                            .trim()
                            .ifBlank { "TV Channel" }
                    }

                    line.startsWith("http://") ||
                    line.startsWith("https://") -> {
                        result.add(
                            TVChannel(
                                name = name,
                                url = line,
                                country = code
                            )
                        )
                        name = "TV Channel"
                    }
                }
            }

            return result
        } finally {
            connection.disconnect()
        }
    }

    private fun translate(
        backend: String,
        text: String,
        key: String
    ): String {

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

            val result = stream.bufferedReader().use {
                it.readText()
            }

            if (code !in 200..299) {
                throw Exception(result)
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
            val body = JSONObject().put("text", text)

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

    private fun playDub(
        audio: ByteArray,
        volume: Float
    ) {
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

    private fun playChannel(
        url: String,
        volume: Float
    ) {
        channelPlayer?.release()

        channelPlayer = MediaPlayer().apply {
            setDataSource(url)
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

    override fun onDestroy() {
        channelPlayer?.release()
        dubPlayer?.release()
        channelPlayer = null
        dubPlayer = null
        super.onDestroy()
    }
}
