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
  const size = 8192;

  for (let i = 0; i < bytes.length; i += size) {
    binary += String.fromCharCode(
      ...bytes.subarray(i, i + size)
    );
  }

  return btoa(binary);
}

// دریافت شبکه‌ها از فهرست عمومی IPTV-org
async function getChannels(url) {
  const response = await fetch(url, {
    headers: {
      "User-Agent": "SAFA-TV/1.0"
    }
  });

  if (!response.ok) {
    return json({
      error: "Channel list could not be loaded",
      status: response.status
    }, 502);
  }

  const playlist = await response.text();
  const lines = playlist.split(/\r?\n/);
  const channels = [];

  let current = null;

  for (const rawLine of lines) {
    const line = rawLine.trim();

    if (line.startsWith("#EXTINF:")) {
      const logo = line.match(/tvg-logo="([^"]*)"/i);
      const group = line.match(/group
