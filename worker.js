const VERSION = "4.0.0";

const TEXT_MODEL = "gemini-3.5-flash-lite";
const SPEECH_MODEL = "gemini-3.8-flash-tts";

const IPTV_BASE =
  "https://iptv-org.github.io/iptv";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}

function errorMessage(message, status = 400) {
  return json({
    service: "SAFA TV",
    status: "error",
    message
  }, status);
}

function getApiKey(body, env) {
  return body?.api_key || env.GEMINI_API_KEY || "";
}

async function readJson(request) {
  try {
    return await request.json();
  } catch {
    throw new Error("بدنه درخواست JSON معتبر نیست");
  }
}

async function geminiRequest(model, apiKey, body) {
  if (!apiKey) {
    throw new Error(
      "کلید Gemini وارد نشده است. api_key یا GEMINI_API_KEY لازم است."
    );
  }

  const endpoint =
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;

  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": apiKey
    },
    body: JSON.stringify(body)
  });

  const result = await response.json().catch(() => ({}));

  if (!response.ok) {
    const message =
      result?.error?.message ||
      `Gemini API error: HTTP ${response.status}`;

    throw new Error(message);
  }

  return result;
}

function extractText(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  return parts
    .filter(part => typeof part.text === "string")
    .map(part => part.text)
    .join("\n")
    .trim();
}

function extractAudio(result) {
  const parts =
    result?.candidates?.[0]?.content?.parts || [];

  const audioPart = parts.find(part =>
    part.inlineData?.data
  );

  if (!audioPart) {
    throw new Error(
      "Gemini پاسخ صوتی تولید نکرد. دوباره تلاش کنید."
    );
  }

  return {
    data: audioPart.inlineData.data,
    mimeType:
      audioPart.inlineData.mimeType || "audio/wav"
  };
}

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
  const chunkSize = 0x8000;

  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...chunk);
  }

  return btoa(binary);
}

function pcmToWav(pcm, sampleRate = 24000) {
  const header = new ArrayBuffer(44);
  const view = new DataView(header);

  const writeText = (offset, value) => {
    for (let i = 0; i < value.length; i++) {
      view.setUint8(offset + i, value.charCodeAt(i));
    }
  };

  writeText(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  writeText(8, "WAVE");
  writeText(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  writeText(36, "data");
  view.setUint32(40, pcm.length, true);

  const output = new Uint8Array(44 + pcm.length);
  output.set(new Uint8Array(header), 0);
  output.set(pcm, 44);

  return output;
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "countries";
  const code = (
    url.searchParams.get("code") || "fas"
  ).toLowerCase();

  if (!["countries", "languages"].includes(type)) {
    throw new Error("نوع فهرست معتبر نیست");
  }

  if (!/^[a-z]{2,3}$/.test(code)) {
    throw new Error("کد کشور یا زبان معتبر نیست");
  }

  if (type === "languages" && code !== "fas") {
    throw new Error("کد زبان پشتیبانی نمی‌شود");
  }

  const playlistUrl =
    `${IPTV_BASE}/${type}/${code}.m3u`;

  const response = await fetch(playlistUrl, {
    headers: {
      "User-Agent": "SAFA-TV/4.0"
    }
  });

  if (!response.ok) {
    throw new Error(
      `منبع شبکه‌ها پاسخ نداد: HTTP ${response.status}`
    );
  }

  const playlist = await response.text();

  if (!playlist.trimStart().startsWith("#EXTM3U")) {
    throw new Error("فهرست دریافت‌شده M3U معتبر نیست");
  }

  return new Response(playlist, {
    status: 200,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
      "Cache-Control": "public, max-age=1800"
    }
  });
}

async function translate(body, env) {
  const text = String(body.text || "").trim();

  if (!text) {
    throw new Error("متنی برای ترجمه ارسال نشده است");
  }

  if (text.length > 12000) {
    throw new Error("متن بیش از حد طولانی است");
  }

  const apiKey = getApiKey(body, env);

  const result = await geminiRequest(
    TEXT_MODEL,
    apiKey,
    {
      contents: [{
        role: "user",
        parts: [{
          text:
            "متن زیر را دقیق و روان به فارسی ترجمه کن. " +
            "معنای اصلی، نام اشخاص، نام مکان‌ها و اعداد را حفظ کن. " +
            "فقط ترجمه فارسی را برگردان:\n\n" + text
        }]
      }]
    }
  );

  const translated = extractText(result);

  if (!translated) {
    throw new Error("ترجمه‌ای از Gemini دریافت نشد");
  }

  return json({
    status: "success",
    provider: "Gemini",
    translated_text: translated
  });
}

async function speech(body, env) {
  const text = String(body.text || "").trim();

  if (!text) {
    throw new Error("متنی برای تولید صدا ارسال نشده است");
  }

  if (text.length > 5000) {
    throw new Error("متن برای تولید صدا بیش از حد طولانی است");
  }

  const apiKey = getApiKey(body, env);

  const result = await geminiRequest(
    SPEECH_MODEL,
    apiKey,
    {
      contents: [{
        role: "user",
        parts: [{
          text:
            "متن زیر را با صدای طبیعی، واضح و آرام به زبان فارسی بخوان:\n\n" +
            text
        }]
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          voiceConfig: {
            prebuiltVoiceConfig: {
              voiceName: "Kore"
            }
          }
        }
      }
    }
  );

  const audio = extractAudio(result);
  let audioBytes = base64ToBytes(audio.data);

  let mimeType = audio.mimeType;

  if (
    mimeType.toLowerCase().includes("l16") ||
    mimeType.toLowerCase().includes("pcm")
  ) {
    const rateMatch = mimeType.match(/rate=(\d+)/i);
    const sampleRate = rateMatch
      ? Number(rateMatch[1])
      : 24000;

    audioBytes = pcmToWav(audioBytes, sampleRate);
    mimeType = "audio/wav";
  }

  return new Response(audioBytes, {
    status: 200,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": mimeType,
      "Content-Disposition": "inline; filename=safa_voice.wav",
      "Cache-Control": "no-store"
    }
  });
}

async function transcribe(body, env) {
  const audioBase64 = String(
    body.audio_base64 || ""
  );

  if (!audioBase64) {
    throw new Error("فایل صوتی ارسال نشده است");
  }

  if (audioBase64.length > 12 * 1024 * 1024) {
    throw new Error("حجم فایل صوتی بیش از حد مجاز است");
  }

  const mimeType =
    body.mime_type || "audio/mp4";

  const apiKey = getApiKey(body, env);

  const result = await geminiRequest(
    TEXT_MODEL,
    apiKey,
    {
      contents: [{
        role: "user",
        parts: [
          {
            inlineData: {
              mimeType,
              data: audioBase64
            }
          },
          {
            text:
              "گفتار موجود در فایل صوتی را تشخیص بده. " +
              "متن کامل گفته‌شده را بدون توضیح اضافی بنویس. " +
              "زبان گفتار را تشخیص بده و متن اصلی را حفظ کن."
          }
        ]
      }]
    }
  );

  const transcript = extractText(result);

  if (!transcript) {
    throw new Error("متنی از فایل صوتی تشخیص داده نشد");
  }

  return {
    transcript,
    provider: "Gemini"
  };
}

async function dub(body, env) {
  const original = await transcribe(body, env);

  const translatedResponse = await translate({
    text: original.transcript,
    api_key: getApiKey(body, env)
  }, env);

  const translatedJson = await translatedResponse.json();

  if (!translatedResponse.ok) {
    throw new Error(
      translatedJson.message || "خطا در ترجمه صدا"
    );
  }

  const translatedText =
    translatedJson.translated_text;

  const audioResponse = await speech({
    text: translatedText,
    api_key: getApiKey(body, env)
  }, env);

  if (!audioResponse.ok) {
    throw new Error("تولید صدای دوبله ناموفق بود");
  }

  const audioBytes = new Uint8Array(
    await audioResponse.arrayBuffer()
  );

  return json({
    status: "success",
    provider: "Gemini",
    original_text: original.transcript,
    translated_text: translatedText,
    audio_mime_type: "audio/wav",
    audio_base64: bytesToBase64(audioBytes)
  });
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS_HEADERS
      });
    }

    try {
      if (request.method === "GET" && path === "/") {
        return json({
          service: "SAFA TV Global AI",
          status: "online",
          version: VERSION,
          provider: "Gemini",
          features: [
            "channels",
            "translation",
            "speech",
            "transcription",
            "audio-dubbing"
          ]
        });
      }

      if (request.method === "GET" && path === "/health") {
        return json({
          service: "SAFA TV",
          status: "healthy",
          version: VERSION
        });
      }

      if (request.method === "GET" && path === "/channels") {
        return await getChannels(url);
      }

      if (request.method !== "POST") {
        return errorMessage(
          "این مسیر از این نوع درخواست پشتیبانی نمی‌کند",
          405
        );
      }

      const body = await readJson(request);

      if (path === "/translate") {
        return await translate(body, env);
      }

      if (path === "/speech") {
        return await speech(body, env);
      }

      if (path === "/transcribe") {
        const result = await transcribe(body, env);

        return json({
          status: "success",
          original_text: result.transcript,
          provider: result.provider
        });
      }

      if (path === "/dub") {
        return await dub(body, env);
      }

      return errorMessage("مسیر درخواست پیدا نشد", 404);

    } catch (error) {
      return errorMessage(
        error?.message || "خطای ناشناخته در سرور",
        500
      );
    }
  }
};
