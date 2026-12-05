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
text: "Translate into fluent natural Persian. Return only translation:\n\n" + text
}]
}]
})
}
);

const result = await response.json();

if (!response.ok) {
  return json({ error: result.error?.message || "Gemini error" }, 502);
}

return json({
  translation: result.candidates?.[0]?.content?.parts?.[0]?.text || ""
});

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
content: "Translate into fluent natural Persian. Return only translation:\n\n" + text
}]
})
}
);

const result = await response.json();

if (!response.ok) {
return json({ error: result.error?.message || "OpenAI error" }, 502);
}

return json({
translation: result.choices?.[0]?.message?.content || ""
});
}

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

async function transcribe(data) {
const key = data.openai_api_key || data.api_key;
const audioBase64 = data.audio_base64;

if (!audioBase64 || !key) {
return json({ error: "Audio or API key is missing" }, 400);
}

const binary = atob(audioBase64);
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
headers: { "Authorization": "Bearer " + key },
body: form
}
);

const result = await response.json();

if (!response.ok) {
return json({ error: result.error?.message || "Transcription error" }, 502);
}

return json({
text: result.text || "",
transcription: result.text || ""
});
}

export default {
async fetch(request, env) {
if (request.method === "OPTIONS") {
return new Response(null, { headers: cors });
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
      ]
    });
  }

  if (request.method === "GET" && url.pathname === "/health") {
    return json({ status: "ok" });
  }

  if (request.method === "GET" && url.pathname === "/channels") {
    let channels = [];

    try {
      channels = JSON.parse(env.CHANNELS_JSON || "[]");
    } catch {
      return json({ error: "Invalid CHANNELS_JSON" }, 500);
    }

    return json({
      status: "ok",
      total: channels.length,
      channels
    });
  }

  if (request.method !== "POST") {
    return json({ error: "Method not allowed" }, 405);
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

  return json({ error: "Endpoint not found" }, 404);

} catch (error) {
  return json({
    error: error.message || "Internal server error"
  }, 500);
}

}
};
