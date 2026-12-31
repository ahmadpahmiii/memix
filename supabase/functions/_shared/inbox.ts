// What submit-sound (L-22), submit-template (L-27), submit-sticker (L-33), hub (L-73) and account (L-76) share: only our app's requests get in, sizes are limited while reading, and what
// passed goes into the private inbox as one row plus its files, or not at all.

const url = Deno.env.get("SUPABASE_URL")!;
const key: string = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS")!)["default"];
const appKeys: string[] = Object.values(JSON.parse(Deno.env.get("SUPABASE_PUBLISHABLE_KEYS")!));

export const answer = (status: number, result: string) =>
  new Response(JSON.stringify({ result }), { status, headers: { "Content-Type": "application/json" } });

export const json = (value: unknown) => new Response(JSON.stringify(value), { headers: { "Content-Type": "application/json" } });

/** Whether the owner has this feature on (public.feature_flags, P6-13). Anything but a clear yes is a no: no answer, no such flag, a database without flags. */
export async function featureOn(id: string): Promise<boolean> {
  try {
    const said = await call("/rest/v1/rpc/feature_on", "POST", "application/json", JSON.stringify({ p_id: id }));
    return said.ok && (await said.json()) === true;
  } catch {
    return false;
  }
}

/** The form of a request from our app, or the answer that refuses it. With a [feature] nothing of the body is read while that is off. */
export async function readForm(request: Request, maxBytes: number, feature?: string): Promise<FormData | Response> {
  if (request.method !== "POST") return answer(405, "refused");
  if (!appKeys.includes(request.headers.get("apikey") ?? "")) return answer(401, "refused");
  if (feature && !(await featureOn(feature))) return answer(403, "off");
  const body = await readLimited(request, maxBytes);
  if (body === null) return answer(413, "too_big");
  try {
    return await new Response(body as BodyInit, { headers: { "Content-Type": request.headers.get("Content-Type") ?? "" } }).formData();
  } catch {
    return answer(400, "refused");
  }
}

export type Person = { id: string; email: string };

/**
 * Who is signed in (L-76), or the answer that refuses the request. The app sends the person's session next to its own key; the sign-in service says whether it still holds and
 * whose it is. Only a Google account counts, and only the address Google gave: whoever has the app's key could otherwise make up an account with any address, or change theirs.
 */
export async function signedIn(request: Request): Promise<Person | Response> {
  const session = request.headers.get("Authorization") ?? "";
  if (!/^Bearer [\w-]+\.[\w-]+\.[\w-]+$/.test(session)) return answer(401, "sign_in");
  let person: { id?: unknown; identities?: { provider?: unknown; identity_data?: { email?: unknown } }[] };
  try {
    const said = await fetch(`${url}/auth/v1/user`, { headers: { apikey: request.headers.get("apikey") ?? "", Authorization: session } });
    if (said.status >= 500 || said.status === 429) return answer(500, "failed");
    if (!said.ok) return answer(401, "sign_in");
    person = await said.json();
  } catch {
    return answer(500, "failed");
  }
  const { id, identities } = person;
  const email = Array.isArray(identities) ? identities.find((one) => one.provider === "google")?.identity_data?.email : undefined;
  return typeof id === "string" && typeof email === "string" ? { id, email: email.toLowerCase() } : answer(401, "sign_in");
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

export function text(form: FormData, name: string): string {
  const value = form.get(name);
  return typeof value === "string" ? value : "";
}

/** Text for one line: control and text-direction characters become a space; the two joiners stay, because emoji and Hindi need them. */
export const oneLine = (value: string) => value.replace(/(?:(?![\u200c\u200d])[\p{C}\s])+/gu, " ").trim();

/** The title, the language and the sharing statement every submission has. */
export function commonFields(form: FormData, termsVersion: number): { title: string; language: string } | null {
  const title = oneLine(text(form, "title"));
  const language = text(form, "language");
  const length = [...title].length;
  return length >= 1 && length <= 60 && /^[a-z]{2}$/.test(language) && text(form, "terms") === String(termsVersion) ? { title, language } : null;
}

export async function bytes(form: FormData, name: string): Promise<Uint8Array | null> {
  const value = form.get(name);
  return value instanceof File ? new Uint8Array(await value.arrayBuffer()) : null;
}

/** A JPEG by its first bytes, small enough. */
export function isJpeg(data: Uint8Array | null, maxBytes: number): data is Uint8Array {
  return data !== null && data.length > 100 && data.length <= maxBytes && data[0] === 0xff && data[1] === 0xd8 && data[2] === 0xff;
}

/** The size the file says it has: cards keep this much room before the picture is there. */
export function jpegSize(data: Uint8Array): { width: number; height: number } | null {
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

export async function sha256(...parts: Uint8Array[]): Promise<string> {
  return hex(await crypto.subtle.digest("SHA-256", await new Blob(parts as BlobPart[]).arrayBuffer()));
}

export type InboxFile = { name: string; type: string; data: Uint8Array };

/** Adds the row with the database function [add], then its files. Without its files a row is worth nothing and would block sending the same thing again, so it goes too. */
export async function submit(add: string, table: string, fields: Record<string, unknown>, files: InboxFile[]): Promise<Response> {
  const added = await call(`/rest/v1/rpc/${add}`, "POST", "application/json", JSON.stringify(fields));
  if (!added.ok) return answer(500, "failed");
  const [{ result, submission_id: id }] = await added.json();
  if (result === "limit") return answer(429, "limit");
  // The same again: it is waiting or was decided already, and the person needs to do nothing.
  if (result === "duplicate") return answer(200, "sent");

  const inbox = "/storage/v1/object/community-inbox";
  try {
    let stored = true;
    for (const file of files) stored = stored && (await call(`${inbox}/${id}/${file.name}`, "POST", file.type, file.data as BodyInit)).ok;
    if (stored) return answer(200, "sent");
  } catch {
    // The connection to the storage broke; cleaned up below like a refusal.
  }
  await call(`/rest/v1/${table}?id=eq.${id}`, "DELETE");
  await call(inbox, "DELETE", "application/json", JSON.stringify({ prefixes: files.map((file) => `${id}/${file.name}`) }));
  return answer(500, "failed");
}

/** Deletes files, and says whether that worked; one that isn't there is no problem. */
export async function drop(bucket: string, files: string[]): Promise<boolean> {
  return files.length === 0 || (await call(`/storage/v1/object/${bucket}`, "DELETE", "application/json", JSON.stringify({ prefixes: [...new Set(files)] }))).ok;
}

/** The files of a meme that waits in the inbox, whichever of them it has. */
export const waitingPost = (id: string) => ["picture.jpg", "base.jpg", "video.mp4"].map((name) => `${id}/${name}`);

export function call(path: string, method: string, type = "application/json", body?: BodyInit) {
  return fetch(url + path, { method, headers: { apikey: key, "Content-Type": type }, body });
}

export const rpc = (name: string, fields: Record<string, unknown>) => call(`/rest/v1/rpc/${name}`, "POST", "application/json", JSON.stringify(fields));

// shortcut: many addresses can still fill all the places that wait. If the inbox gets flooded, switch the category off (then
// nothing is taken) and add an app check (Play Integrity).
export async function senderToday(request: Request): Promise<string> {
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
