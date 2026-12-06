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

async function gemini(model, key, body) {
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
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

  return decodeBase64(audioPart.inlineData.data);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: CORS });
    }

    if (path === "/" || path === "/health") {
      return json({
        service: "SAFA TV Global AI",
        status: "online",
        version: "3.0.0",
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

    // دریافت شبکه‌ها
    if (path === "/channels" && request.method === "GET") {
      try {
        const type = url.searchParams.get("type") || "countries";
        const code = (url.searchParams.get("code") || "ir").toLowerCase();

        if (!["countries", "languages"].includes(type)) {
          return json({ error: "Invalid playlist type" }, 400);
        }

        if (!/^[a-z]{2,3}$/.test(code)) {
          return json({ error: "Invalid code" }, 400);
        }

        const playlist =
          `https://iptv-org.github.io/iptv/${type}/${code}.m3u`;

        const response = await fetch(playlist);

        if (!response.ok) {
          return json({ error: "Playlist unavailable" }, 404);
        }

        return new Response(await response.text(), {
          headers: {
            ...CORS,
            "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
            "Cache-Control": "public, max-age=1800"
          }
        });
      } catch (error) {
        return json({ error: error.message }, 500);
      }
    }

    if (request.method !== "POST") {
      return json({ error: "Method not allowed" }, 405);
    }

    try {
      const data = await request.json();
      const key = data.api_key || env.GEMINI_API_KEY;

      if (!key) {
        return json({
          error: "Gemini API key is not configured"
        }, 401);
      }

      // ترجمه متن به فارسی
      if (path === "/translate") {
        const text = String(data.text || "").trim();

        if (!text) {
          return json({ error: "Text is required" }, 400);
        }

        if (text.length > 12000) {
          return json({ error: "Text is too long" }, 413);
        }

        const translated = await translateText(text, key);

        return json({
          success: true,
          provider: "gemini",
          translated_text: translated
        });
      }

      // تبدیل گفتار به متن
      if (path === "/transcribe") {
        const audio = data.audio_base64;
        const mimeType = data.mime_type || "audio/wav";

        if (!audio) {
          return json({ error: "audio_base64 is required" }, 400);
        }

        if (audio.length > 12000000) {
          return json({ error: "Audio is too large" }, 413);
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

      // تولید صدای فارسی
      if (path === "/speech") {
        const text = String(data.text || "").trim();

        if (!text) {
          return json({ error: "Text is required" }, 400);
        }

        if (text.length > 5000) {
          return json({ error: "Text is too long" }, 413);
        }

        const audio = await makeSpeech(text, key);

        return new Response(audio, {
          headers: {
            ...CORS,
            "Content-Type": "audio/wav",
            "Content-Disposition": "inline; filename=safa_voice.wav",
            "Cache-Control": "no-store"
          }
        });
      }

      // دوبله یک قطعه صوتی:
      // تشخیص گفتار → ترجمه فارسی → تولید صدای فارسی
      if (path === "/dub") {
        const audio = data.audio_base64;
        const mimeType = data.mime_type || "audio/wav";

        if (!audio) {
          return json({ error: "audio_base64 is required" }, 400);
        }

        if (audio.length > 12000000) {
          return json({ error: "Audio is too large" }, 413);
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
          audio_base64: btoa(
            String.fromCharCode(...dubbedAudio)
          ),
          audio_mime_type: "audio/wav"
        });
      }

      return json({ error: "Not found" }, 404);

    } catch (error) {
      return json({
        success: false,
        error: error.message || "Server error"
      }, 502);
    }
  }
};
