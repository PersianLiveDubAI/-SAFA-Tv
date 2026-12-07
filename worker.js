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
  return message.length > 700
    ? `${message.slice(0, 700)}…`
    : message;
}

async function callGemini(model, payload, apiKey) {
  if (!apiKey) {
    throw new Error("کلید Gemini وارد نشده است.");
  }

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
    throw new Error(
      `پاسخ نامعتبر از Gemini (HTTP ${response.status}).`
    );
  }

  if (!response.ok) {
    const message =
      result?.error?.message ||
      `خطای Gemini: ${response.status}`;

    throw new Error(message);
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

function getAudio(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  const audioPart = parts.find(
    part => part?.inlineData?.data
  );

  if (!audioPart) {
    const reason =
      result?.candidates?.[0]?.finishReason;

    throw new Error(
      reason
        ? `خروجی صوتی دریافت نشد (علت: ${reason}).`
        : "صدایی از Gemini دریافت نشد."
    );
  }

  return {
    audio_base64: audioPart.inlineData.data,
    audio_mime_type:
      audioPart.inlineData.mimeType || "audio/wav",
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
            "فقط ترجمه را برگردان و هیچ توضیحی اضافه نکن:\n\n" +
            input,
        }],
      }],
      generationConfig: {
        temperature: 0.2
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

async function speechText(
  text,
  apiKey,
  voiceName = "Kore"
) {
  const input = requireText(text);

  const result = await callGemini(
    SPEECH_MODEL,
    {
      contents: [{
        role: "user",
        parts: [{
          text: input,
          speechMetadata: {
            style:
              "گویندگی فارسی طبیعی، روشن و روان با تلفظ دقیق"
          },
        }],
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          languageCode: "fa-IR",
          voiceConfig: {
            prebuiltVoiceConfig: {
              voiceName:
                ["Kore", "Charon"].includes(voiceName)
                  ? voiceName
                  : "Kore",
            },
          },
        },
      },
    },
    apiKey
  );

  return getAudio(result);
}

// تشخیص گفتار و ترجمه فارسی در یک درخواست
async function translateAudioToPersian(
  audioBase64,
  mimeType,
  apiKey
) {
  const audio = requireAudio(audioBase64);

  const allowedMime =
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
              "گفتار داخل فایل صوتی را تشخیص بده و مستقیماً " +
              "به فارسی روان و طبیعی ترجمه کن. فقط متن نهایی " +
              "فارسی را برگردان؛ متن زبان اصلی یا توضیح اضافه نکن. " +
              "اگر گفتاری وجود ندارد، پاسخ خالی بده."
          },
          {
            inlineData: {
              mimeType: allowedMime,
              data: audio
            }
          }
        ]
      }],
      generationConfig: {
        temperature: 0.1
      }
    },
    apiKey
  );

  return getText(result);
}
