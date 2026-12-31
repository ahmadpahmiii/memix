// L-76: deletes the account of the person who is signed in, with the memes it posted and the templates that still wait. A template that was accepted stays in the library
// with nobody's name on it (public.account_delete). It works while community sharing and the hub are off: people must always be able to leave.
// Somebody who no longer has the app writes to us instead: scripts/media/accounts.py does the same.
// Deploy (owner): supabase functions deploy account. JWT checking is off in supabase/config.toml; the key and the session are checked instead.
// Answers: 200 ok, 400 refused, 401 refused (not our key) or sign_in (no session, or it ran out), 500 failed (nothing is lost by trying again); the body is {"result": "..."}.
import { answer, call, drop, readForm, signedIn, text, waitingPost } from "../_shared/inbox.ts";

const MAX_BODY = 2_000;

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY);
  if (form instanceof Response) return form;
  if (text(form, "action") !== "delete") return answer(400, "refused");
  const person = await signedIn(request);
  if (person instanceof Response) return person;

  const account = JSON.stringify({ p_account: person.id });
  const found = await call("/rest/v1/rpc/account_files", "POST", "application/json", account);
  if (!found.ok) return answer(500, "failed");
  const files: { live: string[]; posts: string[]; templates: string[] } = await found.json();
  // The files first, and nothing else goes until they are gone: once the rows are deleted, nobody knows their names any more.
  const isGone = await dropAll("media", files.live) &&
    await dropAll("community-inbox", [...files.posts.flatMap(waitingPost), ...files.templates.flatMap((id) => [`${id}/poster.jpg`, `${id}/picture.jpg`])]);
  if (!isGone) return answer(500, "failed");
  if (!(await call("/rest/v1/rpc/account_delete", "POST", "application/json", account)).ok) return answer(500, "failed");

  // Last: with the account gone the session no longer counts, and what is left could not be asked for again.
  const gone = await call(`/auth/v1/admin/users/${person.id}`, "DELETE");
  return gone.ok ? answer(200, "ok") : answer(500, "failed");
});

/** The storage takes at most a thousand names at a time. */
async function dropAll(bucket: string, files: string[]): Promise<boolean> {
  for (let at = 0; at < files.length; at += 1000) if (!(await drop(bucket, files.slice(at, at + 1000)))) return false;
  return true;
}
