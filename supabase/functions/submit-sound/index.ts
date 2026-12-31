// L-22: takes one community sound from the app (multipart form: sound, picture, title, language, terms) and puts it in the
// private inbox for the owner to check. Everything the app sends is checked again here, because anyone can call this address.
// Deploy (owner): supabase functions deploy submit-sound. JWT checking is off in supabase/config.toml, because the publishable key isn't a
// JWT; the key is checked instead (../_shared/inbox.ts).
// Answers: 200 sent, 400 refused, 401 refused (not our key), 403 off (community sharing is off), 413 too_big, 429 limit, 500 failed; the body is {"result": "..."}.
import { answer, bytes, commonFields, readForm, senderToday, sha256, submit } from "../_shared/inbox.ts";

const TERMS_VERSION = 1;
const MAX_BODY = 1_900_000;
const MAX_SOUND = 1_500_000; // 30 seconds is about 480 KB at 128 kbps, 1.2 MB at 320 kbps
const MAX_PICTURE = 300_000;
// How the app's picture starts: a PNG of 192 x 192. A few bytes can claim a huge picture, so the size counts too.
const PNG = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52, 0, 0, 0, 192, 0, 0, 0, 192];

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY, "community_sharing");
  if (form instanceof Response) return form;
  const fields = commonFields(form, TERMS_VERSION);
  const sound = await bytes(form, "sound");
  const picture = await bytes(form, "picture");
  if (
    !fields ||
    !sound || sound.length <= 100 || sound.length > MAX_SOUND ||
    // The two zeros matter: a text file can have "ftyp" in the same place, and ffmpeg would open the addresses in it.
    sound[0] !== 0 || sound[1] !== 0 || String.fromCharCode(...sound.subarray(4, 8)) !== "ftyp" ||
    !picture || picture.length > MAX_PICTURE || !PNG.every((byte, i) => picture[i] === byte)
  ) return answer(400, "refused");

  return submit("add_sound_submission", "sound_submissions", {
    p_title: fields.title,
    p_audio_sha256: await sha256(sound),
    p_language: fields.language,
    p_terms_version: TERMS_VERSION,
    p_sender: await senderToday(request),
  }, [
    { name: "sound.m4a", type: "audio/mp4", data: sound },
    { name: "picture.png", type: "image/png", data: picture },
  ]);
});
