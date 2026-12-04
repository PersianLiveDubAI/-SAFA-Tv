package com.safatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.platform.LocalContext
import com.squareup.okhttp3.OkHttpClient
import com.squareup.okhttp3.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Channel(
    val name: String,
    val country: String,
    val language: String,
    val category: String,
    val url: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafaTV() }
    }
}

@Composable
fun SafaTV() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var search by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var originalText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf<Channel?>(null) }
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    val background = Color(0xFF061329)

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF55C8FF),
            background = background,
            surface = Color(0xFF112B4D)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = background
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                item {
                    Text(
                        "SAFA TV",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )

                    Text(
                        "GLOBAL AI • نسخه 0.5",
                        color = Color(0xFF8DD9FF)
                    )
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF15385F)
                        )
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "تنظیمات هوش مصنوعی",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("AI API Key") },
                                visualTransformation =
                                    PasswordVisualTransformation(),
                                singleLine = true
                            )

                            Text(
                                "کلید در این نسخه فقط در حافظه صفحه نگهداری می‌شود.",
                                color = Color.LightGray,
                                fontSize = 11.sp
                            )

                            OutlinedTextField(
                                value = originalText,
                                onValueChange = { originalText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("متن برای ترجمه فارسی") }
                            )

                            Button(
                                onClick = {
                                    if (originalText.isBlank()) {
                                        message = "ابتدا متن را وارد کن."
                                    } else if (apiKey.isBlank()) {
                                        message = "ابتدا API Key را وارد کن."
                                    } else {
                                        message =
                                            "اتصال موتور ترجمه و دوبله هنوز نیازمند تنظیم سرویس AI است."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ترجمه و دوبله فارسی")
                            }

                            if (translatedText.isNotEmpty()) {
                                Text(
                                    translatedText,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            loading = true

                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        val client = OkHttpClient()

                                        val request = Request.Builder()
                                            .url(
                                                "https://iptv-org.github.io/iptv/index.m3u"
                                            )
                                            .build()

                                        client.newCall(request)
                                            .execute()
                                            .use { it.body?.string().orEmpty() }
                                    }

                                    val list = mutableListOf<Channel>()
                                    var name = "شبکه تلویزیونی"
                                    var url = ""

                                    result.lines().forEach { line ->
                                        when {
                                            line.startsWith("#EXTINF") -> {
                                                name = line.substringAfterLast(",")
                                            }

                                            line.startsWith("http") -> {
                                                url = line

                                                list.add(
                                                    Channel(
                                                        name = name,
                                                        country = "جهانی",
                                                        language = "نامشخص",
                                                        category = "عمومی",
                                                        url = url
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    channels = list
                                    message =
                                        "تعداد ${list.size} شبکه دریافت شد."

                                } catch (e: Exception) {
                                    message =
                                        "خطا در دریافت فهرست شبکه‌ها: ${e.message}"
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (loading) "در حال دریافت شبکه‌ها..."
                            else "دریافت شبکه‌های جهانی"
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("جستجوی شبکه") }
                    )
                }

                item {
                    Text(
                        "شبکه‌های جهانی (${channels.size})",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(
                    channels.filter {
                        it.name.contains(search, true)
                    }
                ) { channel ->

                    Card(
                        onClick = {
                            selectedChannel = channel

                            player.setMediaItem(
                                MediaItem.fromUri(channel.url)
                            )
                            player.prepare()
                            player.play()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF15385F)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    channel.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    channel.country,
                                    color = Color(0xFF9EDBFF)
                                )
                            }

                            Text(
                                "پخش",
                                color = Color(0xFF75D2FF)
                            )
                        }
                    }
                }

                item {
                    Text(
                        "SAFA TV • GLOBAL AI",
                        color = Color.LightGray,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            selectedChannel?.let { channel ->
                AlertDialog(
                    onDismissRequest = {
                        selectedChannel = null
                        player.pause()
                    },
                    title = { Text(channel.name) },
                    text = {
                        Column {
                            Text("پخش زنده شبکه")

                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        this.player = player
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                player.play()
                            }
                        ) {
                            Text("ادامه پخش")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                player.pause()
                                selectedChannel = null
                            }
                        ) {
                            Text("بستن")
                        }
                    }
                )
            }

            if (message.isNotEmpty()) {
                AlertDialog(
                    onDismissRequest = { message = "" },
                    title = { Text("SAFA TV") },
                    text = { Text(message) },
                    confirmButton = {
                        TextButton(
                            onClick = { message = "" }
                        ) {
                            Text("باشه")
                        }
                    }
                )
            }
        }
    }
}
