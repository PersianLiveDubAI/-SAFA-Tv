const VERSION = "5.1.0";
const TEXT_MODEL = "gemini-3.8-flash";
const SPEECH_MODEL = "gemini-3.8-flash-tts";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization, x-gemini-api-key",
};

function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, ...extra, "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}

class GeminiError extends Error {
  constructor(message, status = 502, retryAfter = 0) {
    super(message); this.status = status; this.retryAfter = retryAfter;
  }
}

const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms));
const safeError = (e) => String(e?.message || "خطای نامشخص").slice(0, 700);

function requireText(value) {
  if (typeof value !== "string" || !value.trim()) throw new Error("متنی برای پردازش ارسال نشده است.");
  if (value.length > 30000) throw new Error("متن ارسالی بیش از حد مجاز است.");
  return value.trim();
}

async function readBody(request) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > 12 * 1024 * 1024) throw new GeminiError("حجم درخواست بیش از حد مجاز است.", 413);
  try {
    const body = await request.json();
    if (!body || typeof body !== "object" || Array.isArray(body)) throw new Error();
    return body;
  } catch { throw new GeminiError("درخواست JSON معتبر نیست.", 400); }
}

function retrySeconds(result, message) {
  const retry = (result?.error?.details || []).find(x => x?.["@type"]?.includes("RetryInfo"));
  if (retry?.retryDelay) {
    const n = parseFloat(retry.retryDelay);
    if (Number.isFinite(n)) return Math.max(1, Math.ceil(n));
  }
  const match = message.match(/retry in\s+([\d.]+)\s*s/i);
  return match ? Math.max(1, Math.ceil(Number(match[1]))) : 30;
}

function textFrom(result) {
  return (result?.candidates?.[0]?.content?.parts || []).filter(p => typeof p.text === "string").map(p => p.text).join("\n").trim();
}

function audioFrom(result) {
  const part = (result?.candidates?.[0]?.content?.parts || []).find(p => p?.inlineData?.data);
  if (!part) throw new Error("صدای تولیدشده در پاسخ Gemini وجود ندارد.");
  return { audio_base64: part.inlineData.data, audio_mime_type: part.inlineData.mimeType || "audio/L16;rate=24000" };
}

async function callGemini(model, payload, key) {
  if (!key) throw new GeminiError("Secret با نام GEMINI_API_KEY تنظیم نشده است.", 500);
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
  let last = "";
  for (let attempt = 0; attempt < 3; attempt++) {
    let response;
    try {
      response = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": key },
        body: JSON.stringify(payload),
      });
    } catch (e) {
      last = safeError(e);
      if (attempt < 2) { await sleep(700 * (attempt + 1)); continue; }
      throw new GeminiError("ارتباط شبکه‌ای با گوگل برقرار نشد: " + last);
    }
    const raw = await response.text();
    let result;
    try { result = JSON.parse(raw); } catch { throw new GeminiError("پاسخ غیر JSON از Gemini دریافت شد."); }
    if (response.ok) return result;
    const message = result?.error?.message || `HTTP ${response.status}`;
    if (response.status === 429) throw new GeminiError("سهمیه یا محدودیت درخواست Gemini: " + message, 429, retrySeconds(result, message));
    if ([500, 502, 503, 504].includes(response.status)) {
      last = message;
      if (attempt < 2) { await sleep(900 * (attempt + 1)); continue; }
    } else throw new GeminiError(message, response.status);
  }
  throw new GeminiError(last || "سرویس Gemini در دسترس نیست.");
}

async function generateText(input, key) {
  const result = await callGemini(TEXT_MODEL, {
    contents: [{ role: "user", parts: [{ text: requireText(input) }] }],
    generationConfig: { maxOutputTokens: 2048 },
  }, key);
  const output = textFrom(result);
  if (!output) throw new Error("پاسخ متنی خالی از Gemini دریافت شد.");
  return output;
}

async function translateText(input, key) {
  return generateText("متن زیر را دقیق و روان به فارسی ترجمه کن. فقط ترجمه را بنویس:\n\n" + requireText(input), key);
}

async function speechText(input, key, voice = "Kore") {
  const selectedVoice = ["Kore", "Charon"].includes(voice) ? voice : "Kore";
  const result = await callGemini(SPEECH_MODEL, {
    contents: [{ role: "user", parts: [{ text: requireText(input) }] }],
    generationConfig: {
      responseModalities: ["AUDIO"],
      speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: selectedVoice } } },
    },
  }, key);
  return audioFrom(result);
}

function validateAudio(audio, mime) {
  if (typeof audio !== "string" || !audio.trim()) throw new Error("فایل صوتی ارسال نشده است.");
  if (audio.length > 8_000_000) throw new GeminiError("حجم فایل صوتی بیش از حد مجاز است.", 413);
  if (mime && !/^(audio\/|application\/octet-stream)/i.test(mime)) throw new Error("نوع فایل صوتی معتبر نیست.");
}

async function transcribeAudio(audio, mime, key) {
  validateAudio(audio, mime);
  const result = await callGemini(TEXT_MODEL, {
    contents: [{ role: "user", parts: [
      { text: "گفتار فایل صوتی را دقیقاً پیاده‌سازی کن. فقط متن را بنویس." },
      { inlineData: { mimeType: mime || "audio/wav", data: audio } },
    ] }],
  }, key);
  const output = textFrom(result);
  if (!output) throw new Error("گفتاری تشخیص داده نشد.");
  return output;
}

async function translateAudio(audio, mime, key) {
  validateAudio(audio, mime);
  const result = await callGemini(TEXT_MODEL, {
    contents: [{ role: "user", parts: [
      { text: "صدای فایل را تشخیص بده و مستقیماً به فارسی روان ترجمه کن. فقط ترجمه فارسی را بنویس." },
      { inlineData: { mimeType: mime || "audio/wav", data: audio } },
    ] }],
    generationConfig: { maxOutputTokens: 2048 },
  }, key);
  const output = textFrom(result);
  if (!output) throw new Error("ترجمه صوتی خالی است.");
  return output;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
    const path = new URL(request.url).pathname.replace(/\/+$/, "") || "/";

    if (request.method === "GET" && (path === "/" || path === "/health")) {
      return json({ name: "SAFA TV Backend", status: "online", version: VERSION, provider: "Google Gemini", models: { text: TEXT_MODEL, speech: SPEECH_MODEL }, note: "برای آزمایش واقعی Gemini از POST /health استفاده کنید." });
    }
    if (request.method !== "POST") return json({ success: false, error: "مسیر پیدا نشد یا روش درخواست پشتیبانی نمی‌شود." }, 404);

    try {
      const body = await readBody(request);
      const headerKey = request.headers.get("x-gemini-api-key") || "";
      const key = headerKey.trim() || (typeof env.GEMINI_API_KEY === "string" ? env.GEMINI_API_KEY.trim() : "");
      if (!key) throw new GeminiError("Secret با نام GEMINI_API_KEY در تنظیمات Worker ثبت نشده است.", 500);

      if (path === "/health") {
        const answer = await generateText("فقط کلمه متصل را برگردان.", key);
        return json({ success: true, connected: true, text: answer, provider: "Google Gemini", model: TEXT_MODEL, version: VERSION });
      }
      if (path === "/generate") return json({ success: true, text: await generateText(body.text, key), provider: "gemini", version: VERSION });
      if (path === "/translate") return json({ success: true, translated_text: await translateText(body.text, key), provider: "gemini", version: VERSION });
      if (path === "/speech") return json({ success: true, ...await speechText(body.text, key, body.voice), provider: "gemini", version: VERSION });
      if (path === "/transcribe") return json({ success: true, original_text: await transcribeAudio(body.audio_base64, body.mime_type, key), version: VERSION });
      if (path === "/dub") {
        // Pipeline: recognize the original network audio, translate the recognized
        // speech into Persian, then synthesize Persian speech for live dubbing.
        const original = await transcribeAudio(body.audio_base64, body.mime_type, key);
        const translated = await translateText(original, key);
        const audio = await speechText(translated, key, body.voice);
        return json({ success: true, original_text: original, translated_text: translated, ...audio, provider: "gemini", version: VERSION });
      }
      return json({ success: false, error: "مسیر پیدا نشد." }, 404);
    } catch (error) {
      const message = safeError(error);
      const status = error instanceof GeminiError ? error.status : 502;
      const retry = error instanceof GeminiError ? error.retryAfter : 0;
      return json({ success: false, error: message, retry_after: retry, version: VERSION }, status, retry ? { "Retry-After": String(retry) } : {});
    }
  },
};
