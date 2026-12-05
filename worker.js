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

async function getChannels(code = "fas", type = "languages") {
  const allowedTypes = ["languages", "countries"];
  if (!allowedTypes.includes(type)) {
    throw new Error("Invalid channel list type");
  }

  if (!/^[a-z]{2,3}$/i.test(code)) {
    throw new Error("Invalid country or language code");
  }

  const url = `https://iptv-org.github.io/iptv/${type}/${code.toLowerCase()}.m3u`;

  const result = await fetch(url);
  if (!result.ok) {
    throw new Error("Channel playlist not available");
  }

  const playlist = await result.text();
  const channels = [];
  let current = null;

  for (const line of playlist.split("\n")) {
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

async function translate(data, env) {
  const text = data.text;
  const apiKey = data.api_key || env.GEMINI_API_KEY;

  if (!text) {
    return response({ error: "Text is required" }, 400);
  }

  if (!apiKey) {
    return response({ error: "Gemini API key is not configured" }, 500);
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
        contents: [{ parts: [{ text: prompt }] }]
      })
    }
  );

  const dataResult = await result.json();

  if (!result.ok) {
    return response({
      error: "Gemini translation failed",
      details: dataResult
    }, result.status);
  }

  const translated =
    dataResult.candidates?.[0]?.content?.parts
      ?.map(part => part.text || "")
      .join("") || "";

  return response({
    success: true,
    provider: "gemini",
    translated_text: translated
  });
}

async function speech(data, env) {
  const apiKey = data.api_key || env.OPENAI_API_KEY;

  if (!data.text) {
    return response({ error: "Text is required" }, 400);
  }

  if (!apiKey) {
    return response({
      error: "OpenAI API key is required for speech"
    }, 500);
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
        voice: data.voice || "alloy",
        input: data.text,
        response_format: "mp3"
      })
    }
  );

  if (!result.ok) {
    return response({
      error: "Speech generation failed",
      details: await result.text()
    }, result.status);
  }

  return new Response(result.body, {
    headers: {
      ...cors,
      "Content-Type": "audio/mpeg"
    }
  });
}

async function transcribe(request, env) {
  const apiKey = env.OPENAI_API_KEY;

  if (!apiKey) {
    return response({
      error: "Open
