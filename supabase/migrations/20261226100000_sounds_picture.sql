-- L-12: a small picture for a meme sound, shown on its play button in the app's sound lists.
-- Forward only; the "Active sounds are readable" policy and the select grant of 20261111120000_api_role_grants.sql already cover a
-- new column. The app works with or without it, so it can be applied at any time; applying it is an owner step (End-of-build list).
--
-- File (public bucket `media`, later R2, same key, immutable):
--   picture_path  sounds/<yyyy>/<mm>/<id>.jpg   192 x 192, our own drawing, a drawn word, or CC0

alter table public.sounds add column picture_path text;

comment on column public.sounds.picture_path is
  'Key of a square JPEG or WebP (192 x 192) that shows what the sound is, or null. Own art, a drawn word or CC0 only; its license is recorded in the intake batch.';

alter table public.sounds
  add constraint sounds_picture_is_image check (picture_path is null or (picture_path ~ '^[A-Za-z0-9][A-Za-z0-9_/.-]*\.(jpg|webp)$' and picture_path !~ '\.\.'));
