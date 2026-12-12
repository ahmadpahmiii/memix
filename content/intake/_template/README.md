# Starting point for a template and sticker-pack batch (P4-15)

Copy this folder to `content/intake/<name>/` and:

1. Set `batch` and `month` in `manifest.json`, and list the batch's categories (`template_video_*`, `template_photo_*` with kind `template`; `sticker_*` with kind `sticker`).
2. Keep one item per template or pack in `items/`, delete the kinds you do not need, and replace every `TODO`. Files go in `files/`, proofs in `proofs/` (see the notes there).
3. `python3 scripts/media/intake_catalog.py check content/intake/<name>` until it exits 0. As shipped, **every example is refused** (TODO fields and missing files): that is the point.

Never copy the fixtures (`content/intake/fixtures/`); the loader refuses fixture content in a real folder.
