const VERSION = "4.1.0";

const TEXT_MODEL = "gemini-3.5-flash-lite";
const SPEECH_MODEL = "gemini-3.8-flash-tts";

const IPTV_BASE = "https://iptv-org.github.io/iptv";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...cors,
      "Content-Type": "application/json; charset=utf-8",
    },
  });
}

function getApiKey(body, env) {
  return body?.api_key || env.GEMINI_API_KEY || "";
}

async function readBody(request) {
  try {
    return await request.json();
  } catch {
    throw new Error("درخواست JSON معتبر نیست.");
  }
}

async function gemini(model, body, apiKey) {
  if (!apiKey) {
    throw new Error("کلید Gemini وارد نشده است.");
  }

  const url =
    `https://generativelanguage.googleapis.com/v1beta/models/` +
    `${model}:generateContent?key=${encodeURIComponent(apiKey)}`;

  const response = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(body),
  });

  const result = await response.json();

  if (!response.ok) {
    const message =
      result?.error?.message || "خطا در ارتباط با سرویس Gemini";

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

  const audioPart = parts.find(
    (part) => part.inlineData?.data
  );

  if (!audioPart) {
    throw new Error("صدایی از Gemini دریافت نشد.");
  }

  return {
    audio_base64: audioPart.inlineData.data,
    audio_mime_type:
      audioPart.inlineData.mimeType || "audio/wav",
  };
}

async function translateText(text, apiKey) {
  if (!text || !text.trim()) {
    throw new Error("متنی برای ترجمه ارسال نشده است.");
  }

  const result = await gemini(
    TEXT_MODEL,
    {
      contents: [
        {
          role: "user",
          parts: [
            {
              text:
                "متن زیر را دقیق، روان و طبیعی به فارسی ترجمه کن. " +
                "فقط ترجمه را برگردان و توضیح اضافه نده:\n\n" +
                text,
            },
          ],
        },
      ],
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

async function speechText(text, apiKey) {
  if (!text || !text.trim()) {
    throw new Error("متنی برای تولید صدا ارسال نشده است.");
  }

  const result = await gemini(
    SPEECH_MODEL,
    {
      contents: [
        {
          role: "user",
          parts: [
            {
              text:
                "این متن فارسی را واضح و طبیعی با لحن گوینده بخوان:\n" +
                text,
            },
          ],
        },
      ],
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

async function transcribeAudio(
  audioBase64,
  mimeType,
  apiKey
) {
  if (!audioBase64) {
    throw new Error("فایل صوتی ارسال نشده است.");
  }

  const result = await gemini(
    TEXT_MODEL,
    {
      contents: [
        {
          role: "user",
          parts: [
            {
              text:
                "گفتار داخل فایل صوتی را دقیق و بدون توضیح " +
                "به زبان اصلی پیاده‌سازی کن. فقط متن گفتار را بنویس.",
            },
            {
              inlineData: {
                mimeType: mimeType || "audio/wav",
                data: audioBase64,
              },
            },
          ],
        },
      ],
      generationConfig: {
        temperature: 0.1,
      },
    },
    apiKey
  );

  const transcript = getText(result);

  if (!transcript) {
    throw new Error("متنی از فایل صوتی تشخیص داده نشد.");
  }

  return transcript;
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "countries";
  const code = url.searchParams.get("code") || "fas";

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست شبکه معتبر نیست.");
  }

  if (!/^[a-z]{2,3}$/i.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست.");
  }

  const playlistUrl =
    `${IPTV_BASE}/${type}/${code.toLowerCase()}.m3u`;

  const response = await fetch(playlistUrl, {
    headers: {
      "User-Agent": "SAFA-TV/4.1",
    },
  });

  if (!response.ok) {
    throw new Error(
      `دریافت فهرست شبکه‌ها ناموفق بود: ${response.status}`
    );
  }

  const playlist = await response.text();

  return new Response(playlist, {
    status: 200,
    headers: {
      ...cors,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "public, max-age=300",
    },
  });
}

async function handleTranslate(body, env) {
  const apiKey = getApiKey(body, env);
  const translated = await translateText(
    body.text || "",
    apiKey
  );

  return json({
    success: true,
    translated_text: translated,
    provider: "gemini",
    version: VERSION,
  });
}

async function handleSpeech(body, env) {
  const apiKey = getApiKey(body, env);
  const audio = await speechText(
    body.text || "",
    apiKey
  );

  return json({
    success: true,
    ...audio,
    provider: "gemini",
    version: VERSION,
  });
}

async function handleTranscribe(body, env) {
  const apiKey = getApiKey(body, env);

  const transcript = await transcribeAudio(
    body.audio_base64,
    body.mime_type || "audio/wav",
    apiKey
  );

  return json({
    success: true,
    original_text: transcript,
    version: VERSION,
  });
}

async function handleDub(body, env) {
  const apiKey = getApiKey(body, env);

  const originalText = await transcribeAudio(
    body.audio_base64,
    body.mime_type || "audio/wav",
    apiKey
  );

  const translatedText = await translateText(
    originalText,
    apiKey
  );

  const audio = await speechText(
    translatedText,
    apiKey
  );

  return json({
    success: true,
    original_text: originalText,
    translated_text: translatedText,
    audio_mime_type: audio.audio_mime_type,
    audio_base64: audio.audio_base64,
    provider: "gemini",
    version: VERSION,
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: cors,
      });
    }

    const url = new URL(request.url);
    const path = url.pathname;

    try {
      if (request.method === "GET") {
        if (path === "/" || path === "/health") {
          return json({
            name: "SAFA TV Backend",
            status: "online",
            version: VERSION,
            provider: "Google Gemini",
            endpoints: [
              "/health",
              "/channels",
              "/translate",
              "/speech",
              "/transcribe",
              "/dub",
            ],
          });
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

        if (path === "/trans
