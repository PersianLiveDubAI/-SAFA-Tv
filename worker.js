const VERSION = "5.1.0";

const TEXT_MODEL = "gemini-3.5-flash-lite";
const SPEECH_MODEL = "gemini-3.8-flash-tts";

const IPTV_BASE = "https://iptv-org.github.io/iptv";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}

function getKey(body, env) {
  const key = body?.api_key || env?.GEMINI_API_KEY || "";
  return typeof key === "string" ? key.trim() : "";
}

function requiredText(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("متنی برای پردازش ارسال نشده است.");
  }
  return value.trim();
}

function requiredAudio(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (value.length > 28_000_000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  return value.trim();
}

async function readBody(request) {
  try {
    const body = await request.json();

    if (!body || typeof body !== "object" || Array.isArray(body)) {
      throw new Error();
    }

    return body;
  } catch {
    throw new Error("درخواست JSON معتبر نیست.");
  }
}

function errorMessage(error) {
  return String(error?.message || "خطای ناشناخته").slice(0, 700);
}

// ارتباط با Gemini

async function gemini(model, payload, key) {
  if (!key) {
    throw new Error("کلید Gemini وارد نشده است.");
  }

  const endpoint =
    "https://generativelanguage.googleapis.com/v1beta/models/" +
    encodeURIComponent(model) +
    ":generateContent";

  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": key
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(85000)
  });

  const raw = await response.text();

  let result;

  try {
    result = JSON.parse(raw);
  } catch {
    throw new Error("پاسخ Gemini معتبر نیست.");
  }

  if (!response.ok) {
    throw new Error(
      result?.error?.message ||
      `خطای Gemini: HTTP ${response.status}`
    );
  }

  return result;
}

function getText(result) {
  return (
    result?.candidates?.[0]?.content?.parts || []
  )
    .filter(p => typeof p.text === "string")
    .map(p => p.text)
    .join("\n")
    .trim();
}

// تبدیل PCM به WAV

function pcmToWav(pcm, rate = 24000) {
  const header = new ArrayBuffer(44);
  const view = new DataView(header);

  const write = (offset, value) => {
    for (let i = 0; i < value.length; i++) {
      view.setUint8(offset + i, value.charCodeAt(i));
    }
  };

  write(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  write(8, "WAVE");
  write(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, rate, true);
  view.setUint32(28, rate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  write(36, "data");
  view.setUint32(40, pcm.length, true);

  const output = new Uint8Array(44 + pcm.length);
  output.set(new Uint8Array(header));
  output.set(pcm, 44);

  return output;
}

function toBase64(bytes) {
  let binary = "";

  for (let i = 0; i < bytes.length; i += 8192) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, Math.min(i + 8192, bytes.length))
    );
  }

  return btoa(binary);
}

function fromBase64(value) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return bytes;
}

// دریافت صدای Gemini

function extractAudio(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  const audio = parts.find(p => p?.inlineData?.data);

  if (!audio) {
    throw new Error("صدایی از Gemini دریافت نشد.");
  }

  const base64 = audio.inlineData.data;
  const mime = audio.inlineData.mimeType || "audio/wav";

  if (!base64) {
    throw new Error("اطلاعات صدای Gemini خالی است.");
  }

  // اگر Gemini فایل WAV آماده برگرداند، همان فایل حفظ شود.
  if (/audio\/wav|audio\/x-wav/i.test(mime)) {
    return {
      audio_base64: base64,
      audio_mime_type: "audio/wav"
    };
  }

  // تبدیل PCM به WAV
  if (/audio\/pcm|audio\/l16/i.test(mime)) {
    const match = mime.match(/rate=(\d+)/i);
    const rate = match ? Number(match[1]) : 24000;
    const wav = pcmToWav(fromBase64(base64), rate);

    return {
      audio_base64: toBase64(wav),
      audio_mime_type: "audio/wav"
    };
  }

  return {
    audio_base64: base64,
    audio_mime_type: mime
  };
}

// ترجمه فارسی

async function translate(text, key) {
  const input = requiredText(text);

  const result = await gemini(TEXT_MODEL, {
    contents: [{
      role: "user",
      parts: [{
        text:
          "متن زیر را دقیق، روان و طبیعی به فارسی معیار ترجمه کن. " +
          "نام‌ها، اعداد و معنای اصلی را حفظ کن. " +
          "فقط ترجمه را برگردان:\n\n" + input
      }]
    }],
    generationConfig: {
      temperature: 0.2
    }
  }, key);

  const output = getText(result);

  if (!output) {
    throw new Error("ترجمه‌ای دریافت نشد.");
  }

  return output;
}

// تولید صدای فارسی

async function speech(text, key) {
  const input = requiredText(text);

  const result = await gemini(SPEECH_MODEL, {
    contents: [{
      role: "user",
      parts: [{
        text:
          "Read this text aloud in natural Persian (Farsi). " +
          "Use clear pronunciation and a natural television " +
          "broadcaster voice. Do not translate or summarize:\n" +
          input
      }]
    }],
    generationConfig: {
      responseModalities: ["AUDIO"],
      speechConfig: {
        voiceConfig: {
          prebuiltVoiceConfig: {
            voiceName: "Kore"
          }
        }
      }
    }
  }, key);

  return extractAudio(result);
}

// تشخیص گفتار

async function transcribe(audioBase64, mime, key) {
  const audio = requiredAudio(audioBase64);

  const result = await gemini(TEXT_MODEL, {
    contents: [{
      role: "user",
      parts: [
        {
          text:
            "گفتار داخل فایل صوتی را دقیق و به زبان اصلی " +
            "پیاده‌سازی کن. فقط متن گفتار را بنویس."
        },
        {
          inlineData: {
            mimeType:
              typeof mime === "string" && mime.includes("/")
                ? mime
                : "audio/wav",
            data: audio
          }
        }
      ]
    }],
    generationConfig: {
      temperature: 0.1
    }
  }, key);

  const output = getText(result);

  if (!output) {
    throw new Error("گفتاری تشخیص داده نشد.");
  }

  return output;
}

// دریافت شبکه‌ها

async function channels(url) {
  const type = url.searchParams.get("type") || "countries";
  const code = (url.searchParams.get("code") || "fas").toLowerCase();

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست معتبر نیست.");
  }

  if (!/^[a-z]{2,3}$/.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست.");
  }

  const address = `${IPTV_BASE}/${type}/${code}.m3u`;

  const response = await fetch(address, {
    headers: {
      "User-Agent": `SAFA-TV/${VERSION}`
    },
    signal: AbortSignal.timeout(25000)
  });

  if (!response.ok) {
    throw new Error(`دریافت شبکه ناموفق بود: HTTP ${response.status}`);
  }

  const playlist = await response.text();

  if (!playlist.trim().startsWith("#EXTM3U")) {
    throw new Error("فهرست M3U معتبر نیست.");
  }

  return new Response(playlist, {
    status: 200,
    headers: {
      ...CORS,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "public, max-age=300"
    }
  });
}

// مسیر ترجمه

async function handleTranslate(body, env) {
  const result = await translate(body.text, getKey(body, env));

  return json({
    success: true,
    translated_text: result,
    provider: "gemini",
    version: VERSION
  });
}

// مسیر صدا

async function handleSpeech(body, env) {
  const result = await speech(body.text, getKey(body, env));

  return json({
    success: true,
    ...result,
    provider: "gemini",
    version: VERSION
  });
}

// مسیر تشخیص گفتار

async function handleTranscribe(body, env) {
  const result = await transcribe(
    body.audio_base64,
    body.mime_type || "audio/wav",
    getKey(body, env)
  );

  return json({
    success: true,
    original_text: result,
    version: VERSION
  });
}

// دوبله فایل

async function handleDub(body, env) {
  const key = getKey(body, env);

  const original = await transcribe(
    body.audio_base64,
    body.mime_type || "audio/wav",
    key
  );

  const translated = await translate(original, key);
  const audio = await speech(translated, key);

  return json({
    success: true,
    original_text: original,
    translated_text: translated,
    ...audio,
    provider: "gemini",
    version: VERSION
  });
}

// سلامت سرور

function health() {
  return json({
    name: "SAFA TV Backend",
    status: "online",
    version: VERSION,
    provider: "Google Gemini",
    models: {
      text: TEXT_MODEL,
      speech: SPEECH_MODEL
    },
    features: {
      translation: true,
      speech: true,
      transcription: true,
      fileDubbing: true,
      iptv: true
    },
    endpoints: [
      "GET /",
      "GET /health",
      "GET /channels",
      "POST /translate",
      "POST /speech",
      "POST /transcribe",
      "POST /dub"
    ]
  });
}

// مدیریت اصلی درخواست‌ها

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS
      });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    try {
      if (request.method === "GET") {
        if (path === "/" || path === "/health") {
          return health();
        }

        if (path === "/channels") {
          return await channels(url);
        }

        return json({
          success: false,
          error: "مسیر پیدا نشد."
        }, 404);
      }

      if (request.method === "POST") {
        const body = await readBody(request);

        switch (path) {
          case "/translate":
            return await handleTranslate(body, env);

          case "/speech":
            return await handleSpeech(body, env);

          case "/transcribe":
            return await handleTranscribe(body, env);

          case "/dub":
            return await handleDub(body, env);

          default:
            return json({
              success: false,
              error: "مسیر پیدا نشد."
            }, 404);
        }
      }

      return json({
        success: false,
        error: "روش درخواست پشتیبانی نمی‌شود."
      }, 405);

    } catch (error) {
      const message = errorMessage(error);

      const status =
        message.includes("کلید Gemini وارد نشده") ? 401 :
        message.includes("حجم فایل صوتی") ? 413 :
        message.includes("JSON معتبر") ? 400 :
        502;

      return json({
        success: false,
        error: message,
        version: VERSION
      }, status);
    }
  }
};
