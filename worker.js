const VERSION = "1.1.0";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...cors, "Content-Type": "application/json; charset=utf-8" },
  });
}

function decodeBase64(value) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

async function geminiText(apiKey, prompt) {
  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify({
        contents: [{ parts: [{ text: prompt }] }],
      }),
    }
  );

  const result = await response.json();
  if (!response.ok) {
    throw new Error(result.error?.message || `Gemini HTTP ${response.status}`);
  }

  return result.candidates?.[0]?.content?.parts
    ?.map(p => p.text || "")
    .join("") || "";
}

async function translate(data, env) {
  const key = data.api_key || env.GEMINI_API_KEY;
  const text = String(data.text || "").trim();

  if (!key) return json({ error: "کلید Gemini وارد نشده است" }, 401);
  if (!text) return json({ error: "متن خالی است" }, 400);

  const translated = await geminiText(
    key,
    `Translate this text into Persian. Preserve names and meaning. Return only the Persian translation:\n\n${text}`
  );

  return json({
    success: true,
    provider: "gemini",
    translated_text: translated,
    text: translated,
  });
}

async function speech(data, env) {
  const key = data.api_key || env.GEMINI_API_KEY;
  const text = String(data.text || "").trim();

  if (!key) return json({ error: "کلید Gemini وارد نشده است" }, 401);
  if (!text) return json({ error: "متن گفتار خالی است" }, 400);

  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/interactions",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": key,
      },
      body: JSON.stringify({
        model: "gemini-3.8-flash-tts",
        input: [{
          type: "user_input",
          content: [{
            type: "text",
            text: `به فارسی روان و واضح بخوان: ${text}`,
          }],
        }],
        response_format: { type: "audio" },
        generation_config: {
          speech_config: [{ voice: data.voice || "Kore" }],
        },
      }),
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: "خطا در تولید صدای Gemini",
      details: result.error?.message || result,
    }, response.status);
  }

  const audio = result.output_audio?.data;
  if (!audio) {
    return json({ error: "صدایی از Gemini دریافت نشد", details: result }, 502);
  }

  return json({
    success: true,
    provider: "gemini",
    format: "wav",
    mime_type: "audio/wav",
    audio_base64: audio,
  });
}

async function transcribe(data, env) {
  const key = data.api_key || env.GEMINI_API_KEY;

  if (!key) return json({ error: "کلید Gemini وارد نشده است" }, 401);
  if (!data.audio_base64) {
    return json({ error: "فایل صوتی ارسال نشده است" }, 400);
  }

  const mime = data.mime_type || "audio/wav";

  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": key,
      },
      body: JSON.stringify({
        contents: [{
          parts: [
            {
              text: "گفتار داخل این فایل صوتی را دقیق و بدون توضیح اضافه به زبان اصلی پیاده‌سازی کن."
            },
            {
              inline_data: {
                mime_type: mime,
                data: data.audio_base64,
              }
            }
          ]
        }]
      }),
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: "خطا در تشخیص گفتار Gemini",
      details: result.error?.message || result,
    }, response.status);
  }

  const text = result.candidates?.[0]?.content?.parts
    ?.map(p => p.text || "")
    .join("") || "";

  return json({ success: true, text });
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "languages";
  const code = url.searchParams.get("code") || "fas";

  if (!["languages", "countries"].includes(type)) {
    return json({ error: "نوع فهرست نامعتبر است" }, 400);
  }
  if (!/^[a-z]{2,3}$/i.test(code)) {
    return json({ error: "کد کشور یا زبان نامعتبر است" }, 400);
  }

  const response = await fetch(
    `https://iptv-org.github.io/iptv/${type}/${code}.m3u`
  );

  if (!response.ok) {
    return json({ error: "فهرست شبکه‌ها دریافت نشد" }, response.status);
  }

  return new Response(await response.text(), {
    headers: {
      ...cors,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
    },
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }

    const url = new URL(request.url);
    const path = url.pathname;

    try {
      if (request.method === "GET
