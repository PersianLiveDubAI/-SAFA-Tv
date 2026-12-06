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
        return json({ status: "ok", version: VERSION });
      }

      if (request.method === "GET" && path === "/channels") {
        return await getChannels(url);
      }

      if (request.method !== "POST") {
        return json({ error: "Method not allowed" }, 405);
      }

      const data = await request.json();

      if (path === "/translate") return await translate(data, env);
      if (path === "/speech") return await speech(data, env);
      if (path === "/transcribe") return await transcribe(data, env);

      return json({ error: "مسیر پیدا نشد" }, 404);

    } catch (error) {
      return json({
        error: "خطای داخلی سرور",
        details: error.message
      }, 500);
    }
  }
};
