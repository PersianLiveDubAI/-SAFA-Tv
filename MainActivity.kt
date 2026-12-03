package com.safatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafaTvApp()
        }
    }
}

data class Country(
    val name: String,
    val flag: String,
    val channels: List<String>
)

val countries = listOf(
    Country("افغانستان", "🇦🇫", listOf("شبکه ملی", "طلوع", "آریانا")),
    Country("ایران", "🇮🇷", listOf("شبکه یک", "شبکه سه", "آی‌فیلم")),
    Country("تاجیکستان", "🇹🇯", listOf("شبکه اول", "سینما")),
    Country("ازبکستان", "🇺🇿", listOf("شبکه ملی")),
    Country("پاکستان", "🇵🇰", listOf("PTV", "خبر")),
    Country("ترکیه", "🇹🇷", listOf("TRT", "خبر"))
)

val categories = listOf(
    "همه",
    "ورزش",
    "خبر",
    "فیلم و سریال",
    "موسیقی",
    "+18"
)

@Composable
fun SafaTvApp() {
    var selectedCountry by remember { mutableStateOf<Country?>(null) }
    var selectedCategory by remember { mutableStateOf("همه") }
    var showAdultDialog by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf("") }

    val navy = Color(0xFF07152F)
    val blue = Color(0xFF123D78)

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF62C5FF),
            background = navy,
            surface = Color(0xFF10294B)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = navy
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(navy, blue, navy)
                        )
                    )
                    .padding(16.dp)
            ) {
                Text(
                    text = "SAFA TV",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Text(
                    text = "تلویزیون زنده جهان",
                    color = Color(0xFF9EDBFF),
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(18.dp))

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF17385F)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "اتصال هوش مصنوعی",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("API Key") },
                            singleLine = true
                        )

                        Text(
                            text = "این قسمت فعلاً نمایشی است؛ کلید به سرویس متصل یا امن ذخیره نمی‌شود.",
                            color = Color.LightGray,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "دسته‌بندی شبکه‌ها",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column {
                    categories.chunked(3).forEach { group ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            group.forEach { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = {
                                        if (category == "+18") {
                                            showAdultDialog = true
                                        } else {
                                            selectedCategory = category
                                        }
                                    },
                                    label = { Text(category) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "کشورها",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(countries) { country ->
                        Card(
                            onClick = {
                                selectedCountry = country
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF17385F)
                            ),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = country.flag,
                                    fontSize = 34.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = country.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${country.channels.size} شبکه نمونه",
                                    color = Color(0xFF9EDBFF),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "SAFA TV • نسخه آزمایشی",
                    color = Color.LightGray,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            if (showAdultDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showAdultDialog = false
                    },
                    title = {
                        Text("محدودیت سنی")
                    },
                    text = {
                        Text("این بخش مخصوص بزرگسالان است. برای ادامه باید محدودیت سنی و قوانین محل زندگی رعایت شود.")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showAdultDialog = false
                            }
                        ) {
                            Text("متوجه شدم")
                        }
                    }
                )
            }

            selectedCountry?.let { country ->
                AlertDialog(
                    onDismissRequest = {
                        selectedCountry = null
                    },
                    title = {
                        Text("${country.flag} ${country.name}")
                    },
                    text = {
                        Column {
                            country.channels.forEach { channel ->
                                Text(
                                    text = "📺 $channel",
                                    color = Color.White,
                                    modifier = Modifier.padding(vertical = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "این‌ها نام شبکه‌های نمونه هستند و هنوز پخش زنده وصل نشده است.",
                                fontSize = 12.sp
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                selectedCountry = null
                            }
                        ) {
                            Text("بستن")
                        }
                    }
                )
            }
        }
    }
}
