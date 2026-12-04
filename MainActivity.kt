package com.safatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class TVChannel(
    val name: String,
    val url: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                SafaTVScreen()
            }
        }
    }
}

@Composable
fun SafaTVScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<TVChannel>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf<TVChannel?>(null) }
    var searchText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("در حال آماده‌سازی...") }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                message = "پخش این شبکه ممکن نیست؛ شبکه دیگری را امتحان کن."
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) {
                    message = "در حال اتصال به شبکه..."
                } else if (playbackState == Player.STATE_READY) {
                    message = "در حال پخش: ${selectedChannel?.name ?: ""}"
                }
            }
        }

        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    fun playChannel(channel: TVChannel) {
        selectedChannel = channel
        message = "در حال اتصال به ${channel.name}..."

        player.stop()
        player.setMediaItem(MediaItem.fromUri(channel.url))
        player.prepare()
        player.playWhenReady = true
    }

    suspend fun loadChannels() {
        loading = true
        message = "در حال دریافت فهرست شبکه‌ها..."

        try {
            val result = withContext(Dispatchers.IO) {
                val connection = URL(
                    "https://iptv-org.github.io/iptv/languages/fas.m3u"
                ).openConnection() as HttpURLConnection

                connection.connectTimeout = 20000
                connection.readTimeout = 30000
                connection.requestMethod = "GET"
                connection.setRequestProperty(
                    "User-Agent",
                    "SAFA-TV-Android"
                )

                try {
                    val text = connection.inputStream
                        .bufferedReader()
                        .use { it.readText() }

                    parseM3U(text)
                } finally {
                    connection.disconnect()
                }
            }

            channels = result
            message = if (result.isEmpty()) {
                "شبکه‌ای در فهرست پیدا نشد."
            } else {
                "${result.size} شبکه دریافت شد."
            }
        } catch (e: Exception) {
            message = "دریافت شبکه‌ها ناموفق بود. اتصال اینترنت را بررسی کن."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadChannels()
    }

    val filteredChannels = channels.filter {
        it.name.contains(searchText, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text(
            text = "SAFA TV",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "تلویزیون زنده فارسی",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = {
                it.player = player
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("جست‌وجوی شبکه") },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                scope.launch {
                    loadChannels()
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (loading) "در حال دریافت..." else "به‌روزرسانی شبکه‌ها")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "فهرست شبکه‌ها (${filteredChannels.size})",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredChannels.isEmpty() && !loading) {
            Text("شبکه‌ای پیدا نشد.")
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            items(filteredChannels) { channel ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    onClick = {
                        playChannel(channel)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = channel.name,
                            modifier = Modifier.weight(1f)
                        )

                        Text("▶ پخش")
                    }
                }
            }
        }
    }
}

fun parseM3U(content: String): List<TVChannel> {
    val result = mutableListOf<TVChannel>()
    var channelName = ""

    for (rawLine in content.lines()) {
        val line = rawLine.trim()

        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            channelName = line.substringAfterLast(",")
                .trim()
                .ifBlank { "شبکه بدون نام" }
        } else if (
            line.startsWith("http://") ||
            line.startsWith("https://")
        ) {
            if (channelName.isNotBlank()) {
                result.add(
                    TVChannel(
                        name = channelName,
                        url = line
                    )
                )
            }

            channelName = ""
        }
    }

    return result.distinctBy { it.url }
}
