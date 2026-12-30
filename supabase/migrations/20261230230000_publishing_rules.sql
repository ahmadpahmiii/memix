-- Nothing in the catalog goes live by accident (docs/content/publishing.md). An item is off until someone switches it on, and it can only be
-- on with a real license and a recorded approval, however the row gets here: a load script, the dashboard, or a later edit.
alter table public.sounds add column approved_by text, add column approved_at timestamptz;
alter table public.templates add column approved_by text, add column approved_at timestamptz;
alter table public.sticker_packs add column approved_by text, add column approved_at timestamptz;

-- What is live now was approved by the owner before there was a place to write it down (the starter sounds, 8 Oct 2026).
update public.sounds set approved_by = 'owner', approved_at = created_at where is_active;
update public.templates set approved_by = 'owner', approved_at = created_at where is_active;
update public.sticker_packs set approved_by = 'owner', approved_at = created_at where is_active;

alter table public.sounds alter column is_active set default false;
alter table public.templates alter column is_active set default false;
alter table public.sticker_packs alter column is_active set default false;

create function public.check_publishable() returns trigger
language plpgsql set search_path = '' as $$
declare
  wanted_kind text := case tg_table_name when 'sounds' then 'sound' when 'templates' then 'template' else 'sticker' end;
  missing text[] := '{}';
begin
  if not new.is_active then return new; end if;
  -- \W: nothing but spaces (also invisible ones) and signs says nothing.
  if new.source_url ~* '^\W*(todo|tbd|n/?a|none|null|unknown)?\W*$' then missing := missing || 'source_url'::text; end if;
  if new.license_proof ~* '^\W*(todo|tbd|n/?a|none|null|unknown)?\W*$' then missing := missing || 'license_proof'::text; end if;
  if new.source_url ~* '(^|[^a-z0-9-])(youtube\.com|youtu\.be|youtube-nocookie\.com)([^a-z0-9.-]|$)' then missing := missing || 'a source that is not YouTube'::text; end if;
  if new.license_type = 'CC-BY' and btrim(coalesce(new.credit, '')) = '' then missing := missing || 'credit'::text; end if;
  if btrim(coalesce(new.approved_by, '')) = '' or new.approved_at is null then missing := missing || 'approved_by and approved_at'::text; end if;
  -- People in Indonesia read and search the Indonesian title.
  if 'ID' = any (new.regions) and btrim(coalesce(new.title ->> 'id', '')) = '' then missing := missing || 'the Indonesian title'::text; end if;
  -- An item joins a hand-picked collection by a tag, so its own category is never one.
  if new.category_id is not null and not exists (
    select 1 from public.categories c where c.id = new.category_id and c.kind = wanted_kind and c.id !~ '_pick_'
  ) then missing := missing || ('a ' || wanted_kind || ' category')::text; end if;
  if missing <> '{}' then
    raise exception 'Not published: % needs %', new.title ->> 'en', array_to_string(missing, ', ') using errcode = 'check_violation';
  end if;
  return new;
end $$;
revoke execute on function public.check_publishable() from public, anon, authenticated;

create trigger sounds_publishable before insert or update on public.sounds for each row execute function public.check_publishable();
create trigger templates_publishable before insert or update on public.templates for each row execute function public.check_publishable();
create trigger sticker_packs_publishable before insert or update on public.sticker_packs for each row execute function public.check_publishable();

-- "Trending" is a claim: each row says where it was seen (links and dates). A list we picked ourselves is a collection, not this table.
-- (Works because the table is still empty.)
alter table public.trending add column evidence text not null check (char_length(btrim(evidence)) >= 10);

-- The app's key only reads the catalog. Row level security already refused its writes; now the right itself is gone.
revoke insert, update, delete, truncate, references, trigger
  on public.categories, public.sounds, public.templates, public.sticker_packs, public.stickers, public.trending from anon, authenticated;
