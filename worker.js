const cors = {
"Access-Control-Allow-Origin": "*",
"Access-Control-Allow-Methods": "GET, POST, OPTIONS",
"Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function json(data, status = 200) {
return new Response(JSON.stringify(data), {
status,
headers: { ...cors, "Content-Type": "application/json; charset=utf-8" }
});
}

function toBase64(bytes) {
let binary = "";
for (let i = 0; i < bytes.length; i += 8192) {
binary += String.fromCharCode(...bytes.subarray(i, i + 8192));
}
return btoa(binary);
}

function parseM3U(content, country) {
const channels = [];
let name = "";
let logo = "";
let category = "";

for (const raw of content.split(/\r?\n/)) {
const line = raw.trim();

if (line.startsWith("#EXTINF")) {
  const displayName = line.substring(line.lastIndexOf(",") + 1).trim();
  name = displayName || "بدون نام";
  logo = line.match(/tvg-logo="([^"]*)"/)?.[1] || "";
  category = line.match(/group-title="([^"]*)"/)?.[1] || "";
  const tvgName = line.match(/tvg-name="([^"]*)"/)?.[1];
  if (tvgName) name = tvgName;
} else if (/^https?:\/\//i.test(line)) {
  if (name) channels.push({ name, url: line, country, category, logo });
  name = "";
  logo = "";
  category = "";
}

}

return channels;
}

async function getChannels(url) {
const response = await fetch(url, {
headers: { "User-Agent": "SAFA-TV/1.0" }
});

if (!response.ok) {
return json({ status: "error", error: "دریافت فهرست شبکه‌ها ناموفق بود" }, 502);
}

const content = await response.text();
const channels = parseM3U(content, "IPTV-org");
return json({ status: "ok", count: channels.length, channels });
}

async function translate(data) {
const { text, provider, api_key } = data;
if (!text || !api_key) return json({ error: "text and api_key are required" }, 400);

const prompt = "Translate the following speech into fluent Persian. Return only the translation:\n\n" + text;

if (provider === "gemini") {
const response = await fetch(
"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + encodeURIComponent(api_key),
{
method: "POST",
headers: { "Content-Type": "application/json" },
body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }] })
}
);

const result = await response.json();
if (!response.ok) return json({ error: result.error?.message || "Gemini error" }, 502);

return json({
  translation: result.candidates?.[0]?.content?.parts?.[0]?.text || ""
});

}

return json({ error: "فقط ارائه‌دهنده Gemini در این مسیر فعال است" }, 400);
}

async function speech(data) {
const { text, api_key } = data;
if (!text || !api_key) return json({ error: "text and api_key are required" }, 400);

const response = await fetch("https://api.openai.com/v1/audio/speech", {
method: "POST",
headers: {
"Authorization": "Bearer " + api_key,
"Content-Type": "application/json"
},
body: JSON.stringify({
model: "tts-1",
voice: "nova",
input: text,
response_format: "mp3"
})
});

if (!response.ok) return json({ error: await response.text() }, 502);

const audio = await response.arrayBuffer();
return json({ audio_base64: toBase64(new Uint8Array(audio)) });
}

async function transcribe(data) {
const { audio_base64, api_key, language = "fa" } = data;
if (!audio_base64 || !api_key) {
return json({ error: "audio_base64 and api_key are required" }, 400);
}

const binary = atob(audio_base64);
const bytes = new Uint8Array(binary.length);
for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);

const form = new FormData();
form.append("file", new Blob([bytes], { type: "audio/mpeg" }), "audio.mp3");
form.append("model", "whisper-1");
form.append("language", language);

const response = await fetch("https://api.openai.com/v1/audio/transcriptions", {
method: "POST",
headers: { "Authorization": "Bearer " + api_key },
body: form
});

const result = await response.json();
if (!response.ok) return json({ error: result.error?.message || "Transcription error" }, 502);

return json({ text: result.text || "", transcription: result.text || "" });
}

export default {
async fetch(request) {
if (request.method === "OPTIONS") {
return new Response(null, { headers: cors });
}

const url = new URL(request.url);

try {
  if (request.method === "GET" && url.pathname === "/") {
    return json({ name: "SAFA TV Backend", status: "online" });
  }

  if (request.method === "GET" && url.pathname === "/health") {
    return json({ status: "ok" });
  }

  if (request.method === "GET" && url.pathname === "/channels") {
    const country = (url.searchParams.get("country") || "fas").toLowerCase();
    if (!/^[a-z]{2,3}$/.test(country)) {
      return json({ status: "error", error: "کد کشور یا زبان نامعتبر است" }, 400);
    }

    const playlist = country === "fas"
      ? "https://iptv-org.github.io/iptv/languages/fas.m3u"
      : `https://iptv-org.github.io/iptv/countries/${country}.m3u`;

    return await getChannels(playlist);
  }

  if (request.method !== "POST") {
    return json({ error: "Method not allowed" }, 405);
  }

  const data = await request.json();

  if (url.pathname === "/translate") return await translate(data);
  if (url.pathname === "/speech") return await speech(data);
  if (url.pathname === "/transcribe") return await transcribe(data);

  return json({ error: "Not found" }, 404);
} catch (error) {
  return json({ error: error.message || "Internal error" }, 500);
}

}
};
