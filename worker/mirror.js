// GitHub mirror for Cloudflare Workers (PRIVATE by default).
//
// Used by the GitHub Manager app (Settings > Mirror). It forwards requests to GitHub hosts only.
//
//   https://YOUR-WORKER/api.github.com/user                      GitHub API
//   https://YOUR-WORKER/github.com/OWNER/REPO/archive/main.zip   any github.com page / file
//   https://YOUR-WORKER/repo/OWNER/REPO[/REF]                    repository as a .zip
//   https://YOUR-WORKER/release/OWNER/REPO/TAG/ASSET             release asset (TAG may be "latest")
//   https://YOUR-WORKER/status                                   GitHub status (githubstatus.com summary JSON)
//   https://YOUR-WORKER/webhook/github                           GitHub webhook receiver (HMAC with WEBHOOK_SECRET, no MIRROR_KEY)
//   https://YOUR-WORKER/push/register                            device registration for push (MIRROR_KEY)
//
// Privacy rules enforced here:
//   1. The secret MIRROR_KEY is REQUIRED. Without it the Worker refuses everything (it never runs open).
//      Every request must send the header  X-Mirror-Key: <key>.
//   2. Browsers are refused: no CORS, and any request that carries Origin / Sec-Fetch-* headers is
//      rejected, so a web page or the browser console cannot call the Worker (the app never sends them).
//      Set the variable ALLOW_BROWSER=1 only if you really want to open links in a browser (then the key
//      may also be passed as ?k=KEY).
//   3. Only GitHub hosts are reachable, the token goes only to GitHub itself, and redirects can never
//      leave the allowed hosts.

const HOSTS = [
  /^github\.com$/,
  /^([a-z0-9-]+\.)+github\.com$/,
  /^([a-z0-9-]+\.)*githubusercontent\.com$/,
  /^([a-z0-9-]+\.)*githubstatus\.com$/,
  /^productionresultssa\d+\.blob\.core\.windows\.net$/,
];

// the token is only forwarded to GitHub itself, never to the storage hosts GitHub redirects to
const TOKEN_HOSTS = /^(api\.github\.com|uploads\.github\.com|github\.com)$/;

const STATUS_URL = "https://www.githubstatus.com/api/v2/summary.json";

const METHODS = new Set(["GET", "HEAD", "POST", "PUT", "PATCH", "DELETE"]);
const DROP_REQUEST = /^(host|cf-|x-forwarded-|x-real-ip|x-mirror-key|connection|content-length$|origin$|referer$|cookie$|sec-)/i;
const DROP_RESPONSE = /^(set-cookie|strict-transport-security|alt-svc)$/i;

const allowed = (host) => HOSTS.some((re) => re.test(host));

const SAFE_HEADERS = {
  "content-type": "text/plain; charset=utf-8",
  "cache-control": "no-store",
  "x-content-type-options": "nosniff",
  "referrer-policy": "no-referrer",
};

function reply(status, text) {
  return new Response(text, { status, headers: SAFE_HEADERS });
}

// compares two strings without leaking, through timing, how many leading characters matched
async function sameSecret(a, b) {
  const enc = new TextEncoder();
  const [x, y] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(a)),
    crypto.subtle.digest("SHA-256", enc.encode(b)),
  ]);
  const u = new Uint8Array(x);
  const v = new Uint8Array(y);
  let diff = 0;
  for (let i = 0; i < u.length; i++) diff |= u[i] ^ v[i];
  return diff === 0;
}

// friendly shortcuts -> real GitHub URL (or null when the path is not a shortcut)
function shortcut(path) {
  let p;
  try {
    p = path.split("/").filter(Boolean).map(decodeURIComponent);
  } catch (_) {
    return null;
  }
  const safe = (s) => encodeURIComponent(s);
  // githubstatus.com is blocked in some countries: the app asks the Worker for it instead
  if (p[0] === "status" && p.length === 1) return STATUS_URL;
  if (p[0] === "repo" && p.length >= 3) {
    const ref = p.length > 3 ? p.slice(3).map(safe).join("/") : "HEAD";
    return `https://github.com/${safe(p[1])}/${safe(p[2])}/archive/${ref}.zip`;
  }
  if (p[0] === "release" && p.length >= 5) {
    const [, owner, repo, tag] = p;
    const asset = p.slice(4).map(safe).join("/");
    return tag === "latest"
      ? `https://github.com/${safe(owner)}/${safe(repo)}/releases/latest/download/${asset}`
      : `https://github.com/${safe(owner)}/${safe(repo)}/releases/download/${safe(tag)}/${asset}`;
  }
  return null;
}


const KINDS = ["run_ok", "run_fail", "pr_opened", "pr_review", "pr_merged", "issue_opened", "issue_comment", "release"];
const ID_RE = /^[A-Za-z0-9_-]{16,64}$/;
const REPO_RE = /^[A-Za-z0-9._-]{1,100}\/[A-Za-z0-9._-]{1,100}$/;

const enc = new TextEncoder();

function toB64(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s);
}

function fromB64(str) {
  const s = atob(str.replace(/-/g, "+").replace(/_/g, "/"));
  const out = new Uint8Array(s.length);
  for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
  return out;
}

function toB64Url(bytes) {
  return toB64(bytes).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function clip(v, n) {
  const s = String(v == null ? "" : v);
  return s.length > n ? s.slice(0, n - 1) + "\u2026" : s;
}

function hex(bytes) {
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function signatureOk(secret, body, header) {
  if (!header || !header.startsWith("sha256=")) return false;
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const mac = new Uint8Array(await crypto.subtle.sign("HMAC", key, body));
  return sameSecret(hex(mac), header.slice(7).toLowerCase());
}

function classify(event, p) {
  const repo = p.repository && p.repository.full_name;
  if (!repo) return null;
  const who = (p.sender && p.sender.login) || "";
  const base = { v: 1, repo, who, ts: Date.now() };
  if (event === "workflow_run" && p.action === "completed" && p.workflow_run) {
    const r = p.workflow_run;
    const ok = r.conclusion === "success";
    const bad = ["failure", "timed_out", "startup_failure"].includes(r.conclusion);
    if (!ok && !bad) return null;
    return { ...base, kind: ok ? "run_ok" : "run_fail", title: clip(`${repo}: ${r.name} ${r.conclusion}`, 140),
      body: clip(`#${r.run_number} \u00b7 ${r.head_branch || ""}`, 240), url: r.html_url, runId: r.id };
  }
  if (event === "pull_request" && p.pull_request) {
    const pr = p.pull_request;
    let kind = null;
    if (p.action === "opened" || p.action === "ready_for_review") kind = "pr_opened";
    else if (p.action === "review_requested") kind = "pr_review";
    else if (p.action === "closed" && pr.merged) kind = "pr_merged";
    if (!kind) return null;
    return { ...base, kind, title: clip(`${repo}#${pr.number}: ${pr.title}`, 140), body: clip(who, 240), url: pr.html_url, number: pr.number };
  }
  if (event === "pull_request_review" && p.action === "submitted" && p.pull_request && p.review) {
    const pr = p.pull_request;
    return { ...base, kind: "pr_review", title: clip(`${repo}#${pr.number}: ${pr.title}`, 140),
      body: clip(`${who} \u00b7 ${p.review.state}`, 240), url: p.review.html_url || pr.html_url, number: pr.number };
  }
  if (event === "issues" && (p.action === "opened" || p.action === "assigned") && p.issue) {
    return { ...base, kind: "issue_opened", title: clip(`${repo}#${p.issue.number}: ${p.issue.title}`, 140), body: clip(who, 240),
      url: p.issue.html_url, number: p.issue.number };
  }
  if (event === "issue_comment" && p.action === "created" && p.issue && p.comment) {
    return { ...base, kind: "issue_comment", title: clip(`${repo}#${p.issue.number}: ${p.issue.title}`, 140),
      body: clip(`${who}: ${p.comment.body}`, 240), url: p.comment.html_url, number: p.issue.number };
  }
  if (event === "release" && p.action === "published" && p.release) {
    return { ...base, kind: "release", title: clip(`${repo} ${p.release.tag_name}`, 140), body: clip(p.release.name || "", 240), url: p.release.html_url };
  }
  return null;
}

async function seal(keyB64, obj) {
  const raw = fromB64(keyB64);
  const key = await crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt"]);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, enc.encode(JSON.stringify(obj))));
  const out = new Uint8Array(iv.length + ct.length);
  out.set(iv, 0);
  out.set(ct, iv.length);
  return toB64Url(out);
}

function pemToDer(pem) {
  const body = pem.replace(/-----[A-Z ]+-----/g, "").replace(/\s+/g, "");
  return fromB64(body);
}

let fcmCache = { token: "", exp: 0 };

async function fcmAccess(sa) {
  const now = Math.floor(Date.now() / 1000);
  if (fcmCache.token && fcmCache.exp - 60 > now) return fcmCache.token;
  const part = (o) => toB64Url(enc.encode(JSON.stringify(o)));
  const head = part({ alg: "RS256", typ: "JWT" });
  const claim = part({ iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 });
  const key = await crypto.subtle.importKey("pkcs8", pemToDer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, enc.encode(`${head}.${claim}`)));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${head}.${claim}.${toB64Url(sig)}`,
  });
  if (!res.ok) throw new Error("fcm auth");
  const j = await res.json();
  fcmCache = { token: j.access_token, exp: now + (j.expires_in || 3000) };
  return fcmCache.token;
}

function publicHost(h) {
  const host = h.toLowerCase();
  if (host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) return false;
  if (/^\d+\.\d+\.\d+\.\d+$/.test(host)) {
    const [a, b] = host.split(".").map(Number);
    return !(a === 10 || a === 127 || a === 0 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168));
  }
  if (host.includes(":") || host.startsWith("[")) return false;
  return host.includes(".");
}

async function deliver(env, sub, payload) {
  const msg = await seal(sub.key, payload);
  let gone = false;
  try {
    if (sub.type === "up") {
      const res = await fetch(sub.endpoint, {
        method: "POST",
        headers: { "content-type": "application/octet-stream", ttl: "86400", urgency: "high" },
        body: msg,
        redirect: "manual",
      });
      gone = res.status === 404 || res.status === 410;
    } else if (sub.type === "fcm" && env.FCM_SERVICE_ACCOUNT) {
      const sa = JSON.parse(env.FCM_SERVICE_ACCOUNT);
      const access = await fcmAccess(sa);
      const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
        method: "POST",
        headers: { authorization: `Bearer ${access}`, "content-type": "application/json" },
        body: JSON.stringify({ message: { token: sub.token, data: { p: msg }, android: { priority: "HIGH", ttl: "86400s" } } }),
      });
      gone = res.status === 404;
    }
  } catch (_) {
    return;
  }
  if (gone) await env.PUSH.delete(`sub:${sub.id}`);
}

async function fanOut(env, payload) {
  const repo = payload.repo.toLowerCase();
  let cursor;
  do {
    const page = await env.PUSH.list({ prefix: "sub:", cursor });
    for (const k of page.keys) {
      const raw = await env.PUSH.get(k.name);
      if (!raw) continue;
      let sub;
      try {
        sub = JSON.parse(raw);
      } catch (_) {
        continue;
      }
      if (sub.repos.length && !sub.repos.includes(repo)) continue;
      if (sub.events.length && !sub.events.includes(payload.kind)) continue;
      await deliver(env, sub, payload);
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
}

async function handleWebhook(request, env, ctx) {
  if (request.method !== "POST") return reply(405, "Method not allowed");
  if (!env.WEBHOOK_SECRET || env.WEBHOOK_SECRET.length < 16) return reply(503, "Webhook is not configured");
  const body = new Uint8Array(await request.arrayBuffer());
  if (body.length > 1024 * 1024) return reply(413, "Too large");
  if (!(await signatureOk(env.WEBHOOK_SECRET, body, request.headers.get("x-hub-signature-256")))) return reply(401, "Bad signature");
  const event = request.headers.get("x-github-event") || "";
  if (event === "ping") return reply(200, "pong");
  if (!env.PUSH) return reply(503, "Push storage is not configured");
  let data;
  try {
    data = JSON.parse(new TextDecoder().decode(body));
  } catch (_) {
    return reply(400, "Bad JSON");
  }
  const payload = classify(event, data);
  if (!payload) return reply(202, "Ignored");
  ctx.waitUntil(fanOut(env, payload));
  return reply(202, "Accepted");
}

async function handleRegister(request, env) {
  if (!env.PUSH) return reply(503, "Push storage is not configured");
  let b;
  try {
    b = await request.json();
  } catch (_) {
    return reply(400, "Bad JSON");
  }
  if (!b || typeof b.id !== "string" || !ID_RE.test(b.id)) return reply(400, "Bad id");
  if (request.method === "DELETE" || b.remove === true) {
    await env.PUSH.delete(`sub:${b.id}`);
    return reply(200, "Removed");
  }
  if (b.type !== "up" && b.type !== "fcm") return reply(400, "Bad type");
  let key;
  try {
    key = fromB64(String(b.key || ""));
  } catch (_) {
    return reply(400, "Bad key");
  }
  if (key.length !== 32) return reply(400, "Bad key");
  const sub = { id: b.id, type: b.type, key: toB64(key), repos: [], events: [], at: Date.now() };
  if (b.type === "up") {
    let u;
    try {
      u = new URL(String(b.endpoint || ""));
    } catch (_) {
      return reply(400, "Bad endpoint");
    }
    if (u.protocol !== "https:" || u.username || u.password || !publicHost(u.hostname)) return reply(400, "Bad endpoint");
    sub.endpoint = u.toString();
  } else {
    if (!env.FCM_SERVICE_ACCOUNT) return reply(400, "FCM is not configured");
    const t = String(b.token || "");
    if (t.length < 20 || t.length > 4096) return reply(400, "Bad token");
    sub.token = t;
  }
  if (Array.isArray(b.repos)) {
    for (const r of b.repos.slice(0, 50)) {
      if (typeof r === "string" && REPO_RE.test(r)) sub.repos.push(r.toLowerCase());
    }
  }
  if (Array.isArray(b.events)) {
    for (const e of b.events) if (KINDS.includes(e) && !sub.events.includes(e)) sub.events.push(e);
  }
  await env.PUSH.put(`sub:${b.id}`, JSON.stringify(sub));
  return reply(200, "Registered");
}
export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    if (url.pathname === "/webhook/github") return handleWebhook(request, env, ctx);
    const browserMode = env.ALLOW_BROWSER === "1";

    // The key is mandatory: a Worker without MIRROR_KEY would be an open proxy for anyone on the internet.
    if (!env.MIRROR_KEY || env.MIRROR_KEY.length < 32) {
      return reply(503, "Mirror is not configured: add the secret MIRROR_KEY (at least 32 characters).");
    }

    // No CORS at all. Pre-flight requests are refused, so no web page can use this Worker.
    if (request.method === "OPTIONS") return reply(403, "Forbidden");

    // Browser traffic (a page, the console, a link typed in the address bar) always carries these headers.
    if (!browserMode) {
      if (request.headers.has("origin") || request.headers.has("sec-fetch-site") ||
          request.headers.has("sec-fetch-mode") || request.headers.has("sec-fetch-dest")) {
        return reply(403, "Forbidden");
      }
    }

    if (!METHODS.has(request.method)) return reply(405, "Method not allowed");

    const sent = request.headers.get("x-mirror-key") || (browserMode ? url.searchParams.get("k") : "") || "";
    if (!(await sameSecret(sent, env.MIRROR_KEY))) return reply(403, "Forbidden");
    url.searchParams.delete("k");

    if (url.pathname === "/" || url.pathname === "/__health") {
      return reply(200, "GitHub mirror is running.");
    }

    if (url.pathname === "/push/register") return handleRegister(request, env);
    if (url.pathname === "/push/info") {
      return new Response(JSON.stringify({ up: !!env.PUSH, fcm: !!(env.PUSH && env.FCM_SERVICE_ACCOUNT), webhook: !!env.WEBHOOK_SECRET }),
        { status: 200, headers: { ...SAFE_HEADERS, "content-type": "application/json" } });
    }

    const target = shortcut(url.pathname);
    let upstream;
    if (target) {
      upstream = new URL(target);
    } else {
      const m = url.pathname.match(/^\/([^/]+)(\/.*)?$/);
      if (!m) return reply(400, "Bad path");
      const host = m[1].toLowerCase();
      if (!allowed(host)) return reply(403, "Host not allowed");
      upstream = new URL("https://" + host + (m[2] || "/"));
      upstream.search = url.search;
    }

    const headers = new Headers();
    for (const [k, v] of request.headers) {
      if (!DROP_REQUEST.test(k)) headers.set(k, v);
    }
    if (!TOKEN_HOSTS.test(upstream.hostname)) headers.delete("authorization");

    if (!headers.has("user-agent")) headers.set("user-agent", "GitHubManagerApp");

    // the status page is public and changes slowly: a 30 second edge cache keeps it fast and light
    const isStatus = upstream.hostname === "www.githubstatus.com" || upstream.hostname === "githubstatus.com";
    const cache = isStatus && request.method === "GET" ? { cacheTtl: 30, cacheEverything: true } : undefined;

    const hasBody = request.method !== "GET" && request.method !== "HEAD";
    let res;
    try {
      res = await fetch(
        new Request(upstream.toString(), {
          method: request.method,
          headers,
          body: hasBody ? request.body : undefined,
          redirect: "manual",
        }),
        cache ? { cf: cache } : undefined
      );
    } catch (_) {
      return reply(502, "Upstream unreachable");
    }

    const out = new Headers();
    for (const [k, v] of res.headers) {
      if (!DROP_RESPONSE.test(k)) out.set(k, v);
    }
    out.set("cache-control", "no-store");
    out.set("x-content-type-options", "nosniff");
    out.set("referrer-policy", "no-referrer");
    // files from GitHub are never rendered as pages from this origin
    out.set("content-security-policy", "default-src 'none'; sandbox");

    // keep every redirect (release assets, archives, logs, artifacts) inside the mirror
    const loc = res.headers.get("location");
    if (loc) {
      try {
        const next = new URL(loc, upstream);
        if (!allowed(next.hostname)) return reply(502, "Redirect to a host that is not allowed");
        out.set("location", `${url.origin}/${next.hostname}${next.pathname}${next.search}`);
      } catch (_) {
        return reply(502, "Bad redirect");
      }
    }

    return new Response(res.body, { status: res.status, statusText: res.statusText, headers: out });
  },
};
