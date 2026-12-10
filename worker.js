const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, x-goog-api-key",
};

function response(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json; charset=utf-8",
    },
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: corsHeaders });
    }

    const url = new URL(request.url);
    const path = url.pathname;

    if (path === "/" || path === "/health") {
      return response({
        status: "online",
        app: "SAFA TV",
        version: "1.0",
      });
    }

    if (request.method !== "POST") {
      return response({ error: "Method not allowed" }, 405);
    }

    try {
      const body = await request.json();

      if (path === "/translate") {
        if (!env.OPENAI_API_KEY) {
          return response({ error: "OpenAI API key is not configured" }, 500);
        }

        const result = await fetch(
          "https://api.openai.com/v1/chat/completions",
          {
            method: "POST",
            headers: {
              Authorization: `Bearer ${env.OPENAI_API_KEY}`,
              "Content-Type": "application/json",
            },
            body: JSON.stringify({
              model: "gpt-4o-mini",
              messages: [
                {
                  role: "user",
                  content: `Translate this text into Persian. Return only the translation:\n${body.text || ""}`,
                },
              ],
            }),
          }
        );

        const data = await result.json();
        if (!result.ok) return response(data, result.status);

        return response({
          translation: data.choices?.[0]?.message?.content || "",
        });
      }

      if (path === "/speech") {
        if (!env.OPENAI_API_KEY) {
          return response({ error: "OpenAI API key is not configured" }, 500);
        }

        const result = await fetch(
          "https://api.openai.com/v1/audio/speech",
          {
            method: "POST",
            headers: {
              Authorization: `Bearer ${env.OPENAI_API_KEY}`,
              "Content-Type": "application/json",
            },
            body: JSON.stringify({
              model: "tts-1",
              voice: body.voice || "nova",
              input: body.text || "",
            }),
          }
        );

        if (!result.ok) {
          return response({ error: "Speech generation failed" }, result.status);
        }

        return new Response(result.body, {
          headers: {
            ...corsHeaders,
            "Content-Type": "audio/mpeg",
          },
        });
      }

      if (path === "/transcribe") {
        if (!env.OPENAI_API_KEY) {
          return response({ error: "OpenAI API key is not configured" }, 500);
        }

        return response({
          error: "Transcription requires multipart audio upload.",
        }, 501);
      }

      if (path === "/gemini-test") {
        if (!env.GEMINI_API_KEY) {
          return response({ error: "Gemini API key is not configured" }, 500);
        }

        const result = await fetch(
          "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
          {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "x-goog-api-key": env.GEMINI_API_KEY,
            },
            body: JSON.stringify({
              contents: [
                {
                  parts: [{ text: "Reply with: SAFA TV connected" }],
                },
              ],
            }),
          }
        );

        const data = await result.json();
        if (!result.ok) return response(data, result.status);

        return response({
          connected: true,
          message:
            data.candidates?.[0]?.content?.parts?.[0]?.text || "Connected",
        });
      }

      return response({ error: "Route not found" }, 404);
    } catch (error) {
      return response({ error: error.message || "Internal server error" }, 500);
    }
  },
};
