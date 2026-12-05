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
  for (let i = 0; i < bytes.length; i += 8192) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, i + 8192)
    );
  }
  return btoa(binary);
}

function getAttribute(line, name) {
  const match = line.match(
    new RegExp(name + '="([^"]*)"')
  );
  return match ? match[1] : "";
}

async function getChannels(url) {
  const response = await fetch(url);

  if (!response.ok) {
    return json({
      status: "error",
      error: "Channel list unavailable"
    }, 502);
  }

  const lines = (await response.text()).split("\n");
  const channels = [];
  let current = null;

  for (const raw of lines) {
    const line = raw.trim();

    if (line.startsWith("#EXTINF:")) {
      const comma = line.lastIndexOf(",");

      const name = comma >= 0
        ? line.slice(comma + 1).trim()
        : "Unknown";

      current = {
        name,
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
    channels
  });
}

// Gemini translation
async function translate(data, env) {
  const text = data.text;

  const apiKey =
    data.api_key ||
    env.GEMINI_API_KEY;

  if (!text) {
    return json({ error: "Text is required" }, 400);
  }

  if (!apiKey) {
    return json({
      error: "Gemini API key is not configured"
    }, 500);
  }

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
            text:
              "Translate this speech into natural Persian. " +
              "Return only the Persian translation:\n\n" +
              text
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
      ?.map(p => p.text || "")
      .join("") || "";

  return json({
    status: "ok",
    provider: "gemini",
    translation
  });
}

// Speech generation - requires OpenAI key
async function speech(data, env) {
  const text = data.text;
  const apiKey = data.api_key || env.OPENAI_API_KEY;

  if (!text) {
    return json({ error: "Text is required" }, 400);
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

// Speech transcription
async function transcribe(data, env) {
  const apiKey = data.api_key || env.OPENAI_API_KEY;

  if (!data.audio_base64 || !apiKey) {
    return json({
      error: "audio_base64 and OpenAI API key required"
    }, 400);
  }

  const binary = atob(data.audio_base64);
  const bytes = Uint8Array.from(
    binary,
    c => c.charCodeAt(0)
  );

  const form = new FormData();

  form.append(
    "file",
    new Blob([bytes], { type: "audio/mpeg" }),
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

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }

    const url = new URL(request.url);

    try {
      if (request.method === "GET" && url.pathname === "/") {
        return json({
          name: "SAFA TV Backend",
          status: "online",
          version: "1.0.2"
        });
      }

      if (
        request.method === "GET" &&
        url.pathname === "/health"
      ) {
        return json({ status: "ok" });
      }

      if (
        request.method === "GET" &&
        url.pathname === "/channels"
      ) {
        const country = (
          url.searchParams.get("country") || ""
        ).toLowerCase();

        const playlist =
          /^[a-z]{2}$/.test(country)
            ? `https://iptv-org.github.io/iptv/countries/${country}.m3u`
            : "https://iptv-org.github.io/iptv/languages/fas.m3u";

        return await getChannels(playlist);
      }

      if (request.method !== "POST") {
        return json({
          error: "Method not allowed"
        }, 405);
      }

      let data;

      try {
        data = await request.json();
      } catch {
        return json({ error: "Invalid JSON" }, 400);
      }

      if (url.pathname === "/translate") {
        return await translate(data, env);
      }

      if (url.pathname === "/speech") {
        return await speech(data, env);
      }

      if (url.pathname === "/transcribe") {
        return await transcribe(data, env);
      }

      return json({ error: "Not found" }, 404);

    } catch (error) {
      return json({
        status: "error",
        error: error.message || "Internal error"
      }, 500);
    }
  }
};
