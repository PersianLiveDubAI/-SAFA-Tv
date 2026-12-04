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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafaTV() }
    }
}

data class Channel(
    val name: String,
    val country: String,
    val language: String,
    val category: String,
    val access: String
)

val channelList = listOf(
    Channel("شبکه یک", "ایران", "فارسی", "عمومی", "آزاد"),
    Channel("شبکه سه", "ایران", "فارسی", "ورزش", "آزاد"),
    Channel("آی فیلم", "ایران", "فارسی", "فیلم و سریال", "آزاد"),
    Channel("شبکه خبر", "ایران", "فارسی", "خبر", "آزاد"),
    Channel("طلوع", "افغانستان", "فارسی", "عمومی", "آزاد"),
    Channel("آریانا", "افغانستان", "فارسی", "عمومی", "آزاد"),
    Channel("شمشاد", "افغانستان", "فارسی", "عمومی", "آزاد"),
    Channel("صدای آمریکا فارسی", "آمریکا", "فارسی", "خبر", "آزاد"),
    Channel("BBC Persian", "بریتانیا", "فارسی", "خبر", "آزاد"),
    Channel("ایران اینترنشنال", "بریتانیا", "فارسی", "خبر", "آزاد"),
    Channel("من و تو", "بریتانیا", "فارسی", "سرگرمی", "آزاد"),
    Channel("TRT", "ترکیه", "ترکی", "عمومی", "آزاد"),
    Channel("Al Jazeera", "قطر", "عربی", "خبر", "آزاد"),
    Channel("France 24", "فرانسه", "انگلیسی", "خبر", "آزاد"),
    Channel("DW", "آلمان", "چندزبانه", "خبر", "آزاد"),
    Channel("CNN", "آمریکا", "انگلیسی", "خبر", "آزاد"),
    Channel("NHK World", "ژاپن", "انگلیسی", "عمومی", "آزاد"),
    Channel("PTV", "پاکستان", "اردو", "عمومی", "آزاد"),
    Channel("Tajikistan TV", "تاجیکستان", "تاجیکی", "عمومی", "آزاد"),
    Channel("شبکه ورزشی نمونه", "جهانی", "چندزبانه", "ورزش", "کارتی")
)

val filters = listOf(
    "همه", "فارسی", "خبر", "ورزش",
    "فیلم و سریال", "سرگرمی", "آزاد", "کارتی", "۱۸+"
)

@Composable
fun SafaTV() {
    var search by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("همه") }
    var apiKey by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf<Channel?>(null) }
    var adultDialog by remember { mutableStateOf(false) }
    var adultUnlocked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val background = Color(0xFF061329)

    val visibleChannels = channelList.filter { channel ->
        val matchesSearch =
            channel.name.contains(search, ignoreCase = true) ||
            channel.country.contains(search, ignoreCase = true)

        val matchesFilter = when (selectedFilter) {
            "همه" -> true
            "فارسی" -> channel.language == "فارسی"
            "آزاد" -> channel.access == "آزاد"
            "کارتی" -> channel.access == "کارتی"
            else -> channel.category == selectedFilter
        }

        matchesSearch && matchesFilter
    }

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
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        "تلویزیون جهانی با دوبله فارسی هوشمند",
                        color = Color(0xFF8DD9FF)
                    )
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF15385F)
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                "هوش مصنوعی و دوبله فارسی",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(8.dp))

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("AI API Key") },
                                placeholder = { Text("کلید سرویس هوش مصنوعی") },
                                singleLine = true,
                                visualTransformation =
                                    PasswordVisualTransformation()
                            )

                            Text(
                                "کلید فعلاً فقط در حافظه موقت صفحه است و به سرویس متصل نشده.",
                                color = Color.LightGray,
                                fontSize = 11.sp
                            )

                            Spacer(Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    message =
                                        if (apiKey.isBlank()) {
                                            "ابتدا کلید AI را وارد کن."
                                        } else {
                                            "برای فعال شدن دوبله زنده، اتصال امن به سرویس تشخیص گفتار، ترجمه و تولید صدای فارسی لازم است."
                                        }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("آماده‌سازی دوبله زنده فارسی")
                            }
                        }
                    }
                }

                item {
                    Text(
                        "جستجوی شبکه‌ها",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("نام شبکه یا کشور...") },
                        singleLine = true
                    )
                }

                item {
                    Text(
                        "دسته‌بندی شبکه‌ها",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )

                    Column {
                        filters.chunked(3).forEach { group ->
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(5.dp)
                            ) {
                                group.forEach { filter ->
                                    FilterChip(
                                        selected = selectedFilter == filter,
                                        onClick = {
                                            if (filter == "۱۸+") {
                                                adultDialog = true
                                            } else {
                                                selectedFilter = filter
                                            }
                                        },
                                        label = { Text(filter) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF15385F)
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                "اشتراک SAFA TV",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "اشتراک و پرداخت در این نسخه غیرفعال است.",
                                color = Color(0xFF9EDBFF)
                            )
                        }
                    }
                }

                item {
                    Text(
                        "شبکه‌های جهان (${visibleChannels.size})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }

                if (visibleChannels.isEmpty()) {
                    item {
                        Text(
                            "شبکه‌ای با این مشخصات پیدا نشد.",
                            color = Color.White
                        )
                    }
                }

                items(visibleChannels) { channel ->
                    Card(
                        onClick = { selectedChannel = channel },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF15385F)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    channel.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${channel.country} • ${channel.language}",
                                    color = Color(0xFF9EDBFF),
                                    fontSize = 12.sp
                                )
                                Text(
                                    "${channel.category} • ${channel.access}",
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                            }

                            Text(
                                "مشاهده",
                                color = Color(0xFF75D2FF)
                            )
                        }
                    }
                }

                item {
                    Text(
                        "SAFA TV • نسخه آزمایشی",
                        color = Color.LightGray,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        fontSize = 12.sp
                    )
                }
            }

            selectedChannel?.let { channel ->
                AlertDialog(
                    onDismissRequest = {
                        selectedChannel = null
                    },
                    title = {
                        Text(channel.name)
                    },
                    text = {
                        Text(
                            "کشور: ${channel.country}\n" +
                            "زبان: ${channel.language}\n" +
                            "نوع دسترسی: ${channel.access}\n\n" +
                            "هنوز آدرس پخش زنده این شبکه ثبت نشده است."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                message =
                                    "برای پخش زنده باید آدرس قانونی و معتبر این شبکه اضافه شود."
                                selectedChannel = null
                            }
                        ) {
                            Text("بررسی پخش")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { selectedChannel = null }
                        ) {
                            Text("بستن")
                        }
                    }
                )
            }

            if (adultDialog) {
                AlertDialog(
                    onDismissRequest = {
                        adultDialog = false
                    },
                    title = { Text("بخش مخصوص بزرگسالان") },
                    text = {
                        Text(
                            "این بخش فقط برای افراد بزرگسال و مطابق قوانین محل استفاده است. محتوای واقعی هنوز به این نسخه اضافه نشده است."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                adultUnlocked = true
                                adultDialog = false
                                selectedFilter = "۱۸+"
                                message =
                                    "بخش بزرگسالان هنوز فهرست محتوای متصل ندارد."
                            }
                        ) {
                            Text("تأیید سن")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { adultDialog = false }
                        ) {
                            Text("بازگشت")
                        }
                    }
                )
            }

            message?.let { text ->
                AlertDialog(
                    onDismissRequest = { message = null },
                    title = { Text("SAFA TV") },
                    text = { Text(text) },
                    confirmButton = {
                        TextButton(onClick = { message = null }) {
                            Text("باشه")
                        }
                    }
                )
            }
        }
    }
}
