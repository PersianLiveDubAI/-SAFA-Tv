const VERSION = "1.0.4";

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

function base64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;

  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, i + chunkSize)
    );
  }

  return btoa(binary);
}

async function translate(data, env) {
  const text = String(data.text || "").trim();

  if (!text) {
    return json({ error: "متن برای ترجمه خالی است" }, 400);
  }

  const apiKey = data.api_key || env.GEMINI_API_KEY;

  if (!apiKey) {
    return json({ error: "کلید Gemini تنظیم نشده است" }, 401);
  }

  const target = data.target_language || "Persian";
  const prompt =
    `Translate the following text into ${target}. ` +
    `Preserve the meaning and return only the translation:\n\n${text}`;

  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify({
        contents: [
          {
            parts: [{ text: prompt }],
          },
        ],
      }),
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: "خطا در سرویس Gemini",
      details: result.error?.message || result,
    }, response.status);
  }

  const translated =
    result.candidates?.[0]?.content?.parts
      ?.map((part) => part.text || "")
      .join("") || "";

  return json({
    success: true,
    provider: "gemini",
    translated_text: translated,
    text: translated,
  });
}

async function speech(data, env) {
  const text = String(data.text || "").trim();

  if (!text) {
    return json({ error: "متن گفتار خالی است" }, 400);
  }

  const apiKey = data.api_key || env.OPENAI_API_KEY;

  if (!apiKey) {
    return json({
      error: "برای تولید صدا، کلید OPENAI_API_KEY لازم است",
    }, 401);
  }

  const response = await fetch(
    "https://api.openai.com/v1/audio/speech",
    {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: "tts-1",
        voice: data.voice || "nova",
        input: text,
        response_format: "mp3",
      }),
    }
  );

  if (!response.ok) {
    const error = await response.text();
    return json({
      error: "خطا در تولید صدا",
      details: error,
    }, response.status);
  }

  const audio = await response.arrayBuffer();

  return json({
    success: true,
    format: "mp3",
    audio_base64: base64(new Uint8Array(audio)),
  });
}

async function transcribe(data, env) {
  const apiKey = data.api_key || env.OPENAI_API_KEY;

  if (!apiKey) {
    return json({ error: "کلید OPENAI_API_KEY تنظیم نشده است" }, 401);
  }

  if (!data.audio_base64) {
    return json({ error: "فایل صوتی ارسال نشده است" }, 400);
  }

  const binary = atob(data.audio_base64);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  const form = new FormData();
  form.append(
    "file",
    new Blob([bytes], { type: data.mime_type || "audio/mpeg" }),
    data.filename || "audio.mp3"
  );
  form.append("model", "whisper-1");
  form.append("language", data.language || "fa");

  const response = await fetch(
    "https://api.openai.com/v1/audio/transcriptions",
    {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
      },
      body: form,
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: "خطا در تشخیص گفتار",
      details: result,
    }, response.status);
  }

  return json({
    success: true,
    text: result.text || "",
  });
}

async function getChannels(url) {
  const type = url.searchParams.get("type") || "languages";
  const code = url.searchParams.get("code") || "fas";

  if (!["languages", "countries"].includes(type)) {
    return json({ error: "نوع فهرست نامعتبر است" }, 400);
  }

  if (!/^[a-z]{2,3}$/i.test(code)) {
    return json({ error: "کد کشور یا زبان نامعتبر است" }, 400);
  }

  const playlistUrl =
    `https://iptv-org.github.io/iptv/${type}/${code}.m3u`;

  const response = await fetch(playlistUrl);

  if (!response.ok) {
    return json({
      error: "فهرست شبکه‌ها دریافت نشد",
      status: response.status,
    }, response.status);
  }

  const playlist = await response.text();

  return new Response(playlist, {
    headers: {
      ...cors,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
    },
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }

    const url = new URL(request.url);
    const path = url.pathname;

    try {
      if (request.method === "GET" && path === "/") {
        return json({
          name: "SAFA TV Backend",
          status: "online",
          version: VERSION,
        });
      }

      if (request.method === "GET" && path === "/health") {
        return json({
          status: "ok",
          version: VERSION,
        });
      }

      if (request.method === "GET" && path === "/channels") {
        return await getChannels(url);
      }

      if (request.method !== "POST") {
        return json({ error: "Method not allowed" }, 405);
      }

      const data = await request.json();

      if (path === "/translate") {
        return await translate(data, env);
      }

      if (path === "/speech") {
        return await speech(data, env);
      }

      if (path === "/transcribe") {
        return await transcribe(data, env);
      }

      return json({ error: "مسیر پیدا نشد" }, 404);

    } catch (error) {
      return json({
        error: "خطای داخلی سرور",
        details: error.message,
      }, 500);
    }
  },
};
