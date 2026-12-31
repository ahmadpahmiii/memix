-- Nothing goes live without a license and an approval, a collection holds what is tagged with it, and the app's key can only read.
-- Run by run.sh on a throwaway database, never on the live project: it adds rows.
\set ON_ERROR_STOP on
begin;

create function pg_temp.check(what text, got anyelement, wanted anyelement) returns void language plpgsql as $$
begin
  if got is distinct from wanted then raise exception 'FAILED: %: got %, wanted %', what, got, wanted; end if;
  raise notice 'ok: %', what;
end $$;
-- 'done', or what the database said it needs.
create function pg_temp.try(statement text) returns text language plpgsql as $$
begin
  execute statement;
  return 'done';
exception when others then return regexp_replace(sqlerrm, '^Not published: .* needs ', '');
end $$;
create function pg_temp.publish(change text) returns text language sql as $$
  select pg_temp.try('update public.sounds set ' || change || ', is_active = true where id = ''00000000-0000-4000-8000-00000000000a''')
$$;

select pg_temp.check('the starter sounds stay live, with an approval', (select count(*)::int from public.sounds where is_active and approved_by = 'owner' and approved_at is not null), 10);

insert into public.sounds (id, title, category_id, regions, tags, file_path, duration_ms, source_url, license_type, license_proof)
  values ('00000000-0000-4000-8000-00000000000a', '{"en":"Zebra check"}', 'sound_fails', '{ID}', '{sound_pick_check}', 'sounds/check.m4a', 900, 'todo', 'own', ' ');
select pg_temp.check('a new sound is off', (select is_active from public.sounds where id = '00000000-0000-4000-8000-00000000000a'), false);
select pg_temp.check('no source, proof, approval or Indonesian title: not published', pg_temp.publish('tags = tags'),
  'source_url, license_proof, approved_by and approved_at, the Indonesian title');
update public.sounds set license_type = 'own', source_url = 'own:recorded for Memix', license_proof = 'content/check.md', title = '{"en":"Zebra check","id":"Cek zebra"}'
  where id = '00000000-0000-4000-8000-00000000000a';
select pg_temp.check('a license alone is not enough', pg_temp.publish('tags = tags'), 'approved_by and approved_at');
update public.sounds set approved_by = 'owner', approved_at = now() where id = '00000000-0000-4000-8000-00000000000a';
select pg_temp.check('CC-BY needs a credit that says something', pg_temp.publish('license_type = ''CC-BY'', credit = '' '''), 'credit');
select pg_temp.check('YouTube is refused: ' || address, pg_temp.publish(format('source_url = %L', address)), 'a source that is not YouTube')
  from unnest(array['https://www.youtube.com/watch?v=x', 'youtu.be/x', ' https://youtube.com:443/x', 'https://m.youtube.com', 'https://example.com/?u=https://youtu.be/x']) address;
select pg_temp.check('a proof of only signs or invisible spaces is refused', pg_temp.publish('license_proof = U&''\00a0-\2003'''), 'license_proof');
select pg_temp.check('a template category is refused', pg_temp.publish('category_id = ''template_photo_community'''), 'a sound category');
insert into public.categories (id, kind, name) values ('sound_pick_check', 'sound', '{"en":"Check"}');
select pg_temp.check('a collection is not a category of its own', pg_temp.publish('category_id = ''sound_pick_check'''), 'a sound category');
select pg_temp.check('complete: published', pg_temp.publish('tags = tags'), 'done');
select pg_temp.check('a live sound can''t lose its proof', pg_temp.try('update public.sounds set license_proof = ''none'' where id = ''00000000-0000-4000-8000-00000000000a'''), 'license_proof');
select pg_temp.check('a live sound can''t lose its approval', pg_temp.try('update public.sounds set approved_by = null where id = ''00000000-0000-4000-8000-00000000000a'''), 'approved_by and approved_at');

select pg_temp.check('a trending row needs its evidence',
  pg_temp.try('insert into public.trending (month, region, kind, item_id, rank, evidence) values (''2027-01-01'', ''ID'', ''sound'', ''00000000-0000-4000-8000-00000000000a'', 1, '' '')'),
  'new row for relation "trending" violates check constraint "trending_evidence_check"');

set local role anon;
select pg_temp.check('the app finds it by its Indonesian title', (select count(*)::int from public.search_sounds('cek zebra', 'ID')), 1);
select pg_temp.check('it stays out of other countries', (select count(*)::int from public.search_sounds('cek zebra', 'BR')), 0);
select pg_temp.check('the collection holds it', (select count(*)::int from public.sounds where tags @> '{sound_pick_check}'), 1);
select pg_temp.check('the app''s key can''t change a sound', pg_temp.try('update public.sounds set is_active = false'), 'permission denied for table sounds');
select pg_temp.check('or add one', pg_temp.try('insert into public.categories (id, kind, name) values (''x'', ''sound'', ''{"en":"x"}'')'), 'permission denied for table categories');
reset role;

update public.sounds set is_active = false, license_proof = 'none' where id = '00000000-0000-4000-8000-00000000000a';
select pg_temp.check('a takedown always works', (select is_active from public.sounds where id = '00000000-0000-4000-8000-00000000000a'), false);
rollback;
