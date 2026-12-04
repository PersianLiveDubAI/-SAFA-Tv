package com.safatv.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Channel(
    val name: String,
    val country: String,
    val language: String,
    val category: String,
    val url: String
)

private val httpClient = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafaTV()
        }
    }
}

private fun securePrefs(context: Context): SharedPreferences {
    val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    return EncryptedSharedPreferences.create(
        context,
        "safa_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}

private fun readAttribute(line: String, key: String): String {
    val pattern = "(?:^|\\s)${Regex.escape(key)}=\"([^\"]*)\""
    return Regex(pattern).find(line)?.groupValues?.getOrNull(1).orEmpty()
}

private fun parsePlaylist(content: String): List<Channel> {
    val result = mutableListOf<Channel>()

    var name = ""
    var country = ""
    var language = ""
    var category = ""

    content.lineSequence().forEach { raw ->
        val line = raw.trim()

        when {
            line.startsWith("#EXTINF", true) -> {
                name = line.substringAfter(",", "شبکه تلویزیونی").trim()
                country = readAttribute(line, "tvg-country")
                language = readAttribute(line, "tvg-language")
                category = readAttribute(line, "group-title")
            }

            line.startsWith("https://") || line.startsWith("http://") -> {
                result.add(
                    Channel(
                        name = name.ifBlank { "شبکه تلویزیونی" },
                        country = country.ifBlank { "نامشخص" },
                        language = language.ifBlank { "نامشخص" },
                        category = category.ifBlank { "عمومی" },
                        url = line
                    )
                )

                name = ""
                country = ""
                language = ""
                category = ""
            }
        }
    }

    return result.distinctBy { it.url }
}

private fun extractTranslation(responseText: String): String {
    val parsed = JSONTokener(responseText).nextValue()

    if (parsed is String) return parsed

    if (parsed is JSONObject) {
        val keys = listOf(
            "translation",
            "translated_text",
            "translatedText",
            "result",
            "text",
            "output"
        )

        for (key in keys) {
            val value = parsed.optString(key)
            if (value.isNotBlank() && value != "null") {
                return value
            }
        }

        val detail = parsed.optString("detail")
        if (detail.isNotBlank()) return detail
    }

    return responseText
}

@Composable
fun SafaTV() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { securePrefs(context) }

    var provider by remember {
        mutableStateOf(
            prefs.getString("ai_provider", "gemini") ?: "gemini"
        )
    }

    var apiKey by remember {
        mutableStateOf(
            prefs.getString("ai_key_$provider", "") ?: ""
        )
    }

    var showKey by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var originalText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf<Channel?>(null) }

    var loading by remember { mutableStateOf(false) }
    var translating by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    val background = Color(0xFF061329)
    val cardColor = Color(0xFF15385F)
    val cyan = Color(0xFF8DDFFF)

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF55C8FF),
            background = background,
            surface = cardColor
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF061329),
                                Color(0xFF123B70),
                                Color(0xFF061329)
                            )
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                item {
                    Text(
                        "SAFA TV",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )

                    Text(
                        "WORLD TELEVISION • AI",
                        color = cyan,
                        fontSize = 13.sp
                    )

                    Text(
                        "تلویزیون جهانی با ابزار ترجمه هوشمند",
                        color = Color.LightGray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                // تنظیمات هوش مصنوعی
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = cardColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "تنظیمات هوش مصنوعی",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "سرویس موردنظر را انتخاب کن:",
                                color = Color.LightGray
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = provider == "gemini",
                                    onClick = {
                                        provider = "gemini"
                                        prefs.edit()
                                            .putString("ai_provider", "gemini")
                                            .apply()
                                        apiKey = prefs.getString(
                                            "ai_key_gemini", ""
                                        ) ?: ""
                                    }
                                )
                                Text("Google Gemini", color = Color.White)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = provider == "openai",
                                    onClick = {
                                        provider = "openai"
                                        prefs.edit()
                                            .putString("ai_provider", "openai")
                                            .apply()
                                        apiKey = prefs.getString(
                                            "ai_key_openai", ""
                                        ) ?: ""
                                    }
                                )
                                Text("OpenAI", color = Color.White)
                            }

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = {
                                    Text("کلید API شخصی")
                                },
                                singleLine = true,
                                visualTransformation = if (showKey) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password
                                )
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = showKey,
                                    onCheckedChange = { showKey = it }
                                )
                                Text(
                                    "نمایش کلید",
                                    color = Color.White
                                )
                            }

                            Button(
                                onClick = {
                                    if (apiKey.isBlank()) {
                                        message = "ابتدا کلید API را وارد کن."
                                    } else {
                                        prefs.edit()
                                            .putString(
                                                "ai_key_$provider",
                                                apiKey.trim()
                                            )
                                            .putString(
                                                "ai_provider",
                                                provider
                                            )
                                            .apply()

                                        message = "کلید با موفقیت ذخیره شد."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ذخیره کلید")
                            }

                            OutlinedButton(
                                onClick = {
                                    prefs.edit()
                                        .remove("ai_key_$provider")
                                        .apply()

                                    apiKey = ""
                                    message = "کلید حذف شد."
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("حذف کلید ذخیره‌شده")
                            }

                            Text(
                                "کلید در حافظه رمزگذاری‌شده گوشی نگهداری می‌شود و هنگام ترجمه از طریق اتصال امن به سرور ارسال می‌شود.",
                                color = Color.LightGray,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // موتور ترجمه
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = cardColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "موتور ترجمه هوشمند فارسی",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "متن موردنظر را وارد کن تا با سرویس انتخابی ترجمه شود.",
                                color = Color.LightGray
                            )

                            OutlinedTextField(
                                value = originalText,
                                onValueChange = {
                                    originalText = it
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = {
                                    Text("متن اصلی")
                                },
                                minLines = 3
                            )

                            Button(
                                onClick = {
                                    val savedKey = prefs.getString(
                                        "ai_key_$provider", ""
                                    ).orEmpty()

                                    if (originalText.isBlank()) {
                                        message = "متن برای ترجمه وارد نشده است."
                                    } else if (savedKey.isBlank()) {
                                        message = "ابتدا کلید API را ذخیره کن."
                                    } else {
                                        translating = true
                                        translatedText = ""

                                        scope.launch {
                                            try {
                                                val result = withContext(
                                                    Dispatchers.IO
                                                ) {
                                                    val json = JSONObject().apply {
                                                        put("text", originalText)
                                                        put("provider", provider)
                                                        put("api_key", savedKey)
                                                    }

                                                    val body = json.toString()
                                                        .toRequestBody(
                                                            "application/json; charset=utf-8"
                                                                .toMediaType()
                                                        )

                                                    val request = Request.Builder()
                                                        .url(
                                                            "https://safa-tv-backend.vercel.app/translate"
                                                        )
                                                        .post(body)
                                                        .build()

                                                    httpClient.newCall(request)
                                                        .execute()
                                                        .use { response ->
                                                            val responseText =
                                                                response.body
                                                                    ?.string()
                                                                    .orEmpty()

                                                            if (!response.isSuccessful) {
                                                                throw IOException(
                                                                    "خطای سرور ${response.code}: $responseText"
                                                                )
                                                            }

                                                            extractTranslation(
                                                                responseText
                                                            )
                                                        }
                                                }

                                                translatedText = result
                                                message = "ترجمه دریافت شد."

                                            } catch (e: Exception) {
                                                message =
                                                    "ترجمه ناموفق بود: ${e.message}"
                                            } finally {
                                                translating = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !translating
                            ) {
                                Text(
                                    if (translating) {
                                        "در حال ترجمه..."
                                    } else {
                                        "شروع ترجمه فارسی"
                                    }
                                )
                            }

                            if (translatedText.isNotBlank()) {
                                HorizontalDivider(color = Color.Gray)

                                Text(
                                    "نتیجه ترجمه:",
                                    color = cyan,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    translatedText,
                                    color = Color.White,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }

                // دریافت فهرست شبکه‌ها
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = cardColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "شبکه‌های تلویزیونی جهان",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "فهرست عمومی کانال‌های آنلاین را دریافت کن.",
                                color = Color.LightGray
                            )

                            Button(
                                onClick = {
                                    loading = true

                                    scope.launch {
                                        try {
                                            val playlist = withContext(
                                                Dispatchers.IO
                                            ) {
                                                val request = Request.Builder()
                                                    .url(
                                                        "https://iptv-org.github.io/iptv/index.m3u"
                                                    )
                                                    .build()

                                                httpClient.newCall(request)
                                                    .execute()
                                                    .use { response ->
                                                        if (!response.isSuccessful) {
                                                            throw IOException(
                                                                "خطای دریافت فهرست: ${response.code}"
                                                            )
                                                        }

                                                        response.body
                                                            ?.string()
                                                            .orEmpty()
                                                    }
                                            }

                                            channels = parsePlaylist(playlist)

                                            message =
                                                "${channels.size} کانال از فهرست عمومی دریافت شد."

                                        } catch (e: Exception) {
                                            message =
                                                "دریافت شبکه‌ها ناموفق بود: ${e.message}"
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !loading
                            ) {
                                Text(
                                    if (loading) {
                                        "در حال دریافت فهرست..."
                                    } else {
                                        "دریافت شبکه‌های جهانی"
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("جستجوی شبکه، کشور یا زبان")
                        },
                        singleLine = true
                    )
                }

                item {
                    Text(
                        "فهرست کانال‌ها: ${channels.size}",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val filteredChannels = channels.filter {
                    it.name.contains(search, true) ||
                    it.country.contains(search, true) ||
                    it.language.contains(search, true) ||
                    it.category.contains(search, true)
                }

                items(
                    filteredChannels,
                    key = { it.url }
                ) { channel ->

                    Card(
                        onClick = {
                            selectedChannel = channel

                            exoPlayer.setMediaItem(
                                MediaItem.fromUri(channel.url)
                            )
                            exoPlayer.prepare()
                            exoPlayer.play()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = cardColor
                        )
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                channel.name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "کشور: ${channel.country}",
                                color = cyan,
                                fontSize = 12.sp
                            )

                            Text(
                                "زبان: ${channel.language} | دسته: ${channel.category}",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )

                            Text(
                                "▶ پخش شبکه",
                                color = cyan
                            )
                        }
                    }
                }

                if (channels.isEmpty()) {
                    item {
                        Text(
                            "برای نمایش کانال‌ها، دکمه دریافت شبکه‌های جهانی را بزن.",
                            color = Color.LightGray
                        )
                    }
                }

                item {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "SAFA TV • GLOBAL AI",
                        color = Color.LightGray,
                        modifier = Modifier.fillMaxWidth(),
                        fontSize = 12.sp
                    )
                }
            }

            // پنجره پخش ویدئو
            selectedChannel?.let { channel ->
                AlertDialog(
                    onDismissRequest = {
                        exoPlayer.pause()
                        selectedChannel = null
                    },
                    title = {
                        Text(channel.name)
                    },
                    text = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "${channel.country} • ${channel.language}"
                            )

                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                exoPlayer.play()
                            }
                        ) {
                            Text("ادامه پخش")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                exoPlayer.pause()
                                selectedChannel = null
                            }
                        ) {
                            Text("بستن")
                        }
                    }
                )
            }

            if (message.isNotBlank()) {
                AlertDialog(
                    onDismissRequest = {
                        message = ""
                    },
                    title = {
                        Text("SAFA TV")
                    },
                    text = {
                        Text(message)
                    },
                    confirmButton
