-- L-27: community templates. People offer a meme they made as a template; the owner looks at each one before anyone else can see it.
-- Forward only. Applying it is an owner step (End-of-build list), after 20261227100000_community_sounds.sql and together with deploying the
-- Edge Functions `submit-template` and `submit-sound` (they share a file now).
--
-- As with community sounds, the app gets no new right: it calls the function, which checks and writes here with the secret key. An approved
-- one becomes an ordinary row of public.templates (scripts/media/community_templates.py, then intake_catalog.py).

-- The switches, one per side of the Templates screen: the app offers "Share as a template" and shows the Community chip, and the server
-- takes templates, only while the category is active. Off until the owner turns them on:
--   update public.categories set is_active = true where id in ('template_photo_community', 'template_video_community');
insert into public.categories (id, kind, name, sort, is_active) values
  ('template_photo_community', 'template', '{"en":"Community","id":"Komunitas","es":"Comunidad","pt":"Comunidade","hi":"कम्युनिटी"}', 110, false),
  ('template_video_community', 'template', '{"en":"Community","id":"Komunitas","es":"Comunidad","pt":"Comunidade","hi":"कम्युनिटी"}', 110, false)
on conflict (id) do nothing;

-- A community template has no preview video: its Template screen shows the poster.
alter table public.templates alter column preview_path drop not null;

create table public.template_submissions (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('photo_template', 'video_preset')),
  title text not null check (char_length(title) between 1 and 60),
  preset jsonb not null check (public.template_preset_valid(preset)),
  -- Of the recipe and the picture. Kept after a refusal too, so the same one can't come back every day.
  content_sha256 text not null unique check (content_sha256 ~ '^[0-9a-f]{64}$'),
  language text check (language ~ '^[a-z]{2}$'),
  -- Which version of the sharing statement the person agreed to (docs/ux/specs/L-23-fast-memes.md, L-27).
  terms_version int not null check (terms_version > 0),
  -- As in sound_submissions: a hash that only counts how many came from one place today, cleared when one arrives on a later day.
  sender text not null,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  created_at timestamptz not null default now()
);
create index template_submissions_waiting on public.template_submissions (created_at) where status = 'pending';
create index template_submissions_sender on public.template_submissions (sender);

alter table public.template_submissions enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes it.
revoke all on public.template_submissions from public, anon, authenticated;
grant select, insert, update, delete on public.template_submissions to service_role;
-- The table's check calls it as whoever inserts.
grant execute on function public.template_preset_valid(jsonb) to service_role;

-- Counts and adds in one step. 20 a day from one place, 100 waiting in all (at most about 170 MB; with 200 sounds the inbox stays under the
-- free plan's 1 GB), none while the side's switch is off.
create function public.add_template_submission(p_kind text, p_title text, p_content_sha256 text, p_preset jsonb, p_language text, p_terms_version int, p_sender text)
returns table (result text, submission_id uuid)
language plpgsql security invoker set search_path = '' as $$
begin
  perform pg_catalog.pg_advisory_xact_lock(20261228);
  update public.template_submissions s set sender = '' where s.sender <> '' and s.created_at < pg_catalog.now() - interval '1 day';
  if exists (select 1 from public.template_submissions s where s.content_sha256 = p_content_sha256) then
    return query select 'duplicate', null::uuid;
  elsif not exists (
          select 1 from public.categories c
          where c.is_active and c.id = case p_kind when 'photo_template' then 'template_photo_community' when 'video_preset' then 'template_video_community' end)
     or (select count(*) from public.template_submissions s where s.sender = p_sender) >= 20
     or (select count(*) from public.template_submissions s where s.status = 'pending') >= 100 then
    return query select 'limit', null::uuid;
  else
    return query
      insert into public.template_submissions (kind, title, content_sha256, preset, language, terms_version, sender)
      values (p_kind, p_title, p_content_sha256, p_preset, p_language, p_terms_version, p_sender)
      returning 'added', id;
  end if;
end $$;
revoke all on function public.add_template_submission(text, text, text, jsonb, text, int, text) from public, anon, authenticated;
grant execute on function public.add_template_submission(text, text, text, jsonb, text, int, text) to service_role;

-- The private inbox now takes the poster and the picture too.
update storage.buckets set allowed_mime_types = array['audio/mp4', 'image/png', 'image/jpeg'] where id = 'community-inbox';
