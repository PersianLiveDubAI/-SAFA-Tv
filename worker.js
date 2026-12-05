const cors = {
"Access-Control-Allow-Origin": "*",
"Access-Control-Allow-Methods": "GET, POST, OPTIONS",
"Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function json(data, status = 200) {
return new Response(JSON.stringify(data), {
status,
headers: {
...cors,
"Content-Type": "application/json; charset=utf-8"
}
});
}

function toBase64(bytes) {
let binary = "";
for (let i = 0; i < bytes.length; i += 8192) {
binary += String.fromCharCode(...bytes.subarray(i, i + 8192));
}
return btoa(binary);
}

/* ---------------- CHANNELS ---------------- */

const IPTV_BASE = "https://iptv-org.github.io/iptv";

function validCode(value) {
return /^[a-z0-9-]{2,20}$/i.test(value || "");
}

function parseM3U(content) {
const lines = content.split(/\r?\n/);
const channels = [];
let info = null;

for (const rawLine of lines) {
const line = rawLine.trim();

if (!line) continue;

if (line.startsWith("#EXTINF:")) {
  info = line;
  continue;
}

if (line.startsWith("#")) continue;

if (!/^https?:\/\//i.test(line)) {
  info = null;
  continue;
}

if (!info) continue;

const getAttribute = (name) => {
  const match = info.match(
    new RegExp(name + '="([^"]*)"', "i")
  );
  return match ? match[1] : "";
};

const comma = info.lastIndexOf(",");
const name = comma >= 0
  ? info.substring(comma + 1).trim()
  : "Unknown channel";

channels.push({
  id: getAttribute("tvg-id"),
  name,
  logo: getAttribute("tvg-logo"),
  category: getAttribute("group-title"),
  url: line,
  source: "iptv-org"
});

info = null;

if (channels.length >= 5000) break;

}

return channels;
}

async function getChannels(request, env) {
const url = new URL(request.url);

// Optional manually configured channel list
if (url.searchParams.get("custom") === "1" && env.CHANNELS_JSON) {
try {
const channels = JSON.parse(env.CHANNELS_JSON);

  if (!Array.isArray(channels)) {
    return json({ error: "CHANNELS_JSON must be an array" }, 500);
  }

  return json({
    status: "ok",
    source: "custom",
    total: channels.length,
    channels
  });
} catch {
  return json({ error: "Invalid CHANNELS_JSON" }, 500);
}

}

let playlistUrl;
let source;

const country = url.searchParams.get("country");
const language = url.searchParams.get("language");
const region = url.searchParams.get("region");
const category = url.searchParams.get("category");
const all = url.searchParams.get("all");

if (country) {
if (!validCode(country)) {
return json({ error: "Invalid country code" }, 400);
}

playlistUrl = `${IPTV_BASE}/countries/${country.toLowerCase()}.m3u`;
source = "country:" + country.toLowerCase();

} else if (language) {
if (!validCode(language)) {
return json({ error: "Invalid language code" }, 400);
}

playlistUrl = `${IPTV_BASE}/languages/${language.toLowerCase()}.m3u`;
source = "language:" + language.toLowerCase();

} else if (region) {
if (!validCode(region)) {
return json({ error: "Invalid region code" }, 400);
}

playlistUrl = `${IPTV_BASE}/regions/${region.toLowerCase()}.m3u`;
source = "region:" + region.toLowerCase();

} else if (category) {
if (!validCode(category)) {
return json({ error: "Invalid category" }, 400);
}

playlistUrl = `${IPTV_BASE}/categories/${category.toLowerCase()}.m3u`;
source = "category:" + category.toLowerCase();

} else if (all === "1") {
playlistUrl = "${IPTV_BASE}/index.m3u";
source = "all";

} else {
// Default: Persian language channels
playlistUrl = "${IPTV_BASE}/languages/fas.m3u";
source = "language:fas";
}

try {
const response = await fetch(playlistUrl, {
headers: {
"Accept": "text/plain"
},
cf: {
cacheTtl: 900,
cacheEverything: true
}
});

if (!response.ok) {
  return json({
    error: "Channel playlist is unavailable",
    upstream_status: response.status,
    source
  }, 502);
}

const content = await response.text();

if (!content.startsWith("#EXTM3U")) {
  return json({ error: "Invalid playlist format" }, 502);
}

const channels = parseM3U(content);

const requestedLimit = Number(url.searchParams.get("limit") || 1000);
const limit = Number.isFinite(requestedLimit)
  ? Math.min(Math.max(requestedLimit, 1), 1000)
  : 1000;

const result = channels.slice(0, limit);

return json({
  status: "ok",
  source,
  total: channels.length,
  returned: result.length,
  channels: result
});

} catch (error) {
return json({
error: "Could not load channels",
details: error.message
}, 502);
}
}

/* ---------------- TRANSLATION ---------------- */

async function translate(data) {
const {
text,
provider = "openai",
openai_api_key,
gemini_api_key,
api_key
} = data;

const key = provider === "gemini"
? (gemini_api_key || api_key)
: (openai_api_key || api_key);

if (!text || !key) {
return json({ error: "Text or API key is missing" }, 400);
}

if (provider === "gemini") {
const response = await fetch(
"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" +
encodeURIComponent(key),
{
method: "POST",
headers: { "Content-Type": "application/json" },
body: JSON.stringify({
contents: [{
parts: [{
text:
"Translate into fluent natural Persian. Return only translation:\n\n" +
text
}]
}]
})
}
);

const result = await response.json();

if (!response.ok) {
  return json({
    error: result.error?.message || "Gemini error"
  }, 502);
}

return json({
  translation:
    result.candidates?.[0]?.content?.parts?.[0]?.text || ""
});

}

if (provider !== "openai") {
return json({ error: "Unsupported provider" }, 400);
}

const response = await fetch(
"https://api.openai.com/v1/chat/completions",
{
method: "POST",
headers: {
"Authorization": "Bearer " + key,
"Content-Type": "application/json"
},
body: JSON.stringify({
model: "gpt-4o-mini",
messages: [{
role: "user",
content:
"Translate into fluent natural Persian. Return only translation:\n\n" +
text
}]
})
}
);

const result = await response.json();

if (!response.ok) {
return json({
error: result.error?.message || "OpenAI error"
}, 502);
}

return json({
translation: result.choices?.[0]?.message?.content || ""
});
}

/* ---------------- TEXT TO SPEECH ---------------- */

async function speech(data) {
const text = data.text;
const key = data.openai_api_key || data.api_key;

if (!text || !key) {
return json({ error: "Text or API key is missing" }, 400);
}

const response = await fetch(
"https://api.openai.com/v1/audio/speech",
{
method: "POST",
headers: {
"Authorization": "Bearer " + key,
"Content-Type": "application/json"
},
body: JSON.stringify({
model: "tts-1",
voice: "nova",
input: text,
response_format: "mp3"
})
}
);

if (!response.ok) {
return json({ error: await response.text() }, 502);
}

const audio = await response.arrayBuffer();

return json({
audio_base64: toBase64(new Uint8Array(audio)),
mime_type: "audio/mpeg"
});
}

/* ---------------- SPEECH TO TEXT ---------------- */

async function transcribe(data) {
const key = data.openai_api_key || data.api_key;
const audioBase64 = data.audio_base64;

if (!audioBase64 || !key) {
return json({ error: "Audio or API key is missing" }, 400);
}

let binary;

try {
binary = atob(audioBase64);
} catch {
return json({ error: "Invalid audio_base64" }, 400);
}

const bytes = new Uint8Array(binary.length);

for (let i = 0; i < binary.length; i++) {
bytes[i] = binary.charCodeAt(i);
}

const form = new FormData();

form.append(
"file",
new Blob([bytes], {
type: data.mime_type || "audio/mpeg"
}),
data.filename || "audio.mp3"
);

form.append("model", "whisper-1");
form.append("language", data.language || "fa");

const response = await fetch(
"https://api.openai.com/v1/audio/transcriptions",
{
method: "POST",
headers: {
"Authorization": "Bearer " + key
},
body: form
}
);

const result = await response.json();

if (!response.ok) {
return json({
error: result.error?.message || "Transcription error"
}, 502);
}

return json({
text: result.text || "",
transcription: result.text || ""
});
}

/* ---------------- MAIN WORKER ---------------- */

export default {
async fetch(request, env) {
if (request.method === "OPTIONS") {
return new Response(null, {
headers: cors
});
}

const url = new URL(request.url);

try {
  if (request.method === "GET" && url.pathname === "/") {
    return json({
      name: "SAFA TV Backend",
      status: "online",
      services: [
        "channels",
        "translate",
        "speech",
        "transcribe"
      ],
      channel_sources: [
        "Persian",
        "Countries",
        "Languages",
        "Regions",
        "Categories"
      ]
    });
  }

  if (request.method === "GET" && url.pathname === "/health") {
    return json({
      status: "ok"
    });
  }

  if (request.method === "GET" && url.pathname === "/channels") {
    return await getChannels(request, env);
  }

  if (request.method !== "POST") {
    return json({
      error: "Method not allowed"
    }, 405);
  }

  const data = await request.json();

  if (url.pathname === "/translate") {
    return await translate(data);
  }

  if (url.pathname === "/speech") {
    return await speech(data);
  }

  if (url.pathname === "/transcribe") {
    return await transcribe(data);
  }

  return json({
    error: "Endpoint not found"
  }, 404);

} catch (error) {
  return json({
    error: error.message || "Internal server error"
  }, 500);
}

}
};
