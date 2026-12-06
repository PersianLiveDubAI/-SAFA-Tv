const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...CORS,
      "Content-Type": "application/json; charset=utf-8"
    }
  });
}

function decodeBase64(value) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return bytes;
}

function encodeBase64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;

  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(
      i,
      Math.min(i + chunkSize, bytes.length)
    );
    binary += String.fromCharCode(...chunk);
  }

  return btoa(binary);
}

function pcmToWav(pcm, sampleRate = 24000, channels = 1) {
  const header = new ArrayBuffer(44);
  const view = new DataView(header);

  const writeString = (offset, value) => {
    for (let i = 0; i < value.length; i++) {
      view.setUint8(offset + i, value.charCodeAt(i));
    }
  };

  writeString(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  writeString(8, "WAVE");
  writeString(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, channels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * channels * 2, true);
  view.setUint16(32, channels * 2, true);
  view.setUint16(34, 16, true);
  writeString(36, "data");
  view.setUint32(40, pcm.length, true);

  const output = new Uint8Array(44 + pcm.length);
  output.set(new Uint8Array(header), 0);
  output.set(pcm, 44);

  return output;
}

async function gemini(model, key, body) {
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json"
      },
      body: JSON.stringify(body)
    }
  );

  const result = await response.json();

  if (!response.ok) {
    throw new Error(
      result.error?.message || `Gemini error: ${response.status}`
    );
  }

  return result;
}

function getText(result) {
  return (result.candidates?.[0]?.content?.parts || [])
    .map(part => part.text || "")
    .join("")
    .trim();
}

async function translateText(text, key) {
  const result = await gemini("gemini-2.5-flash", key, {
    contents: [{
      parts: [{
        text:
          "این متن را دقیق و روان به فارسی ترجمه کن. " +
          "فقط ترجمه را برگردان:\n\n" + text
      }]
    }],
    generationConfig: {
      temperature: 0.2
    }
  });

  const translated = getText(result);

  if (!translated) {
    throw new Error("ترجمه خالی برگشت.");
  }

  return translated;
}

async function transcribeAudio(audio, mimeType, key) {
  const result = await gemini("gemini-2.5-flash", key, {
    contents: [{
      parts: [
        {
          inlineData: {
            mimeType,
            data: audio
          }
        },
        {
          text:
            "گفتار داخل این فایل صوتی را دقیق پیاده‌سازی کن. " +
            "فقط متن گفته‌شده را بنویس."
        }
      ]
    }]
  });

  const transcript = getText(result);

  if (!transcript) {
    throw new Error("متنی از صدای ورودی تشخیص داده نشد.");
  }

  return transcript;
}

async function makeSpeech(text, key) {
  const result = await gemini(
    "gemini-2.5-flash-preview-tts",
    key,
    {
      contents: [{
        parts: [{
          text: "Say the following in Persian:\n" + text
        }]
      }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: {
          languageCode: "fa-IR",
          voiceConfig: {
            prebuiltVoiceConfig: {
              voiceName: "Kore"
            }
          }
        }
      }
    }
  );

  const parts = result.candidates?.[0]?.content?.parts || [];
  const audioPart = parts.find(p => p.inlineData?.data);

  if (!audioPart) {
    throw new Error("Gemini صدایی تولید نکرد.");
  }

  const pcm = decodeBase64(audioPart.inlineData.data);

  // خروجی PCM شانزده‌بیتی Gemini به WAV استاندارد تبدیل می‌شود.
  return pcmToWav(pcm, 24000, 1);
}

async function getPlaylist(type, code) {
  const playlist =
    `https://iptv-org.github.io/iptv/${type}/${code}.m3u`;

  let lastError;

  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const response = await fetch(playlist, {
        headers: {
          "User-Agent": "SAFA-TV"
        }
      });

      if (!response.ok) {
        throw new Error(`Playlist HTTP ${response.status}`);
      }

      const text = await response.text();

      if (!text.includes("#EXTM3U")) {
        throw new Error("فهرست M3U معتبر نیست.");
      }

      return text;
    } catch (error) {
      lastError = error;
    }
  }

  throw lastError || new Error("Playlist unavailable");
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: CORS
      });
    }

    if (path === "/" || path === "/health") {
      return json({
        service: "SAFA TV Global AI",
        status: "online",
        version: "3.1.0",
        provider: "Gemini",
        features: [
          "channels",
          "translation",
          "speech",
          "transcription",
          "dubbing"
        ]
      });
    }

    if (path === "/channels" && request.method === "GET") {
      try {
        const type =
          url.searchParams.get("type") || "countries";

        const code =
          (url.searchParams.get("code") || "ir").toLowerCase();

        if (!["countries", "languages"].includes(type)) {
          return json({
            error: "Invalid playlist type"
          }, 400);
        }

        if (!/^[a-z]{2,3}$/.test(code)) {
          return json({
            error: "Invalid code"
          }, 400);
        }

        const playlist = await getPlaylist(type, code);

        return new Response(playlist, {
          status: 200,
          headers: {
            ...CORS,
            "Content-Type":
              "application/vnd.apple.mpegurl; charset=utf-8",
            "Cache-Control": "public, max-age=1800"
          }
        });
      } catch (error) {
        return json({
          success: false,
          error: error.message || "Playlist error"
        }, 502);
      }
    }

    if (request.method !== "POST") {
      return json({
        error: "Method not allowed"
      }, 405);
    }

    try {
      const data = await request.json();

      const key = data.api_key || env.GEMINI_API_KEY;

      if (!key) {
        return json({
          error: "Gemini API key is not configured"
        }, 401);
      }

      if (path === "/translate") {
        const text = String(data.text || "").trim();

        if (!text) {
          return json({
            error: "Text is required"
          }, 400);
        }

        if (text.length > 12000) {
          return json({
            error: "Text is too long"
          }, 413);
        }

        const translated = await translateText(text, key);

        return json({
          success: true,
          provider: "gemini",
          translated_text: translated
        });
      }

      if (path === "/transcribe") {
        const audio = data.audio_base64;
        const mimeType = data.mime_type || "audio/wav";

        if (!audio) {
          return json({
            error: "audio_base64 is required"
          }, 400);
        }

        if (audio.length > 12000000) {
          return json({
            error: "Audio is too large"
          }, 413);
        }

        const transcript = await transcribeAudio(
          audio,
          mimeType,
          key
        );

        return json({
          success: true,
          provider: "gemini",
          transcript
        });
      }

      if (path === "/speech") {
        const text = String(data.text || "").trim();

        if (!text) {
          return json({
            error: "Text is required"
          }, 400);
        }

        if (text.length > 5000) {
          return json({
            error: "Text is too long"
          }, 413);
        }

        const audio = await makeSpeech(text, key);

        return new Response(audio, {
          status: 200,
          headers: {
            ...CORS,
            "Content-Type": "audio/wav",
            "Content-Disposition":
              "inline; filename=safa_voice.wav",
            "Cache-Control": "no-store"
          }
        });
      }

      if (path === "/dub") {
        const audio = data.audio_base64;
        const mimeType = data.mime_type || "audio/mp4";

        if (!audio) {
          return json({
            error: "audio_base64 is required"
          }, 400);
        }

        if (audio.length > 12000000) {
          return json({
            error: "Audio is too large"
          }, 413);
        }

        const transcript = await transcribeAudio(
          audio,
          mimeType,
          key
        );

        const translated = await translateText(
          transcript,
          key
        );

        const dubbedAudio = await makeSpeech(
          translated,
          key
        );

        return json({
          success: true,
          provider: "gemini",
          original_text: transcript,
          translated_text: translated,
          audio_base64: encodeBase64(dubbedAudio),
          audio_mime_type: "audio/wav"
        });
      }

      return json({
        error: "Not found"
      }, 404);

    } catch (error) {
      return json({
        success: false,
        error: error.message || "Server error"
      }, 502);
    }
  }
};
