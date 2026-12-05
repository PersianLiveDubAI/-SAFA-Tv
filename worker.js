const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...cors,
      "Content-Type": "application/json; charset=utf-8"
    }
  });
}

function toBase64(bytes) {
  let binary = "";
  const size = 8192;

  for (let i = 0; i < bytes.length; i += size) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, i + size)
    );
  }

  return btoa(binary);
}

// خواندن مشخصات شبکه از M3U
function getAttribute(line, name) {
  const match = line.match(
    new RegExp(name + '="([^"]*)"', "i")
  );

  return match ? match[1] : "";
}

// پردازش فهرست شبکه‌ها
function parseM3U(content) {
  const channels = [];
  const lines = content.split(/\r?\n/);

  let current = null;

  for (const raw of lines) {
    const line = raw.trim();

    if (line.startsWith("#EXTINF:")) {
      const comma = line.lastIndexOf(",");

      const name = comma >= 0
        ? line.substring(comma + 1).trim()
        : "Unknown channel";

      current = {
        name: getAttribute(line, "tvg-name") || name,
        title: name,
        logo: getAttribute(line, "tvg-logo"),
        group: getAttribute(line, "group-title"),
        country: getAttribute(line, "tvg-country"),
        language: getAttribute(line, "tvg-language"),
        url: "",
        streamUrl: ""
      };

    } else if (
      current &&
      line &&
      !line.startsWith("#") &&
      /^https?:\/\//i.test(line)
    ) {
      current.url = line;
      current.streamUrl = line;

      channels.push(current);
      current = null;
    }
  }

  return channels;
}

// دریافت شبکه‌ها
async function getChannels(playlistUrl) {
  const response = await fetch(playlistUrl, {
    headers: {
      "User-Agent": "SAFA-TV/1.0"
    }
  });

  if (!response.ok) {
    return json({
      status: "error",
      error: "Channel list could not be loaded",
      http_status: response.status
    }, 502);
  }

  const content = await response.text();
  const channels = parseM3U(content);

  return json({
    status: "ok",
    count: channels.length,
    channels
  });
}

// ترجمه با Gemini
async function translate(data, env) {
  const text = data.text;

  const apiKey =
    data.api_key ||
    env.GEMINI_API_KEY;

  if (!text) {
    return json({
      error: "Text is required"
    }, 400);
  }

  if (!apiKey) {
    return json({
      error: "Gemini API key is not configured"
    }, 500);
  }

  const prompt =
    "Translate the following speech into fluent, natural Persian. " +
    "Preserve names and meaning. Return only the Persian translation:\n\n" +
    text;

  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" +
    encodeURIComponent(apiKey),
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        contents: [{
          parts: [{
            text: prompt
          }]
        }]
      })
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: result.error?.message || "Gemini error"
    }, 502);
  }

  const translation =
    result.candidates?.[0]?.content?.parts
      ?.map(part => part.text || "")
      .join("") || "";

  if (!translation) {
    return json({
      error: "Gemini returned an empty translation"
    }, 502);
  }

  return json({
    status: "ok",
    provider: "gemini",
    translation
  });
}

// تولید صدای MP3
// نیازمند OPENAI_API_KEY یا api_key اختصاصی OpenAI
async function speech(data, env) {
  const text = data.text;

  const apiKey =
    data.api_key ||
    env.OPENAI_API_KEY;

  if (!text) {
    return json({
      error: "Text is required"
    }, 400);
  }

  if (!apiKey) {
    return json({
      error: "Speech requires an OpenAI API key"
    }, 400);
  }

  const response = await fetch(
    "https://api.openai.com/v1/audio/speech",
    {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + apiKey,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: "tts-1",
        voice: "nova",
        input: text,
        response_format: "mp3"
      })
    }
  );

  if (!response.ok) {
    return json({
      error: await response.text()
    }, 502);
  }

  const audio = await response.arrayBuffer();

  return json({
    status: "ok",
    format: "mp3",
    audio_base64: toBase64(
      new Uint8Array(audio)
    )
  });
}

// تبدیل گفتار به متن
async function transcribe(data, env) {
  const audioBase64 = data.audio_base64;

  const apiKey =
    data.api_key ||
    env.OPENAI_API_KEY;

  if (!audioBase64) {
    return json({
      error: "audio_base64 is required"
    }, 400);
  }

  if (!apiKey) {
    return json({
      error: "OpenAI API key is required for transcription"
    }, 400);
  }

  let binary;

  try {
    binary = atob(audioBase64);
  } catch {
    return json({
      error: "Invalid audio_base64"
    }, 400);
  }

  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  const form = new FormData();

  form.append(
    "file",
    new Blob([bytes], {
      type: "audio/mpeg"
    }),
    "audio.mp3"
  );

  form.append("model", "whisper-1");
  form.append("language", data.language || "fa");

  const response = await fetch(
    "https://api.openai.com/v1/audio/transcriptions",
    {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + apiKey
      },
      body: form
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: result.error?.message || "Transcription error"
    }, 502);
  }

  return json({
    status: "ok",
    text: result.text || "",
    transcription: result.text || ""
  });
}

// مسیرهای اصلی SAFA TV
export default {
  async fetch(request, env) {

    if (request.method === "OPTIONS") {
      return new Response(null, {
        headers: cors
      });
    }

    const url = new URL(request.url);

    try {

      // صفحه اصلی
      if (
        request.method === "GET" &&
        url.pathname === "/"
      ) {
        return json({
          name: "SAFA TV Backend",
          status: "online",
          version: "1.0.3"
        });
      }

      // سلامت سرور
      if (
        request.method === "GET" &&
        url.pathname === "/health"
      ) {
        return json({
          status: "ok"
        });
      }

      // فهرست شبکه‌ها
      if (
        request.method === "GET" &&
        url.pathname === "/channels"
      ) {
        const country = (
          url.searchParams.get("country") || "fas"
        ).toLowerCase();

        if (!/^[a-z]{2,3}$/.test(country)) {
          return json({
            error: "Invalid country or language code"
          }, 400);
        }

        const playlistUrl =
          country === "fas"
            ? "https://iptv-org.github.io/iptv/languages/fas.m3u"
            : `https://iptv-org.github.io/iptv/countries/${country}.m3u`;

        return await getChannels(playlistUrl);
      }

      // سایر مسیرها فقط POST
      if (request.method !== "POST") {
        return json({
          error: "Method not allowed"
        }, 405);
      }

      let data;

      try {
        data = await request.json();
      } catch {
        return json({
          error: "Invalid JSON"
        }, 400);
      }

      // ترجمه
      if (url.pathname === "/translate") {
        return await translate(data, env);
      }

      // تولید صدا
      if (url.pathname === "/speech") {
        return await speech(data, env);
      }

      // تبدیل گفتار به متن
      if (url.pathname === "/transcribe") {
        return await transcribe(data, env);
      }

      return json({
        error: "Not found"
      }, 404);

    } catch (error) {

      return json({
        status: "error",
        error: error.message || "Internal server error"
      }, 500);

    }
  }
};
