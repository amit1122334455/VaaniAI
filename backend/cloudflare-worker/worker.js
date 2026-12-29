/**
 * Bhumika AI — Free Cloudflare Worker Proxy (No-Key Friend Mode)
 *
 * Keeps your API keys safely hidden in Cloudflare Secrets (zero keys in APK!).
 * Supports OpenAI-compatible POST /v1/chat/completions with automatic fallback:
 *   1. Groq (ultra-fast free tier)
 *   2. Gemini (OpenAI-compatible endpoint)
 *   3. OpenRouter (free models)
 *
 * Required Cloudflare Secrets (Settings -> Variables and Secrets):
 *   - GROQ_API_KEY        (optional)
 *   - GEMINI_API_KEY      (optional)
 *   - OPENROUTER_API_KEY  (optional)
 * Optional:
 *   - APP_SECRET          (if set, clients must send Authorization: Bearer <APP_SECRET>)
 *   - MAX_REQ_PER_MIN     (default: 20 per IP)
 */

const ipBuckets = new Map();

function checkRateLimit(ip, limit) {
  const now = Date.now();
  const windowMs = 60_000;
  const entry = ipBuckets.get(ip) || { count: 0, resetAt: now + windowMs };
  if (now > entry.resetAt) {
    entry.count = 0;
    entry.resetAt = now + windowMs;
  }
  entry.count += 1;
  ipBuckets.set(ip, entry);
  return entry.count <= limit;
}

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS"
    }
  });
}

async function callUpstream(url, apiKey, payload, extraHeaders = {}) {
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": `Bearer ${apiKey}`,
      ...extraHeaders
    },
    body: JSON.stringify(payload)
  });
  const text = await res.text();
  return { ok: res.ok, status: res.status, text };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return json({ ok: true }, 204);
    }

    const url = new URL(request.url);
    const available = [
      env.GROQ_API_KEY ? "groq" : null,
      env.GEMINI_API_KEY ? "gemini" : null,
      env.OPENROUTER_API_KEY ? "openrouter" : null
    ].filter(Boolean);

    if (url.pathname === "/health" || url.pathname === "/") {
      return json({
        ok: true,
        service: "Bhumika AI Proxy",
        creator: "AmmuAicreation",
        providers: available
      });
    }

    if (url.pathname !== "/v1/chat/completions" || request.method !== "POST") {
      return json({ error: { message: "Not found. Use POST /v1/chat/completions" } }, 404);
    }

    // Optional shared secret protection so strangers cannot abuse your proxy
    if (env.APP_SECRET) {
      const auth = request.headers.get("Authorization") || "";
      if (auth !== `Bearer ${env.APP_SECRET}`) {
        return json({ error: { message: "Unauthorized proxy access" } }, 401);
      }
    }

    const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
    const maxPerMin = Number(env.MAX_REQ_PER_MIN || 20);
    if (!checkRateLimit(clientIp, maxPerMin)) {
      return json({ error: { message: "Too many requests. Please wait a minute." } }, 429);
    }

    if (available.length === 0) {
      return json({ error: { message: "No provider keys configured in Cloudflare Secrets." } }, 500);
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: { message: "Invalid JSON body" } }, 400);
    }

    const errors = [];

    // 1. Groq (fast primary)
    if (env.GROQ_API_KEY) {
      const groqPayload = { ...body, model: "llama-3.3-70b-versatile" };
      delete groqPayload.reasoning_effort;
      const r = await callUpstream(
        "https://api.groq.com/openai/v1/chat/completions",
        env.GROQ_API_KEY,
        groqPayload
      );
      if (r.ok) {
        return new Response(r.text, {
          status: 200,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" }
        });
      }
      errors.push(`groq:${r.status}`);
    }

    // 2. Gemini (OpenAI-compatible endpoint)
    if (env.GEMINI_API_KEY) {
      const gemPayload = { ...body, model: "gemini-2.5-flash" };
      delete gemPayload.reasoning_effort;
      const r = await callUpstream(
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        env.GEMINI_API_KEY,
        gemPayload
      );
      if (r.ok) {
        return new Response(r.text, {
          status: 200,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" }
        });
      }
      errors.push(`gemini:${r.status}`);
    }

    // 3. OpenRouter (free fallback)
    if (env.OPENROUTER_API_KEY) {
      const orPayload = { ...body, model: "openrouter/free" };
      const r = await callUpstream(
        "https://openrouter.ai/api/v1/chat/completions",
        env.OPENROUTER_API_KEY,
        orPayload,
        { "HTTP-Referer": "https://bhumika-ai.local", "X-Title": "Bhumika AI" }
      );
      if (r.ok) {
        return new Response(r.text, {
          status: 200,
          headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" }
        });
      }
      errors.push(`openrouter:${r.status}`);
    }

    return json(
      { error: { message: `All upstream providers failed (${errors.join(", ")})` } },
      502
    );
  }
};
