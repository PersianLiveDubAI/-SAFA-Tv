const VERSION = "4.6.0";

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

// ارتباط با Gemini همراه با تلاش مجدد برای خطاهای موقت
async function callGemini(model, payload, key) {
  if (!key) throw new Error("کلید Gemini وارد نشده است.");

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/` +
    `${model}:generateContent`;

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
        throw new Error(`پاسخ نامعتبر Gemini: HTTP ${response.status}`);
      }

      if (response.ok) return result;

      const message =
        result?.error?.message || `Gemini HTTP ${response.status}`;

      lastError = message;

      // فقط خطاهای موقت دوباره امتحان شوند.
      if (
        response.status !== 429 &&
        response.status !== 500 &&
        response.status !== 502 &&
        response.status !== 503 &&
        response.status !== 504
      ) {
        throw new Error(message);
      }

    } catch (error) {
      lastError = safeError(error);

      if (
        !lastError.includes("429") &&
        !lastError.includes("500") &&
        !lastError.includes("502") &&
        !lastError.includes("503") &&
        !lastError.includes("504")
      ) {
        throw error;
      }
    }

    if (attempt < 2) {
      await new Promise(resolve =>
        setTimeout(resolve, 1200 * (attempt + 1))
      );
    }
  }

  throw new Error(lastError || "سرویس Gemini موقتاً در دسترس نیست.");
}

function getText(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];

  return parts
    .filter(p => typeof p.text === "string")
    .map(p => p.text)
    .join("\n")
    .trim();
}

function getAudio(result) {
  const parts = result?.candidates?.[0]?.content?.parts || [];

  const part = parts.find(p => p?.inlineData?.data);

  if (!part) {
    const reason = result?.candidates?.[0]?.finishReason;
    throw new Error(
      reason
        ? `صدایی تولید نشد: ${reason}`
        : "Gemini صدایی برنگرداند."
    );
  }

  return {
    audio_base64: part.inlineData.data,
    audio_mime_type: part.inlineData.mimeType || "audio/wav",
  };
}

async function generateText(text, key) {
  const result = await callGemini(
    TEXT_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{ text: requireText(text) }],
      }],
      generationConfig: {
        temperature: 0.3,
        maxOutputTokens: 2048,
      },
    },
    key
  );

  const output = getText(result);
  if (!output) throw new Error("پاسخ متنی Gemini خالی است.");

  return output;
}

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
            "فقط ترجمه را بنویس:\n\n" + requireText(text),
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
  if (!output) throw new Error("ترجمه خالی دریافت شد.");

  return output;
}

// تولید صدای فارسی با Gemini TTS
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

// تشخیص گفتار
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
              "گفتار داخل فایل صوتی را دقیقاً به زبان اصلی پیاده‌سازی کن. " +
              "فقط متن گفتار را بنویس.",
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
  if (!output) throw new Error("گفتاری تشخیص داده نشد.");

  return output;
}

// تشخیص و ترجمه مستقیم صدای شبکه به فارسی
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
              "صدای داخل فایل را بشنو، گفتار را تشخیص بده و مستقیماً " +
              "به فارسی روان و طبیعی ترجمه کن. " +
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
      cf: {
        cacheTtl: 300,
        cacheEverything: true,
      },
    }
  );

  if (!response.ok) {
    throw new Error(`دریافت شبکه‌ها ناموفق بود: ${response.status}`);
  }

  const playlist = await response.text();

  if (!playlist.trim().startsWith("#EXTM3U")) {
    throw new Error("فهرست شبکه معتبر نیست.");
  }

  return new Response(playlist, {
    headers: {
      ...CORS,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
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

      const body = await readBody(request);
      const key = getKey(body);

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
          ...await speechText(
            body.text,
            key,
            body.voice || "Kore"
          ),
          provider: "gemini",
          version: VERSION,
        });
      }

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

      if (path === "/dub") {
        const translated = await translateAudio(
          body.audio_base64,
          body.mime_type || "audio/wav",
          key
        );

        if (!translated) {
          return json({
            success: true,
            translated_text: "",
            audio_base64: "",
            audio_mime_type: "audio/wav",
            provider: "gemini",
            version: VERSION,
          });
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
