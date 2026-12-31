// L-73, L-74, L-75: everything the meme hub writes. One multipart form per call: `action` plus its fields. Reading the live posts needs no function (row level
// security, supabase/migrations/20261230150000_meme_hub.sql and 20261230200000_meme_hub_talk_and_video.sql). `key` is the random number the person's phone made; only its hash goes any further.
// Posting a meme needs a person who signed in with Google (L-76), and the database writes down which account it was; a comment carries the session of whoever is signed in, so that others see their username (L-77); everything else goes by the phone's number alone.
// Everything the app sends is checked again here, because anyone can call this address.
// Deploy (owner): supabase functions deploy hub. JWT checking is off in supabase/config.toml; the key is checked instead.
// Answers: 200 {"result": "sent" | "ok" | "gone", ...}, 400 refused, 401 refused (not our key) or sign_in (a post without a session, or one that ran out), 403 off (the hub is off: no post, reaction or comment; deleting and reporting go on), 413 too_big, 429 limit, 500 failed.
import { answer, bytes, drop, featureOn, type InboxFile, isJpeg, json, jpegSize, oneLine, type Person, readForm, rpc, senderToday, sha256, signedIn, submit, text, waitingPost } from "../_shared/inbox.ts";

const TERMS_VERSION = 2;
const MAX_BODY = 10_000_000;
const MAX_PICTURE = 1_400_000;
const MAX_VIDEO = 8_000_000;
const MAX_VIDEO_MS = 31_000;
const MAX_COMMENT = 200;
const MAX_PRESET = 20_000;
const MAX_WORDS = 1_000;
const MAX_SLOTS = 8;
const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;
const REACTIONS = ["laugh", "love", "wow", "sad"];
// The same rule as hubCommentHasContact in :core:domain, where the person is told: no links, mail addresses, names on other apps or phone numbers.
const CONTACT = /https?:|www\.|[\p{L}\p{N}-]\.(com|net|org|id|in|br|mx|me|io|co|ly|gg|app|xyz|link|site|shop|store|online|info)(?![\p{L}\p{N}])|@[\p{L}\p{N}_]|\d(?:[\s().+-]*\d){7,}/iu;
const REASONS = ["rights", "sexual", "child", "me", "hate", "other"];

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY);
  if (form instanceof Response) return form;
  const key = text(form, "key");
  if (!/^[0-9a-f]{64}$/.test(key)) return answer(400, "refused");
  const person = await sha256(new TextEncoder().encode(key));
  const post = text(form, "post");
  const comment = text(form, "comment");
  const country = text(form, "country");
  const action = text(form, "action");
  if ((post !== "" && !UUID.test(post)) || (comment !== "" && !UUID.test(comment))) return answer(400, "refused");
  if (["post", "react", "comment"].includes(action) && !(await featureOn("meme_hub"))) return answer(403, "off");

  switch (action) {
    case "post": {
      const account = await signedIn(request);
      return account instanceof Response ? account : await add(form, account, person, country, await senderToday(request));
    }
    case "react": {
      // No kind takes the reaction back.
      const kind = text(form, "kind");
      if (!post || (kind !== "" && !REACTIONS.includes(kind))) return answer(400, "refused");
      return await say("hub_react", { p_key: person, p_post: post, p_kind: kind || null, p_country: country, p_sender: await senderToday(request) });
    }
    case "comment": {
      if (!post) return answer(400, "refused");
      // No login needed; whoever is signed in is seen by their username.
      const account = request.headers.has("Authorization") ? await signedIn(request) : null;
      return account instanceof Response ? account : await addComment(form, person, post, country, await senderToday(request), account);
    }
    case "delete_comment":
      return comment ? await say("hub_delete_comment", { p_key: person, p_comment: comment }) : answer(400, "refused");
    case "report":
      if ((!post && !comment) || !REASONS.includes(text(form, "reason"))) return answer(400, "refused");
      if (comment) return await say("hub_report_comment", { p_reporter: person, p_comment: comment, p_reason: text(form, "reason"), p_sender: await senderToday(request) });
      return await say("hub_report", { p_reporter: person, p_post: post, p_reason: text(form, "reason"), p_sender: await senderToday(request) });
    case "report_person": {
      // A username or a photo: the meme next to it stays.
      const subject = text(form, "person");
      return UUID.test(subject) ? await say("hub_report_person", { p_reporter: person, p_person: subject, p_sender: await senderToday(request) }) : answer(400, "refused");
    }
    case "versions":
      if (!post) return answer(400, "refused");
      return await say("hub_set_versions", { p_key: person, p_post: post, p_allow: text(form, "on") === "true" });
    case "mine": {
      const [posts, comments] = await Promise.all([rpc("hub_mine", { p_key: person }), rpc("hub_mine_comments", { p_key: person })]);
      return posts.ok && comments.ok ? json({ result: "ok", posts: await posts.json(), comments: await comments.json() }) : answer(500, "failed");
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

async function add(form: FormData, account: Person, person: string, country: string, sender: string): Promise<Response> {
  const picture = await bytes(form, "picture");
  const base = await bytes(form, "base");
  const video = await bytes(form, "video");
  const duration = text(form, "duration_ms");
  const allow = text(form, "allow_versions") === "true";
  const parent = text(form, "parent");
  const name = text(form, "name");
  const language = text(form, "language");
  const words = [...oneLine(text(form, "words"))].slice(0, MAX_WORDS).join("");
  const preset = text(form, "preset") === "" ? null : recipe(text(form, "preset"));
  const size = isJpeg(picture, MAX_PICTURE) ? jpegSize(picture) : null;
  // A video comes with its length and a picture out of it, and offers no version.
  const videoOk = video === null ? duration === "" : isMp4(video) && /^\d{3,5}$/.test(duration) && Number(duration) >= 100 && Number(duration) <= MAX_VIDEO_MS && !allow;
  if (!size || !videoOk || (base !== null && !isJpeg(base, MAX_PICTURE)) || text(form, "terms") !== String(TERMS_VERSION) || !/^[A-Z]{2}$/.test(country) || !/^[a-z]{2}$/.test(language) ||
    !/^\d{1,2}-\d{1,2}-\d{1,2}$/.test(name) || (parent !== "" && !UUID.test(parent)) || (text(form, "preset") !== "" && !preset) || (!allow && (base !== null || preset !== null))) {
    return answer(400, "refused");
  }
  const files: InboxFile[] = [{ name: "picture.jpg", type: "image/jpeg", data: picture! }];
  if (base) files.push({ name: "base.jpg", type: "image/jpeg", data: base });
  if (video) files.push({ name: "video.mp4", type: "video/mp4", data: video });
  return submit("add_hub_post", "hub_posts", {
    p_account: account.id,
    p_email: account.email,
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
    p_answer: text(form, "answer") === "true",
    p_duration_ms: video ? Number(duration) : null,
    p_language: language,
    p_terms_version: TERMS_VERSION,
    p_content_sha256: await sha256(...(video ? [video] : [picture!])),
  }, files);
}

/** One of the app's ready-made replies by its number, or words, which the owner reads before anyone else does. */
async function addComment(form: FormData, person: string, post: string, country: string, sender: string, account: Person | null): Promise<Response> {
  const name = text(form, "name");
  const language = text(form, "language");
  const ready = text(form, "ready");
  const words = oneLine(text(form, "words"));
  const wordsOk = ready !== "" ? words === "" && /^\d{1,2}$/.test(ready) : words !== "" && [...words].length <= MAX_COMMENT && !CONTACT.test(words);
  if (!wordsOk || !/^\d{1,2}-\d{1,2}-\d{1,2}$/.test(name) || !/^[a-z]{2}$/.test(language)) return answer(400, "refused");
  const added = await rpc("hub_comment", {
    p_key: person,
    p_post: post,
    p_name: name,
    p_ready: ready === "" ? null : Number(ready),
    p_words: words || null,
    p_language: language,
    p_country: country,
    p_sender: sender,
    p_account: account?.id ?? null,
  });
  if (!added.ok) return answer(500, "failed");
  const [{ result, comment_id: id }] = await added.json();
  return result === "limit" ? answer(429, "limit") : json({ result, id });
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
  await drop("community-inbox", rows.flatMap((row) => row.waiting ? waitingPost(row.waiting) : []));
  return answer(200, "ok");
}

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

/** An MP4 by its first box, small enough. The owner's script draws it anew before anyone sees it. */
function isMp4(data: Uint8Array): boolean {
  return data.length > 1_000 && data.length <= MAX_VIDEO && String.fromCharCode(...data.slice(4, 8)) === "ftyp";
}
