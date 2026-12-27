-- L-22: community sounds. People offer a sound from the app; the owner listens to each one before anyone else can see it.
-- Forward only. Applying it is an owner step (End-of-build list), together with deploying the Edge Function `submit-sound`.
--
-- The app gets no new right: it can't read or write this table or the bucket. It calls the function, which checks the files and
-- writes here with the secret key. An approved sound becomes an ordinary row of public.sounds in the category sound_community
-- (scripts/media/community_sounds.py, then intake_sounds.py), so lists, search, downloads and reports work as they do.

-- The switch: the app shows the Community tab, and the server takes sounds, only while this category is active. Off until the owner turns it on:
--   update public.categories set is_active = true where id = 'sound_community';
insert into public.categories (id, kind, name, sort, is_active) values
  ('sound_community', 'sound', '{"en":"Community","id":"Komunitas","es":"Comunidad","pt":"Comunidade","hi":"कम्युनिटी"}', 110, false)
on conflict (id) do nothing;

create table public.sound_submissions (
  id uuid primary key default gen_random_uuid(),
  title text not null check (char_length(title) between 1 and 60),
  -- Kept after a refusal too, so the same file can't come back every day.
  audio_sha256 text not null unique check (audio_sha256 ~ '^[0-9a-f]{64}$'),
  language text check (language ~ '^[a-z]{2}$'),
  -- Which version of the sharing statement the person agreed to (docs/ux/specs/L-22-community-sounds.md).
  terms_version int not null check (terms_version > 0),
  -- A hash of the network address and the day, made with the secret key: it only counts how many came from one place today, and is
  -- cleared when a sound arrives on a later day.
  sender text not null,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  created_at timestamptz not null default now()
);
create index sound_submissions_waiting on public.sound_submissions (created_at) where status = 'pending';
create index sound_submissions_sender on public.sound_submissions (sender);

alter table public.sound_submissions enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes it.
revoke all on public.sound_submissions from public, anon, authenticated;
grant select, insert, update, delete on public.sound_submissions to service_role;
grant select on public.categories to service_role;

-- Counts and adds in one step, so two requests at once can't slip past a limit. 20 a day from one place (one mobile network can put
-- many phones behind one address), 200 waiting in all (at most about 360 MB in the inbox; the free plan has 1 GB), none while the switch is off.
create function public.add_sound_submission(p_title text, p_audio_sha256 text, p_language text, p_terms_version int, p_sender text)
returns table (result text, submission_id uuid)
language plpgsql security invoker set search_path = '' as $$
begin
  perform pg_catalog.pg_advisory_xact_lock(20261227);
  update public.sound_submissions s set sender = '' where s.sender <> '' and s.created_at < pg_catalog.now() - interval '1 day';
  if exists (select 1 from public.sound_submissions s where s.audio_sha256 = p_audio_sha256) then
    return query select 'duplicate', null::uuid;
  elsif not exists (select 1 from public.categories c where c.id = 'sound_community' and c.is_active)
     or (select count(*) from public.sound_submissions s where s.sender = p_sender) >= 20
     or (select count(*) from public.sound_submissions s where s.status = 'pending') >= 200 then
    return query select 'limit', null::uuid;
  else
    return query
      insert into public.sound_submissions (title, audio_sha256, language, terms_version, sender)
      values (p_title, p_audio_sha256, p_language, p_terms_version, p_sender)
      returning 'added', id;
  end if;
end $$;
revoke all on function public.add_sound_submission(text, text, text, int, text) from public, anon, authenticated;
grant execute on function public.add_sound_submission(text, text, text, int, text) to service_role;

-- Private: no public address, and no storage.objects policy, so the publishable key can neither read, list nor write it.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('community-inbox', 'community-inbox', false, 1572864, array['audio/mp4', 'image/png'])
on conflict (id) do update set public = excluded.public, file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;
