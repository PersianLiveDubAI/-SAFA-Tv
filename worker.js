const VERSION = "1.0.4";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
};

function response(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...cors,
      "Content-Type": "application/json; charset=utf-8"
    }
  });
}

// دریافت فهرست شبکه‌ها
async function getChannels(code = "fas", type = "languages") {
  const allowedTypes = ["languages", "countries"];

  if (!allowedTypes.includes(type)) {
    throw new Error("Invalid channel list type");
  }

  if (!/^[a-z]{2,3}$/i.test(code)) {
    throw new Error("Invalid country or language code");
  }

  const url =
    `https://iptv-org.github.io/iptv/${type}/${code.toLowerCase()}.m3u`;

  const result = await fetch(url);

  if (!result.ok) {
    throw new Error("Channel playlist not available");
  }

  const playlist = await result.text();
  const channels = [];
  let current = null;

  for (const line of playlist.split(/\r?\n/)) {
    const item = line.trim();

    if (item.startsWith("#EXTINF:")) {
      const name = item.split(",").pop().trim();
      const logo = item.match(/tvg-logo="([^"]*)"/i);
      const group = item.match(/group-title="([^"]*)"/i);

      current = {
        name,
        logo: logo ? logo[1] : "",
        category: group ? group[1] : "General",
        url: ""
      };
    } else if (item.startsWith("http") && current) {
      current.url = item;
      channels.push(current);
      current = null;
    }
  }

  return channels;
}

// ترجمه با Google Gemini
async function translate(data, env) {
  const text = data.text;
  const apiKey = data.api_key || env.GEMINI_API_KEY;

  if (!text || typeof text !== "string") {
    return response({ error: "Text is required" }, 400);
  }

  if (!apiKey) {
    return response({
      error: "Gemini API key is not configured"
    }, 500);
  }

  const target = data.target_language || "Persian";
  const source = data.source_language || "auto";

  const prompt =
    `Translate the following text from ${source} to ${target}. ` +
    `Return only the translated text:\n\n${text}`;

  const result = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey
      },
      body: JSON.stringify({
        contents: [
          {
            parts: [{ text: prompt }]
          }
        ]
      })
    }
  );

  const resultData = await result.json();

  if (!result.ok) {
    return response({
      error: "Gemini translation failed",
      details: resultData
    }, 502);
  }

  const translated =
    resultData.candidates?.[0]?.content?.parts
      ?.map(part => part.text || "")
      .join("") || "";

  if (!translated) {
    return response({
      error: "Gemini returned an empty translation",
      details: resultData
    }, 502);
  }

  return response({
    success: true,
    provider: "gemini",
    translated_text: translated
  });
}

// تبدیل متن به گفتار با OpenAI
async function speech(data,
