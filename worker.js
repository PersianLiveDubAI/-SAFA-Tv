
const VERSION = "5.5.0";
const TEXT_MODEL = "gemini-3.8-flash";
const SPEECH_MODEL = "gemini-3.8-flash-lite-tts";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization, x-gemini-api-key",
};

function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS,
      ...extra,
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

const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const safeError = e => String(e?.message || "خطای نامشخص").slice(0, 700);

function requireText(value) {
  if (typeof value !== "string" || !value.trim()) {
    throw new Error("متنی برای پردازش ارسال نشده است.");
  }
  if (value.length > 30000) {
    throw new GeminiError("متن ارسالی بیش از حد مجاز است.", 413);
  }
  return value.trim();
}

async function readBody(request) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > 12 * 1024 * 1024) {
    throw new GeminiError("حجم درخواست بیش از حد مجاز است.", 413);
  }

  try {
    const body = await request.json();
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      throw new Error();
    }
    return body;
  } catch {
    throw new GeminiError("درخواست JSON معتبر نیست.", 400);
  }
}

function retrySeconds(result, message) {
  const retry = (result?.error?.details || []).find(
    x => x?.["@type"]?.includes("RetryInfo")
  );

  if (retry?.retryDelay) {
    const n = parseFloat(retry.retryDelay);
    if (Number.isFinite(n)) return Math.max(1, Math.ceil(n));
  }

  const match = message.match(/retry in\s+([\d.]+)\s*s/i);
  return match ? Math.max(1, Math.ceil(Number(match[1]))) : 30;
}

function textFrom(result) {
  return (result?.candidates?.[0]?.content?.parts || [])
    .filter(p => typeof p.text === "string")
    .map(p => p.text)
    .join("\n")
    .trim();
}

function audioFrom(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];
  const part = parts.find(p => p?.inlineData?.data);

  if (!part) {
    throw new GeminiError("Gemini پاسخ داد اما فایل صوتی تولید نکرد.");
  }

  return {
    audio_base64: part.inlineData.data,
    audio_mime_type: part.inlineData.mimeType || "audio/wav",
  };
}

async function requestGemini(model, payload, key, timeoutMs = 45000) {
  if (!key) {
    throw new GeminiError(
      "کلید Gemini تنظیم نشده است. Secret با نام GEMINI_API_KEY را در Worker ثبت کن.",
      500
    );
  }

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;

  let lastError = "";

  for (let attempt = 0; attempt < 2; attempt++) {
    let response;

    try {
      response = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": key,
        },
        body: JSON.stringify(payload),
        signal: AbortSignal.timeout(timeoutMs),
      });
    } catch (e) {
      lastError = safeError(e);

      if (attempt === 0) {
        await sleep(500);
        continue;
      }

      throw new GeminiError(
        "ارتباط شبکه‌ای با Gemini برقرار نشد: " + lastError,
        504
      );
    }

    const raw = await response.text();
    let result;

    try {
      result = JSON.parse(raw);
    } catch {
      throw new GeminiError("پاسخ غیر JSON از Gemini دریافت شد.");
    }

    if (response.ok) return result;

    const message = result?.error?.message || `HTTP ${response.status}`;

    if (response.status === 429) {
      throw new GeminiError(
        "محدودیت سهمیه Gemini: " + message,
        429,
        retrySeconds(result, message)
      );
    }

    if ([500, 502, 503, 504].includes(response.status)) {
      lastError = message;

      if (attempt === 0) {
        await sleep(700);
        continue;
      }
    } else {
      throw new GeminiError(message, response.status);
    }
  }

  throw new GeminiError(lastError || "سرویس Gemini در دسترس نیست.", 502);
}

async function generateText(input, key, maxOutputTokens = 1024) {
  const result = await requestGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{ text: requireText(input) }],
      }],
      generationConfig: {
        maxOutputTokens,
        temperature: 0.2,
      },
    },
    key,
    45000
  );

  const output = textFrom(result);

  if (!output) {
    throw new GeminiError("پاسخ متنی Gemini خالی است.");
  }

  return output;
}

async function translateText(input, key) {
  const prompt =
    "متن زیر را دقیق، روان و بدون حذف جزئیات به فارسی ترجمه کن. " +
    "فقط متن ترجمه‌شده را بنویس:\n\n" +
    requireText(input);

  return generateText(prompt, key, 2048);
}

/*
 * Gemini TTS:
 * خروجی این مدل از generateContent و responseModalities AUDIO گرفته می‌شود.
 */
async function speechText(input, key, voice = "Kore") {
  const allowedVoices = ["Kore", "Charon", "Puck", "Aoede"];
  const selectedVoice = allowedVoices.includes(voice) ? voice : "Kore";

  const result = await requestGemini(
    SPEECH_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text: requireText(input),
          speechMetadata: {
            style:
              "Speak fluent Persian clearly. Use a natural, neutral " +
              "television dubbing voice at a steady pace.",
          },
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
    key,
    65000
  );

  return audioFrom(result);
}

function validateAudio(audio, mime) {
  if (typeof audio !== "string" || !audio.trim()) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  if (audio.length > 8_000_000) {
    throw new GeminiError("حجم فایل صوتی بیش از حد مجاز است.", 413);
  }

  if (mime && !/^(audio\/|application\/octet-stream)/i.test(mime)) {
    throw new Error("نوع فایل صوتی معتبر نیست.");
  }
}

async function transcribeAudio(audio, mime, key) {
  validateAudio(audio, mime);

  const result = await requestGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [
          {
            text:
              "گفتار موجود در فایل صوتی را دقیق و کامل پیاده‌سازی کن. " +
              "زبان گفتار را حفظ کن. فقط متن شنیده‌شده را بنویس.",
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
        maxOutputTokens: 2048,
        temperature: 0.1,
      },
    },
    key,
    50000
  );

  const output = textFrom(result);

  if (!output) {
    throw new GeminiError("گفتاری در فایل صوتی تشخیص داده نشد.");
  }

  return output;
}

async function translateAudio(audio, mime, key) {
  validateAudio(audio, mime);

  const result = await requestGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [
          {
            text:
              "گفتار فایل صوتی را تشخیص بده و مستقیماً به فارسی روان " +
              "ترجمه کن. فقط ترجمه فارسی را بنویس.",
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
        maxOutputTokens: 2048,
        temperature: 0.2,
      },
    },
    key,
    50000
  );

  const output = textFrom(result);

  if (!output) {
    throw new GeminiError("ترجمه صوتی خالی است.");
  }

  return output;
}

async function runHealthTest(key) {
  const checks = {
    text_generation: { success: false },
    translation: { success: false },
    speech_synthesis: { success: false },
    speech_recognition: { success: false },
  };

  try {
    await generateText("فقط کلمه OK را بنویس.", key, 32);
    checks.text_generation.success = true;
  } catch (e) {
    throw new GeminiError(
      "آزمایش تولید متن ناموفق بود: " + safeError(e),
      e.status || 502,
      e.retryAfter || 0
    );
  }

  try {
    const translated = await translateText("Good morning.", key);
    if (!translated.trim()) throw new Error("ترجمه خالی است.");
    checks.translation.success = true;
  } catch (e) {
    throw new GeminiError(
      "آزمایش موتور ترجمه ناموفق بود: " + safeError(e),
      e.status || 502,
      e.retryAfter || 0
    );
  }

  let speech;

  try {
    speech = await speechText("سلام، این آزمایش صدای فارسی سفاست.", key, "Kore");

    if (!speech.audio_base64) {
      throw new Error("فایل صوتی تولید نشد.");
    }

    checks.speech_synthesis = {
      success: true,
      audio_mime_type: speech.audio_mime_type,
    };
  } catch (e) {
    throw new GeminiError(
      "آزمایش موتور دوبله ناموفق بود: " + safeError(e),
      e.status || 502,
      e.retryAfter || 0
    );
  }

  try {
    const recognized = await transcribeAudio(
      speech.audio_base64,
      speech.audio_mime_type || "audio/wav",
      key
    );

    if (!recognized.trim()) {
      throw new Error("تشخیص گفتار خروجی خالی داشت.");
    }

    checks.speech_recognition = {
      success: true,
      test_text: recognized.slice(0, 200),
    };
  } catch (e) {
    throw new GeminiError(
      "آزمایش موتور تشخیص گفتار ناموفق بود: " + safeError(e),
      e.status || 502,
      e.retryAfter || 0
    );
  }

  return checks;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }

    const path =
      new URL(request.url).pathname.replace(/\/+$/, "") || "/";

    if (
      request.method === "GET" &&
      (path === "/" || path === "/health")
    ) {
      return json({
        name: "SAFA TV Backend",
        status: "online",
        version: VERSION,
        provider: "Google Gemini",
        models: {
          text: TEXT_MODEL,
          speech: SPEECH_MODEL,
        },
        note:
          "برای آزمایش واقعی چهار موتور، از POST /health استفاده کنید.",
      });
    }

    if (request.method !== "POST") {
      return json({
        success: false,
        error: "مسیر پیدا نشد یا روش درخواست پشتیبانی نمی‌شود.",
      }, 404);
    }

    try {
      const body = await readBody(request);

      const headerKey =
        request.headers.get("x-gemini-api-key") || "";

      const key =
        headerKey.trim() ||
        (typeof env.GEMINI_API_KEY === "string"
          ? env.GEMINI_API_KEY.trim()
          : "");

      if (!key) {
        throw new GeminiError(
          "کلید Gemini موجود نیست. کلید را در Worker با نام GEMINI_API_KEY ثبت کن.",
          500
        );
      }

      if (path === "/health") {
        const engines = await runHealthTest(key);

        return json({
          success: true,
          connected: true,
          text: "متصل",
          provider: "Google Gemini",
          engines,
          version: VERSION,
        });
      }

      if (path === "/generate") {
        const text = await generateText(body.text, key);

        return json({
          success: true,
          text,
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/translate") {
        const translated = await translateText(body.text, key);

        return json({
          success: true,
          translated_text: translated,
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/speech") {
        const audio = await speechText(
          body.text,
          key,
          body.voice
        );

        return json({
          success: true,
          ...audio,
          provider: "gemini",
          version: VERSION,
        });
      }

      if (path === "/transcribe") {
        const original = await transcribeAudio(
          body.audio_base64,
          body.mime_type,
          key
        );

        return json({
          success: true,
          original_text: original,
          version: VERSION,
        });
      }

      if (path === "/dub") {
        let originalText;

        try {
          originalText = await transcribeAudio(
            body.audio_base64,
            body.mime_type,
            key
          );
        } catch (e) {
          throw new GeminiError(
            "مرحله ۱/۳ ـ تشخیص گفتار ناموفق بود: " + safeError(e),
            e.status || 502,
            e.retryAfter || 0
          );
        }

        let translatedText;

        try {
          translatedText = await translateText(originalText, key);
        } catch (e) {
          throw new GeminiError(
            "مرحله ۲/۳ ـ ترجمه ناموفق بود: " + safeError(e),
            e.status || 502,
            e.retryAfter || 0
          );
        }

        let audio;

        try {
          audio = await speechText(
            translatedText,
            key,
            body.voice
          );
        } catch (e) {
          throw new GeminiError(
            "مرحله ۳/۳ ـ تولید صدای دوبله ناموفق بود: " + safeError(e),
            e.status || 502,
            e.retryAfter || 0
          );
        }

        return json({
          success: true,
          stages: {
            speech_recognition: true,
            translation: true,
            speech_synthesis: true,
          },
          original_text: originalText,
          translated_text: translatedText,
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
      const status =
        error instanceof GeminiError ? error.status : 502;
      const retry =
        error instanceof GeminiError ? error.retryAfter : 0;

      return json({
        success: false,
        error: message,
        retry_after: retry,
        version: VERSION,
      }, status, retry
        ? { "Retry-After": String(retry) }
        : {});
    }
  },
};
