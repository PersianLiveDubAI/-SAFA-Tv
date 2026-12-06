const VERSION = "5.0.0";

const TEXT_MODEL = "gemini-3.5-flash-lite";
const SPEECH_MODEL = "gemini-3.8-flash-tts";

const IPTV_BASE = "https://iptv-org.github.io/iptv";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

function getApiKey(body, env) {
  const key = body?.api_key || env?.GEMINI_API_KEY || "";
  return typeof key === "string" ? key.trim() : "";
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

function requireText(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("متنی برای پردازش ارسال نشده است.");
  }

  return value.trim();
}

function requireAudio(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (value.length > 12_000_000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  return value.trim();
}

function safeError(error) {
  const message = String(error?.message || "خطای ناشناخته");
  return message.length > 700
    ? message.substring(0, 700)
    : message;
}

// اتصال به Google Gemini

async function callGemini(model, payload, apiKey) {
  if (!apiKey) {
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
      "x-goog-api-key": apiKey,
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(85000),
  });

  const raw = await response.text();

  let result;

  try {
    result = raw ? JSON.parse(raw) : {};
  } catch {
    throw new Error("پاسخ Gemini معتبر نیست.");
  }

  if (!response.ok) {
    throw new Error(
      result?.error?.message ||
      `خطای Gemini با کد ${response.status}`
    );
  }

  return result;
}

function getText(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  return parts
    .filter(part => typeof part.text === "string")
    .map(part => part.text)
    .join("\n")
    .trim();
}

// تبدیل خروجی PCM به WAV برای پخش در اندروید

function base64ToBytes(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return bytes;
}

function bytesToBase64(bytes) {
  let binary = "";

  for (let i = 0; i < bytes.length; i += 0x8000) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, Math.min(i + 0x8000, bytes.length))
    );
  }

  return btoa(binary);
}

function pcmToWav(pcm, sampleRate = 24000, channels = 1) {
  const header = new ArrayBuffer(44);
  const view = new DataView(header);

  const byteRate = sampleRate * channels * 2;
  const blockAlign = channels * 2;

  function writeString(offset, value) {
    for (let i = 0; i < value.length; i++) {
      view.setUint8(offset + i, value.charCodeAt(i));
    }
  }

  writeString(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  writeString(8, "WAVE");
  writeString(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, channels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, byteRate, true);
  view.setUint16(32, blockAlign, true);
  view.setUint16(34, 16, true);
  writeString(36, "data");
  view.setUint32(40, pcm.length, true);

  const wav = new Uint8Array(44 + pcm.length);
  wav.set(new Uint8Array(header), 0);
  wav.set(pcm, 44);

  return wav;
}

function getAudio(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  const audioPart = parts.find(
    part => part?.inlineData?.data
  );

  if (!audioPart) {
    throw new Error("صدایی از Gemini دریافت نشد.");
  }

  const originalBase64 = audioPart.inlineData.data;
  const mime = audioPart.inlineData.mimeType || "audio/pcm";
  const normalizedMime = mime.toLowerCase();

  if (
    normalizedMime.includes("audio/pcm") ||
    normalizedMime.includes("audio/l16")
  ) {
    const rateMatch = mime.match(/rate=(\d+)/i);
    const sampleRate = rateMatch
      ? Number(rateMatch[1])
      : 24000;

    const pcm = base64ToBytes(originalBase64);
    const wav = pcmToWav(pcm, sampleRate, 1);

    return {
      audio_base64: bytesToBase64(wav),
      audio_mime_type: "audio/wav",
      sample_rate: sampleRate,
    };
  }

  return {
    audio_base64: originalBase64,
    audio_mime_type: mime,
  };
}

// ترجمه فارسی

async function translateText(text, apiKey) {
  const input = requireText(text);

  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text:
            "متن زیر را دقیق، روان و طبیعی به فارسی معیار ترجمه کن. " +
            "نام اشخاص، اعداد و معنای جمله‌ها را حفظ کن. " +
            "فقط ترجمه را برگردان:\n\n" + input,
        }],
      }],
      generationConfig: {
        temperature: 0.2,
      },
    },
    apiKey
  );

  const translated = getText(result);

  if (!translated) {
    throw new Error("ترجمه خالی دریافت شد.");
  }

  return translated;
}

// تولید صدای فارسی با Gemini

async function speechText(text, apiKey) {
  const input = requireText(text);

  const result = await callGemini(
    SPEECH_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text:
            "Read the following text in natural Persian (Farsi). " +
            "Use clear pronunciation and a natural broadcaster voice. " +
            "Do not translate, summarize, or add any words:\n" + input,
        }],
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          voiceConfig: {
            prebuiltVoiceConfig: {
              voiceName: "Kore",
            },
          },
        },
      },
    },
    apiKey
  );

  return getAudio(result);
}

// تشخیص گفتار از فایل صوتی

async function transcribeAudio(
  audioBase64,
  mimeType,
  apiKey
) {
  const audio = requireAudio(audioBase64);

  const mime =
    typeof mimeType === "string" &&
    mimeType.includes("/")
      ? mimeType
      : "audio/wav";

  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [
          {
            text:
              "گفتار داخل فایل صوتی را دقیق و به زبان اصلی " +
              "پیاده‌سازی کن. فقط متن گفتار را بنویس.",
          },
          {
            inlineData: {
              mimeType: mime,
              data: audio,
            },
          },
        ],
      }],
      generationConfig: {
        temperature: 0.1,
      },
    },
    apiKey
  );

  const transcript = getText(result);

  if (!transcript) {
    throw new Error("گفتاری از فایل صوتی تشخیص داده نشد.");
  }

  return transcript;
}

// دریافت شبکه‌های IPTV

async function getChannels(url) {
  const type =
    url.searchParams.get("type") || "countries";

  const code =
    (url.searchParams.get("code") || "fas").toLowerCase();

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست شبکه معتبر نیست.");
  }

  if (!/^[a-z]{2,3}$/.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست.");
  }

  const playlistUrl =
    `${IPTV_BASE}/${type}/${code}.m3u`;

  const response = await fetch(playlistUrl, {
    headers: {
      "User-Agent": `SAFA-TV/${VERSION}`,
    },
    signal: AbortSignal.timeout(25000),
  });

  if (!response.ok) {
    throw new Error(
      `دریافت شبکه‌ها ناموفق بود: HTTP ${response.status}`
    );
  }

  const playlist = await response.text();

  if (!playlist.trim().startsWith("#EXTM3U")) {
    throw new Error("فهرست M3U معتبر نیست.");
  }

  return new Response(playlist, {
    status: 200,
    headers: {
      ...CORS_HEADERS,
      "Content-Type":
        "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

// مسیر ترجمه

async function handleTranslate(body, env) {
  const key = getApiKey(body, env);

  const translated = await translateText(
    body.text,
    key
  );

  return json({
    success: true,
    translated_text: translated,
    provider: "gemini",
    version: VERSION,
  });
}

// مسیر تولید صدا

async function handleSpeech(body, env) {
  const audio = await speechText(
    body.text,
    getApiKey(body, env)
  );

  return json({
    success: true,
    ...audio,
    provider: "gemini",
    version: VERSION,
  });
}

// مسیر تشخیص گفتار

async function handleTranscribe(body, env) {
  const transcript = await transcribeAudio(
    body.audio_base64,
    body.mime_type || "audio/wav",
    getApiKey(body, env)
  );

  return json({
    success: true,
    original_text: transcript,
    version: VERSION,
  });
}

// مسیر دوبله فایل صوتی ارسالی

async function handleDub(body, env) {
  const key = getApiKey(body, env);

  const originalText = await transcribeAudio(
    body.audio_base64,
    body.mime_type || "audio/wav",
    key
  );

  const translatedText = await translateText(
    originalText,
    key
  );

  const audio = await speechText(
    translatedText,
    key
  );

  return json({
    success: true,
    original_text: originalText,
    translated_text: translatedText,
    ...audio,
    provider: "gemini",
    version: VERSION,
  });
}

// بررسی سلامت سرور

function healthResponse() {
  return json({
    name: "SAFA TV Backend",
    status: "online",
    version: VERSION,
    provider: "Google Gemini",
    models: {
      text: TEXT_MODEL,
      speech: SPEECH_MODEL,
    },
    features: {
      translation: true,
      speech: true,
      transcription: true,
      fileDubbing: true,
      iptv: true,
    },
    endpoints: [
      "GET /",
      "GET /health",
      "GET /channels",
      "POST /translate",
      "POST /speech",
      "POST /transcribe",
      "POST /dub",
    ],
  });
}

// مدیریت درخواست‌ها

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS_HEADERS,
      });
    }

    const url = new URL(request.url);
    const path =
      url.pathname.replace(/\/+$/, "") || "/";

    try {
      if (request.method === "GET") {
        if (path === "/" || path === "/health") {
          return healthResponse();
        }

        if (path === "/channels") {
          return await getChannels(url);
        }

        return json({
          success: false,
          error: "مسیر موردنظر پیدا نشد.",
        }, 404);
      }

      if (request.method === "POST") {
        const body = await readBody(request);

        if (path === "/translate") {
          return await handleTranslate(body, env);
        }

        if (path === "/speech") {
          return await handleSpeech(body, env);
        }

        if (path === "/transcribe") {
          return await handleTranscribe(body, env);
        }

        if (path === "/dub") {
          return await handleDub(body, env);
        }

        return json({
          success: false,
          error: "مسیر موردنظر پیدا نشد.",
        }, 404);
      }

      return json({
        success: false,
        error: "روش درخواست پشتیبانی نمی‌شود.",
      }, 405);

    } catch (error) {
      const message = safeError(error);

      const status =
        message.includes("کلید Gemini وارد نشده") ? 401 :
        message.includes("حجم فایل صوتی") ? 413 :
        message.includes("JSON معتبر") ? 400 :
        502;

      return json({
        success: false,
        error: message,
        version: VERSION,
      }, status);
    }
  },
};
