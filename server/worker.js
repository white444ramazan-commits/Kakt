const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS, GET",
  "Access-Control-Allow-Headers": "Authorization, Content-Type",
  "Access-Control-Max-Age": "86400"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" }
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }

    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "Bohdan Bridge API proxy" });
    }

    if (url.pathname !== "/v1/responses" || request.method !== "POST") {
      return json({ error: "Not found" }, 404);
    }

    if (!env.OPENAI_API_KEY || !env.BRIDGE_TOKEN) {
      return json({ error: "Worker secrets are not configured" }, 503);
    }

    const authorization = request.headers.get("Authorization") || "";
    if (authorization !== "Bearer " + env.BRIDGE_TOKEN) {
      return json({ error: "Unauthorized" }, 401);
    }

    try {
      const raw = await request.text();
      if (new TextEncoder().encode(raw).length > 96 * 1024) {
        return json({ error: "Request body too large" }, 413);
      }

      const body = JSON.parse(raw);
      if (typeof body.model !== "string" || !Array.isArray(body.input)) {
        return json({ error: "Expected model and input fields" }, 400);
      }

      body.store = false;
      body.stream = false;

      const upstream = await fetch("https://api.openai.com/v1/responses", {
        method: "POST",
        headers: {
          "Authorization": "Bearer " + env.OPENAI_API_KEY,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(body)
      });

      const headers = new Headers(CORS);
      headers.set("Content-Type", upstream.headers.get("Content-Type") || "application/json");
      headers.set("Cache-Control", "no-store");
      return new Response(upstream.body, { status: upstream.status, headers });
    } catch (error) {
      return json({ error: "Proxy request failed", detail: String(error) }, 502);
    }
  }
};
