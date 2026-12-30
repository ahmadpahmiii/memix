// L-33: takes one community sticker from the app (multipart form: sticker, title, language, terms) and puts it in the private inbox for the owner to look at.
// Everything the app sends is checked again here, because anyone can call this address. The file is never opened here: the owner's script
// (scripts/media/community_stickers.py) makes a new one from its pictures before it can be listed.
// Deploy (owner): supabase functions deploy submit-sticker. JWT checking is off in supabase/config.toml; the key is checked instead.
// Answers: 200 sent, 400 refused, 401 refused (not our key), 403 off (community sharing is off), 413 too_big, 429 limit, 500 failed; the body is {"result": "..."}.
import { answer, bytes, commonFields, readForm, senderToday, sha256, submit } from "../_shared/inbox.ts";

const TERMS_VERSION = 1;
const MAX_STICKER = 3_000_000;
const MAX_BODY = MAX_STICKER + 10_000;

Deno.serve(async (request: Request) => {
  const form = await readForm(request, MAX_BODY, "community_sharing");
  if (form instanceof Response) return form;
  const fields = commonFields(form, TERMS_VERSION);
  const sticker = await bytes(form, "sticker");
  const format = sticker && formatOf(sticker);
  if (!fields || !sticker || !format || sticker.length > MAX_STICKER) return answer(400, "refused");

  return submit("add_sticker_submission", "sticker_submissions", {
    p_title: fields.title,
    p_format: format,
    p_content_sha256: await sha256(sticker),
    p_language: fields.language,
    p_terms_version: TERMS_VERSION,
    p_sender: await senderToday(request),
  }, [{ name: `sticker.${format}`, type: `image/${format}`, data: sticker }]);
});

/** What the file is by its first bytes, whatever the app calls it. */
function formatOf(data: Uint8Array): "gif" | "webp" | "png" | null {
  // Not a TextDecoder: its "latin1" is windows-1252, where a PNG's first byte is another character.
  const head = String.fromCharCode(...data.subarray(0, 12));
  if (/^GIF8[79]a/.test(head)) return "gif";
  if (/^RIFF[^]{4}WEBP$/.test(head)) return "webp";
  return head.startsWith("\x89PNG\r\n\x1a\n") ? "png" : null;
}
