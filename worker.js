const VERSION = "4.8.1";

const TEXT_MODEL = "gemini-3.8-flash";
const SPEECH_MODEL = "gemini-3.8-flash-tts";
const IPTV_BASE = "https://iptv-org.github.io/iptv";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS,
      ...extraHeaders,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

class GeminiError extends Error {
  constructor(message, status = 502, retryAfter = 0) {
    super(message);
    this.status = status;
    this.retryAfter = retryAfter;
  }
}

function safeError(error) {
  return String(error?.message || "خطای نامشخص").slice(0, 700);
}

function getRetrySeconds(result, message) {
  const details = result?.error?.details || [];
  const retry = details.find(x =>
    x["@type"]?.includes("RetryInfo")
  );

  if (retry?.retryDelay) {
    const n = parseFloat(retry.retryDelay);
    if (Number.isFinite(n)) return Math.max(1, Math.ceil(n));
  }

  const match = message.match(/retry in\s+([\d.]+)\s*s/i);
  return match ? Math.max(1, Math.ceil(Number(match[1]))) : 30;
}

function requireText(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("متنی برای پردازش ارسال نشده است.");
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

function getText(result) {
  return (result?.candidates?.[0]?.content?.parts || [])
    .filter(x => typeof x.text === "string")
    .map(x => x.text)
    .join("\n")
    .trim();
}

function getAudio(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];
  const part = parts.find(x => x?.inlineData?.data);

  if (!part) {
    throw new Error("صدای تولیدشده در پاسخ Gemini وجود ندارد.");
  }

  return {
    audio_base64: part.inlineData.data,
    audio_mime_type: part.inlineData.mimeType || "audio/wav",
  };
}

async function callGemini(model, payload, key) {
  if (!key) {
    throw new GeminiError("کلید API سرور تنظیم نشده است.", 500);
  }

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;

  let lastMessage = "";

  for (let attempt = 0; attempt < 3; attempt++) {
    let response;

    try {
      response = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": key,
        },
        body: JSON.stringify(payload),
      });
    } catch (error) {
      lastMessage = safeError(error);

      if (attempt < 2) {
        await new Promise(resolve =>
          setTimeout(resolve, 1000 * (attempt + 1))
        );
        continue;
      }

      throw new GeminiError(
        "ارتباط با گوگل برقرار نشد: " + lastMessage
      );
    }

    const raw = await response.text();
    let result;

    try {
      result = JSON.parse(raw);
    } catch {
      throw new GeminiError("پاسخ نامعتبر از Gemini دریافت شد.");
    }

    if (response.ok) return result;

    const message =
      result?.error?.message || `HTTP ${response.status}`;

    if (response.status === 429) {
      throw new GeminiError(
        "سهمیه Gemini تکمیل شده است. " + message,
        429,
        getRetrySeconds(result, message)
      );
    }

    if ([500, 502, 503, 504].includes(response.status)) {
      lastMessage = message;

      if (attempt < 2) {
        await new Promise(resolve =>
          setTimeout(resolve, 1000 * (attempt + 1))
        );
        continue;
      }
    } else {
      throw new GeminiError(message, response.status);
    }
  }

  throw new GeminiError(
    lastMessage || "سرویس Gemini در دسترس نیست."
  );
}

async function generateText(text, key) {
  const result = await callGemini(TEXT_MODEL, {
    contents: [{
      role: "user",
      parts: [{ text: requireText(text) }],
    }],
    generationConfig: {
      temperature: 0.3,
      maxOutputTokens: 2048,
    },
  }, key);

  const output = getText(result);

  if (!output) {
    throw new Error("پاسخ متنی خالی است.");
  }

  return output;
}

async function translateText(text, key) {
  return generateText(
    "متن زیر را دقیق و روان به فارسی ترجمه کن. فقط ترجمه را بنویس:\n\n" +
    requireText(text),
    key
  );
}

async function speechText(text, key, voice = "Kore") {
  const selectedVoice = ["Kore", "Charon"].includes(voice)
    ? voice
    : "Kore";

  const result = await callGemini(SPEECH_MODEL, {
    contents: [{
      role: "user",
      parts: [{ text: requireText(text) }],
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
  }, key);

  return getAudio(result);
}

async function transcribeAudio(audio, mime, key) {
  if (typeof audio !== "string" || !audio.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (audio.length > 8000000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  const result = await callGemini(TEXT_MODEL, {
    contents: [{
      role: "user",
      parts: [
        {
          text: "گفتار فایل صوتی را دقیقاً پیاده‌سازی کن. فقط متن را بنویس.",
        },
        {
          inlineData: {
            mimeType: mime || "audio/wav",
            data: audio,
          },
        },
      ],
    }],
  }, key);

  const output = getText(result);

  if (!output) {
    throw new Error("گفتاری تشخیص داده نشد.");
  }

  return output;
}

async function translateAudio(audio, mime, key) {
  if (typeof audio !== "string" || !audio.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (audio.length > 8000000) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است.");
  }

  const result = await callGemini(TEXT_MODEL, {
    contents: [{
      role: "user",
      parts: [
        {
          text:
            "صدای فایل را تشخیص بده و مستقیماً به فارسی روان ترجمه کن. " +
            "فقط ترجمه فارسی را بنویس.",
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
  }, key);

  return getText(result);
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "countries";
  const code = (url.searchParams.get("code") || "fas").toLowerCase();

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

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS,
      });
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
            provider: "Google Gemini",
            models: {
              text: TEXT_MODEL,
              speech: SPEECH_MODEL,
            },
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

      const body = await readBody(request);

      // کلید فقط از Secret سرور خوانده می‌شود.
      // هیچ کلیدی از اپلیکیشن دریافت یا پذیرفته نمی‌شود.
      const key = env.GEMINI_API_KEY;

      if (typeof key !== "string" || !key.trim()) {
        throw new GeminiError(
          "Secret با نام GEMINI_API_KEY تنظیم نشده است.",
          500
        );
      }

      if (path === "/generate") {
        return json({
          success: true,
          text: await generateText(body.text, key),
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/translate") {
        return json({
          success: true,
          translated_text: await translateText(body.text, key),
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/speech") {
        return json({
          success: true,
          ...await speechText(body.text, key, body.voice),
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/transcribe") {
        return json({
          success: true,
          original_text: await transcribeAudio(
            body.audio_base64,
            body.mime_type,
            key
          ),
          version: VERSION,
        });
      }

      if (path === "/dub") {
        const translated = await translateAudio(
          body.audio_base64,
          body.mime_type,
          key
        );

        if (!translated) {
          throw new Error("ترجمه صوتی خالی است.");
        }

        const audio = await speechText(
          translated,
          key,
          body.voice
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

      const status = error instanceof GeminiError
        ? error.status
        : message.includes("JSON معتبر") ? 400
        : message.includes("حجم فایل صوتی") ? 413
        : 502;

      const retry = error instanceof GeminiError
        ? error.retryAfter
        : 0;

      return json({
        success: false,
        error: message,
        retry_after: retry,
        version: VERSION,
      }, status, retry > 0
        ? { "Retry-After": String(retry) }
        : {}
      );
    }
  },
};
