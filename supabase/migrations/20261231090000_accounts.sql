-- L-76, L-77: a post to the meme hub and a community template now come from somebody who signed in with Google, and the server writes down who sent what. In the hub they have a
-- username and a photo. Nothing else in Memix needs an account. Forward only. Applying it is an owner step (docs/runbooks/sign-in.md), after 20261230230000_publishing_rules.sql and together with deploying
-- `submit-template`, `hub` and `account`: the older functions can't add anything any more, because the two functions below want to know who it is.
--
-- The accounts themselves are Supabase's own (auth.users). This is the only place that ties one to what it sent.

create table public.sent_log (
  -- The id in hub_posts or template_submissions.
  item uuid primary key,
  kind text not null check (kind in ('post', 'template')),
  -- The id in auth.users. No foreign key on purpose: a line can outlive its account, see gone_at.
  account uuid not null,
  -- Google's, not the one of the Supabase account, which its owner might change.
  email text not null check (char_length(email) between 3 and 320),
  -- Who it was in the hub (hub_members.id): a block sits there. Null for a template.
  member uuid,
  content_sha256 text not null check (content_sha256 ~ '^[0-9a-f]{64}$'),
  sent_at timestamptz not null default now(),
  -- Reported by somebody, hidden, or refused by the owner.
  flagged_at timestamptz,
  -- Its sender deleted it, or the account. The line goes with it, but a flagged one stays 90 more days: otherwise whoever sends something bad removes the only trace.
  gone_at timestamptz
);
create index sent_log_account on public.sent_log (account, sent_at desc);
create index sent_log_email on public.sent_log (email);
create index sent_log_gone on public.sent_log (gone_at) where gone_at is not null;

alter table public.sent_log enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes it.
revoke all on public.sent_log from public, anon, authenticated;
grant select, insert, update, delete on public.sent_log to service_role;

create function public.sent_log_flag() returns trigger
language plpgsql set search_path = '' as $$
begin
  update public.sent_log s set flagged_at = pg_catalog.now()
    where s.item = case when tg_table_name = 'hub_reports' then (pg_catalog.to_jsonb(new) ->> 'post')::uuid else (pg_catalog.to_jsonb(new) ->> 'id')::uuid end and s.flagged_at is null;
  return null;
end $$;
create trigger sent_log_flag after update of status on public.hub_posts for each row when (new.status in ('hidden', 'rejected')) execute function public.sent_log_flag();
create trigger sent_log_flag after update of status on public.template_submissions for each row when (new.status = 'rejected') execute function public.sent_log_flag();
create trigger sent_log_flag after insert on public.hub_reports for each row execute function public.sent_log_flag();

create function public.sent_log_gone() returns trigger
language plpgsql set search_path = '' as $$
begin
  delete from public.sent_log s where s.item = old.id and s.flagged_at is null;
  update public.sent_log s set gone_at = pg_catalog.now() where s.item = old.id and s.gone_at is null;
  return null;
end $$;
create trigger sent_log_gone after delete on public.hub_posts for each row execute function public.sent_log_gone();
create trigger sent_log_gone after delete on public.template_submissions for each row execute function public.sent_log_gone();

-- As before, and now from an account: at most 20 a day from one, and one line in the log.
drop function public.add_template_submission(text, text, text, jsonb, text, int, text);
create function public.add_template_submission(p_account uuid, p_email text, p_kind text, p_title text, p_content_sha256 text, p_preset jsonb, p_language text, p_terms_version int,
  p_sender text)
returns table (result text, submission_id uuid)
language plpgsql security invoker set search_path = '' as $$
declare made uuid;
begin
  perform pg_catalog.pg_advisory_xact_lock(20261228);
  update public.template_submissions s set sender = '' where s.sender <> '' and s.created_at < pg_catalog.now() - interval '1 day';
  if exists (select 1 from public.template_submissions s where s.content_sha256 = p_content_sha256) then
    return query select 'duplicate', null::uuid;
  elsif not exists (
          select 1 from public.categories c
          where c.is_active and c.id = case p_kind when 'photo_template' then 'template_photo_community' when 'video_preset' then 'template_video_community' end)
     or (select count(*) from public.template_submissions s where s.sender = p_sender) >= 20
     or (select count(*) from public.sent_log s where s.account = p_account and s.kind = 'template' and s.sent_at > pg_catalog.now() - interval '1 day') >= 20
     or (select count(*) from public.template_submissions s where s.status = 'pending') >= 100 then
    return query select 'limit', null::uuid;
  else
    insert into public.template_submissions (kind, title, content_sha256, preset, language, terms_version, sender)
      values (p_kind, p_title, p_content_sha256, p_preset, p_language, p_terms_version, p_sender) returning id into made;
    insert into public.sent_log (item, kind, account, email, content_sha256) values (made, 'template', p_account, p_email, p_content_sha256);
    return query select 'added', made;
  end if;
end $$;

-- L-77: what others see of a signed-in person in the hub: a username they chose and, if they want, a photo. Nobody sees either before the owner said yes; until then, and
-- for whoever didn't sign in, the made-up name shows as before. Never anything from the Google account.
create table public.hub_people (
  -- Public, on posts and comments. The account is not.
  id uuid primary key default gen_random_uuid(),
  account uuid not null unique,
  username text unique check (username ~ '^[a-z0-9_]{3,20}$'),
  photo_path text check (photo_path ~ '^hub/[0-9a-f-]{36}\.jpg$'),
  -- What waits for the owner. The photo is community-inbox/people/<next_photo>.jpg.
  next_username text unique check (next_username ~ '^[a-z0-9_]{3,20}$'),
  next_photo uuid,
  -- The owner said no to the last change; the app tells the person.
  refused boolean not null default false,
  -- Three people reported it: out of sight until the owner looked. checked: they looked, so nobody can report the same username and photo again.
  hidden boolean not null default false,
  checked boolean not null default false,
  changes int not null default 0,
  changed_on date not null default current_date,
  created_at timestamptz not null default now()
);
create index hub_people_waiting on public.hub_people (created_at) where next_username is not null or next_photo is not null or hidden;

alter table public.hub_posts add column profile uuid references public.hub_people (id) on delete set null;
create index hub_posts_profile on public.hub_posts (profile) where profile is not null;
grant select (profile) on public.hub_posts to anon, authenticated;
alter table public.hub_comments add column profile uuid references public.hub_people (id) on delete set null;
create index hub_comments_profile on public.hub_comments (profile) where profile is not null;
grant select (profile) on public.hub_comments to anon, authenticated;

alter table public.hub_people enable row level security;
-- The rules of posts and comments apply inside: a person is there while something of theirs is, so nobody can list who else has an account.
create policy "anyone reads who made what they can see" on public.hub_people for select to anon, authenticated
  using (username is not null and not hidden
    and (exists (select 1 from public.hub_posts p where p.profile = hub_people.id) or exists (select 1 from public.hub_comments c where c.profile = hub_people.id)));
revoke all on public.hub_people from public, anon, authenticated;
grant select (id, username, photo_path) on public.hub_people to anon, authenticated;
grant select, insert, update, delete on public.hub_people to service_role;

create table public.hub_person_reports (
  person uuid not null references public.hub_people (id) on delete cascade,
  reporter text not null,
  sender text not null,
  created_at timestamptz not null default now(),
  primary key (person, reporter)
);
create index hub_person_reports_sender on public.hub_person_reports (sender) where sender <> '';
alter table public.hub_person_reports enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes them.
revoke all on public.hub_person_reports from public, anon, authenticated;
grant select, insert, update, delete on public.hub_person_reports to service_role;

-- Saves what the person chose. What others see already stays until the owner said yes to the new one; taking the photo away works at once. p_photo: a new one, already in the
-- inbox. Answers with the files nobody needs any more. Five changes a day.
create function public.hub_person_save(p_account uuid, p_username text, p_photo uuid, p_remove_photo boolean) returns table (result text, old_waiting uuid, old_live text)
language plpgsql set search_path = '' as $$
declare mine public.hub_people; today int;
begin
  perform pg_catalog.pg_advisory_xact_lock(20261231);
  select * into mine from public.hub_people h where h.account = p_account;
  today := case when mine.changed_on = current_date then mine.changes else 0 end;
  if today >= 5 then
    return query select 'limit', null::uuid, null::text;
    return;
  end if;
  if exists (select 1 from public.hub_people h where h.account <> p_account and p_username in (h.username, h.next_username)) then
    return query select 'taken', null::uuid, null::text;
    return;
  end if;
  insert into public.hub_people as h (account, next_username, next_photo, changes) values (p_account, p_username, p_photo, 1)
    on conflict (account) do update set
      next_username = nullif(p_username, h.username),
      next_photo = case when p_remove_photo then null else coalesce(p_photo, h.next_photo) end,
      photo_path = case when p_remove_photo then null else h.photo_path end,
      refused = false, changes = today + 1, changed_on = current_date;
  return query select 'ok', case when p_remove_photo or p_photo is not null then mine.next_photo end, case when p_remove_photo then mine.photo_path end;
end $$;

-- The owner's answer (scripts/media/hub_posts.py) to exactly what they looked at: 'gone' when the person changed it meanwhile. p_ok is about the username; p_path is where an accepted
-- photo is now, for everyone, and null after a no.
create function public.hub_person_decide(p_person uuid, p_ok boolean, p_username text, p_photo uuid, p_path text) returns text
language plpgsql set search_path = '' as $$
begin
  update public.hub_people h set
      username = case when p_ok then coalesce(h.next_username, h.username) else h.username end,
      photo_path = coalesce(p_path, h.photo_path),
      next_username = null, next_photo = null,
      refused = (h.next_username is not null and not p_ok) or (h.next_photo is not null and p_path is null),
      -- Something new shows, so reports count again.
      checked = h.checked and p_path is null and not (p_ok and h.next_username is not null)
    where h.id = p_person and h.next_username is not distinct from p_username and h.next_photo is not distinct from p_photo;
  return case when found then 'ok' else 'gone' end;
end $$;

-- After a report: it may stay (p_ok), or username and photo go and the person chooses again.
create function public.hub_person_checked(p_person uuid, p_ok boolean) returns void
language sql set search_path = '' as $$
  update public.hub_people h set hidden = false, checked = p_ok, username = case when p_ok then h.username end, photo_path = case when p_ok then h.photo_path end,
    refused = h.refused or not p_ok where h.id = p_person;
  delete from public.hub_person_reports r where r.person = p_person;
$$;

-- As hub_report: three different people hide it, at most ten reports a day from one place, all kinds together.
create function public.hub_report_person(p_reporter text, p_person uuid, p_sender text) returns text
language plpgsql set search_path = '' as $$
begin
  update public.hub_person_reports r set sender = '' where r.sender <> '' and r.created_at < pg_catalog.now() - interval '1 day';
  if not exists (select 1 from public.hub_people h where h.id = p_person and h.username is not null and not h.checked) then return 'ok'; end if;
  if (select count(*) from public.hub_reports r where r.sender = p_sender) + (select count(*) from public.hub_comment_reports r where r.sender = p_sender)
     + (select count(*) from public.hub_person_reports r where r.sender = p_sender) >= 10 then return 'limit'; end if;
  insert into public.hub_person_reports (person, reporter, sender) values (p_person, p_reporter, p_sender) on conflict do nothing;
  if (select count(*) from public.hub_person_reports r where r.person = p_person) >= 3 then
    update public.hub_people h set hidden = true where h.id = p_person;
  end if;
  return 'ok';
end $$;

-- As before, and the reports of people are tied to nobody, too.
create or replace function public.hub_delete(p_key text, p_post uuid) returns table (file text, waiting uuid)
language plpgsql set search_path = '' as $$
declare person uuid; mine uuid[]; touched uuid[]; other uuid;
begin
  -- Someone who only reported is no member, but has something to delete too.
  -- The report itself stays, tied to nobody, or deleting would give the same place its thirty reports back.
  if p_post is null then
    update public.hub_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key;
    update public.hub_comment_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key;
    update public.hub_person_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key;
  end if;
  select m.id into person from public.hub_members m where m.key_sha256 = p_key;
  if person is null then return; end if;
  select coalesce(array_agg(p.id), '{}') into mine from public.hub_posts p where p.author = person and (p_post is null or p.id = p_post);
  return query select unnest(array[p.picture_path, p.base_path, p.video_path]), case when p.picture_path is null then p.id end from public.hub_posts p where p.id = any (mine);
  select coalesce(array_agg(t.post order by t.post), '{}') into touched from (
    select p.parent as post from public.hub_posts p where p.id = any (mine) and p.parent is not null
    union select l.post from public.hub_laughs l where p_post is null and l.member = person
    union select c.post from public.hub_comments c where p_post is null and c.author = person) t;
  delete from public.hub_posts p where p.id = any (mine);
  if p_post is null then
    -- Someone who is blocked can't come back by deleting: only the number and the end of the block stay.
    delete from public.hub_members m where m.id = person and (m.banned_until is null or m.banned_until < pg_catalog.now());
    delete from public.hub_laughs l where l.member = person;
    delete from public.hub_comments c where c.author = person;
  end if;
  foreach other in array touched loop perform public.hub_recount(other); end loop;
end $$;

-- As before, and under the username of whoever is signed in (p_account). A block of the account counts here too.
drop function public.hub_comment(text, uuid, text, int, text, text, text, text);
create function public.hub_comment(p_key text, p_post uuid, p_name text, p_ready int, p_words text, p_language text, p_country text, p_sender text, p_account uuid default null)
returns table (result text, comment_id uuid)
language plpgsql set search_path = '' as $$
declare member uuid; made uuid;
begin
  update public.hub_comments c set sender = '' where c.sender <> '' and c.created_at < pg_catalog.now() - interval '1 day';
  if not public.hub_is_open(p_country) or not exists (select 1 from public.hub_posts p where p.id = p_post and p.status = 'live') then
    return query select 'gone', null::uuid;
    return;
  end if;
  member := public.hub_member(p_key, p_sender);
  if member is null
     or exists (select 1 from public.hub_members m where m.id = member and m.banned_until > pg_catalog.now())
     or exists (select 1 from public.sent_log s join public.hub_members m on m.id = s.member where s.account = p_account and m.banned_until > pg_catalog.now())
     or (select count(*) from public.hub_comments c where c.author = member and c.created_at > pg_catalog.now() - interval '1 day' and (c.ready is null) = (p_ready is null))
        >= (case when p_ready is null then 30 else 100 end)
     or (select count(*) from public.hub_comments c where c.sender = p_sender) >= 200
     or (p_ready is null and (select count(*) from public.hub_comments c where c.status = 'pending') >= 500) then
    return query select 'limit', null::uuid;
    return;
  end if;
  select c.id into made from public.hub_comments c where c.post = p_post and c.author = member and c.status in ('pending', 'live')
    and c.ready is not distinct from p_ready and c.words is not distinct from p_words;
  if made is null then
    insert into public.hub_comments (post, author, profile, name, ready, words, language, sender, status)
      values (p_post, member, (select h.id from public.hub_people h where h.account = p_account), p_name, p_ready, p_words, p_language, p_sender,
        case when p_ready is null then 'pending' else 'live' end)
      on conflict do nothing returning id into made;
    if p_ready is not null then perform public.hub_recount(p_post); end if;
  end if;
  return query select 'ok', made;
end $$;

-- As before, and now from an account. The ten a day and a block count for the account too, so a new phone or cleared app data is no way around them;
-- nor is deleting the refused posts, or making the account again with the same address: their lines stay for 90 days, a block lasts 30.
drop function public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text);
create function public.add_hub_post(p_account uuid, p_email text, p_key text, p_sender text, p_country text, p_name text, p_words text, p_width int, p_height int, p_preset jsonb,
  p_allow_versions boolean, p_parent uuid, p_answer boolean, p_duration_ms int, p_language text, p_terms_version int, p_content_sha256 text)
returns table (result text, submission_id uuid)
language plpgsql set search_path = '' as $$
declare person uuid; first_name text; made uuid;
begin
  perform pg_catalog.pg_advisory_xact_lock(20261230);
  update public.hub_posts p set sender = '' where p.sender <> '' and p.created_at < pg_catalog.now() - interval '1 day';
  if exists (select 1 from public.hub_posts p where p.content_sha256 = p_content_sha256) then
    return query select 'duplicate', null::uuid;
    return;
  end if;
  if not public.hub_is_open(p_country)
     or (select count(*) from public.hub_posts p where p.sender = p_sender) >= 30
     or (select count(*) from public.hub_posts p where p.status = 'pending') >= 300 then
    return query select 'limit', null::uuid;
    return;
  end if;
  person := public.hub_member(p_key, p_sender);
  if person is null
     or exists (select 1 from public.hub_members m where m.id = person and m.banned_until > pg_catalog.now())
     or exists (select 1 from public.sent_log s join public.hub_members m on m.id = s.member
                where (s.account = p_account or s.email = p_email) and m.banned_until > pg_catalog.now())
     or (select count(*) from public.hub_posts p where p.author = person and p.created_at > pg_catalog.now() - interval '1 day') >= 10
     or (select count(*) from public.sent_log s where s.account = p_account and s.kind = 'post' and s.sent_at > pg_catalog.now() - interval '1 day') >= 10 then
    return query select 'limit', null::uuid;
    return;
  end if;
  select p.name into first_name from public.hub_posts p where p.id = p_parent and p.approved_at is not null and (p_answer or p.allow_versions);
  insert into public.hub_posts (author, profile, name, words, width, height, preset, allow_versions, is_version, is_answer, parent, parent_name, kind, duration_ms, language, content_sha256,
      terms_version, sender)
    values (person, (select h.id from public.hub_people h where h.account = p_account), p_name, p_words, p_width, p_height, p_preset, p_allow_versions, p_parent is not null and not p_answer, p_parent is not null and p_answer,
      case when first_name is not null then p_parent end, first_name, case when p_duration_ms is null then 'photo' else 'video' end, p_duration_ms, p_language, p_content_sha256,
      p_terms_version, p_sender)
    returning id into made;
  insert into public.sent_log (item, kind, account, email, member, content_sha256) values (made, 'post', p_account, p_email, person, p_content_sha256);
  return query select 'added', made;
end $$;

-- What is left of a deleted line goes after 90 days, every night. Supabase has pg_cron; the local database of supabase/checks/run.sh usually doesn't, and only leaves the job out.
create function public.sent_log_clean() returns void language sql set search_path = '' as $$
  delete from public.sent_log s where s.gone_at < pg_catalog.now() - interval '90 days'
$$;
do $$ begin
  if exists (select 1 from pg_catalog.pg_available_extensions where name = 'pg_cron') then
    create extension if not exists pg_cron;
    perform cron.schedule('sent-log-clean', '17 19 * * *', 'select public.sent_log_clean()');
  end if;
end $$;

-- Everything of the account with this address that is still in the log. The address comes in the body of a request, never in its URL, where the server's own logs would keep it.
create function public.sent_by(p_email text) returns setof public.sent_log language sql stable set search_path = '' as $$
  select * from public.sent_log s where s.email = p_email order by s.sent_at desc limit 1000
$$;

-- Deleting an account (the function `account`, or scripts/media/accounts.py) takes two steps, so that nothing public can be left behind unseen: the caller deletes the files that
-- account_files names, and only when that worked calls account_delete. Trying again after a failure finds the same files. What a post that is approved in between leaves is found by
-- `hub_posts.py clean`.
-- One value, not rows: the API cuts a list of rows after a thousand.
create function public.account_files(p_account uuid) returns jsonb
language sql stable set search_path = '' as $$
  select pg_catalog.jsonb_build_object(
    'live', (select coalesce(pg_catalog.jsonb_agg(f.file), '[]') from (
      select unnest(array[p.picture_path, p.base_path, p.video_path]) as file from public.sent_log s join public.hub_posts p on p.id = s.item where s.account = p_account
      union all select h.photo_path from public.hub_people h where h.account = p_account) f where f.file is not null),
    'photos', (select coalesce(pg_catalog.jsonb_agg(h.next_photo), '[]') from public.hub_people h where h.account = p_account and h.next_photo is not null),
    'posts', (select coalesce(pg_catalog.jsonb_agg(p.id), '[]') from public.sent_log s join public.hub_posts p on p.id = s.item where s.account = p_account and p.picture_path is null),
    'templates', (select coalesce(pg_catalog.jsonb_agg(t.id), '[]') from public.sent_log s join public.template_submissions t on t.id = s.item
      where s.account = p_account and t.status = 'pending'))
$$;

-- Every meme it posted goes, from whatever phone, every comment under its username, the username and photo, and every template that still waits. A template that was accepted stays in the library with nobody's name on it.
create function public.account_delete(p_account uuid) returns void
language plpgsql set search_path = '' as $$
declare one record; touched uuid[]; other uuid;
begin
  for one in select p.id, m.key_sha256 from public.sent_log s join public.hub_posts p on p.id = s.item join public.hub_members m on m.id = p.author where s.account = p_account loop
    perform public.hub_delete(one.key_sha256, one.id);
  end loop;
  with gone as (delete from public.hub_comments c using public.hub_people h where h.id = c.profile and h.account = p_account returning c.post)
    select coalesce(array_agg(distinct g.post order by g.post), '{}') into touched from gone g;
  foreach other in array touched loop perform public.hub_recount(other); end loop;
  delete from public.hub_people h where h.account = p_account;
  delete from public.template_submissions t using public.sent_log s where s.item = t.id and s.account = p_account and t.status = 'pending';
  delete from public.sent_log s where s.account = p_account and s.flagged_at is null;
  update public.sent_log s set gone_at = pg_catalog.now() where s.account = p_account and s.gone_at is null;
end $$;

-- Nobody but the secret key calls these.
revoke all on function public.sent_log_flag(), public.sent_log_gone(), public.sent_log_clean(), public.sent_by(text), public.account_files(uuid), public.account_delete(uuid),
  public.hub_person_save(uuid, text, uuid, boolean), public.hub_person_decide(uuid, boolean, text, uuid, text), public.hub_person_checked(uuid, boolean),
  public.hub_report_person(text, uuid, text), public.hub_comment(text, uuid, text, int, text, text, text, text, uuid),
  public.add_template_submission(uuid, text, text, text, text, jsonb, text, int, text),
  public.add_hub_post(uuid, text, text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text) from public, anon, authenticated;
grant execute on function public.sent_by(text), public.account_files(uuid), public.account_delete(uuid),
  public.hub_person_save(uuid, text, uuid, boolean), public.hub_person_decide(uuid, boolean, text, uuid, text), public.hub_person_checked(uuid, boolean),
  public.hub_report_person(text, uuid, text), public.hub_comment(text, uuid, text, int, text, text, text, text, uuid),
  public.add_template_submission(uuid, text, text, text, text, jsonb, text, int, text),
  public.add_hub_post(uuid, text, text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text) to service_role;
