const VERSION = "5.3.0";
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

async function callGemini(model, payload, key, timeoutMs = 35000) {
  if (!key) throw new GeminiError("Secret با نام GEMINI_API_KEY تنظیم نشده است.", 500);
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
  let last = "";
  for (let attempt = 0; attempt < 2; attempt++) {
    let response;
    try {
      response = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": key },
        body: JSON.stringify(payload),
        signal: AbortSignal.timeout(timeoutMs),
      });
    } catch (e) {
      last = safeError(e);
      if (attempt === 0) { await sleep(250); continue; }
      throw new GeminiError("ارتباط شبکه‌ای با گوگل برقرار نشد: " + last, 504);
    }
    const raw = await response.text();
    let result;
    try { result = JSON.parse(raw); } catch { throw new GeminiError("پاسخ غیر JSON از Gemini دریافت شد."); }
    if (response.ok) return result;
    const message = result?.error?.message || `HTTP ${response.status}`;
    if (response.status === 429) throw new GeminiError("سهمیه یا محدودیت درخواست Gemini: " + message, 429, retrySeconds(result, message));
    if ([500, 502, 503, 504].includes(response.status)) {
      last = message;
      if (attempt === 0) { await sleep(350); continue; }
    } else throw new GeminiError(message, response.status);
  }
  throw new GeminiError(last || "سرویس Gemini در دسترس نیست.", 502);
}

async function callGeminiTts(input, key, voice) {
  if (!key) throw new GeminiError("Secret با نام GEMINI_API_KEY تنظیم نشده است.", 500);
  const endpoint = "https://generativelanguage.googleapis.com/v1beta/interactions";
  const payload = {
    model: SPEECH_MODEL,
    input: [{
      type: "user_input",
      content: [{ type: "text", text: requireText(input), annotations: [{ type: "speech_metadata", style: "Speak fluent Persian clearly in a natural, neutral television dubbing voice at a steady pace." }] }],
    }],
    response_format: { type: "audio", mime_type: "audio/wav", sample_rate: 24000 },
    generation_config: { speech_config: [{ voice }] },
  };
  let response;
  try {
    response = await fetch(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": key },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(55000),
    });
  } catch (e) {
    throw new GeminiError("ارتباط با موتور گفتار Gemini برقرار نشد: " + safeError(e), 504);
  }
  const raw = await response.text();
  let result;
  try { result = JSON.parse(raw); } catch { throw new GeminiError("پاسخ غیر JSON از موتور گفتار دریافت شد."); }
  if (!response.ok) {
    const message = result?.error?.message || `HTTP ${response.status}`;
    if (response.status === 429) throw new GeminiError("محدودیت سهمیه موتور گفتار: " + message, 429, retrySeconds(result, message));
    throw new GeminiError("خطای موتور گفتار Gemini: " + message, response.status);
  }
  // Interactions REST returns audio under steps[].content[].data. Keep support
  // for output_audio too, so response shape changes do not silently break TTS.
  const direct = result?.output_audio;
  if (direct?.data) {
    return { audio_base64: direct.data, audio_mime_type: direct.mime_type || "audio/wav" };
  }
  const steps = Array.isArray(result?.steps) ? result.steps : [];
  for (let i = steps.length - 1; i >= 0; i--) {
    const content = Array.isArray(steps[i]?.content) ? steps[i].content : [];
    const audio = content.find(part => part?.type === "audio" && typeof part.data === "string" && part.data.length);
    if (audio) return { audio_base64: audio.data, audio_mime_type: audio.mime_type || "audio/wav" };
  }
  throw new GeminiError("موتور گفتار پاسخ داد اما فایل صوتی در پاسخ وجود ندارد.");
}

async function checkGeminiApi(key) {
  if (!key) throw new GeminiError("Secret با نام GEMINI_API_KEY تنظیم نشده است.", 500);
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${TEXT_MODEL}`;
  let response;
  try {
    response = await fetch(endpoint, {
      method: "GET",
      headers: { "x-goog-api-key": key },
      signal: AbortSignal.timeout(12000),
    });
  } catch (e) {
    throw new GeminiError("ارتباط با سرویس Gemini برقرار نشد: " + safeError(e), 504);
  }
  const raw = await response.text();
  let result;
  try { result = JSON.parse(raw); } catch { throw new GeminiError("پاسخ نامعتبر از سرویس Gemini دریافت شد."); }
  if (!response.ok) {
    const message = result?.error?.message || `HTTP ${response.status}`;
    throw new GeminiError("بررسی اتصال Gemini ناموفق بود: " + message, response.status);
  }
  return result?.name || `models/${TEXT_MODEL}`;
}

async function generateText(input, key, maxOutputTokens = 1024) {
  const result = await callGemini(TEXT_MODEL, {
    contents: [{ role: "user", parts: [{ text: requireText(input) }] }],
    generationConfig: { maxOutputTokens, temperature: 0.2 },
  }, key);
  const output = textFrom(result);
  if (!output) throw new Error("پاسخ متنی خالی از Gemini دریافت شد.");
  return output;
}

async function translateText(input, key) {
  return generateText("متن زیر را دقیق و روان به فارسی ترجمه کن. فقط ترجمه را بنویس:\n\n" + requireText(input), key);
}

async function speechText(input, key, voice = "Kore") {
  const selectedVoice = ["Kore", "Charon", "Puck", "Aoede"].includes(voice) ? voice : "Kore";
  return callGeminiTts(input, key, selectedVoice);
}

function validateAudio(audio, mime) {
  if (typeof audio !== "string" || !audio.trim()) throw new Error("فایل صوتی ارسال نشده است.");
  if (audio.length > 8_000_000) throw new GeminiError("حجم فایل صوتی بیش از حد مجاز است.", 413);
  if (mime && !/^(audio\/|application\/octet-stream)/i.test(mime)) throw new Error("نوع فایل صوتی معتبر نیست.");
}

async function recognizeAndTranslateAudio(audio, mime, key) {
  validateAudio(audio, mime);
  const result = await callGemini(TEXT_MODEL, {
    contents: [{ role: "user", parts: [
      { text: "صدای ورودی را گوش کن. اگر گفتار قابل فهم وجود دارد، متن زبان اصلی و ترجمه دقیق و طبیعی فارسی را استخراج کن. نام‌ها و اعداد را حفظ کن. فقط یک JSON معتبر با کلیدهای original_text و translated_text برگردان؛ اگر گفتاری نیست هر دو را رشته خالی بگذار." },
      { inlineData: { mimeType: mime || "audio/wav", data: audio } },
    ] }],
    generationConfig: { maxOutputTokens: 1024, responseMimeType: "application/json", temperature: 0.1 },
  }, key, 45000);
  const output = textFrom(result);
  if (!output) return { originalText: "", translatedText: "" };
  try {
    const parsed = JSON.parse(output.replace(/^```(?:json)?\s*/i, "").replace(/\s*```$/, ""));
    return {
      originalText: String(parsed.original_text || "").trim(),
      translatedText: String(parsed.translated_text || "").trim(),
    };
  } catch {
    // Fallback: if the model returns plain Persian text instead of JSON,
    // keep the translation usable rather than failing the entire dub cycle.
    return { originalText: "", translatedText: output.trim() };
  }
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
        const model = await checkGeminiApi(key);
        return json({ success: true, connected: true, text: "متصل", provider: "Google Gemini", model, version: VERSION });
      }
      if (path === "/generate") return json({ success: true, text: await generateText(body.text, key), provider: "gemini", version: VERSION });
      if (path === "/translate") return json({ success: true, translated_text: await translateText(body.text, key), provider: "gemini", version: VERSION });
      if (path === "/speech") return json({ success: true, ...await speechText(body.text, key, body.voice), provider: "gemini", version: VERSION });
      if (path === "/transcribe") return json({ success: true, original_text: await transcribeAudio(body.audio_base64, body.mime_type, key), version: VERSION });
      if (path === "/dub") {
        // One multimodal request recognizes and translates the TV audio. A second
        // request uses the official Interactions TTS endpoint to return a WAV file.
        const { originalText, translatedText } = await recognizeAndTranslateAudio(body.audio_base64, body.mime_type, key);
        if (!translatedText) {
          return json({ success: true, original_text: originalText, translated_text: "", audio_base64: "", audio_mime_type: "audio/wav", provider: "gemini", version: VERSION });
        }
        const audio = await speechText(translatedText, key, body.voice);
        return json({ success: true, original_text: originalText, translated_text: translatedText, ...audio, provider: "gemini", version: VERSION });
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
