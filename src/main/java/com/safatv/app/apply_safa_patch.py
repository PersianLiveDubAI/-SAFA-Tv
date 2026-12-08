#!/usr/bin/env python3
from pathlib import Path
import sys

if len(sys.argv) != 2:
    print("Usage: python apply_safa_patch.py /path/to/MainActivity.kt")
    raise SystemExit(2)

p = Path(sys.argv[1])
src = p.read_text(encoding="utf-8")
original = src

def rep(old, new, label):
    global src
    if old not in src:
        raise SystemExit("Patch stopped; anchor missing: " + label)
    src = src.replace(old, new, 1)
    print("Applied:", label)

rep(
    '    var showAi by remember { mutableStateOf(false) }',
    '    var showAi by remember { mutableStateOf(false) }\n'
    '    var showMenu by remember { mutableStateOf(false) }\n'
    '    var showAudio by remember { mutableStateOf(false) }',
    "menu/audio state"
)
rep(
    '            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED',
    '            else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE',
    "restore landscape"
)

# Fix the malformed tvg-logo regex by replacing its source line.
lines = src.splitlines()
for idx, line in enumerate(lines):
    if 'logo = Regex(' in line and 'tvg-logo=' in line:
        lines[idx] = r'                                logo = Regex("tvg-logo=\"([^\"]*)\"")'
        break
else:
    raise SystemExit("Patch stopped; logo regex line not found")
src = "\n".join(lines) + ("\n" if original.endswith("\n") else "")
print("Applied: logo regex")

rep('audioCapture.takeWavIfReady(45)', 'audioCapture.takeWavIfReady(6)', "live dub chunk duration")
rep(
    'private fun callWorkerDub(\n    wavBytes: ByteArray,\n    voice: String\n): LiveDubResult {',
    'private fun callWorkerDub(\n    wavBytes: ByteArray,\n    voice: String\n): LiveDubResult {\n'
    '    require(wavBytes.isNotEmpty()) { "داده صوتی برای دوبله خالی است" }',
    "empty audio guard"
)

start = '            // نوار بالایی برنامه'
end = '            // بخش اصلی: پلیر سمت راست، فهرست کانال‌ها سمت چپ'
i = src.find(start)
j = src.find(end, i)
if i < 0 or j < 0:
    raise SystemExit("Patch stopped; header/country strip anchors missing")
header = r'''            // هدر جمع‌وجور: لوگو و منوی اصلی
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF100B31), Color(0xFF07152D))
                        ),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "▶ SAFA TV",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("GLOBAL TELEVISION", color = Gold,
                        style = MaterialTheme.typography.labelSmall)
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Text("☰", color = Color.White,
                            style = MaterialTheme.typography.headlineMedium)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(Color(0xFF10132B))
                    ) {
                        countries.forEach { country ->
                            DropdownMenuItem(
                                text = {
                                    Text("${flagFor(country.code)}  ${country.name}",
                                        color = if (selectedCountry.code == country.code) Blue else Color.White)
                                },
                                onClick = { showMenu = false; loadCountry(country) }
                            )
                        }
                        Divider(color = Color(0xFF34385A))
                        DropdownMenuItem(
                            text = { Text("✈ تلگرام و فیلم و سریال", color = Color.White) },
                            onClick = { showMenu = false; showTelegram = true }
                        )
                        DropdownMenuItem(
                            text = { Text("✦ هوش مصنوعی", color = Color.White) },
                            onClick = { showMenu = false; showAi = true }
                        )
                        DropdownMenuItem(
                            text = { Text("↻ بروزرسانی کانال‌ها", color = Color.White) },
                            onClick = { showMenu = false; loadCountry(selectedCountry) }
                        )
                        DropdownMenuItem(
                            text = { Text("＋ افزودن فهرست M3U", color = Color.White) },
                            onClick = { showMenu = false; showPlaylist = true }
                        )
                    }
                }
            }

            Spacer(Modifier.height(9.dp))

'''
src = src[:i] + header + src[j:]
rep('.weight(3.15f)', '.weight(3.65f)', "wider player")
rep('.weight(1.25f)', '.weight(1.05f)', "narrower channel list")
rep('Triple("★", "علاقه‌مندی‌ها", Color(0xFFFFB21C))',
    'Triple("🔊", "صدا", Color(0xFFFFB21C))', "audio bottom button")
rep(
    '                                    2 -> status =\n                                        "علاقه‌مندی‌ها در نسخه بعدی تکمیل می‌شود."',
    '                                    2 -> showAudio = true',
    "audio button action"
)
rep(
    'enabled = selectedChannel != null || showAi || showPlaylist || showAdult',
    'enabled = selectedChannel != null || showAi || showPlaylist || showAdult || showAudio || showMenu',
    "back handler"
)
rep(
    '            showAdult -> showAdult = false',
    '            showAdult -> showAdult = false\n            showAudio -> showAudio = false\n            showMenu -> showMenu = false',
    "back dismiss"
)

anchor = '        if (showPlaylist) {'
dialog = r'''        if (showAudio) {
            AlertDialog(
                onDismissRequest = { showAudio = false },
                title = { Text("تنظیمات صدا و دوبله") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("صدای کانال: ${(channelVolume * 100).toInt()}%", color = Crystal)
                        Slider(value = channelVolume, onValueChange = {
                            channelVolume = it
                            if (!voicePlayer.isPlaying) player.volume = it
                        }, valueRange = 0f..1f)
                        Text("صدای دوبله: ${(dubVolume * 100).toInt()}%", color = Crystal)
                        Slider(value = dubVolume, onValueChange = {
                            dubVolume = it
                            voicePlayer.volume = it
                        }, valueRange = 0f..1f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = liveDubEnabled,
                                onCheckedChange = { liveDubEnabled = it })
                            Text("دوبله زنده فارسی", color = Crystal)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = reduceOriginalDuringDub,
                                onCheckedChange = { reduceOriginalDuringDub = it })
                            Text("کاهش صدای اصلی هنگام دوبله", color = Crystal)
                        }
                        Text("صدای دوبله: $dubVoice", color = Crystal)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf("Kore", "Puck", "Charon", "Aoede").forEach { voice ->
                                FilterChip(selected = dubVoice == voice,
                                    onClick = { dubVoice = voice },
                                    label = { Text(voice) })
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAudio = false }) { Text("بستن") }
                }
            )
        }

'''
rep(anchor, dialog + anchor, "audio controls dialog")

if src == original:
    raise SystemExit("No modifications made.")
p.with_suffix(p.suffix + ".bak").write_text(original, encoding="utf-8")
p.write_text(src, encoding="utf-8")
print("Updated:", p)
print("Backup:", p.with_suffix(p.suffix + ".bak"))
