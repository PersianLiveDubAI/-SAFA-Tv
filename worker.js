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

// خواندن مشخصات از M3U
function getAttribute(line, name) {
  const key = name + '="';
  const start = line.indexOf(key);

  if (start === -1) return "";

  const valueStart = start + key.length;
  const end = line.indexOf('"', valueStart);

  if (end === -1) return "";

  return line.substring(valueStart, end);
}

// دریافت شبکه‌ها
async function getChannels(url) {
  const response = await fetch(url);

  if (!response.ok) {
    return json({
      status: "error",
      error: "Channel list could not be loaded",
      http_status: response.status
    }, 502);
  }

  const playlist = await response.text();
  const lines = playlist.split("\n");
  const channels = [];

  let current = null;

  for (const rawLine of lines) {
    const line = rawLine.trim();

    if (line.startsWith("#EXTINF:")) {
      const comma = line.lastIndexOf(",");

      const name = comma >= 0
        ? line.substring(comma + 1).trim()
        : "Unknown channel";

      current = {
        name: name,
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
      line.length > 0 &&
      !line.startsWith("#")
    ) {
      current.url = line;
      current.streamUrl = line;

      channels.push(current);
      current = null;
    }
  }

  return json({
    status: "ok",
    count: channels.length,
    channels: channels
  });
}

// ترجمه متن با Gemini یا OpenAI
async function translate(data) {
  const text = data.text;
  const provider = data.provider || "gemini";
  const apiKey = data.api_key;

  if (!text || !apiKey) {
    return json({
      error: "text and api_key are required"
    }, 400);
  }

  const prompt =
    "Translate the following speech into fluent Persian. Return only the translation:\n\n" +
    text;

  if (provider === "gemini") {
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

    return json({
      translation:
        result.candidates?.[0]?.content?.parts?.[0]?.text || ""
    });
  }

  const response = await fetch(
    "https://api.openai.com/v1/chat/completions",
    {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + apiKey,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: "gpt-4o-mini",
        messages: [{
          role: "user",
          content: prompt
        }]
      })
    }
  );

  const result = await response.json();

  if (!response.ok) {
    return json({
      error: result.error?.message || "OpenAI error"
    }, 502);
  }

  return json({
    translation:
      result.choices?.[0]?.message?.content || ""
  });
}

// تبدیل متن به صدای فارسی
async function speech(data) {
  const text = data.text;
  const apiKey = data.api_key;

  if (!text || !apiKey) {
    return json({
      error: "text and api_key are required"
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
    audio_base64: toBase64(new Uint8Array(audio))
  });
}

// تبدیل صدا به متن
async function transcribe(data) {
  const audioBase64 = data.audio_base64;
  const apiKey = data.api_key;
  const language = data.language || "fa";

  if (!audioBase64 || !apiKey) {
    return json({
      error: "audio_base64 and api_key are required"
    }, 400);
  }

  const binary = atob(audioBase64);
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
  form.append("language", language);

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
    text: result.text || "",
    transcription: result.text || ""
  });
}

// مسیرهای اصلی SAFA TV
export default {
  async fetch(request) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        headers: cors
      });
    }

    const url = new URL(request.url);

    try {
      if (
        request.method === "GET" &&
        url.pathname === "/"
      ) {
        return json({
          name: "SAFA TV Backend",
          status: "online",
          version: "1.0.1"
        });
      }

      if (
        request.method === "GET" &&
        url.pathname === "/health"
      ) {
        return json({
          status: "ok"
        });
      }

      // فهرست شبکه‌های فارسی یا کشورهای مختلف
      if (
        request.method === "GET" &&
        url.pathname === "/channels"
      ) {
        const country = (
          url.searchParams.get("country") || ""
        ).toLowerCase();

        let playlistUrl =
          "https://iptv-org.github.io/iptv/languages/fas.m3u";

        const validCountry =
          country.length === 2 &&
          country >= "aa" &&
          country <= "zz";

        if (validCountry) {
          playlistUrl =
            "https://iptv-org.github.io/iptv/countries/" +
            country +
            ".m3u";
        }

        return await getChannels(playlistUrl);
      }

      if (request.method !== "POST") {
        return json({
          error: "Method not allowed"
        }, 405);
      }

      const data = await request.json();

      if (url.pathname === "/translate") {
        return await translate(data);
      }

      if (url.pathname === "/speech") {
        return await speech(data);
      }

      if (url.pathname === "/transcribe") {
        return await transcribe(data);
      }

      return json({
        error: "Not found"
      }, 404);

    } catch (error) {
      return json({
        status: "error",
        error: error.message || "Internal error"
      }, 500);
    }
  }
};
