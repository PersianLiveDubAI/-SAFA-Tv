package com.safatv.app

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class TVChannel(val name: String, val url: String, val country: String)
data class Country(val name: String, val code: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme = darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF55C8FF), background = androidx.compose.ui.graphics.Color(0xFF071A2C), surface = androidx.compose.ui.graphics.Color(0xFF102B43))) { SafaScreen() } } }
}

private val countries = listOf(
    Country("همه شبکه‌های فارسی", "fas"), Country("ایران", "ir"), Country("افغانستان", "af"), Country("تاجیکستان", "tj"),
    Country("آمریکا", "us"), Country("اسپانیا", "es"), Country("ژاپن", "jp"), Country("چین", "cn"), Country("مالزی", "my"), Country("هند", "in"),
    Country("آلمان", "de"), Country("انگلستان", "gb"), Country("فرانسه", "fr"), Country("ترکیه", "tr"), Country("عراق", "iq"), Country("امارات", "ae"),
    Country("کانادا", "ca"), Country("استرالیا", "au"), Country("ایتالیا", "it"), Country("روسیه", "ru"), Country("کره جنوبی", "kr"), Country("پاکستان", "pk")
)

@Composable
fun SafaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf(emptyList<TVChannel>()) }
    var filtered by remember { mutableStateOf(emptyList<TVChannel>()) }
    var selectedCountry by remember { mutableStateOf(countries.first()) }
    var selected by remember { mutableStateOf<TVChannel?>(null) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("برای دریافت شبکه‌ها یک کشور را انتخاب کنید") }
    var busy by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showM3u by remember { mutableStateOf(false) }
    var aiKey by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiResponse by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var m3uUrl by remember { mutableStateOf("") }
    var spokenText by remember { mutableStateOf("") }
    val exoPlayer = remember { ExoPlayer.Builder(ctx).build() }
    val tts = remember { TextToSpeech(ctx) { if (it == TextToSpeech.SUCCESS) ttsLanguage = true } }
    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release(); tts.shutdown() } }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!words.isNullOrEmpty()) { spokenText = words[0]; status = "گفتار به متن: ${words[0]}"; tts.language = Locale("fa", "IR") }
    }
    fun speak() { if (spokenText.isNotBlank()) { tts.language = Locale("fa", "IR"); tts.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "safa-tts") } }
    suspend fun load(url: String, country: String) {
        busy = true; status = "در حال دریافت فهرست شبکه‌ها…"
        try {
            val loaded = withContext(Dispatchers.IO) {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 25000; c.setRequestProperty("User-Agent", "SAFA-TV/1.0")
                try { parseM3u(c.inputStream.bufferedReader().use { it.readText() }, country) } finally { c.disconnect() }
            }
            channels = (channels.filterNot { it.country == country } + loaded).distinctBy { it.url }
            filtered = loaded; status = if (loaded.isEmpty()) "در این فهرست شبکه‌ای پیدا نشد." else "${loaded.size} شبکه دریافت شد. لینک‌ها ممکن است بسته به کشور یا مالک شبکه تغییر کنند."
        } catch (_: Exception) { status = "دریافت ناموفق بود؛ اینترنت یا فهرست را بررسی کنید." } finally { busy = false }
    }
    LaunchedEffect(Unit) {
        aiKey = readGeminiKey(ctx)
        load("https://iptv-org.github.io/iptv/languages/fas.m3u", "fas")
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("SAFA TV", style = MaterialTheme.typography.headlineLarge); Text("تلویزیون زنده • Crystal Blue") }
            Row { Button(onClick = { aiKey = readGeminiKey(ctx); showAi = true }) { Text("دستیار Gemini") }; Spacer(Modifier.width(8.dp)); Button(onClick = { showM3u = true }) { Text("افزودن M3U") } }
        }
        Spacer(Modifier.height(8.dp))
        AndroidView(Modifier.fillMaxWidth().height(220.dp), factory = { PlayerView(it).apply { player = exoPlayer; useController = true; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT } }, update = { it.player = exoPlayer })
        Text(status, Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(query, { query = it; filtered = channels.filter { ch -> ch.name.contains(it, true) } }, Modifier.weight(1f), label = { Text("جست‌وجوی شبکه") }, singleLine = true)
            Button(onClick = { scope.launch { load("https://iptv-org.github.io/iptv/${if (selectedCountry.code == "fas") "languages/fas" else "countries/${selectedCountry.code}"}.m3u", selectedCountry.code) } }, enabled = !busy) { Text("بارگذاری") }
        }
        Spacer(Modifier.height(6.dp))
        Text("کشورها و دسته‌ها", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(countries) { country -> FilterChip(selected = selectedCountry == country, onClick = { selectedCountry = country; query = ""; scope.launch { load("https://iptv-org.github.io/iptv/${if (country.code == "fas") "languages/fas" else "countries/${country.code}"}.m3u", country.code) } }, label = { Text(country.name) }) } }
        Text("شبکه‌ها (${filtered.size})", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f)) { items(filtered.filter { it.name.contains(query, true) }) { ch -> Card(Modifier.fillMaxWidth().padding(vertical = 3.dp), onClick = { selected = ch; exoPlayer.setMediaItem(MediaItem.fromUri(ch.url)); exoPlayer.prepare(); exoPlayer.play(); status = "در حال پخش: ${ch.name}" }) { Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(ch.name, Modifier.weight(1f)); Text("▶ پخش") } } } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { speechLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")) }) { Text("گفتار به متن") }
            Button(onClick = { speak() }, enabled = spokenText.isNotBlank()) { Text("خواندن متن") }
        }
    }
    if (showAi) AlertDialog(
        onDismissRequest = { showAi = false },
        title = { Text("دستیار هوش مصنوعی Gemini") },
        text = {
            Column {
                Text("کلید Google AI Studio را وارد و ذخیره کن. کلید فقط روی همین دستگاه نگهداری می‌شود.")
                OutlinedTextField(aiKey, { aiKey = it }, label = { Text("Gemini API Key") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        try {
                            val master = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                            EncryptedSharedPreferences.create(ctx, "safa_secure", master,
                                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
                                .edit().putString("ai_key", aiKey.trim()).apply()
                            status = "کلید Gemini ذخیره شد."
                        } catch (_: Exception) { status = "ذخیره امن کلید ناموفق بود." }
                    }) { Text("ذخیره کلید") }
                    TextButton(onClick = {
                        aiKey = ""
                        try {
                            val master = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                            EncryptedSharedPreferences.create(ctx, "safa_secure", master,
                                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
                                .edit().remove("ai_key").apply()
                            status = "کلید حذف شد."
                        } catch (_: Exception) { status = "حذف کلید ناموفق بود." }
                    }) { Text("حذف کلید") }
                }
                OutlinedTextField(
                    value = aiPrompt, onValueChange = { aiPrompt = it },
                    label = { Text("پیام یا متن برای ترجمه و کمک Gemini") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp),
                    minLines = 3
                )
                Button(
                    onClick = {
                        scope.launch {
                            aiBusy = true; aiResponse = "در حال ارتباط با Gemini…"
                            try {
                                val key = aiKey.trim().ifBlank { readGeminiKey(ctx) }
                                if (key.isBlank()) throw IllegalStateException("ابتدا API Key جمنای را وارد و ذخیره کن.")
                                aiResponse = withContext(Dispatchers.IO) { geminiGenerateContent(key, aiPrompt) }
                            } catch (e: Exception) {
                                aiResponse = "خطا: ${e.message ?: "ارتباط با Gemini برقرار نشد"}"
                            } finally { aiBusy = false }
                        }
                    }, enabled = !aiBusy && aiPrompt.isNotBlank()
                ) { Text(if (aiBusy) "در حال پردازش…" else "ارسال به Gemini") }
                if (aiResponse.isNotBlank()) Text(aiResponse, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { showAi = false }) { Text("بستن") } }
    )
    if (showM3u) AlertDialog(onDismissRequest = { showM3u = false }, title = { Text("افزودن فهرست IPTV") }, text = { OutlinedTextField(m3uUrl, { m3uUrl = it }, label = { Text("آدرس فایل M3U") }) }, confirmButton = { TextButton(onClick = { val url = m3uUrl.trim(); showM3u = false; if (url.startsWith("https://")) scope.launch { selectedCountry = Country("فهرست شخصی", "custom"); load(url, "custom") } else status = "فقط نشانی HTTPS معتبر وارد کنید." }) { Text("بارگذاری") } }, dismissButton = { TextButton(onClick = { showM3u = false }) { Text("انصراف") } })
}

private fun parseM3u(text: String, country: String): List<TVChannel> {
    val out = mutableListOf<TVChannel>(); var name = "شبکه بدون نام"
    text.lineSequence().forEach { raw -> val line = raw.trim(); if (line.startsWith("#EXTINF", true)) name = line.substringAfterLast(',').trim().ifBlank { "شبکه بدون نام" } else if (line.startsWith("https://") || line.startsWith("http://")) { out.add(TVChannel(name, line, country)); name = "شبکه بدون نام" } }
    return out.distinctBy { it.url }
}

private var ttsLanguage = false


private fun readGeminiKey(context: android.content.Context): String {
    return try {
        val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(context, "safa_secure", master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            .getString("ai_key", "") ?: ""
    } catch (_: Exception) { "" }
}

private fun geminiGenerateContent(apiKey: String, prompt: String): String {
    val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent")
    val connection = endpoint.openConnection() as HttpURLConnection
    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 60000
    connection.doOutput = true
    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
    connection.setRequestProperty("x-goog-api-key", apiKey)
    try {
        val body = JSONObject().put("contents", JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        )).toString()
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val message = try { JSONObject(responseText).getJSONObject("error").optString("message", "HTTP $code") } catch (_: Exception) { "HTTP $code" }
            throw IllegalStateException(message)
        }
        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates") ?: throw IllegalStateException("پاسخی از Gemini دریافت نشد.")
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("متن پاسخ Gemini خالی است.")
        return (0 until parts.length()).mapNotNull { i -> parts.optJSONObject(i)?.optString("text") }
            .filter { it.isNotBlank() }.joinToString("\n").ifBlank { "پاسخ متنی دریافت نشد." }
    } finally { connection.disconnect() }
}
