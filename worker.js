const VERSION = "4.5.0";

const TEXT_MODEL = "gemini-3.8-flash";
const SPEECH_MODEL = "gemini-3.8-flash-tts";
const IPTV_BASE = "https://iptv-org.github.io/iptv";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400",
};

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

function getApiKey(body) {
  // هر نصب فقط از کلید شخصی ارسال‌شده توسط همان کاربر استفاده می‌کند.
  const key = body?.api_key || "";
  return typeof key === "string" ? key.trim() : "";
}

async function readBody(request) {
  try {
    const body = await request.json();
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      throw new Error("بدنه درخواست باید یک شیء JSON باشد.");
    }
    return body;
  } catch {
    throw new Error("درخواست JSON معتبر نیست.");
  }
}

function safeErrorMessage(error) {
  const message = String(error?.message || "خطای ناشناخته");
  return message.length > 700 ? `${message.slice(0, 700)}…` : message;
}

async function callGemini(model, payload, apiKey) {
  if (!apiKey) throw new Error("کلید Gemini وارد نشده است.");

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/` +
    `${encodeURIComponent(model)}:generateContent`;

  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": apiKey,
    },
    body: JSON.stringify(payload),
  });

  const raw = await response.text();
  let result;
  try {
    result = raw ? JSON.parse(raw) : {};
  } catch {
    throw new Error(`پاسخ نامعتبر از Gemini (HTTP ${response.status}).`);
  }

  if (!response.ok) {
    const message = result?.error?.message || `خطای Gemini: ${response.status}`;
    throw new Error(message);
  }
  return result;
}

function getText(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];
  return parts
    .filter((part) => typeof part.text === "string")
    .map((part) => part.text)
    .join("\n")
    .trim();
}

function getAudio(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];
  const audioPart = parts.find((part) => part?.inlineData?.data);

  if (!audioPart) {
    const reason = result?.candidates?.[0]?.finishReason;
    throw new Error(
      reason
        ? `خروجی صوتی دریافت نشد (علت: ${reason}).`
        : "صدایی از Gemini دریافت نشد."
    );
  }

  return {
    audio_base64: audioPart.inlineData.data,
    audio_mime_type: audioPart.inlineData.mimeType || "audio/wav",
  };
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
  // جلوگیری از درخواست‌های بسیار بزرگ و خطای حافظه در Worker
  if (value.length > 8_000_000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }
  return value.trim();
}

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
            "فقط ترجمه را برگردان و هیچ توضیحی اضافه نکن:\n\n" + input,
        }],
      }],
      generationConfig: { temperature: 0.2 },
    },
    apiKey
  );

  const translated = getText(result);
  if (!translated) throw new Error("ترجمه خالی دریافت شد.");
  return translated;
}

async function speechText(text, apiKey, voiceName = "Kore") {
  const input = requireText(text);
  const result = await callGemini(
    SPEECH_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text: input,
          speechMetadata: { style: "گویندگی فارسی طبیعی، روشن و روان با تلفظ دقیق" },
        }],
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          languageCode: "fa-IR",
          voiceConfig: {
            prebuiltVoiceConfig: { voiceName: ["Kore", "Charon"].includes(voiceName) ? voiceName : "Kore" },
          },
        },
      },
    },
    apiKey
  );

  return getAudio(result);
}

async function transcribeAudio(audioBase64, mimeType, apiKey) {
  const audio = requireAudio(audioBase64);
  const allowedMime = typeof mimeType === "string" && mimeType.includes("/")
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
              "گفتار داخل فایل صوتی را دقیق و به زبان اصلی پیاده‌سازی کن. " +
              "فقط متن گفتار را بنویس؛ توضیح، ترجمه یا برچسب اضافه نکن.",
          },
          {
            inlineData: { mimeType: allowedMime, data: audio },
          },
        ],
      }],
      generationConfig: { temperature: 0.1 },
    },
    apiKey
  );

  const transcript = getText(result);
  if (!transcript) throw new Error("گفتاری از فایل صوتی تشخیص داده نشد.");
  return transcript;
}

// یک درخواست Gemini برای شنیدن صدای اصلی و برگرداندن ترجمه فارسی؛
// سپس فقط یک درخواست TTS برای ساخت صدای دوبله انجام می‌شود.
async function translateAudioToPersian(audioBase64, mimeType, apiKey) {
  const audio = requireAudio(audioBase64);
  const allowedMime = typeof mimeType === "string" && mimeType.includes("/")
    ? mimeType : "audio/wav";
  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{ role: "user", parts: [
        { text: "گفتار داخل فایل صوتی را تشخیص بده و مستقیماً به فارسی روان و طبیعی ترجمه کن. فقط متن نهایی فارسی را برگردان؛ متن زبان اصلی یا توضیح اضافه نکن. اگر گفتاری وجود ندارد، پاسخ خالی بده." },
        { inlineData: { mimeType: allowedMime, data: audio } }
      ] }],
      generationConfig: { temperature: 0.1 },
    },
    apiKey
  );
  return getText(result);
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "countries";
  const code = (url.searchParams.get("code") || "fas").toLowerCase();

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست شبکه معتبر نیست.");
  }
  if (!/^[a-z]{2,3}$/.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست.");
  }

  const playlistUrl = `${IPTV_BASE}/${type}/${code}.m3u`;
  const response = await fetch(playlistUrl, {
    headers: { "User-Agent": `SAFA-TV/${VERSION}` },
    cf: { cacheTtl: 300, cacheEverything: true },
  });

  if (!response.ok) {
    throw new Error(`دریافت فهرست شبکه‌ها ناموفق بود (HTTP ${response.status}).`);
  }

  const playlist = await response.text();
  if (!playlist.trim().startsWith("#EXTM3U")) {
    throw new Error("فهرست دریافتی قالب M3U معتبر ندارد.");
  }

  return new Response(playlist, {
    status: 200,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "public, max-age=300",
    },
  });
}

async function generateText(text, apiKey) {
  const input = requireText(text);
  const result = await callGemini(
    TEXT_MODEL,
    { contents: [{ role: "user", parts: [{ text: input }] }] },
    apiKey
  );
  const output = getText(result);
  if (!output) throw new Error("پاسخ متنی Gemini خالی است.");
  return output;
}

async function handleGenerate(body, env) {
  const output = await generateText(body.text || "", getApiKey(body));
  return json({ success: true, text: output, provider: "gemini", version: VERSION });
}

async function handleTranslate(body, env) {
  const translated = await translateText(body.text || "", getApiKey(body));
  return json({
    success: true,
    translated_text: translated,
    provider: "gemini",
    version: VERSION,
  });
}

async function handleSpeech(body, env) {
  const audio = await speechText(body.text || "", getApiKey(body), body.voice || "Kore");
  return json({
    success: true,
    ...audio,
    provider: "gemini",
    version: VERSION,
  });
}

async function handleTranscribe(body, env) {
  const transcript = await transcribeAudio(
    body.audio_base64,
    body.mime_type || "audio/wav",
    getApiKey(body)
  );
  return json({
    success: true,
    original_text: transcript,
    version: VERSION,
  });
}

async function handleDub(body, env) {
  const apiKey = getApiKey(body);
  // به‌جای دو درخواست جداگانه تشخیص گفتار و ترجمه، هر دو در یک درخواست انجام می‌شوند.
  const translatedText = await translateAudioToPersian(
    body.audio_base64,
    body.mime_type || "audio/wav",
    apiKey
  );
  if (!translatedText) {
    return json({ success: true, original_text: "", translated_text: "", audio_base64: "", audio_mime_type: "audio/wav", provider: "gemini", version: VERSION });
  }
  const audio = await speechText(translatedText, apiKey, body.voice || "Kore");

  return json({
    success: true,
    original_text: "",
    translated_text: translatedText,
    ...audio,
    provider: "gemini",
    version: VERSION,
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    try {
      if (request.method === "GET") {
        if (path === "/" || path === "/health") {
          return json({
            name: "SAFA TV Backend",
            status: "online",
            version: VERSION,
            provider: "Google Gemini · کلید اختصاصی هر کاربر",
            models: { text: TEXT_MODEL, speech: SPEECH_MODEL },
            endpoints: [
              "GET /health",
              "GET /channels?type=countries&code=de",
              "GET /channels?type=languages&code=fas",
              "POST /generate",
              "POST /translate",
              "POST /speech",
              "POST /transcribe",
              "POST /dub",
            ],
          });
        }
        if (path === "/channels") return await getChannels(url);
        return json({ success: false, error: "مسیر موردنظر پیدا نشد." }, 404);
      }

      if (request.method === "POST") {
        const body = await readBody(request);
        if (path === "/generate") return await handleGenerate(body, env);
        if (path === "/translate") return await handleTranslate(body, env);
        if (path === "/speech") return await handleSpeech(body, env);
        if (path === "/transcribe") return await handleTranscribe(body, env);
        if (path === "/dub") return await handleDub(body, env);
        return json({ success: false, error: "مسیر موردنظر پیدا نشد." }, 404);
      }

      return json(
        { success: false, error: "روش درخواست پشتیبانی نمی‌شود." },
        405,
        { Allow: "GET, POST, OPTIONS" }
      );
    } catch (error) {
      const message = safeErrorMessage(error);
      const status =
        message.includes("کلید Gemini وارد نشده") ? 401 :
        message.includes("حجم فایل صوتی") ? 413 :
        message.includes("JSON معتبر") ? 400 : 502;

      return json({
        success: false,
        error: message,
        version: VERSION,
      }, status);
    }
  },
};
