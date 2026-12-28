-- L-33: community stickers. People offer a sticker they made (GIF, WebP or PNG); the owner looks at each one before anyone else can see it.
-- Forward only. The Edge Function `submit-sticker` is deployed by the owner, together with switching the category on.
--
-- As with community sounds and templates the app gets no new right to write: it calls the function, which checks and writes here with the secret key.
-- An approved one becomes a pack of one sticker in public.sticker_packs and public.stickers (scripts/media/community_stickers.py, then intake_catalog.py).

-- The switch: the app shows the Community tab of the Stickers sheet and offers "Share with everyone", and the server takes stickers, only while the
-- category is active. Off until the owner turns it on:
--   update public.categories set is_active = true where id = 'sticker_community';
insert into public.categories (id, kind, name, sort, is_active) values
  ('sticker_community', 'sticker', '{"en":"Community","id":"Komunitas","es":"Comunidad","pt":"Comunidade","hi":"कम्युनिटी"}', 10, false)
on conflict (id) do nothing;

create table public.sticker_submissions (
  id uuid primary key default gen_random_uuid(),
  title text not null check (char_length(title) between 1 and 60),
  format text not null check (format in ('gif', 'webp', 'png')),
  -- Kept after a refusal too, so the same one can't come back every day.
  content_sha256 text not null unique check (content_sha256 ~ '^[0-9a-f]{64}$'),
  language text check (language ~ '^[a-z]{2}$'),
  -- Which version of the sharing statement the person agreed to (docs/ux/specs/L-29-stickers-that-move.md, L-33).
  terms_version int not null check (terms_version > 0),
  -- As in sound_submissions: a hash that only counts how many came from one place today, cleared when one arrives on a later day.
  sender text not null,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  created_at timestamptz not null default now()
);
create index sticker_submissions_waiting on public.sticker_submissions (created_at) where status = 'pending';
create index sticker_submissions_sender on public.sticker_submissions (sender);

alter table public.sticker_submissions enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes it.
revoke all on public.sticker_submissions from public, anon, authenticated;
grant select, insert, update, delete on public.sticker_submissions to service_role;

-- Counts and adds in one step. 20 a day from one place, 60 waiting in all (at most 180 MB; with 200 sounds and 100 templates the inbox stays under
-- the free plan's 1 GB), none while the switch is off.
create function public.add_sticker_submission(p_title text, p_format text, p_content_sha256 text, p_language text, p_terms_version int, p_sender text)
returns table (result text, submission_id uuid)
language plpgsql security invoker set search_path = '' as $$
begin
  perform pg_catalog.pg_advisory_xact_lock(20261230);
  update public.sticker_submissions s set sender = '' where s.sender <> '' and s.created_at < pg_catalog.now() - interval '1 day';
  if exists (select 1 from public.sticker_submissions s where s.content_sha256 = p_content_sha256) then
    return query select 'duplicate', null::uuid;
  elsif not exists (select 1 from public.categories c where c.is_active and c.id = 'sticker_community')
     or (select count(*) from public.sticker_submissions s where s.sender = p_sender) >= 20
     or (select count(*) from public.sticker_submissions s where s.status = 'pending') >= 60 then
    return query select 'limit', null::uuid;
  else
    return query
      insert into public.sticker_submissions (title, format, content_sha256, language, terms_version, sender)
      values (p_title, p_format, p_content_sha256, p_language, p_terms_version, p_sender)
      returning 'added', id;
  end if;
end $$;
revoke all on function public.add_sticker_submission(text, text, text, text, int, text) from public, anon, authenticated;
grant execute on function public.add_sticker_submission(text, text, text, text, int, text) to service_role;

-- What the Community tab shows: the newest first, or what matches the words typed, small typing mistakes included (as search_sounds and search_templates do).
-- `preview_path` is the small file for the tile, `file_path` the one that goes into the project. Nothing comes back while the switch is off.
-- shortcut: no index, a few thousand rows are read in a few ms; add a gin index as sounds_search_trgm has when there are more.
select extensions.word_similarity('a', 'a'); -- loads pg_trgm, so the setting below is known (see 20261229100000_template_search.sql)
create function public.community_stickers(q text default '', lim int default 30, off int default 0)
returns table (id uuid, title text, preview_path text, file_path text, animated boolean)
language sql stable security invoker
set search_path = ''
set pg_trgm.word_similarity_threshold = '0.4' as $$
  select p.id, p.title ->> 'en', p.cover_path, s.file_path, s.animated
  from public.sticker_packs p
  join lateral (select f.file_path, f.animated from public.stickers f where f.pack_id = p.id order by f.sort, f.id limit 1) s on true
  where p.is_active
    and p.category_id = 'sticker_community'
    and exists (select 1 from public.categories c where c.id = 'sticker_community' and c.is_active)
    -- Nobody types more; without a limit one very long text keeps the database busy for seconds.
    and (q = '' or left(q, 100) operator(extensions.<%) public.sound_search_text(p.title, p.tags))
  order by case when q = '' then 0 else extensions.word_similarity(left(q, 100), public.sound_search_text(p.title, p.tags)) end desc, p.created_at desc, p.id
  limit least(greatest(lim, 1), 100) offset greatest(off, 0);
$$;
grant execute on function public.community_stickers(text, int, int) to anon, authenticated;

-- The private inbox now takes a sticker file too, up to 3 MB (it was 1.5 MB).
update storage.buckets set file_size_limit = 3145728, allowed_mime_types = array['audio/mp4', 'image/png', 'image/jpeg', 'image/webp', 'image/gif'] where id = 'community-inbox';
