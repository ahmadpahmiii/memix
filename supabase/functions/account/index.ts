// L-76, L-77: the account of the person who is signed in. Three actions:
//   delete        the account with its username and photo, the memes it posted, what it said under its username and the templates that still wait. A template that was accepted stays
//                 in the library with nobody's name on it (public.account_delete). Works while community sharing and the hub are off: people must always be able to leave.
//   profile       the username and photo others see in the hub, and what waits for the owner's yes
//   save_profile  a new username (`username`), and a new photo (`photo`, a square JPEG) or none any more (`remove_photo`)
// Somebody who no longer has the app writes to us instead: scripts/media/accounts.py deletes the same.
// Deploy (owner): supabase functions deploy account. JWT checking is off in supabase/config.toml; the key and the session are checked instead.
// Answers: 200 ok (profile and save_profile with the profile next to it), taken or not_allowed (a username), 400 refused, 401 refused (not our key) or sign_in (no session, or it ran
// out), 403 off (the hub is off: nothing to have a username for), 429 limit, 500 failed (nothing is lost by trying again); the body is {"result": "..."}.
import { answer, bytes, call, drop, featureOn, isJpeg, jpegSize, json, type Person, readForm, rpc, signedIn, text, waitingPost } from "../_shared/inbox.ts";

const MAX_BODY = 250_000;
const MAX_PHOTO = 200_000;
// The same rules as in :core:domain (usernameProblem), where the person is told while typing.
const USERNAME = /^(?=.*[a-z])[a-z0-9_]{3,20}$/;
const RESERVED = /memix|admin|official|moderator|support|^mod$|^staff$|^system$/;

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY);
  if (form instanceof Response) return form;
  const action = text(form, "action");
  if (!["delete", "profile", "save_profile"].includes(action)) return answer(400, "refused");
  if (action !== "delete" && !(await featureOn("meme_hub"))) return answer(403, "off");
  const person = await signedIn(request);
  if (person instanceof Response) return person;
  return action === "delete" ? await remove(person) : action === "profile" ? await profile(person) : await save(form, person);
});

/** What the hub knows of this person. A photo that waits is only said to be there: nobody can open it before the owner said yes. */
async function profile(person: Person): Promise<Response> {
  const found = await call(`/rest/v1/hub_people?account=eq.${person.id}&select=id,username,photo_path,next_username,next_photo,refused`, "GET");
  if (!found.ok) return answer(500, "failed");
  const [mine] = await found.json();
  return json({
    result: "ok",
    id: mine?.id ?? null,
    username: mine?.username ?? null,
    photo_path: mine?.photo_path ?? null,
    next_username: mine?.next_username ?? null,
    photo_waits: Boolean(mine?.next_photo),
    refused: mine?.refused ?? false,
  });
}

async function save(form: FormData, person: Person): Promise<Response> {
  const username = text(form, "username");
  const photo = await bytes(form, "photo");
  const size = isJpeg(photo, MAX_PHOTO) ? jpegSize(photo) : null;
  if (photo !== null && (!size || size.width !== size.height || size.width > 512)) return answer(400, "refused");
  // Seven digits are a phone number.
  if (!USERNAME.test(username) || RESERVED.test(username) || username.replace(/\D/g, "").length >= 7) return answer(200, "not_allowed");
  const waiting = photo ? crypto.randomUUID() : null;
  if (waiting && !(await call(`/storage/v1/object/community-inbox/${photoOf(waiting)}`, "POST", "image/jpeg", photo as BodyInit)).ok) return answer(500, "failed");
  const saved = await rpc("hub_person_save", { p_account: person.id, p_username: username, p_photo: waiting, p_remove_photo: photo === null && text(form, "remove_photo") === "true" });
  const [{ result, old_waiting: oldWaiting, old_live: oldLive }] = saved.ok ? await saved.json() : [{ result: "failed" }];
  // Not wanted any more. What a failed delete leaves is found by `hub_posts.py clean`.
  const unused = result === "ok" ? oldWaiting : waiting;
  if (unused) await drop("community-inbox", [photoOf(unused)]);
  if (oldLive) await drop("media", [oldLive]);
  return result === "ok" ? await profile(person) : result === "limit" ? answer(429, "limit") : result === "taken" ? answer(200, "taken") : answer(500, "failed");
}

/** Where the photo with this id waits for the owner. */
const photoOf = (id: string) => `people/${id}.jpg`;

async function remove(person: Person): Promise<Response> {
  const account = JSON.stringify({ p_account: person.id });
  const found = await call("/rest/v1/rpc/account_files", "POST", "application/json", account);
  if (!found.ok) return answer(500, "failed");
  const files: { live: string[]; photos: string[]; posts: string[]; templates: string[] } = await found.json();
  // The files first, and nothing else goes until they are gone: once the rows are deleted, nobody knows their names any more.
  const isGone = await dropAll("media", files.live) &&
    await dropAll("community-inbox", [...files.photos.map(photoOf), ...files.posts.flatMap(waitingPost), ...files.templates.flatMap((id) => [`${id}/poster.jpg`, `${id}/picture.jpg`])]);
  if (!isGone) return answer(500, "failed");
  if (!(await call("/rest/v1/rpc/account_delete", "POST", "application/json", account)).ok) return answer(500, "failed");

  // Last: with the account gone the session no longer counts, and what is left could not be asked for again.
  const gone = await call(`/auth/v1/admin/users/${person.id}`, "DELETE");
  return gone.ok ? answer(200, "ok") : answer(500, "failed");
}

/** The storage takes at most a thousand names at a time. */
async function dropAll(bucket: string, files: string[]): Promise<boolean> {
  for (let at = 0; at < files.length; at += 1000) if (!(await drop(bucket, files.slice(at, at + 1000)))) return false;
  return true;
}
