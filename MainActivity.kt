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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07152F)
private val Blue = Color(0xFF123C70)
private val LightBlue = Color(0xFF55C8FF)
private val Glass = Color(0xFF18365A)
private val White = Color(0xFFFFFFFF)

data class Country(
val name: String,
val flag: String,
val channels: List<String>
)

private val countries = listOf(
Country("ایران", "🇮🇷", listOf("شبکه یک", "شبکه دو", "شبکه سه", "شبکه خبر")),
Country("افغانستان", "🇦🇫", listOf("طلوع", "آریانا", "شمشاد")),
Country("تاجیکستان", "🇹🇯", listOf("تلویزیون تاجیکستان")),
Country("آلمان", "🇩🇪", listOf("DW فارسی")),
Country("آمریکا", "🇺🇸", listOf("صدای آمریکا")),
Country("بریتانیا", "🇬🇧", listOf("BBC فارسی")),
Country("ترکیه", "🇹🇷", listOf("شبکه‌های فارسی‌زبان")),
Country("جهانی", "🌍", listOf("شبکه‌های بین‌المللی"))
)

class MainActivity : ComponentActivity() {
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
setContent {
SafaTvApp()
}
}
}

@Composable
fun SafaTvApp() {
var search by remember { mutableStateOf("") }
var apiKey by remember { mutableStateOf("") }
var showKey by remember { mutableStateOf(false) }
var selectedCountry by remember { mutableStateOf<Country?>(null) }
var selectedCategory by remember { mutableStateOf("همه") }
var showAdultDialog by remember { mutableStateOf(false) }
var adultUnlocked by remember { mutableStateOf(false) }

MaterialTheme {
Surface(
modifier = Modifier.fillMaxSize(),
color = Navy
) {
Column(
modifier = Modifier
.fillMaxSize()
.background(
Brush.verticalGradient(
colors = listOf(Navy, Blue, Navy)
)
)
.padding(16.dp)
) {
Header()
Spacer(modifier = Modifier.height(20.dp))

OutlinedTextField(
value = search,
onValueChange = { search = it },
modifier = Modifier.fillMaxWidth(),
placeholder = { Text("جست‌وجوی شبکه یا کشور...") },
leadingIcon = {
Icon(Icons.Default.Search, contentDescription = "Search")
},
singleLine = true,
shape = RoundedCornerShape(16.dp),
colors = OutlinedTextFieldDefaults.colors(
focusedTextColor = White,
unfocusedTextColor = White,
focusedBorderColor = LightBlue,
unfocusedBorderColor = LightBlue.copy(alpha = 0.5f),
focusedPlaceholderColor = White.copy(alpha = 0.6f),
unfocusedPlaceholderColor = White.copy(alpha = 0.6f),
cursorColor = LightBlue
)
)

Spacer(modifier = Modifier.height(16.dp))

AiKeyCard(
apiKey = apiKey,
onApiKeyChange = { apiKey = it },
showKey = showKey,
onShowKeyChange = { showKey = it }
)

Spacer(modifier = Modifier.height(16.dp))

AiStatusCard()

Spacer(modifier = Modifier.height(20.dp))

Text(
text = "دسته‌بندی شبکه‌ها",
color = White,
fontSize = 20.sp,
fontWeight = FontWeight.Bold
)

Spacer(modifier = Modifier.height(12.dp))

val categories = listOf(
"همه",
"ورزش",
"خبر",
"فیلم و سریال",
"موسیقی",
"+18"
)

categories.chunked(3).forEach { rowCategories ->
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
rowCategories.forEach { category ->
FilterChip(
selected = selectedCategory == category,
onClick = {
if (category == "+18") {
showAdultDialog = true
} else {
selectedCategory = category
}
},
label = { Text(category) },
colors = FilterChipDefaults.filterChipColors(
selectedContainerColor = LightBlue,
selectedLabelColor = Navy,
labelColor = White
)
)
}
}
Spacer(modifier = Modifier.height(8.dp))
}

Spacer(modifier = Modifier.height(12.dp))

Text(
text = "شبکه‌های تلویزیونی جهان",
color = White,
fontSize = 20.sp,
fontWeight = FontWeight.Bold
)

Spacer(modifier = Modifier.height(12.dp))

LazyVerticalGrid(
columns = GridCells.Fixed(2),
modifier = Modifier.weight(1f),
verticalArrangement = Arrangement.spacedBy(12.dp),
horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
items(
countries.filter {
it.name.contains(search, ignoreCase = true) ||
it.channels.any { channel ->
channel.contains(search, ignoreCase = true)
}
}
) { country ->
CountryCard(country = country) {
selectedCountry = country
}
}
}
}
if (showAdultDialog) {
AlertDialog(
onDismissRequest = {
showAdultDialog = false
},
title = {
Text("تأیید سن")
},
text = {
Text("آیا تأیید می‌کنی که بالای ۱۸ سال هستی؟")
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
title = {
Text(" {country.name}")
},
text = {
Column {
country.channels.forEach { channel ->
Text(
text = "📺 $channel",
modifier = Modifier
.fillMaxWidth()
.padding(vertical = 8.dp),
color = Navy
)
}
}
},
confirmButton = {
TextButton(
onClick = {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        color = Navy
                    )
                }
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
}  @Composable
fun Header() {
Column(
modifier = Modifier.fillMaxWidth(),
horizontalAlignment = Alignment.CenterHorizontally
) {
Text(
text = "SAFA TV",
color = LightBlue,
fontSize = 34.sp,
fontWeight = FontWeight.ExtraBold
)

Text(
text = "تلویزیون فارسی‌زبان جهان",
color = White,
fontSize = 14.sp
)
}
}

@Composable
fun AiKeyCard(
apiKey: String,
onApiKeyChange: (String) -> Unit,
showKey: Boolean,
onShowKeyChange: (Boolean) -> Unit
) {
Card(
modifier = Modifier.fillMaxWidth(),
colors = CardDefaults.cardColors(
containerColor = Glass
),
shape = RoundedCornerShape(18.dp)
) {
Column(
modifier = Modifier.padding(16.dp)
) {
Text(
text = "کلید اختصاصی هوش مصنوعی",
color = White,
fontSize = 17.sp,
fontWeight = FontWeight.Bold
)

Spacer(modifier = Modifier.height(10.dp))

OutlinedTextField(
value = apiKey,
onValueChange = onApiKeyChange,
modifier = Modifier.fillMaxWidth(),
placeholder = {
Text("API Key خود را وارد کنید")
},
singleLine = true,
visualTransformation = if (showKey) {
VisualTransformation.None
} else {
PasswordVisualTransformation()
},
colors = OutlinedTextFieldDefaults.colors(
focusedTextColor = White,
unfocusedTextColor = White,
focusedBorderColor = LightBlue,
unfocusedBorderColor = LightBlue.copy(alpha = 0.5f),
focusedPlaceholderColor = White.copy(alpha = 0.6f),
unfocusedPlaceholderColor = White.copy(alpha = 0.6f),
cursorColor = LightBlue
)
)

TextButton(
onClick = {
onShowKeyChange(!showKey)
}
) {
Text(
if (showKey) "پنهان کردن کلید" else "نمایش کلید",
color = LightBlue
)
}

Text(
text = "این قسمت فعلاً نمایشی است؛ کلید ذخیره یا به سرویس AI متصل نمی‌شود.",
color = White.copy(alpha = 0.7f),
fontSize = 11.sp
)
}
}
}

@Composable
fun AiStatusCard() {
Card(
modifier = Modifier.fillMaxWidth(),
colors = CardDefaults.cardColors(
containerColor = Blue
),
shape = RoundedCornerShape(16.dp)
) {
Row(
modifier = Modifier.padding(16.dp),
verticalAlignment = Alignment.CenterVertically
) {
Icon(
imageVector = Icons.Default.Translate,
contentDescription = null,
tint = LightBlue
)

Spacer(modifier = Modifier.width(10.dp))

Column {
Text(
text = "دستیار هوشمند SAFA",
color = White,
fontWeight = FontWeight.Bold
)

Text(
text = "آماده اتصال به سرویس هوش مصنوعی",
color = White.copy(alpha = 0.7f),
fontSize = 12.sp
)
}
}
}
}

@Composable
fun CountryCard(
country: Country,
onClick: () -> Unit
) {
Card(
modifier = Modifier
.fillMaxWidth()
.clickable { onClick() },
colors = CardDefaults.cardColors(
containerColor = Glass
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

Spacer(modifier = Modifier.height(8.dp))

Text(
text = country.name,
color = White,
fontWeight = FontWeight.Bold
)

Text(
text = "${country.channels.size} شبکه نمونه",
color = LightBlue,
fontSize = 12.sp
)
}
}
}
