const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function response(data, status = 200, type = "application/json") {
  return new Response(
    type === "application/json" ? JSON.stringify(data) : data,
    {
      status,
      headers: {
        ...CORS,
        "Content-Type": type
      }
    }
  );
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: CORS });
    }

    if (path === "/" || path === "/health") {
      return response({
        service: "SAFA TV Global AI",
        status: "online",
        version: "1.2.0"
      });
    }

    if (path === "/channels") {
      try {
        const type = url.searchParams.get("type") || "countries";
        const code = (url.searchParams.get("code") || "ir")
          .toLowerCase();

        if (!/^[a-z]{2,3}$/.test(code)) {
          return response({ error: "Invalid country or language code" }, 400);
        }

        const allowed = ["countries", "languages"];

        if (!allowed.includes(type)) {
          return response({ error: "Invalid playlist type" }, 400);
        }

        const playlist =
          `https://iptv-org.github.io/iptv/${type}/${code}.m3u`;

        const result = await fetch(playlist);

        if (!result.ok) {
          return response({
            error: "Playlist unavailable",
            code
          }, 404);
        }

        const content = await result.text();

        return response(content, 200, "application/vnd.apple.mpegurl");

      } catch (error) {
        return response({ error: error.message }, 500);
      }
    }

    if (path === "/translate" && request.method === "POST") {
      try {
        const data = await request.json();

        const text = String(data.text || "").trim();
        const apiKey = data.api_key || env.GEMINI_API_KEY;

        if (!text) {
          return response({ error: "Text is required" }, 400);
        }

        if (!apiKey) {
          return response({ error: "Gemini API key is required" }, 401);
        }

        const result = await fetch(
          "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" +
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
                    "متن زیر را دقیق، روان و طبیعی به فارسی ترجمه کن. " +
                    "فقط ترجمه را برگردان:\n\n" + text
                }]
              }],
              generationConfig: {
                temperature: 0.2
              }
            })
          }
        );

        const resultData = await result.json();

        if (!result.ok) {
          return response({
            error: "Gemini request failed",
            details: resultData
          }, 502);
        }

        const translated =
          resultData.candidates?.[0]?.content?.parts
            ?.map(p => p.text || "")
            .join("") || "";

        return response({
          success: true,
          provider: "gemini",
          translated_text: translated
        });

      } catch (error) {
        return response({ error: error.message }, 500);
      }
    }

    if (path === "/speech" && request.method === "POST") {
      try {
        const data = await request.json();
        const text = String(data.text || "").trim();

        if (!text) {
          return response({ error: "Text is required" }, 400);
        }

        const apiKey = data.api_key || env.OPENAI_API_KEY;

        if (!apiKey) {
          return response({
            error: "OpenAI API key required for speech"
          }, 401);
        }

        const result = await fetch(
          "https://api.openai.com/v1/audio/speech",
          {
            method: "POST",
            headers: {
              "Authorization": `Bearer ${apiKey}`,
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

        if (!result.ok) {
          return response({
            error: "Speech generation failed",
            details: await result.text()
          }, 502);
        }

        return new Response(result.body, {
          status: 200,
          headers: {
            ...CORS,
            "Content-Type": "audio/mpeg",
            "Content-Disposition": "inline; filename=safa_voice.mp3"
          }
        });

      } catch (error) {
        return response({ error: error.message }, 500);
      }
    }

    if (path === "/transcribe" && request.method === "POST") {
      try {
        const apiKey = env.OPENAI_API_KEY;

        if (!apiKey) {
          return response({
            error: "OPENAI_API_KEY is not configured"
          }, 401);
        }

        const incoming = await request.formData();
        const audio = incoming.get("file");

        if (!audio) {
          return response({ error: "Audio file is required" }, 400);
        }

        const form = new FormData();
        form.append("file", audio, "audio.m4a");
        form.append("model", "whisper-1");
        form.append("language", "fa");

        const result = await fetch(
          "https://api.openai.com/v1/audio/transcriptions",
          {
            method: "POST",
            headers: {
              "Authorization": `Bearer ${apiKey}`
            },
            body: form
          }
        );

        const resultData = await result.json();

        if (!result.ok) {
          return response({
            error: "Transcription failed",
            details: resultData
          }, 502);
        }

        return response({
          success: true,
          text: resultData.text || ""
        });

      } catch (error) {
        return response({ error: error.message }, 500);
      }
    }

    return response({ error: "Not found" }, 404);
  }
};
