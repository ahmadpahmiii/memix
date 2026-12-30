-- L-74, L-75: the meme hub, stages 2 and 3. Four ways to react, ready-made and written comments, answering with a meme, and video memes. Forward only, on top of
-- 20261230150000_meme_hub.sql. The Edge Function `hub` calls what this replaces, so apply it and deploy the function together, while no country is open.

-- ---- Counting. Every number on a post is counted anew from its rows whenever one of them changes: nothing to add up or take off, so nothing can drift.

-- shortcut: a post with a hundred thousand reactions counts that many small index entries per tap; then add and subtract instead.
alter table public.hub_laughs add column kind text not null default 'laugh' check (kind in ('laugh', 'love', 'wow', 'sad'));
create index hub_laughs_post on public.hub_laughs (post, kind);

alter table public.hub_posts
  add column loves int not null default 0,
  add column wows int not null default 0,
  add column sads int not null default 0,
  add column reactions int generated always as (laughs + loves + wows + sads) stored,
  add column comments int not null default 0,
  -- An answer to a meme, not a version of it: `parent` says which one. Like is_version it stays when that one is deleted.
  add column is_answer boolean not null default false,
  add column answers int not null default 0,
  -- A video's picture_path is a picture out of it, which every list shows; the video itself is loaded when somebody plays it.
  add column kind text not null default 'photo' check (kind in ('photo', 'video')),
  add column video_path text check (video_path ~ '^hub/[0-9a-f-]{36}\.mp4$'),
  add column duration_ms int check (duration_ms between 100 and 31000),
  add check (not (is_answer and is_version)),
  add check ((kind = 'video') = (duration_ms is not null)),
  add check (kind = 'photo' or (not allow_versions and preset is null)),
  add check (status <> 'live' or kind = 'photo' or video_path is not null);
grant select (loves, wows, sads, reactions, comments, is_answer, answers, kind, video_path, duration_ms) on public.hub_posts to anon, authenticated;

-- ---- Comments: either one of the app's ready-made replies, by its number and shown in each reader's language, or words somebody wrote. Nobody sees written words
-- before the owner read them.
create table public.hub_comments (
  id uuid primary key default gen_random_uuid(),
  post uuid not null references public.hub_posts (id) on delete cascade,
  author uuid not null references public.hub_members (id) on delete cascade,
  name text not null check (name ~ '^[0-9]{1,2}-[0-9]{1,2}-[0-9]{1,2}$'),
  ready int check (ready between 0 and 99),
  words text check (char_length(words) <= 200),
  language text not null check (language ~ '^[a-z]{2}$'),
  sender text not null,
  status text not null check (status in ('pending', 'live', 'hidden', 'rejected')),
  reason text check (reason in ('rights', 'person', 'offensive', 'other')),
  checked boolean not null default false,
  created_at timestamptz not null default now(),
  check ((ready is null) <> (words is null))
);
create index hub_comments_live on public.hub_comments (post, created_at desc) where status = 'live';
create index hub_comments_author on public.hub_comments (author, created_at desc);
create index hub_comments_waiting on public.hub_comments (created_at) where status in ('pending', 'hidden');
create index hub_comments_sender on public.hub_comments (sender) where sender <> '';
-- The same ready-made reply twice says nothing more.
create unique index hub_comments_ready_once on public.hub_comments (post, author, ready) where ready is not null;

alter table public.hub_comments enable row level security;
-- The rule of hub_posts applies inside: a comment is there while its meme is.
create policy "anyone reads live comments on live posts" on public.hub_comments for select to anon, authenticated
  using (status = 'live' and exists (select 1 from public.hub_posts p where p.id = post));
revoke all on public.hub_comments from public, anon, authenticated;
grant select (id, post, author, name, ready, words, created_at) on public.hub_comments to anon, authenticated;
grant select, insert, update, delete on public.hub_comments to service_role;

create table public.hub_comment_reports (
  comment uuid not null references public.hub_comments (id) on delete cascade,
  reporter text not null,
  reason text not null check (reason in ('rights', 'sexual', 'child', 'me', 'hate', 'other')),
  sender text not null,
  created_at timestamptz not null default now(),
  primary key (comment, reporter)
);
create index hub_comment_reports_sender on public.hub_comment_reports (sender) where sender <> '';
alter table public.hub_comment_reports enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes them.
revoke all on public.hub_comment_reports from public, anon, authenticated;
grant select, insert, update, delete on public.hub_comment_reports to service_role;

-- Locks the post first, so two people at the same moment are both counted. Not `for update`: that would wait for everyone who is adding a row to the post.
create function public.hub_recount(p_post uuid) returns void
language plpgsql set search_path = '' as $$
begin
  perform 1 from public.hub_posts p where p.id = p_post for no key update;
  update public.hub_posts p set laughs = r.laughs, loves = r.loves, wows = r.wows, sads = r.sads, comments = c.live, versions = m.versions, answers = m.answers,
      hot = case when p.approved_at is null then 0 else public.hub_hotness(r.laughs + r.loves + r.wows + r.sads, m.versions + m.answers, p.approved_at) end
    from (select count(*) filter (where l.kind = 'laugh')::int as laughs, count(*) filter (where l.kind = 'love')::int as loves,
            count(*) filter (where l.kind = 'wow')::int as wows, count(*) filter (where l.kind = 'sad')::int as sads from public.hub_laughs l where l.post = p_post) r,
         (select count(*)::int as live from public.hub_comments k where k.post = p_post and k.status = 'live') c,
         (select count(*) filter (where v.is_version)::int as versions, count(*) filter (where v.is_answer)::int as answers
            from public.hub_posts v where v.parent = p_post and v.status = 'live') m
    where p.id = p_post;
end $$;

-- One reaction of one person to one post; null takes it back.
drop function public.hub_laugh(text, uuid, boolean, text, text);
create function public.hub_react(p_key text, p_post uuid, p_kind text, p_country text, p_sender text) returns text
language plpgsql set search_path = '' as $$
declare person uuid;
begin
  if not public.hub_is_open(p_country) or not exists (select 1 from public.hub_posts p where p.id = p_post and p.status = 'live') then return 'gone'; end if;
  person := public.hub_member(p_key, p_sender);
  if person is null or (p_kind is not null and (select count(*) from public.hub_laughs l where l.member = person and l.created_at > pg_catalog.now() - interval '1 day') >= 500) then return 'limit'; end if;
  if p_kind is null then
    delete from public.hub_laughs l where l.post = p_post and l.member = person;
  else
    insert into public.hub_laughs (post, member, kind) values (p_post, person, p_kind) on conflict (post, member) do update set kind = excluded.kind;
  end if;
  perform public.hub_recount(p_post);
  return 'ok';
end $$;

-- As before, and now also an answer (p_answer) and a video (p_duration_ms).
drop function public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, text, int, text);
create function public.add_hub_post(p_key text, p_sender text, p_country text, p_name text, p_words text, p_width int, p_height int, p_preset jsonb,
  p_allow_versions boolean, p_parent uuid, p_answer boolean, p_duration_ms int, p_language text, p_terms_version int, p_content_sha256 text)
returns table (result text, submission_id uuid)
language plpgsql set search_path = '' as $$
declare person uuid; first_name text;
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
     or (select count(*) from public.hub_posts p where p.author = person and p.created_at > pg_catalog.now() - interval '1 day') >= 10 then
    return query select 'limit', null::uuid;
    return;
  end if;
  select p.name into first_name from public.hub_posts p where p.id = p_parent and p.approved_at is not null and (p_answer or p.allow_versions);
  return query
    insert into public.hub_posts (author, name, words, width, height, preset, allow_versions, is_version, is_answer, parent, parent_name, kind, duration_ms, language, content_sha256,
      terms_version, sender)
    values (person, p_name, p_words, p_width, p_height, p_preset, p_allow_versions, p_parent is not null and not p_answer, p_parent is not null and p_answer,
      case when first_name is not null then p_parent end, first_name, case when p_duration_ms is null then 'photo' else 'video' end, p_duration_ms, p_language, p_content_sha256,
      p_terms_version, p_sender)
    returning 'added', id;
end $$;

-- A ready-made reply is there at once, a written one after the owner read it. 100 and 30 a day from one person, 200 from one place, 500 waiting in all.
create function public.hub_comment(p_key text, p_post uuid, p_name text, p_ready int, p_words text, p_language text, p_country text, p_sender text)
returns table (result text, comment_id uuid)
language plpgsql set search_path = '' as $$
declare person uuid; made uuid;
begin
  update public.hub_comments c set sender = '' where c.sender <> '' and c.created_at < pg_catalog.now() - interval '1 day';
  if not public.hub_is_open(p_country) or not exists (select 1 from public.hub_posts p where p.id = p_post and p.status = 'live') then
    return query select 'gone', null::uuid;
    return;
  end if;
  person := public.hub_member(p_key, p_sender);
  if person is null
     or exists (select 1 from public.hub_members m where m.id = person and m.banned_until > pg_catalog.now())
     or (select count(*) from public.hub_comments c where c.author = person and c.created_at > pg_catalog.now() - interval '1 day' and (c.ready is null) = (p_ready is null))
        >= (case when p_ready is null then 30 else 100 end)
     or (select count(*) from public.hub_comments c where c.sender = p_sender) >= 200
     or (p_ready is null and (select count(*) from public.hub_comments c where c.status = 'pending') >= 500) then
    return query select 'limit', null::uuid;
    return;
  end if;
  select c.id into made from public.hub_comments c where c.post = p_post and c.author = person and c.status in ('pending', 'live')
    and c.ready is not distinct from p_ready and c.words is not distinct from p_words;
  if made is null then
    insert into public.hub_comments (post, author, name, ready, words, language, sender, status)
      values (p_post, person, p_name, p_ready, p_words, p_language, p_sender, case when p_ready is null then 'pending' else 'live' end)
      on conflict do nothing returning id into made;
    if p_ready is not null then perform public.hub_recount(p_post); end if;
  end if;
  return query select 'ok', made;
end $$;

-- Whoever wrote it, or whoever made the meme it is under.
create function public.hub_delete_comment(p_key text, p_comment uuid) returns text
language plpgsql set search_path = '' as $$
declare person uuid; under uuid;
begin
  select m.id into person from public.hub_members m where m.key_sha256 = p_key;
  delete from public.hub_comments c where c.id = p_comment and (c.author = person or exists (select 1 from public.hub_posts p where p.id = c.post and p.author = person))
    returning c.post into under;
  if under is not null then perform public.hub_recount(under); end if;
  return 'ok';
end $$;

-- The rules of hub_report, for the words somebody wrote. The reports of posts and comments from one place count together.
create function public.hub_report_comment(p_reporter text, p_comment uuid, p_reason text, p_sender text) returns text
language plpgsql set search_path = '' as $$
declare under uuid;
begin
  update public.hub_comment_reports r set sender = '' where r.sender <> '' and r.created_at < pg_catalog.now() - interval '1 day';
  if not exists (select 1 from public.hub_comments c where c.id = p_comment and c.words is not null) then return 'ok'; end if;
  if (select count(*) from public.hub_reports r where r.sender = p_sender) + (select count(*) from public.hub_comment_reports r where r.sender = p_sender)
     >= (case when p_reason in ('child', 'me') then 30 else 10 end) then return 'limit'; end if;
  insert into public.hub_comment_reports as r (comment, reporter, reason, sender) values (p_comment, p_reporter, p_reason, p_sender)
    on conflict (comment, reporter) do update set reason = excluded.reason where r.reason not in ('child', 'me', excluded.reason) and excluded.reason in ('sexual', 'child', 'me');
  if not found then return 'ok'; end if;
  if p_reason in ('sexual', 'child', 'me') or (select count(*) from public.hub_comment_reports r where r.comment = p_comment) >= 3 then
    update public.hub_comments c set status = 'hidden' where c.id = p_comment and c.status = 'live' and (not c.checked or p_reason in ('child', 'me')) returning c.post into under;
    if under is not null then perform public.hub_recount(under); end if;
  end if;
  return 'ok';
end $$;

-- As before; a hidden version or answer is no longer counted on the meme it belongs to.
create or replace function public.hub_report(p_reporter text, p_post uuid, p_reason text, p_sender text) returns text
language plpgsql set search_path = '' as $$
declare above uuid;
begin
  update public.hub_reports r set sender = '' where r.sender <> '' and r.created_at < pg_catalog.now() - interval '1 day';
  if not exists (select 1 from public.hub_posts p where p.id = p_post) then return 'ok'; end if;
  if (select count(*) from public.hub_reports r where r.sender = p_sender) + (select count(*) from public.hub_comment_reports r where r.sender = p_sender)
     >= (case when p_reason in ('child', 'me') then 30 else 10 end) then return 'limit'; end if;
  insert into public.hub_reports as r (post, reporter, reason, sender) values (p_post, p_reporter, p_reason, p_sender)
    on conflict (post, reporter) do update set reason = excluded.reason where r.reason not in ('child', 'me', excluded.reason) and excluded.reason in ('sexual', 'child', 'me');
  if not found then return 'ok'; end if;
  if p_reason in ('sexual', 'child', 'me') or (select count(*) from public.hub_reports r where r.post = p_post) >= 3 then
    update public.hub_posts p set status = 'hidden' where p.id = p_post and p.status = 'live' and (not p.checked or p_reason in ('child', 'me')) returning p.parent into above;
    if above is not null then perform public.hub_recount(above); end if;
  end if;
  return 'ok';
end $$;

drop function public.hub_mine(text);
create function public.hub_mine(p_key text)
returns table (id uuid, author uuid, name text, words text, width int, height int, picture_path text, allow_versions boolean, is_version boolean, parent uuid, parent_name text,
  laughs int, loves int, wows int, sads int, versions int, comments int, answers int, is_answer boolean, kind text, video_path text, duration_ms int,
  status text, reason text, created_at timestamptz)
language sql stable set search_path = '' as $$
  select p.id, p.author, p.name, p.words, p.width, p.height, case when p.status = 'live' then p.picture_path end, p.allow_versions, p.is_version, p.parent, p.parent_name,
    p.laughs, p.loves, p.wows, p.sads, p.versions, p.comments, p.answers, p.is_answer, p.kind, case when p.status = 'live' then p.video_path end, p.duration_ms,
    p.status, p.reason, p.created_at
  from public.hub_posts p join public.hub_members m on m.id = p.author where m.key_sha256 = p_key order by p.created_at desc limit 200
$$;

create function public.hub_mine_comments(p_key text)
returns table (id uuid, post uuid, author uuid, name text, ready int, words text, status text, reason text, created_at timestamptz)
language sql stable set search_path = '' as $$
  select c.id, c.post, c.author, c.name, c.ready, c.words, c.status, c.reason, c.created_at
  from public.hub_comments c join public.hub_members m on m.id = c.author where m.key_sha256 = p_key order by c.created_at desc limit 200
$$;

-- As before, with the comments and the video.
create or replace function public.hub_delete(p_key text, p_post uuid) returns table (file text, waiting uuid)
language plpgsql set search_path = '' as $$
declare person uuid; mine uuid[]; touched uuid[]; other uuid;
begin
  -- Someone who only reported is no member, but has something to delete too.
  -- The report itself stays, tied to nobody, or deleting would give the same place its thirty reports back.
  if p_post is null then
    update public.hub_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key;
    update public.hub_comment_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key;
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

-- Three refused posts or comments block the person for 30 days.
create function public.hub_refused(p_member uuid) returns void
language sql set search_path = '' as $$
  update public.hub_members m set refused = m.refused + 1,
    banned_until = case when (m.refused + 1) % 3 = 0 then pg_catalog.now() + interval '30 days' else m.banned_until end where m.id = p_member
$$;

-- As before, with the video.
drop function public.hub_decide(uuid, boolean, text, text, text);
create function public.hub_decide(p_post uuid, p_ok boolean, p_reason text, p_picture text, p_base text, p_video text) returns text
language plpgsql set search_path = '' as $$
declare post public.hub_posts;
begin
  select * into post from public.hub_posts p where p.id = p_post for update;
  if post.id is null or post.status not in ('pending', 'hidden') then return 'gone'; end if;
  if p_ok then
    update public.hub_posts p set status = 'live', reason = null, checked = post.status = 'hidden', picture_path = coalesce(p_picture, p.picture_path),
      base_path = coalesce(p_base, p.base_path), video_path = coalesce(p_video, p.video_path), approved_at = coalesce(p.approved_at, pg_catalog.now()) where p.id = p_post;
    perform public.hub_recount(p_post);
  else
    update public.hub_posts p set status = 'rejected', reason = p_reason, preset = null, words = '' where p.id = p_post;
    -- Its versions show the same picture: they wait until the owner looked at them too. An answer is a meme of its own.
    update public.hub_posts p set status = 'hidden', checked = false where p.parent = p_post and p.is_version and p.status = 'live';
    perform public.hub_refused(post.author);
  end if;
  if post.parent is not null then perform public.hub_recount(post.parent); end if;
  return 'ok';
end $$;

create function public.hub_decide_comment(p_comment uuid, p_ok boolean, p_reason text) returns text
language plpgsql set search_path = '' as $$
declare said public.hub_comments;
begin
  select * into said from public.hub_comments c where c.id = p_comment for update;
  if said.id is null or said.status not in ('pending', 'hidden') then return 'gone'; end if;
  if p_ok then
    update public.hub_comments c set status = 'live', reason = null, checked = said.status = 'hidden' where c.id = p_comment;
  else
    update public.hub_comments c set status = 'rejected', reason = p_reason, words = '' where c.id = p_comment;
    perform public.hub_refused(said.author);
  end if;
  perform public.hub_recount(said.post);
  return 'ok';
end $$;

-- Nobody but the secret key calls these.
revoke all on function public.hub_recount(uuid), public.hub_react(text, uuid, text, text, text),
  public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text),
  public.hub_comment(text, uuid, text, int, text, text, text, text), public.hub_delete_comment(text, uuid), public.hub_report_comment(text, uuid, text, text),
  public.hub_mine(text), public.hub_mine_comments(text), public.hub_refused(uuid), public.hub_decide(uuid, boolean, text, text, text, text),
  public.hub_decide_comment(uuid, boolean, text) from public, anon, authenticated;
grant execute on function public.hub_recount(uuid), public.hub_react(text, uuid, text, text, text),
  public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, boolean, int, text, int, text),
  public.hub_comment(text, uuid, text, int, text, text, text, text), public.hub_delete_comment(text, uuid), public.hub_report_comment(text, uuid, text, text),
  public.hub_mine(text), public.hub_mine_comments(text), public.hub_refused(uuid), public.hub_decide(uuid, boolean, text, text, text, text),
  public.hub_decide_comment(uuid, boolean, text) to service_role;

-- A video meme waits in the private inbox like everything else: at most 8 MB, which the function checks.
update storage.buckets set file_size_limit = 8388608, allowed_mime_types = allowed_mime_types || '{video/mp4}'::text[]
  where id = 'community-inbox' and not 'video/mp4' = any (allowed_mime_types);
