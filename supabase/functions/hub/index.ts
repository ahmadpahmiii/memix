// L-73: everything the meme hub writes. One multipart form per call: `action` plus its fields. Reading the live posts needs no function (row level
// security, supabase/migrations/20261230150000_meme_hub.sql). `key` is the random number the person's phone made; only its hash goes any further.
// Everything the app sends is checked again here, because anyone can call this address.
// Deploy (owner): supabase functions deploy hub. JWT checking is off in supabase/config.toml; the key is checked instead.
// Answers: 200 {"result": "sent" | "ok" | "gone", ...}, 400 refused, 401 refused (not our key), 413 too_big, 429 limit, 500 failed.
import { answer, bytes, call, type InboxFile, oneLine, readForm, senderToday, sha256, submit, text } from "../_shared/inbox.ts";

const TERMS_VERSION = 1;
const MAX_BODY = 3_000_000;
const MAX_PICTURE = 1_400_000;
const MAX_PRESET = 20_000;
const MAX_WORDS = 1_000;
const MAX_SLOTS = 8;
const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;
const REASONS = ["rights", "sexual", "child", "me", "hate", "other"];

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY);
  if (form instanceof Response) return form;
  const key = text(form, "key");
  if (!/^[0-9a-f]{64}$/.test(key)) return answer(400, "refused");
  const person = await sha256(new TextEncoder().encode(key));
  const post = text(form, "post");
  const country = text(form, "country");
  const action = text(form, "action");
  if (post !== "" && !UUID.test(post)) return answer(400, "refused");

  switch (action) {
    case "post":
      return await add(form, person, country, await senderToday(request));
    case "laugh":
      if (!post) return answer(400, "refused");
      return await say("hub_laugh", { p_key: person, p_post: post, p_on: text(form, "on") === "true", p_country: country, p_sender: await senderToday(request) });
    case "report":
      if (!post || !REASONS.includes(text(form, "reason"))) return answer(400, "refused");
      return await say("hub_report", { p_reporter: person, p_post: post, p_reason: text(form, "reason"), p_sender: await senderToday(request) });
    case "versions":
      if (!post) return answer(400, "refused");
      return await say("hub_set_versions", { p_key: person, p_post: post, p_allow: text(form, "on") === "true" });
    case "mine": {
      const mine = await rpc("hub_mine", { p_key: person });
      return mine.ok ? json({ result: "ok", posts: await mine.json() }) : answer(500, "failed");
    }
    case "delete":
      if (!post) return answer(400, "refused");
      return await remove(person, post);
    case "delete_all":
      return await remove(person, null);
    default:
      return answer(400, "refused");
  }
});

async function add(form: FormData, person: string, country: string, sender: string): Promise<Response> {
  const picture = await bytes(form, "picture");
  const base = await bytes(form, "base");
  const allow = text(form, "allow_versions") === "true";
  const parent = text(form, "parent");
  const name = text(form, "name");
  const language = text(form, "language");
  const words = [...oneLine(text(form, "words"))].slice(0, MAX_WORDS).join("");
  const preset = text(form, "preset") === "" ? null : recipe(text(form, "preset"));
  const size = isJpeg(picture) ? jpegSize(picture) : null;
  if (!size || (base !== null && !isJpeg(base)) || text(form, "terms") !== String(TERMS_VERSION) || !/^[A-Z]{2}$/.test(country) || !/^[a-z]{2}$/.test(language) ||
    !/^\d{1,2}-\d{1,2}-\d{1,2}$/.test(name) || (parent !== "" && !UUID.test(parent)) || (text(form, "preset") !== "" && !preset) || (!allow && (base !== null || preset !== null))) {
    return answer(400, "refused");
  }
  const files: InboxFile[] = [{ name: "picture.jpg", type: "image/jpeg", data: picture! }];
  if (base) files.push({ name: "base.jpg", type: "image/jpeg", data: base });
  return submit("add_hub_post", "hub_posts", {
    p_key: person,
    p_sender: sender,
    p_country: country,
    p_name: name,
    p_words: words,
    p_width: size.width,
    p_height: size.height,
    p_preset: preset,
    p_allow_versions: allow,
    p_parent: parent || null,
    p_language: language,
    p_terms_version: TERMS_VERSION,
    p_content_sha256: await sha256(picture!),
  }, files);
}

/** Runs a database function that answers with one word. */
async function say(name: string, fields: Record<string, unknown>): Promise<Response> {
  const said = await rpc(name, fields);
  if (!said.ok) return answer(500, "failed");
  const result = await said.json();
  return answer(result === "limit" ? 429 : 200, result);
}

/** The rows go first: from then on nobody can find the files, and a file that can't be deleted now is found by `hub_posts.py clean`. */
async function remove(person: string, post: string | null): Promise<Response> {
  const removed = await rpc("hub_delete", { p_key: person, p_post: post });
  if (!removed.ok) return answer(500, "failed");
  const rows: { file: string | null; waiting: string | null }[] = await removed.json();
  await drop("media", rows.flatMap((row) => row.file ? [row.file] : []));
  await drop("community-inbox", rows.flatMap((row) => row.waiting ? [`${row.waiting}/picture.jpg`, `${row.waiting}/base.jpg`] : []));
  return answer(200, "ok");
}

async function drop(bucket: string, files: string[]) {
  if (files.length > 0) await call(`/storage/v1/object/${bucket}`, "DELETE", "application/json", JSON.stringify({ prefixes: [...new Set(files)] }));
}

const rpc = (name: string, fields: Record<string, unknown>) => call(`/rest/v1/rpc/${name}`, "POST", "application/json", JSON.stringify(fields));

const json = (value: unknown) => new Response(JSON.stringify(value), { headers: { "Content-Type": "application/json" } });

/** Where the words go, with nothing else in it: only the fields the app uses, so nobody can hide a text the owner never sees (`sample` is shown to them). */
function recipe(source: string): Record<string, unknown> | null {
  if (source.length > MAX_PRESET) return null;
  try {
    const { version, captionSlots } = JSON.parse(source);
    if (version !== 1 || !Array.isArray(captionSlots) || captionSlots.length === 0 || captionSlots.length > MAX_SLOTS) return null;
    return { version, captionSlots: captionSlots.map((source, index) => slot(isObject(source) ? source : {}, index)) };
  } catch {
    return null;
  }
}

function slot(source: Record<string, unknown>, index: number): Record<string, unknown> {
  const clean = plain(source, ["id", "maxLength", "centerX", "centerY", "styleId", "mixedCase", "scale", "rotation"]);
  clean.label = { en: `Text ${index + 1}` }; // the database wants one; never the sender's
  if (isObject(source.box)) clean.box = plain(source.box, ["width", "height"]);
  if (isObject(source.sample)) clean.sample = Object.fromEntries(Object.entries(source.sample).filter(([language, words]) => /^[a-z]{2}$/.test(language) && typeof words === "string"));
  if (isObject(source.style)) {
    const style = plain(source.style, ["fontId", "color", "outlineColor", "align", "letterSpacing", "lineSpacing", "curve"]);
    if (isObject(source.style.shadow)) style.shadow = plain(source.style.shadow, ["color", "softness"]);
    if (isObject(source.style.box)) style.box = plain(source.style.box, ["color", "corners"]);
    clean.style = style;
  }
  return clean;
}

/** The named fields that hold a number, a switch, nothing, or an id of the app: never a sentence. */
function plain(source: Record<string, unknown>, names: string[]): Record<string, unknown> {
  const ok = (value: unknown) => value === null || typeof value === "number" || typeof value === "boolean" || (typeof value === "string" && /^[A-Za-z0-9_-]{1,40}$/.test(value));
  return Object.fromEntries(names.filter((name) => name in source && ok(source[name])).map((name) => [name, source[name]]));
}

const isObject = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null && !Array.isArray(value);

/** A JPEG by its first bytes, small enough. */
function isJpeg(data: Uint8Array | null): data is Uint8Array {
  return data !== null && data.length > 100 && data.length <= MAX_PICTURE && data[0] === 0xff && data[1] === 0xd8 && data[2] === 0xff;
}

/** The size the file says it has: cards keep this much room before the picture is there. */
function jpegSize(data: Uint8Array): { width: number; height: number } | null {
  let at = 2;
  while (at + 9 < data.length && data[at] === 0xff) {
    const marker = data[at + 1];
    if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
      const height = data[at + 5] * 256 + data[at + 6];
      const width = data[at + 7] * 256 + data[at + 8];
      return width >= 100 && width <= 4096 && height >= 100 && height <= 4096 ? { width, height } : null;
    }
    at += 2 + data[at + 2] * 256 + data[at + 3];
  }
  return null;
}
