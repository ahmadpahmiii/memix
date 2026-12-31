-- With a flag off, nobody outside can read or add anything of community sharing or the hub, even with every finer switch on and approved rows there.
-- Run by run.sh on a throwaway database, never on the live project: it adds rows.
\set ON_ERROR_STOP on
begin;

-- Everything open and filled, but for the flags.
update public.categories set is_active = true where id like '%\_community';
insert into public.hub_countries values ('ID') on conflict do nothing;
insert into public.sounds (id, title, category_id, file_path, duration_ms, source_url, license_type, license_proof, approved_by, approved_at, is_active)
  values ('00000000-0000-4000-8000-000000000001', '{"en":"Zebra check"}', 'sound_community', 'sounds/check.m4a', 900, 'https://memix.invalid', 'own', 'check.md', 'check', now(), true);
insert into public.templates (id, kind, title, category_id, poster_path, asset_paths, preset, source_url, license_type, license_proof, approved_by, approved_at, is_active)
  values ('00000000-0000-4000-8000-000000000002', 'photo_template', '{"en":"Zebra check"}', 'template_photo_community', 'templates/check.webp', '{}', '{"version":1}', 'https://memix.invalid', 'own', 'check.md', 'check', now(), true);
insert into public.sticker_packs (id, title, category_id, cover_path, source_url, license_type, license_proof, approved_by, approved_at, is_active)
  values ('00000000-0000-4000-8000-000000000003', '{"en":"Zebra check"}', 'sticker_community', 'stickers/check.webp', 'https://memix.invalid', 'own', 'check.md', 'check', now(), true);
insert into public.stickers (pack_id, file_path) values ('00000000-0000-4000-8000-000000000003', 'stickers/check.webp');
insert into public.hub_members (id, key_sha256, sender) values ('00000000-0000-4000-8000-000000000004', repeat('a', 64), '');
insert into public.hub_posts (id, author, name, words, width, height, picture_path, allow_versions, language, content_sha256, terms_version, sender, status, approved_at)
  values ('00000000-0000-4000-8000-000000000005', '00000000-0000-4000-8000-000000000004', '1-2-3', 'check', 1080, 1080, 'hub/00000000-0000-4000-8000-000000000005.jpg', true, 'id', repeat('b', 64), 2, '', 'live', now());
insert into public.hub_comments (post, author, name, ready, language, sender, status)
  values ('00000000-0000-4000-8000-000000000005', '00000000-0000-4000-8000-000000000004', '1-2-3', 1, 'id', '', 'live');

-- What the app's key sees of all that: one number per way to it.
create function pg_temp.seen() returns int[] language sql as $$
  select array[
    (select count(*) from public.categories where id like '%\_community'),
    (select count(*) from public.sounds where category_id = 'sound_community'),
    (select count(*) from public.search_sounds('zebra')),
    (select count(*) from public.templates where category_id like '%\_community'),
    (select count(*) from public.search_templates('zebra')),
    (select count(*) from public.sticker_packs where category_id = 'sticker_community'),
    (select count(*) from public.stickers),
    (select count(*) from public.community_stickers('zebra')),
    (select count(*) from public.hub_countries),
    (select count(id) from public.hub_posts),
    (select count(id) from public.hub_comments)]::int[]
$$;
-- What the Edge Functions get back when they add something: the answer, or 'refused' when the database throws.
create function pg_temp.sent(what text) returns text language plpgsql as $$
declare said text;
begin
  case what
    when 'sound' then select result into said from public.add_sound_submission('t', md5(random()::text) || md5(random()::text), 'id', 1, 's');
    when 'template' then select result into said from public.add_template_submission(gen_random_uuid(), 'a@memix.invalid', 'photo_template', 't', md5(random()::text) || md5(random()::text), '{"version":1}', 'id', 1, 's');
    when 'sticker' then select result into said from public.add_sticker_submission('t', 'png', md5(random()::text) || md5(random()::text), 'id', 1, 's');
    when 'post' then select result into said from public.add_hub_post(gen_random_uuid(), 'a@memix.invalid', repeat('c', 64), 's', 'ID', '1-2-3', 'w', 1080, 1080, null, false, null, false, null, 'id', 2, md5(random()::text) || md5(random()::text));
    when 'react' then said := public.hub_react(repeat('c', 64), '00000000-0000-4000-8000-000000000005', 'laugh', 'ID', 's');
    when 'comment' then select result into said from public.hub_comment(repeat('c', 64), '00000000-0000-4000-8000-000000000005', '1-2-3', 2, null, 'id', 'ID', 's');
  end case;
  return said;
exception when insufficient_privilege then return 'refused';
end $$;
create function pg_temp.sent_all() returns text[] language sql as $$
  select array_agg(pg_temp.sent(w) order by n) from unnest(array['sound', 'template', 'sticker', 'post', 'react', 'comment']) with ordinality as t(w, n)
$$;
create function pg_temp.check(what text, got anyelement, wanted anyelement) returns void language plpgsql as $$
begin
  if got is distinct from wanted then raise exception 'FAILED: %: got %, wanted %', what, got, wanted; end if;
  raise notice 'ok: %', what;
end $$;
create temp table own_catalog as select count(*)::int as sounds from public.sounds where is_active and category_id not like '%\_community';
grant select on own_catalog to anon;

set local role anon;
select pg_temp.check('flags off: the app sees nothing of community or hub', pg_temp.seen(), array_fill(0, array[11]));
select pg_temp.check('flags off: Memix''s own sounds are all there', (select count(*)::int from public.sounds), (select sounds from own_catalog));
select pg_temp.check('the app can''t turn a flag on', (select count(*)::int from information_schema.role_table_grants where table_name = 'feature_flags' and grantee in ('anon', 'authenticated') and privilege_type <> 'SELECT'), 0);
reset role;
set local role service_role;
select pg_temp.check('flags off: nothing is taken', pg_temp.sent_all(), array['refused', 'refused', 'refused', 'limit', 'gone', 'gone']);
select pg_temp.check('flags off: no row was added', (select count(*) from public.sound_submissions) + (select count(*) from public.template_submissions) + (select count(*) from public.sticker_submissions)
  + (select count(*) from public.hub_posts) + (select count(*) from public.hub_comments) + (select count(*) from public.hub_laughs), 2::bigint);
select pg_temp.check('flags off: a person can still see their own posts', (select count(*)::int from public.hub_mine(repeat('a', 64))), 1);
savepoint own_post;
select count(*) from public.hub_delete(repeat('a', 64), '00000000-0000-4000-8000-000000000005') \g /dev/null
select pg_temp.check('flags off: and delete them', (select count(*)::int from public.hub_posts), 0);
rollback to own_post;

update public.feature_flags set is_on = true where id = 'community_sharing';
select pg_temp.check('sharing on: only sharing is taken', pg_temp.sent_all(), array['added', 'added', 'added', 'limit', 'gone', 'gone']);
reset role;
set local role anon;
select pg_temp.check('sharing on: only sharing is seen', pg_temp.seen(), array[4, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0]);
reset role;
update public.categories set is_active = false where id = 'sound_community';
set local role anon;
select pg_temp.check('sharing on, sounds switched off: community sounds are gone, the rest stays', pg_temp.seen(), array[3, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0]);
reset role;
update public.categories set is_active = true where id = 'sound_community';

set local role service_role;
update public.feature_flags set is_on = (id = 'meme_hub');
select pg_temp.check('hub on: only the hub takes something', pg_temp.sent_all(), array['refused', 'refused', 'refused', 'added', 'ok', 'ok']);
reset role;
set local role anon;
select pg_temp.check('hub on: only the hub is seen', pg_temp.seen(), array[0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2]);
reset role;
delete from public.feature_flags;
set local role anon;
select pg_temp.check('a flag that isn''t there is off', pg_temp.seen(), array_fill(0, array[11]));
rollback;
