-- P6-13: community sharing and the meme hub are built, but not part of the first release. One flag each, off until the owner turns it on; the code and
-- the data stay. Forward only. Applying it is an owner step (docs/runbooks/community-flags.md): from that moment both are off for everyone, whatever
-- the categories and countries say.
--
-- Turning one on is one line in the SQL editor (what has to be true first is in the runbook):
--   update public.feature_flags set is_on = true where id = 'community_sharing';  -- sounds, templates and stickers from people
--   update public.feature_flags set is_on = true where id = 'meme_hub';           -- posts, videos, reactions and comments
-- The finer switches still count after that: the four community categories (is_active) and the countries of the hub (hub_countries).

create table public.feature_flags (
  id text primary key check (id in ('community_sharing', 'meme_hub')),
  is_on boolean not null default false
);
insert into public.feature_flags (id) values ('community_sharing'), ('meme_hub');

alter table public.feature_flags enable row level security;
create policy "anyone reads the flags" on public.feature_flags for select to anon, authenticated using (true);
revoke all on public.feature_flags from public, anon, authenticated;
grant select on public.feature_flags to anon, authenticated;
grant select, update on public.feature_flags to service_role;

-- A flag that isn't there is off.
create function public.feature_on(p_id text) returns boolean
language sql stable set search_path = '' as $$
  select coalesce((select f.is_on from public.feature_flags f where f.id = p_id), false)
$$;
revoke all on function public.feature_on(text) from public;
grant execute on function public.feature_on(text) to anon, authenticated, service_role;

-- Reading, community sharing. The app shows its Community tabs and "Share" only while it can read their categories, so this hides them in every build.
alter policy "Active categories are readable" on public.categories
  using (is_active and (id not like '%\_community' or (select public.feature_on('community_sharing'))));
-- What people sent and the owner approved is an ordinary row of the catalog: until now it stayed in the lists and the search when its category was
-- switched off. The categories' own rule applies inside `exists`, so the flag and is_active both count. The stickers follow their pack.
alter policy "Active sounds are readable" on public.sounds
  using (is_active and (category_id not like '%\_community' or exists (select 1 from public.categories c where c.id = category_id)));
alter policy "Active templates are readable" on public.templates
  using (is_active and (category_id not like '%\_community' or exists (select 1 from public.categories c where c.id = category_id)));
alter policy "Active sticker packs are readable" on public.sticker_packs
  using (is_active and (coalesce(category_id, '') not like '%\_community' or exists (select 1 from public.categories c where c.id = category_id)));

-- Writing, community sharing. On the tables, so it holds for every function that adds a row, now and later. An error, not the answer 'limit'.
create function public.refuse_while_off() returns trigger
language plpgsql set search_path = '' as $$
begin
  if not public.feature_on(tg_argv[0]) then
    raise exception '% is off', tg_argv[0] using errcode = 'insufficient_privilege';
  end if;
  return new;
end $$;
create trigger refuse_while_off before insert on public.sound_submissions for each row execute function public.refuse_while_off('community_sharing');
create trigger refuse_while_off before insert on public.template_submissions for each row execute function public.refuse_while_off('community_sharing');
create trigger refuse_while_off before insert on public.sticker_submissions for each row execute function public.refuse_while_off('community_sharing');

-- Reading, the hub. No country can be read while it is off: the app then has no Memes tab, and the rules of the posts and, through them, of the comments
-- find no open country either.
alter policy "anyone reads the open countries" on public.hub_countries using ((select public.feature_on('meme_hub')));
-- Writing, the hub: posting, reacting and commenting ask this one. Seeing one's own posts, deleting them and reporting still work while it is off.
create or replace function public.hub_is_open(p_country text) returns boolean
language sql stable set search_path = '' as $$
  select public.feature_on('meme_hub') and exists (select 1 from public.hub_countries c where c.country = p_country)
$$;
