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

function decodeBase64(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);

  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }

  return bytes;
}

async function geminiRequest(model, key, body) {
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

  const data = await response.json();

  if (!response.ok) {
    throw new Error(
      data.error?.message || `Gemini error ${response.status}`
    );
  }

  return data;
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
        version: "2.0.0",
        provider: "Gemini"
      });
    }

    // دریافت شبکه‌های عمومی
    if (path === "/channels" && request.method === "GET") {
      try {
        const type =
          url.searchParams.get("type") || "countries";

        const code =
          (url.searchParams.get("code") || "ir").toLowerCase();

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
          return json({
            error: "Playlist unavailable",
            code
          }, 404);
        }

        return new Response(await response.text(), {
          headers: {
            ...CORS,
            "Content-Type":
              "application/vnd.apple.mpegurl; charset=utf-8"
          }
        });

      } catch (error) {
        return json({ error: error.message }, 500);
      }
    }

    // ترجمه فارسی با Gemini
    if (path === "/translate" && request.method === "POST") {
      try {
        const data = await request.json();

        const text = String(data.text || "").trim();
        const key = data.api_key || env.GEMINI_API_KEY;

        if (!text) {
          return json({ error: "Text is required" }, 400);
        }

        if (!key) {
          return json({
            error: "Gemini API key is required"
          }, 401);
        }

        const result = await geminiRequest(
          "gemini-2.5-flash",
          key,
          {
            contents: [{
              parts: [{
                text:
                  "متن زیر را دقیق و روان به فارسی ترجمه کن. فقط ترجمه را برگردان:\n\n" +
                  text
              }]
            }],
            generationConfig: {
              temperature: 0.2
            }
          }
        );

        const translated =
          result.candidates?.[0]?.content?.parts
            ?.map(part => part.text || "")
            .join("") || "";

        if (!translated) {
          return json({
            error: "Gemini returned an empty translation"
          }, 502);
        }

        return json({
          success: true,
          provider: "gemini",
          translated_text: translated
        });

      } catch (error) {
        return json({ error: error.message }, 502);
      }
    }

    // تولید صدای دوبله با Gemini
    if (path === "/speech" && request.method === "POST") {
      try {
        const data = await request.json();

        const text = String(data.text || "").trim();
        const key = data.api_key || env.GEMINI_API_KEY;

        if (!text) {
          return json({ error: "Text is required" }, 400);
        }

        if (!key) {
          return json({
            error: "Gemini API key is required"
          }, 401);
        }

        const result = await geminiRequest(
          "gemini-3.8-flash-tts",
          key,
          {
            contents: [{
              parts: [{
                text:
                  "متن زیر را با صدای طبیعی و واضح فارسی بخوان:\n" +
                  text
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

        const parts =
          result.candidates?.[0]?.content?.parts || [];

        const audioPart = parts.find(
          part => part.inlineData?.data
        );

        if (!audioPart) {
          return json({
            error: "Gemini did not return audio"
          }, 502);
        }

        const audio = decodeBase64(
          audioPart.inlineData.data
        );

        return new Response(audio, {
          status: 200,
          headers: {
            ...CORS,
            "Content-Type": "audio/wav",
            "Content-Disposition":
              "inline; filename=safa_voice.wav"
          }
        });

      } catch (error) {
        return json({
          error: error.message
        }, 502);
      }
    }

    return json({ error: "Not found" }, 404);
  }
};
