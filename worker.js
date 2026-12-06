const VERSION = "1.2.0";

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

function getKey(data, env) {
  return data.api_key || data.apiKey || env.GEMINI_API_KEY;
}

async function gemini(model, key, body) {
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": key
      },
      body: JSON.stringify(body)
    }
  );

  const result = await response.json();

  if (!response.ok) {
    throw new Error(
      result.error?.message || `Gemini API error: ${response.status}`
    );
  }

  return result;
}

function getText(result) {
  return (result.candidates?.[0]?.content?.parts || [])
    .filter(part => part.text)
    .map(part => part.text)
    .join("\n");
}

function base64ToBytes(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return bytes;
}

function pcmToWav(pcm, sampleRate = 24000) {
  const header = new ArrayBuffer(44);
  const view = new DataView(header);

  const write = (offset, value) => {
    for (let i = 0; i < value.length; i++) {
      view.setUint8(offset + i, value.charCodeAt(i));
    }
  };

  write(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  write(8, "WAVE");
  write(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  write(36, "data");
  view.setUint32(40, pcm.length, true);

  const output = new Uint8Array(44 + pcm.length);
  output.set(new Uint8Array(header), 0);
  output.set(pcm, 44);

  return output;
}

function bytesToBase64(bytes) {
  let binary = "";
  const chunkSize = 8192;

  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, i + chunkSize)
    );
  }

  return btoa(binary);
}

async function translate(data, env) {
  const key = getKey(data, env);
  const text = data.text || "";
  const target = data.target_language || data.target || "Persian";

  if (!key) return json({ error: "Gemini API key is missing" }, 401);
  if (!text.trim()) return json({ error: "Text is required" }, 400);

  const result = await gemini("gemini-2.5-flash", key, {
    contents: [{
      parts: [{
        text: `Translate the following text into ${target}.
Return only the translation:\n\n${text}`
      }]
    }]
  });

  const translatedText = getText(result);

  return json({
    success: true,
    translatedText,
    text: translatedText,
    provider: "Gemini"
  });
}

async function speech(data, env) {
  const key = getKey(data, env);
  const text = data.text || "";

  if (!key) return json({ error: "Gemini API key is missing" }, 401);
  if (!text.trim()) return json({ error: "Text is required" }, 400);

  const result = await gemini(
    "gemini-2.5-flash-preview-tts",
    key,
    {
      contents: [{
        parts: [{ text }]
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

  const audioPart = (
    result.candidates?.[0]?.content?.parts || []
  ).find(part => part.inlineData?.data);

  if (!audioPart) {
    throw new Error("Gemini returned no audio data");
  }

  let audio = base64ToBytes(audioPart.inlineData.data);
  let mimeType = audioPart.inlineData.mimeType || "audio/L16";

  if (
    mimeType.includes("L16") ||
    mimeType.includes("pcm")
  ) {
    audio = pcmToWav(audio);
    mimeType = "audio/wav";
  }

  return json({
    success: true,
    audio: bytesToBase64(audio),
    mime_type: mimeType,
    provider: "Gemini"
  });
}

async function transcribe(data, env) {
  const key = getKey(data, env);
  const audio = data.audio || data.audio_base64 || "";
  const mimeType = data.mime_type || data.mimeType || "audio/wav";

  if (!key) return json({ error: "Gemini API key is missing" }, 401);
  if (!audio) return json({ error: "Audio is required" }, 400);

  const result = await gemini("gemini-2.5-flash", key, {
    contents: [{
      parts: [
        {
          text: "Transcribe this audio accurately. Return only the spoken words."
        },
        {
          inlineData: {
            mimeType,
            data: audio
          }
        }
      ]
    }]
  });

  const transcript = getText(result);

  return json({
    success: true,
    transcript,
    text: transcript,
    provider: "Gemini"
  });
}

async function getChannels(url) {
  const language = url.searchParams.get("language");
  const country = url.searchParams.get("country");

  let playlist;

  if (country) {
    playlist = `https://iptv-org.github.io/iptv/countries/${country.toLowerCase()}.m3u`;
  } else {
    const code = language || "fas";
    playlist = `https://iptv-org.github.io/iptv/languages/${code.toLowerCase()}.m3u`;
  }

  const response = await fetch(playlist);

  if (!response.ok) {
    return json({
      error: "Playlist unavailable",
      status: response.status
    }, 502);
  }

  return new Response(await response.text(), {
    headers: {
      ...cors,
      "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8"
    }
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
          provider: "Gemini"
        });
      }

      if (request.method === "GET" && path === "/health") {
        return json({
          status: "ok",
          version: VERSION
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
        success: false,
        error: "خطای داخلی سرور",
        details: error.message || "Unknown error",
        version: VERSION
      }, 500);
    }
  }
};
