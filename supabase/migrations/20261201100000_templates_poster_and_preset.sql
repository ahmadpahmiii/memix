-- P4-05a: templates get a poster, `preview_path` becomes the muted preview video, and `preset` gets a checked shape.
-- Forward only; nothing here touches RLS or grants (the "Active templates are readable" policy and the select grant of
-- 20261111120000_api_role_grants.sql already cover a new column). Applying it is an owner step (End-of-build list).
--
-- Files (public bucket `media`, later R2, same keys, immutable):
--   poster_path   templates/<yyyy>/<mm>/<id>-poster.webp   a still, 9:16 (video) or 4:5 (photo), at most 60 KB
--   preview_path  templates/<yyyy>/<mm>/<id>-preview.mp4   muted, 3 to 6 s, at most 2 MB (was: "a preview file")
--   asset_paths   the files the template needs to build a project (template video, character, sounds, a picture)
-- Rows are checked NOT VALID: new and updated rows must pass, and rows written before this migration are left alone
-- (there are none in the live project; `alter table ... validate constraint <name>` checks them once the owner has looked).

alter table public.templates add column poster_path text;

comment on column public.templates.poster_path is
  'Key of the WebP still shown in the Templates grid (at most 60 KB). Null only on a row that is not active.';
comment on column public.templates.preview_path is
  'Key of the muted preview mp4 (3 to 6 s, at most 2 MB) shown on the Template screen. Not the template''s own video: that is in asset_paths.';
comment on column public.templates.preset is
  'Versioned JSON: {"version":1, "durationMs", "mediaSlots":[{"id","accepts","label":{"en":..},"lengthMs"}], "captionSlots":[{"id","label":{"en":..},"sample":{"en":..},...}], "soundCues":[], "effects":[]}. See docs/TECHNICAL_DESIGN.md -> Backend -> Template preset.';

-- The shape the app can read. The app ignores fields it does not know and drops a row it can not read, so this guards the
-- CMS against typos rather than the app. English text is required (catalog rule), a slot needs an id and a label.
create function public.template_preset_valid(p jsonb) returns boolean
language sql immutable set search_path = '' as $$
  select coalesce(
    jsonb_typeof(p) = 'object'
    and jsonb_typeof(p -> 'version') = 'number'
    and (p ->> 'version') ~ '^[1-9][0-9]?$'
    and (p -> 'durationMs' is null or (jsonb_typeof(p -> 'durationMs') = 'number' and (p ->> 'durationMs') ~ '^[1-9][0-9]{0,6}$'))
    and not exists (
      select 1
      from unnest(array['mediaSlots', 'captionSlots', 'soundCues', 'effects']) as list(name)
      where p -> list.name is not null
        and (jsonb_typeof(p -> list.name) is distinct from 'array' or jsonb_array_length(p -> list.name) > 8)
    )
    and not exists (
      select 1
      from unnest(array['mediaSlots', 'captionSlots', 'soundCues', 'effects']) as list(name),
           jsonb_array_elements(case when jsonb_typeof(p -> list.name) = 'array' then p -> list.name else '[]'::jsonb end) as item,
           jsonb_each(case when jsonb_typeof(item) = 'object' then item else '{}'::jsonb end) as field
      where field.key in ('lengthMs', 'startMs', 'durationMs', 'atMs')
        and (jsonb_typeof(field.value) is distinct from 'number' or field.value::text !~ '^[0-9]{1,7}$')
    )
    and not exists (
      select 1
      from jsonb_array_elements(case when jsonb_typeof(p -> 'soundCues') = 'array' then p -> 'soundCues' else '[]'::jsonb end) as cue
      where jsonb_typeof(cue) is distinct from 'object' or jsonb_typeof(cue -> 'soundId') is distinct from 'string'
    )
    and not exists (
      select 1
      from jsonb_array_elements(case when jsonb_typeof(p -> 'effects') = 'array' then p -> 'effects' else '[]'::jsonb end) as effect
      where jsonb_typeof(effect) is distinct from 'object' or jsonb_typeof(effect -> 'effectId') is distinct from 'string'
    )
    and not exists (
      select 1
      from unnest(array['mediaSlots', 'captionSlots']) as list(name),
           jsonb_array_elements(case when jsonb_typeof(p -> list.name) = 'array' then p -> list.name else '[]'::jsonb end) as slot
      where jsonb_typeof(slot) is distinct from 'object'
         or jsonb_typeof(slot -> 'id') is distinct from 'string'
         or jsonb_typeof(slot -> 'label') is distinct from 'object'
         or coalesce(not (slot -> 'label' ? 'en'), true)
         or (slot -> 'sample' is not null
             and (jsonb_typeof(slot -> 'sample') is distinct from 'object' or coalesce(not (slot -> 'sample' ? 'en'), true)))
    ), false);
$$;
-- Only the table constraint calls it; nobody needs to run it through the API.
revoke execute on function public.template_preset_valid(jsonb) from public, anon, authenticated;

alter table public.templates
  add constraint templates_preset_shape check (public.template_preset_valid(preset)) not valid,
  add constraint templates_active_has_poster check (not is_active or poster_path is not null) not valid,
  add constraint templates_poster_is_webp check (poster_path is null or (poster_path ~ '^[A-Za-z0-9][A-Za-z0-9_/.-]*\.webp$' and poster_path !~ '\.\.')) not valid,
  add constraint templates_preview_is_mp4 check (preview_path ~ '^[A-Za-z0-9][A-Za-z0-9_/.-]*\.mp4$' and preview_path !~ '\.\.') not valid;

-- The Templates screen filters by kind and by category, newest first; Trending and the detail read by id (primary key).
-- templates_kind_recent already serves the "All" chip; this one serves a category chip, and regions the Local filter.
create index templates_category_recent on public.templates (category_id, created_at desc) where is_active;
create index templates_regions on public.templates using gin (regions);
