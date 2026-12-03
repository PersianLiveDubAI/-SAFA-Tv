package com.safatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF061426)
private val Panel = Color(0xFF102B49)
private val Gold = Color(0xFF8FE8FF) // Crystal ice-blue accent
private val Muted = Color(0xFFA9C9DF)
private val Crystal = Color(0xFFBDEFFF)
private val DeepBlue = Color(0xFF0A2039)

data class Country(val name: String, val flag: String, val language: String, val countLabel: String)
data class TvChannel(val name: String, val country: String, val category: String, val mark: String)

private val countries = listOf(
    Country("آمریکا", "🇺🇸", "انگلیسی", "شبکه‌ها"),
    Country("بریتانیا", "🇬🇧", "انگلیسی", "شبکه‌ها"),
    Country("چین", "🇨🇳", "چینی", "شبکه‌ها"),
    Country("فرانسه", "🇫🇷", "فرانسوی", "شبکه‌ها"),
    Country("اسرائیل", "🇮🇱", "عبری", "شبکه‌ها"),
    Country("رومانی", "🇷🇴", "رومانیایی", "شبکه‌ها"),
    Country("اسپانیا", "🇪🇸", "اسپانیایی", "شبکه‌ها"),
    Country("ایتالیا", "🇮🇹", "ایتالیایی", "شبکه‌ها"),
    Country("کشورهای عربی", "🇸🇦", "عربی", "شبکه‌ها"),
    Country("آلمان", "🇩🇪", "آلمانی", "شبکه‌ها"),
    Country("روسیه", "🇷🇺", "روسی", "شبکه‌ها"),
    Country("ترکیه", "🇹🇷", "ترکی", "شبکه‌ها"),
    Country("ژاپن", "🇯🇵", "ژاپنی", "شبکه‌ها"),
    Country("کره جنوبی", "🇰🇷", "کره‌ای", "شبکه‌ها"),
    Country("هند", "🇮🇳", "هندی", "شبکه‌ها"),
    Country("پرتغال", "🇵🇹", "پرتغالی", "شبکه‌ها")
)

private val demoChannels = listOf(
    TvChannel("SAFA World Demo", "بین‌المللی", "عمومی", "SW"),
    TvChannel("Global News Demo", "آمریکا", "اخبار", "GN"),
    TvChannel("Culture Demo", "فرانسه", "مستند", "CU"),
    TvChannel("Cinema Demo", "ایتالیا", "فیلم", "CI"),
    TvChannel("Sports Demo", "بریتانیا", "ورزش", "SP"),
    TvChannel("World Music Demo", "کشورهای عربی", "موسیقی", "WM")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafaTvApp() }
    }
}

@Composable
fun SafaTvApp() {
    var isUnlocked by remember { mutableStateOf(false) }
    var selectedCountry by remember { mutableStateOf<Country?>(null) }
    var selectedChannel by remember { mutableStateOf<TvChannel?>(null) }
    var search by remember { mutableStateOf("") }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel, onSurface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = Night) {
            if (!isUnlocked) {
                LockScreen { isUnlocked = true }
            } else {
                Column(Modifier.fillMaxSize().background(Night).padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(22.dp))
                    Header()
                    Spacer(Modifier.height(16.dp))
                    Text("تلویزیون جهان، با دوبله فارسی", color = Muted, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("جست‌وجوی کشور یا شبکه...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold, unfocusedBorderColor = Panel
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                    AiStatusCard()
                    Spacer(Modifier.height(18.dp))
                    Text("کشورها", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 22.dp)
                    ) {
                        items(countries.filter {
                            it.name.contains(search, true) || it.language.contains(search, true)
                        }) { country ->
                            CountryCard(country) { selectedCountry = country }
                        }
                    }
                    Text(
                        "کشورها و شبکه‌های نمایش‌داده‌شده نمونه اولیه‌اند؛ فهرست کامل و لوگوهای رسمی پس از دریافت فهرست منابع مجاز و اتصال کاتالوگ تکمیل می‌شوند.",
                        color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
            }
        }
    }

    selectedCountry?.let { country ->
        val list = demoChannels.filter { it.country == country.name || it.country == "بین‌المللی" }
        AlertDialog(
            onDismissRequest = { selectedCountry = null },
            containerColor = Panel,
            title = { Text("${country.flag}  ${country.name}") },
            text = {
                Column {
                    Text("زبان اصلی: ${country.language}", color = Muted)
                    Spacer(Modifier.height(10.dp))
                    if (list.isEmpty()) {
                        Text("هنوز شبکه‌ای برای این کشور به کاتالوگ متصل نشده است.")
                    } else {
                        list.forEach { channel ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChannelLogo(channel.mark)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(channel.name, fontWeight = FontWeight.SemiBold)
                                    Text(channel.category, color = Muted, fontSize = 11.sp)
                                }
                                TextButton(onClick = { selectedChannel = channel }) {
                                    Text("انتخاب", color = Gold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCountry = null }) { Text("بستن") }
            }
        )
    }

    selectedChannel?.let { channel ->
        AlertDialog(
            onDismissRequest = { selectedChannel = null },
            containerColor = Panel,
            title = { Text(channel.name) },
            text = { Text("این مورد نمونه نمایشی است. لینک پخش قانونی هنوز ثبت نشده است.") },
            confirmButton = {
                TextButton(onClick = { selectedChannel = null }) { Text("متوجه شدم") }
            }
        )
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).background(
                Brush.linearGradient(listOf(Color(0xFFE6FBFF), Crystal, Color(0xFF4AAED6))),
                RoundedCornerShape(14.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Text("S", color = Night, fontSize = 28.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text("SAFA TV", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text("WORLD TELEVISION • AI", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
        }
        Spacer(Modifier.weight(1f))
        Text("PREMIUM", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AiStatusCard() {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Translate, null, tint = Gold)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("دوبله هوشمند فارسی", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("همیشه روشن به‌صورت پیش‌فرض", color = Muted, fontSize = 11.sp)
            }
            Surface(color = Color(0xFF123D56), shape = RoundedCornerShape(50)) {
                Text("روشن", color = Color(0xFFB7F2FF), fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun CountryCard(country: Country, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).background(
                    Brush.linearGradient(listOf(Color(0xFF28618A), Color(0xFF102B49), Color(0xFF174A70))),
                    RoundedCornerShape(12.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(country.flag, fontSize = 23.sp)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(country.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(country.language, color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ChannelLogo(mark: String) {
    Box(
        Modifier.size(42.dp).background(
            Brush.linearGradient(listOf(Color(0xFFE6FBFF), Color(0xFF79DFFF), Color(0xFF267EAE))),
            RoundedCornerShape(12.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        Text(mark, color = Night, fontWeight = FontWeight.Black, fontSize = 12.sp)
    }
}

@Composable
private fun LockScreen(onDemoUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Night).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(82.dp).background(Brush.linearGradient(listOf(Color(0xFF1E6088), Panel, DeepBlue)), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lock, null, tint = Gold, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("SAFA TV", color = Gold, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Text("WORLD TELEVISION • POWERED BY AI", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(28.dp))
        Text("دسترسی به اشتراک نیاز دارد", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            "برای تماشای شبکه‌ها، اشتراک ماهانه خود را فعال کنید. پرداخت واقعی پس از اتصال درگاه اضافه می‌شود.",
            color = Muted, textAlign = TextAlign.Center, lineHeight = 22.sp
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = { /* TODO: secure payment checkout */ },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night),
            shape = RoundedCornerShape(14.dp)
        ) { Text("خرید / فعال‌سازی اشتراک", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onDemoUnlock, modifier = Modifier.fillMaxWidth()) {
            Text("ورود نمایشی برای بررسی", color = Gold)
        }
        Spacer(Modifier.height(10.dp))
        Text("ورود نمایشی پرداخت یا اشتراک واقعی را فعال نمی‌کند.", color = Muted, fontSize = 11.sp)
    }
}            if (showAdultDialog) {
                AlertDialog(
                    onDismissRequest = { showAdultDialog = false },
                    containerColor = Panel,
                    title = {
                        Text("🔞 تأیید سن")
                    },
                    text = {
                        Text(
                            "این بخش فقط برای افراد بزرگسال و محتوای قانونی و مجاز است. آیا بالای ۱۸ سال هستید؟"
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                adultUnlocked = true
                                selectedCategory = "+18"
                                showAdultDialog = false
                            }
                        ) {
                            Text("بله، بالای ۱۸ سال هستم")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                adultUnlocked = false
                                selectedCategory = "همه"
                                showAdultDialog = false
                            }
                        ) {
                            Text("خیر")
                        }
                    }
                )
            }

            selectedCountry?.let { country ->
                AlertDialog(
                    onDismissRequest = {
                        selectedCountry = null
                    },
                    containerColor = Panel,
                    title = {
                        Text("${country.flag} ${country.name}")
                    },
                    text = {
                        Column {
                            Text(
                                "زبان: ${country.language}",
                                color = Muted
                            )

                            Spacer(Modifier.height(12.dp))

                            Text("شبکه‌های نمونه")

                            listOf(
                                "شبکه عمومی",
                                "شبکه اخبار",
                                "شبکه ورزشی",
                                "شبکه فیلم و سریال",
                                "شبکه موسیقی"
                            ).forEach { channel ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "▶",
                                        color = Gold
                                    )

                                    Spacer(Modifier.width(10.dp))

                                    Text(channel)
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                "این شبکه‌ها نمونه نمایشی هستند و لینک پخش واقعی هنوز متصل نشده است.",
                                color = Muted,
                                fontSize = 11.sp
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

@Composable
private fun Header() {
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFE6FBFF),
                            Crystal,
                            Color(0xFF4AAED6)
                        )
                    ),
                    RoundedCornerShape(14.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "S",
                color = Night,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(Modifier.width(11.dp))

        Column {
            Text(
                "SAFA TV",
                color = Gold,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Text(
                "WORLD TELEVISION • AI",
                color = Muted,
                fontSize = 9.sp
            )
        }

        Spacer(Modifier.weight(1f))

        Text(
            "PREMIUM",
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AiKeyCard(
    apiKey: String,
    onKeyChange: (String) -> Unit,
    showKey: Boolean,
    onShowKeyChange: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = Panel
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                "تنظیمات هوش مصنوعی",
                color = Gold,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = onKeyChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = {
                    Text("کلید API شخصی")
                },
                visualTransformation = if (showKey)
                    VisualTransformation.None
                else
                    PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            onShowKeyChange(!showKey)
                        }
                    ) {
                        Icon(
                            if (showKey)
                                Icons.Default.VisibilityOff
                            else
                                Icons.Default.Visibility,
                            contentDescription = "نمایش کلید"
                        )
                    }
                }
            )

            Spacer(Modifier.height(6.dp))

            Text(
                "کلید API خودت را وارد کن. فعلاً اتصال واقعی انجام نشده است.",
                color = Muted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun AiStatusCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = Panel
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Translate,
                null,
                tint = Gold
            )

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    "دوبله هوشمند فارسی",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    "آماده اتصال به سرویس AI",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            Surface(
                color = Color(0xFF123D56),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    "AI",
                    color = Color(0xFFB7F2FF),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(
                        horizontal = 12.dp,
                        vertical = 6.dp
                    )
                )
            }
        }
    }
}
@Composable
private fun CountryCard(
    country: Country,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = Panel
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF28618A),
                                Color(0xFF102B49),
                                Color(0xFF174A70)
                            )
                        ),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    country.flag,
                    fontSize = 23.sp
                )
            }

            Spacer(Modifier.width(9.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    country.name,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )

                Text(
                    country.language,
                    color = Muted,
                    fontSize = 10.sp
                )
            }
        }
    }
}
