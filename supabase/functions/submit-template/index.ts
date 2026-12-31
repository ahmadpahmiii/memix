// L-27: takes one community template from the app (multipart form: kind, preset, poster, picture for a photo template, title, language, terms)
// and puts it in the private inbox for the owner to look at. A video template is only its recipe and a poster: nobody's video is sent.
// Everything the app sends is checked again here, because anyone can call this address; the recipe's shape is checked by the database
// (template_preset_valid) and once more by the owner's script (scripts/media/intake_catalog.py) before it can be listed.
// Deploy (owner): supabase functions deploy submit-template. JWT checking is off in supabase/config.toml; the key is checked instead.
// Only from somebody who signed in with Google (L-76): the database writes down which account sent it.
// Answers: 200 sent, 400 refused, 401 refused (not our key) or sign_in (no session, or it ran out), 403 off (community sharing is off), 413 too_big, 429 limit, 500 failed; the body is {"result": "..."}.
import { answer, bytes, commonFields, type InboxFile, readForm, senderToday, sha256, signedIn, submit, text } from "../_shared/inbox.ts";

const TERMS_VERSION = 1;
const MAX_BODY = 1_900_000;
const MAX_PICTURE = 1_400_000;
const MAX_POSTER = 300_000;
const MAX_PRESET = 20_000;

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY, "community_sharing");
  if (form instanceof Response) return form;
  const person = await signedIn(request);
  if (person instanceof Response) return person;
  const fields = commonFields(form, TERMS_VERSION);
  const kind = text(form, "kind");
  const isPhoto = kind === "photo_template";
  const poster = await bytes(form, "poster");
  const picture = await bytes(form, "picture");
  const preset = recipe(text(form, "preset"));
  if (!fields || !preset || (!isPhoto && kind !== "video_preset") || !isJpeg(poster, MAX_POSTER) || (isPhoto ? !isJpeg(picture, MAX_PICTURE) : picture !== null)) {
    return answer(400, "refused");
  }
  const files: InboxFile[] = [{ name: "poster.jpg", type: "image/jpeg", data: poster }];
  if (picture) files.push({ name: "picture.jpg", type: "image/jpeg", data: picture });

  return submit("add_template_submission", "template_submissions", {
    p_account: person.id,
    p_email: person.email,
    p_kind: kind,
    p_title: fields.title,
    p_content_sha256: await sha256(new TextEncoder().encode(JSON.stringify(preset)), picture ?? new Uint8Array()),
    p_preset: preset,
    p_language: fields.language,
    p_terms_version: TERMS_VERSION,
    p_sender: await senderToday(request),
  }, files);
});

/** The recipe, with nothing in it but the lists a community template has. */
function recipe(json: string): Record<string, unknown> | null {
  if (json.length > MAX_PRESET) return null;
  try {
    const { version, durationMs, mediaSlots, captionSlots, soundCues, effects } = JSON.parse(json);
    if (version !== 1 || !Array.isArray(captionSlots) || captionSlots.length === 0) return null;
    return { version, durationMs, mediaSlots, captionSlots, soundCues, effects };
  } catch {
    return null;
  }
}

/** A JPEG by its first bytes, small enough. */
function isJpeg(data: Uint8Array | null, max: number): data is Uint8Array {
  return data !== null && data.length > 100 && data.length <= max && data[0] === 0xff && data[1] === 0xd8 && data[2] === 0xff;
}
