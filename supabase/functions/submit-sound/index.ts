// L-22: takes one community sound from the app (multipart form: sound, picture, title, language, terms) and puts it in the
// private inbox for the owner to check. Everything the app sends is checked again here, because anyone can call this address.
// Deploy (owner): supabase functions deploy submit-sound. JWT checking is off in supabase/config.toml, because the publishable key isn't a
// JWT; the key is checked here instead.
// Answers: 200 sent, 400 refused, 401 refused (not our key), 413 too_big, 429 limit, 500 failed; the body is {"result": "..."}.

const TERMS_VERSION = 1;
const MAX_BODY = 1_900_000;
const MAX_SOUND = 1_500_000; // 30 seconds is about 480 KB at 128 kbps, 1.2 MB at 320 kbps
const MAX_PICTURE = 300_000;
// How the app's picture starts: a PNG of 192 x 192. A few bytes can claim a huge picture, so the size counts too.
const PNG = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, 192, 0, 0, 0, 192];

const url = Deno.env.get("SUPABASE_URL")!;
const key: string = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")!)["default"];

const appKeys: string[] = Object.values(JSON.parse(Deno.env.get("SUPABASE_PUBLISHABLE_KEYS")!));

const answer = (status: number, result: string) =>
  new Response(JSON.stringify({ result }), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (request: Request) => {
  if (request.method !== "POST") return answer(405, "refused");
  if (!appKeys.includes(request.headers.get("apikey") ?? "")) return answer(401, "refused");
  const body = await readLimited(request, MAX_BODY);
  if (body === null) return answer(413, "too_big");

  let form: FormData;
  try {
    form = await new Response(body, { headers: { "Content-Type": request.headers.get("Content-Type") ?? "" } }).formData();
  } catch {
    return answer(400, "refused");
  }
  // Control and text-direction characters become a space; the two joiners stay, because emoji and Hindi need them.
  const title = text(form, "title").replace(/(?:(?![\u200c\u200d])[\p{C}\s])+/gu, " ").trim();
  const language = text(form, "language");
  const sound = await bytes(form, "sound");
  const picture = await bytes(form, "picture");
  const fits = [...title].length >= 1 && [...title].length <= 60 && /^[a-z]{2}$/.test(language) && text(form, "terms") === String(TERMS_VERSION) &&
    sound !== null && sound.length > 100 && sound.length <= MAX_SOUND &&
    // The two zeros matter: a text file can have "ftyp" in the same place, and ffmpeg would open the addresses in it.
    sound[0] === 0 && sound[1] === 0 && String.fromCharCode(...sound.subarray(4, 8)) === "ftyp" &&
    picture !== null && picture.length <= MAX_PICTURE && PNG.every((byte, i) => picture[i] === byte);
  if (!fits) return answer(400, "refused");

  const added = await call("/rest/v1/rpc/add_sound_submission", "POST", "application/json", JSON.stringify({
    p_title: title,
    p_audio_sha256: hex(await crypto.subtle.digest("SHA-256", sound)),
    p_language: language,
    p_terms_version: TERMS_VERSION,
    p_sender: await senderToday(request),
  }));
  if (!added.ok) return answer(500, "failed");
  const [{ result, submission_id: id }] = await added.json();
  if (result === "limit") return answer(429, "limit");
  // The same file again: it is waiting or was decided already, and the person needs to do nothing.
  if (result === "duplicate") return answer(200, "sent");

  const inbox = "/storage/v1/object/community-inbox";
  const files = [`${id}/sound.m4a`, `${id}/picture.png`];
  try {
    const first = await call(`${inbox}/${files[0]}`, "POST", "audio/mp4", sound);
    if (first.ok && (await call(`${inbox}/${files[1]}`, "POST", "image/png", picture)).ok) return answer(200, "sent");
  } catch {
    // The connection to the storage broke; cleaned up below like a refusal.
  }
  // Without its files a row is worth nothing and would block sending the sound again.
  await call(`/rest/v1/sound_submissions?id=eq.${id}`, "DELETE");
  await call(inbox, "DELETE", "application/json", JSON.stringify({ prefixes: files }));
  return answer(500, "failed");
});

function call(path: string, method: string, type = "application/json", body?: BodyInit) {
  return fetch(url + path, { method, headers: { apikey: key, "Content-Type": type }, body });
}

async function readLimited(request: Request, limit: number): Promise<Uint8Array | null> {
  const parts: Uint8Array[] = [];
  let size = 0;
  for await (const part of request.body ?? []) {
    size += part.length;
    if (size > limit) return null;
    parts.push(part);
  }
  const all = new Uint8Array(size);
  let at = 0;
  for (const part of parts) {
    all.set(part, at);
    at += part.length;
  }
  return all;
}

function text(form: FormData, name: string): string {
  const value = form.get(name);
  return typeof value === "string" ? value : "";
}

async function bytes(form: FormData, name: string): Promise<Uint8Array | null> {
  const value = form.get(name);
  return value instanceof File ? new Uint8Array(await value.arrayBuffer()) : null;
}

// shortcut: many addresses can still fill the 200 places that wait in all. If the inbox gets flooded, switch the category off (then
// nothing is taken) and add an app check (Play Integrity).
async function senderToday(request: Request): Promise<string> {
  // Cloudflare, in front of every Supabase project, sets the first header itself; the start of the second one is whatever the caller wrote.
  const address = request.headers.get("cf-connecting-ip") ?? (request.headers.get("x-forwarded-for") ?? "").split(",")[0].trim();
  // One home has a whole block of IPv6 addresses: only the first half, the network, counts.
  const place = address.includes(":") ? address.split("::")[0].split(":").slice(0, 4).join(":").replace(/(:0)+$/, "") : address;
  const secret = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const day = new Date().toISOString().slice(0, 10);
  return hex(await crypto.subtle.sign("HMAC", secret, new TextEncoder().encode(`${day} ${place}`)));
}

function hex(buffer: ArrayBuffer): string {
  return [...new Uint8Array(buffer)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}
