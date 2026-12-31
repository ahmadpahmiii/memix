-- L-76: a post to the meme hub and a community template now come from somebody who signed in with Google, and the server writes down who sent what. Nothing else in Memix
-- needs an account. Forward only. Applying it is an owner step (docs/runbooks/sign-in.md), after 20261230230000_publishing_rules.sql and together with deploying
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
  insert into public.hub_posts (author, name, words, width, height, preset, allow_versions, is_version, is_answer, parent, parent_name, kind, duration_ms, language, content_sha256,
      terms_version, sender)
    values (person, p_name, p_words, p_width, p_height, p_preset, p_allow_versions, p_parent is not null and not p_answer, p_parent is not null and p_answer,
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
    'live', (select coalesce(pg_catalog.jsonb_agg(f.file), '[]') from public.sent_log s join public.hub_posts p on p.id = s.item
      cross join lateral unnest(array[p.picture_path, p.base_path, p.video_path]) as f (file) where s.account = p_account and f.file is not null),
    'posts', (select coalesce(pg_catalog.jsonb_agg(p.id), '[]') from public.sent_log s join public.hub_posts p on p.id = s.item where s.account = p_account and p.picture_path is null),
    'templates', (select coalesce(pg_catalog.jsonb_agg(t.id), '[]') from public.sent_log s join public.template_submissions t on t.id = s.item
      where s.account = p_account and t.status = 'pending'))
$$;

-- Every meme it posted goes, from whatever phone, and every template that still waits. A template that was accepted stays in the library with nobody's name on it.
create function public.account_delete(p_account uuid) returns void
language plpgsql set search_path = '' as $$
declare one record;
begin
  for one in select p.id, m.key_sha256 from public.sent_log s join public.hub_posts p on p.id = s.item join public.hub_members m on m.id = p.author where s.account = p_account loop
    perform public.hub_delete(one.key_sha256, one.id);
  end loop;
  delete from public.template_submissions t using public.sent_log s where s.item = t.id and s.account = p_account and t.status = 'pending';
  delete from public.sent_log s where s.account = p_account and s.flagged_at is null;
  update public.sent_log s set gone_at = pg_catalog.now() where s.account = p_account and s.gone_at is null;
end $$;

-- Nobody but the secret key calls these.
revoke all on function public.sent_log_flag(), public.sent_log_gone(), public.sent_log_clean(), public.sent_by(text), public.account_files(uuid), public.account_delete(uuid),
  public.add_template_submission(uuid, text, text, text, text, jsonb, text, int, text),
  public.add_hub_post(uuid, text, text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text) from public, anon, authenticated;
grant execute on function public.sent_by(text), public.account_files(uuid), public.account_delete(uuid),
  public.add_template_submission(uuid, text, text, text, text, jsonb, text, int, text),
  public.add_hub_post(uuid, text, text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text) to service_role;
