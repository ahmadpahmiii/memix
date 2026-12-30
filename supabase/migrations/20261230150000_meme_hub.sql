-- L-73: the meme hub, stage 1. People post a finished photo meme; the owner looks at each one before anyone else can see it; others laugh at
-- it and make their own version. Forward only. Applying it is an owner step, together with deploying the Edge Function `hub`.
--
-- The app reads the live posts with the publishable key and writes nothing: every laugh, post, report and delete goes through the function,
-- which holds the secret key. A person is a random number their phone made (only its hash is kept here): no name, no email, no login.

-- The switch: the hub exists only in the countries listed here. Empty = off everywhere, for reading and writing. The owner turns a country on:
--   insert into public.hub_countries values ('ID');
create table public.hub_countries (
  country text primary key check (country ~ '^[A-Z]{2}$')
);
alter table public.hub_countries enable row level security;
create policy "anyone reads the open countries" on public.hub_countries for select to anon, authenticated using (true);
revoke all on public.hub_countries from public, anon, authenticated;
grant select on public.hub_countries to anon, authenticated;
grant select, insert, update, delete on public.hub_countries to service_role;

create table public.hub_members (
  -- Public: the app blocks a person by it.
  id uuid primary key default gen_random_uuid(),
  -- Of the number on the phone. Whoever has that number can delete the posts, so it is never sent back or stored.
  key_sha256 text not null unique check (key_sha256 ~ '^[0-9a-f]{64}$'),
  refused int not null default 0,
  banned_until timestamptz,
  -- As in sound_submissions: a hash that only counts how many came from one place today; cleared later.
  sender text not null,
  created_at timestamptz not null default now()
);
create index hub_members_sender on public.hub_members (sender) where sender <> '';

create table public.hub_posts (
  id uuid primary key default gen_random_uuid(),
  author uuid not null references public.hub_members (id) on delete cascade,
  -- "3-7-42": an adjective, an animal and a number out of the app's own lists, shown in each reader's language. Never typed.
  name text not null check (name ~ '^[0-9]{1,2}-[0-9]{1,2}-[0-9]{1,2}$'),
  -- The words on the picture, for screen readers and for the owner's check.
  words text not null check (char_length(words) <= 1000),
  width int not null check (width between 100 and 4096),
  height int not null check (height between 100 and 4096),
  -- Where the words go and how they look, for "Make my version"; null when the maker said no.
  preset jsonb check (preset is null or public.template_preset_valid(preset)),
  picture_path text check (picture_path ~ '^hub/[0-9a-f-]{36}\.jpg$'),
  -- The picture without its words; null when there are none, or no versions.
  base_path text check (base_path ~ '^hub/[0-9a-f-]{36}\.jpg$'),
  allow_versions boolean not null,
  -- What the app reads of the two above: gone the moment the maker says no versions, back when they say yes again.
  open_preset jsonb generated always as (case when allow_versions then preset end) stored,
  open_base_path text generated always as (case when allow_versions then base_path end) stored,
  -- A version keeps is_version when the first meme is deleted and parent becomes null.
  is_version boolean not null default false,
  parent uuid references public.hub_posts (id) on delete set null,
  parent_name text,
  language text not null check (language ~ '^[a-z]{2}$'),
  content_sha256 text not null unique check (content_sha256 ~ '^[0-9a-f]{64}$'),
  terms_version int not null check (terms_version > 0),
  sender text not null,
  -- hidden: reported, waits for the owner to look again.
  status text not null default 'pending' check (status in ('pending', 'live', 'hidden', 'rejected')),
  reason text check (reason in ('rights', 'person', 'offensive', 'other')),
  -- The owner looked again after a report: only "a child" and "this is me" can hide it a second time.
  checked boolean not null default false,
  laughs int not null default 0,
  versions int not null default 0,
  -- Newer and funnier is higher, and it only changes when one of the two does: ten times the laughs is worth 12.5 hours.
  hot double precision not null default 0,
  created_at timestamptz not null default now(),
  approved_at timestamptz,
  check (status <> 'live' or (picture_path is not null and approved_at is not null))
);
create index hub_posts_hot on public.hub_posts (hot desc) where status = 'live';
create index hub_posts_new on public.hub_posts (approved_at desc) where status = 'live';
create index hub_posts_parent on public.hub_posts (parent);
create index hub_posts_author on public.hub_posts (author);
create index hub_posts_waiting on public.hub_posts (created_at) where status in ('pending', 'hidden');

alter table public.hub_posts enable row level security;
create policy "anyone reads live posts while the hub is open" on public.hub_posts for select to anon, authenticated
  using (status = 'live' and (select exists (select 1 from public.hub_countries)));
revoke all on public.hub_posts from public, anon, authenticated;
-- Only what the app shows. Not: the sender, the hash, the reason, how it was checked, a recipe its maker took back.
grant select (id, author, name, words, width, height, open_preset, picture_path, open_base_path, allow_versions, is_version, parent, parent_name, language, laughs, versions, hot, approved_at)
  on public.hub_posts to anon, authenticated;
grant select, insert, update, delete on public.hub_posts to service_role;

create table public.hub_laughs (
  post uuid not null references public.hub_posts (id) on delete cascade,
  member uuid not null references public.hub_members (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post, member)
);
create index hub_laughs_member on public.hub_laughs (member);

create table public.hub_reports (
  post uuid not null references public.hub_posts (id) on delete cascade,
  -- A hash of the number on the phone. A report makes no member: looking and reporting need none.
  reporter text not null,
  reason text not null check (reason in ('rights', 'sexual', 'child', 'me', 'hate', 'other')),
  sender text not null,
  created_at timestamptz not null default now(),
  primary key (post, reporter)
);
create index hub_reports_sender on public.hub_reports (sender) where sender <> '';

alter table public.hub_members enable row level security;
alter table public.hub_laughs enable row level security;
alter table public.hub_reports enable row level security;
-- No policy on purpose, and no privilege either: only the secret key reads or writes them.
revoke all on public.hub_members, public.hub_laughs, public.hub_reports from public, anon, authenticated;
grant select, insert, update, delete on public.hub_members, public.hub_laughs, public.hub_reports to service_role;

create function public.hub_hotness(p_laughs int, p_versions int, p_approved_at timestamptz) returns double precision
language sql immutable set search_path = '' as $$
  select log(greatest(p_laughs + 3 * p_versions, 1)::numeric)::double precision + extract(epoch from p_approved_at)::double precision / 45000
$$;

create function public.hub_is_open(p_country text) returns boolean
language sql stable set search_path = '' as $$
  select exists (select 1 from public.hub_countries c where c.country = p_country)
$$;

-- The member with this number, made now when it is new; null when too many new ones came from one place today.
create function public.hub_member(p_key text, p_sender text) returns uuid
language plpgsql set search_path = '' as $$
declare found_id uuid;
begin
  select m.id into found_id from public.hub_members m where m.key_sha256 = p_key;
  if found_id is not null then return found_id; end if;
  update public.hub_members m set sender = '' where m.sender <> '' and m.created_at < pg_catalog.now() - interval '1 day';
  -- Many phones of one mobile network share an address, so this is generous.
  if (select count(*) from public.hub_members m where m.sender = p_sender) >= 300 then return null; end if;
  insert into public.hub_members (key_sha256, sender) values (p_key, p_sender)
    on conflict (key_sha256) do update set key_sha256 = excluded.key_sha256 returning id into found_id;
  return found_id;
end $$;

-- Laughs, or takes it back. Twice is once.
create function public.hub_laugh(p_key text, p_post uuid, p_on boolean, p_country text, p_sender text) returns text
language plpgsql set search_path = '' as $$
declare person uuid; changed int;
begin
  if not public.hub_is_open(p_country) or not exists (select 1 from public.hub_posts p where p.id = p_post and p.status = 'live') then return 'gone'; end if;
  person := public.hub_member(p_key, p_sender);
  if person is null or (p_on and (select count(*) from public.hub_laughs l where l.member = person and l.created_at > pg_catalog.now() - interval '1 day') >= 500) then return 'limit'; end if;
  if p_on then
    insert into public.hub_laughs (post, member) values (p_post, person) on conflict do nothing;
  else
    delete from public.hub_laughs l where l.post = p_post and l.member = person;
  end if;
  get diagnostics changed = row_count;
  if changed > 0 then
    update public.hub_posts p set laughs = p.laughs + case when p_on then 1 else -1 end,
      hot = public.hub_hotness(p.laughs + case when p_on then 1 else -1 end, p.versions, p.approved_at) where p.id = p_post;
  end if;
  return 'ok';
end $$;

-- Counts and adds in one step, as add_template_submission does: 10 a day from one person, 30 from one place, 300 waiting in all.
create function public.add_hub_post(p_key text, p_sender text, p_country text, p_name text, p_words text, p_width int, p_height int, p_preset jsonb,
  p_allow_versions boolean, p_parent uuid, p_language text, p_terms_version int, p_content_sha256 text)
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
  select p.name into first_name from public.hub_posts p where p.id = p_parent and p.allow_versions;
  return query
    insert into public.hub_posts (author, name, words, width, height, preset, allow_versions, is_version, parent, parent_name, language, content_sha256, terms_version, sender)
    values (person, p_name, p_words, p_width, p_height, p_preset, p_allow_versions, p_parent is not null, case when first_name is not null then p_parent end, first_name,
      p_language, p_content_sha256, p_terms_version, p_sender)
    returning 'added', id;
end $$;

-- What the reporter calls sexual, a child or themselves is hidden for everyone at once; anything else after three people said it. The first ten
-- reports of a day from one place count (thirty for a child or oneself), so one person can't empty the hub. A post the owner looked at again
-- stays, unless someone says it shows a child or themselves, which each person can say once about a post.
create function public.hub_report(p_reporter text, p_post uuid, p_reason text, p_sender text) returns text
language plpgsql set search_path = '' as $$
begin
  update public.hub_reports r set sender = '' where r.sender <> '' and r.created_at < pg_catalog.now() - interval '1 day';
  if not exists (select 1 from public.hub_posts p where p.id = p_post) then return 'ok'; end if;
  if (select count(*) from public.hub_reports r where r.sender = p_sender) >= (case when p_reason in ('child', 'me') then 30 else 10 end) then return 'limit'; end if;
  insert into public.hub_reports as r (post, reporter, reason, sender) values (p_post, p_reporter, p_reason, p_sender)
    on conflict (post, reporter) do update set reason = excluded.reason where r.reason not in ('child', 'me', excluded.reason) and excluded.reason in ('sexual', 'child', 'me');
  if not found then return 'ok'; end if;
  if p_reason in ('sexual', 'child', 'me') or (select count(*) from public.hub_reports r where r.post = p_post) >= 3 then
    update public.hub_posts p set status = 'hidden' where p.id = p_post and p.status = 'live' and (not p.checked or p_reason in ('child', 'me'));
  end if;
  return 'ok';
end $$;

create function public.hub_mine(p_key text)
returns table (id uuid, author uuid, name text, words text, width int, height int, picture_path text, allow_versions boolean, is_version boolean, parent uuid, parent_name text,
  laughs int, versions int, status text, reason text, created_at timestamptz)
language sql stable set search_path = '' as $$
  select p.id, p.author, p.name, p.words, p.width, p.height, case when p.status = 'live' then p.picture_path end, p.allow_versions, p.is_version, p.parent, p.parent_name,
    p.laughs, p.versions, p.status, p.reason, p.created_at
  from public.hub_posts p join public.hub_members m on m.id = p.author where m.key_sha256 = p_key order by p.created_at desc limit 200
$$;

-- Stops or allows new versions; the ones already made stay. The app offers no version of a post that doesn't allow them.
create function public.hub_set_versions(p_key text, p_post uuid, p_allow boolean) returns text
language plpgsql set search_path = '' as $$
begin
  update public.hub_posts p set allow_versions = p_allow from public.hub_members m
    where p.id = p_post and m.id = p.author and m.key_sha256 = p_key and (not p_allow or p.preset is not null);
  return case when found then 'ok' else 'gone' end;
end $$;

-- Deletes one post of this person, or with no post everything about them. Returns the files that have to go.
create function public.hub_delete(p_key text, p_post uuid) returns table (file text, waiting uuid)
language plpgsql set search_path = '' as $$
declare person uuid; mine uuid[];
begin
  -- Someone who only reported is no member, but has something to delete too.
  -- The report itself stays, tied to nobody, or deleting would give the same place its thirty reports back.
  if p_post is null then update public.hub_reports r set reporter = gen_random_uuid()::text where r.reporter = p_key; end if;
  select m.id into person from public.hub_members m where m.key_sha256 = p_key;
  if person is null then return; end if;
  select coalesce(array_agg(p.id), '{}') into mine from public.hub_posts p where p.author = person and (p_post is null or p.id = p_post);
  return query select unnest(array[p.picture_path, p.base_path]), case when p.picture_path is null then p.id end from public.hub_posts p where p.id = any (mine);
  update public.hub_posts p set versions = p.versions - gone.count, hot = public.hub_hotness(p.laughs, p.versions - gone.count, p.approved_at)
    from (select c.parent, count(*)::int as count from public.hub_posts c where c.id = any (mine) and c.status in ('live', 'hidden') group by c.parent) gone
    where p.id = gone.parent and p.approved_at is not null;
  delete from public.hub_posts p where p.id = any (mine);
  if p_post is null then
    update public.hub_posts p set laughs = p.laughs - 1, hot = public.hub_hotness(p.laughs - 1, p.versions, p.approved_at)
      from public.hub_laughs l where l.post = p.id and l.member = person and p.approved_at is not null;
    -- Someone who is blocked can't come back by deleting: only the number and the end of the block stay.
    delete from public.hub_members m where m.id = person and (m.banned_until is null or m.banned_until < pg_catalog.now());
    delete from public.hub_laughs l where l.member = person;
  end if;
end $$;

-- The owner's answer (scripts/media/hub_posts.py). Three refused posts block the person for 30 days.
create function public.hub_decide(p_post uuid, p_ok boolean, p_reason text, p_picture text, p_base text) returns text
language plpgsql set search_path = '' as $$
declare post public.hub_posts;
begin
  select * into post from public.hub_posts p where p.id = p_post for update;
  if post.id is null or post.status not in ('pending', 'hidden') then return 'gone'; end if;
  if p_ok then
    update public.hub_posts p set status = 'live', reason = null, checked = post.status = 'hidden', picture_path = coalesce(p_picture, p.picture_path),
      base_path = coalesce(p_base, p.base_path), approved_at = coalesce(p.approved_at, pg_catalog.now()),
      hot = public.hub_hotness(p.laughs, p.versions, coalesce(p.approved_at, pg_catalog.now())) where p.id = p_post;
    if post.approved_at is null and post.parent is not null then
      update public.hub_posts p set versions = p.versions + 1, hot = public.hub_hotness(p.laughs, p.versions + 1, p.approved_at) where p.id = post.parent and p.approved_at is not null;
    end if;
  else
    update public.hub_posts p set status = 'rejected', reason = p_reason, preset = null, words = '' where p.id = p_post;
    if post.status = 'hidden' then
      update public.hub_posts p set versions = p.versions - 1, hot = public.hub_hotness(p.laughs, p.versions - 1, p.approved_at) where p.id = post.parent and p.approved_at is not null;
    end if;
    -- Its versions show the same picture: they wait until the owner looked at them too.
    update public.hub_posts p set status = 'hidden', checked = false where p.parent = p_post and p.status = 'live';
    update public.hub_members m set refused = m.refused + 1,
      banned_until = case when (m.refused + 1) % 3 = 0 then pg_catalog.now() + interval '30 days' else m.banned_until end where m.id = post.author;
  end if;
  return 'ok';
end $$;

-- Nobody but the secret key calls these.
revoke all on function public.hub_hotness(int, int, timestamptz), public.hub_is_open(text), public.hub_member(text, text), public.hub_laugh(text, uuid, boolean, text, text),
  public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, text, int, text), public.hub_report(text, uuid, text, text), public.hub_mine(text),
  public.hub_set_versions(text, uuid, boolean), public.hub_delete(text, uuid), public.hub_decide(uuid, boolean, text, text, text) from public, anon, authenticated;
grant execute on function public.hub_hotness(int, int, timestamptz), public.hub_is_open(text), public.hub_member(text, text), public.hub_laugh(text, uuid, boolean, text, text),
  public.add_hub_post(text, text, text, text, text, int, int, jsonb, boolean, uuid, text, int, text), public.hub_report(text, uuid, text, text), public.hub_mine(text),
  public.hub_set_versions(text, uuid, boolean), public.hub_delete(text, uuid), public.hub_decide(uuid, boolean, text, text, text) to service_role;
