const VERSION = "4.7.0";

const TEXT_MODEL = "gemini-3.8-flash";
const SPEECH_MODEL = "gemini-3.8-flash-tts";
const IPTV_BASE = "https://iptv-org.github.io/iptv";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

class GeminiRequestError extends Error {
  constructor(message, status = 502, retryAfter = 0) {
    super(message);
    this.status = status;
    this.retryAfter = retryAfter;
  }
}

function getKey(body) {
  return typeof body?.api_key === "string"
    ? body.api_key.trim()
    : "";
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

function safeError(error) {
  return String(error?.message || "خطای ناشناخته").slice(0, 700);
}

function getRetrySeconds(result, message) {
  const details = result?.error?.details || [];

  const retryInfo = details.find(item =>
    item["@type"]?.includes("RetryInfo")
  );

  if (retryInfo?.retryDelay) {
    const seconds = parseFloat(retryInfo.retryDelay);

    if (Number.isFinite(seconds)) {
      return Math.ceil(seconds);
    }
  }

  const match = message.match(/retry in\s+([\d.]+)\s*s/i);

  return match ? Math.ceil(Number(match[1])) : 10;
}

// اتصال به Gemini با مدیریت محدودیت سهمیه
async function callGemini(model, payload, key) {
  if (!key) {
    throw new GeminiRequestError(
      "کلید Gemini وارد نشده است.",
      401
    );
  }

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;

  let lastError = "";

  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const response = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": key,
        },
        body: JSON.stringify(payload),
      });

      const raw = await response.text();

      let result;

      try {
        result = JSON.parse(raw);
      } catch {
        throw new GeminiRequestError(
          `پاسخ نامعتبر Gemini: HTTP ${response.status}`,
          response.status
        );
      }

      if (response.ok) {
        return result;
      }

      const message =
        result?.error?.message ||
        `Gemini HTTP ${response.status}`;

      // خطای سهمیه؛ بدون ارسال مجدد درخواست
      if (response.status === 429) {
        throw new GeminiRequestError(
          "سهمیه درخواست Gemini تکمیل شده است. " + message,
          429,
          getRetrySeconds(result, message)
        );
      }

      // خطاهای موقت سرور
      if (
        [500, 502, 503, 504].includes(response.status) &&
        attempt < 2
      ) {
        lastError = message;

        await new Promise(resolve =>
          setTimeout(resolve, 1000 * (attempt + 1))
        );

        continue;
      }

      throw new GeminiRequestError(
        message,
        response.status
      );

    } catch (error) {
      if (error instanceof GeminiRequestError) {
        if (
          error.status !== 500 &&
          error.status !== 502 &&
          error.status !== 503 &&
          error.status !== 504
        ) {
          throw error;
        }
      }

      lastError = safeError(error);

      if (attempt < 2) {
        await new Promise(resolve =>
          setTimeout(resolve, 1000 * (attempt + 1))
        );
      }
    }
  }

  throw new GeminiRequestError(
    lastError || "سرویس Gemini موقتاً در دسترس نیست.",
    502
  );
}

// استخراج متن پاسخ Gemini
function getText(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  return parts
    .filter(part => typeof part.text === "string")
    .map(part => part.text)
    .join("\n")
    .trim();
}

// استخراج فایل صوتی
function getAudio(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  const part = parts.find(
    item => item?.inlineData?.data
  );

  if (!part) {
    const reason =
      result?.candidates?.[0]?.finishReason;

    throw new Error(
      reason
        ? `صدایی تولید نشد: ${reason}`
        : "Gemini صدایی برنگرداند."
    );
  }

  return {
    audio_base64: part.inlineData.data,
    audio_mime_type:
      part.inlineData.mimeType || "audio/wav",
  };
}

// تولید متن هوش مصنوعی
async function generateText(text, key) {
  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text: requireText(text),
        }],
      }],
      generationConfig: {
        temperature: 0.3,
        maxOutputTokens: 2048,
      },
    },
    key
  );

  const output = getText(result);

  if (!output) {
    throw new Error("پاسخ متنی Gemini خالی است.");
  }

  return output;
}

// ترجمه فارسی
async function translateText(text, key) {
  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text:
            "متن زیر را دقیق و روان به فارسی معیار ترجمه کن. " +
            "معنای جمله‌ها، نام‌ها و اعداد را حفظ کن. " +
            "فقط ترجمه را بنویس:\n\n" +
            requireText(text),
        }],
      }],
      generationConfig: {
        temperature: 0.2,
        maxOutputTokens: 4096,
      },
    },
    key
  );

  const output = getText(result);

  if (!output) {
    throw new Error("ترجمه خالی دریافت شد.");
  }

  return output;
}

// تولید صدای زن یا مرد
async function speechText(text, key, voice = "Kore") {
  const selectedVoice = ["Kore", "Charon"].includes(voice)
    ? voice
    : "Kore";

  const result = await callGemini(
    SPEECH_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text: requireText(text),
        }],
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          voiceConfig: {
            prebuiltVoiceConfig: {
              voiceName: selectedVoice,
            },
          },
        },
      },
    },
    key
  );

  return getAudio(result);
}

// تبدیل صوت به متن
async function transcribeAudio(audio, mime, key) {
  if (typeof audio !== "string" || !audio.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (audio.length > 8000000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [
          {
            text:
              "گفتار داخل فایل صوتی را دقیقاً به زبان اصلی " +
              "پیاده‌سازی کن. فقط متن گفتار را بنویس.",
          },
          {
            inlineData: {
              mimeType: mime || "audio/wav",
              data: audio,
            },
          },
        ],
      }],
    },
    key
  );

  const output = getText(result);

  if (!output) {
    throw new Error("گفتاری تشخیص داده نشد.");
  }

  return output;
}

// ترجمه مستقیم صدای شبکه به فارسی
async function translateAudio(audio, mime, key) {
  if (typeof audio !== "string" || !audio.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (audio.length > 8000000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [
          {
            text:
              "صدای داخل فایل را بشنو، گفتار را تشخیص بده " +
              "و مستقیماً به فارسی روان و طبیعی ترجمه کن. " +
              "فقط ترجمه فارسی را برگردان.",
          },
          {
            inlineData: {
              mimeType: mime || "audio/wav",
              data: audio,
            },
          },
        ],
      }],
      generationConfig: {
        temperature: 0.2,
        maxOutputTokens: 2048,
      },
    },
    key
  );

  return getText(result);
}

// دریافت فهرست شبکه‌های IPTV
async function getChannels(url) {
  const type =
    url.searchParams.get("type") || "countries";

  const code =
    (url.searchParams.get("code") || "fas").toLowerCase();

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست معتبر نیست.");
  }

  if (!/^[a-z]{2,3}$/.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست.");
  }

  const response = await fetch(
    `${IPTV_BASE}/${type}/${code}.m3u`,
    {
      headers: {
        "User-Agent": `SAFA-TV/${VERSION}`,
      },
      cf: {
        cacheTtl: 300,
        cacheEverything: true,
      },
    }
  );

  if (!response.ok) {
    throw new Error(
      `دریافت شبکه‌ها ناموفق بود: ${response.status}`
    );
  }

  const playlist = await response.text();

  if (!playlist.trim().startsWith("#EXTM3U")) {
    throw new Error("فهرست شبکه معتبر نیست.");
  }

  return new Response(playlist, {
    headers: {
      ...CORS,
      "Content-Type":
        "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "public, max-age=300",
    },
  });
}

// مسیر اصلی Worker
export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS,
      });
    }

    const url = new URL(request.url);

    const path =
      url.pathname.replace(/\/+$/, "") || "/";

    try {
      // درخواست‌های GET
      if (request.method === "GET") {
        if (path === "/" || path === "/health") {
          return json({
            name: "SAFA TV Backend",
            status: "online",
            version: VERSION,
            provider: "Google Gemini",

            models: {
              text: TEXT_MODEL,
              speech: SPEECH_MODEL,
            },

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

        if (path === "/channels") {
          return await getChannels(url);
        }

        return json({
          success: false,
          error: "مسیر پیدا نشد.",
        }, 404);
      }

      if (request.method !== "POST") {
        return json({
          success: false,
          error: "روش درخواست پشتیبانی نمی‌شود.",
        }, 405);
      }

      // دریافت اطلاعات درخواست
      const body = await readBody(request);
      const key = getKey(body);

      // تولید متن
      if (path === "/generate") {
        return json({
          success: true,
          text: await generateText(body.text, key),
          provider: "gemini",
          version: VERSION,
        });
      }

      // ترجمه متن
      if (path === "/translate") {
        return json({
          success: true,
          translated_text: await translateText(body.text, key),
          provider: "gemini",
          version: VERSION,
        });
      }

      // تولید صدا
      if (path === "/speech") {
        return json({
          success: true,
          ...await speechText(
            body.text,
            key,
            body.voice || "Kore"
          ),
          provider: "gemini",
          version: VERSION,
        });
      }

      // تبدیل صدا به متن
      if (path === "/transcribe") {
        return json({
          success: true,
          original_text: await transcribeAudio(
            body.audio_base64,
            body.mime_type || "audio/wav",
            key
          ),
          version: VERSION,
        });
      }

      // ترجمه صدا و تولید دوبله فارسی
      if (path === "/dub") {
        const translated = await translateAudio(
          body.audio_base64,
          body.mime_type || "audio/wav",
          key
        );

        if (!translated) {
          throw new Error("ترجمه صوتی دریافت نشد.");
        }

        const audio = await speechText(
          translated,
          key,
          body.voice || "Kore"
        );

        return json({
          success: true,
          original_text: "",
          translated_text: translated,
          ...audio,
          provider: "gemini",
          version: VERSION,
        });
      }

      return json({
        success: false,
        error: "مسیر پیدا نشد.",
      }, 404);

    } catch (error) {
      const message = safeError(error);

      const status = error instanceof GeminiRequestError
        ? error.status
        : message.includes("JSON معتبر") ? 400
        : message.includes("حجم فایل صوتی") ? 413
        : 502;

      return json({
        success: false,
        error: message,
        retry_after: error.retryAfter || 0,
        version: VERSION,
      }, status);
    }
  },
};
