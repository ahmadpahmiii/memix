-- Who sent what (L-76): every post and template has a line, nobody can read it with the app's key, and deleting an account takes away what it sent.
-- Run by run.sh on a throwaway database, never on the live project: it adds rows.
\set ON_ERROR_STOP on
begin;
update public.feature_flags set is_on = true;
update public.categories set is_active = true where id like '%\_community';
insert into public.hub_countries values ('ID') on conflict do nothing;

create function pg_temp.check(what text, got anyelement, wanted anyelement) returns void language plpgsql as $$
begin
  if got is distinct from wanted then raise exception 'FAILED: %: got %, wanted %', what, got, wanted; end if;
  raise notice 'ok: %', what;
end $$;
-- Ana and Budi, by their first letter; Ana has two phones.
create function pg_temp.who(p text) returns uuid language sql as $$ select ('00000000-0000-4000-8000-00000000000' || p)::uuid $$;
create function pg_temp.post(person text, phone text, picture text, email text default null) returns text language sql as $$
  select result from public.add_hub_post(pg_temp.who(person), coalesce(email, person || '@memix.invalid'), repeat(phone, 64), '', 'ID', '1-2-3', 'w', 1080, 1080, null, false, null, false, null, 'id', 2, repeat(picture, 64))
$$;
create function pg_temp.template(person text, picture text) returns text language sql as $$
  select result from public.add_template_submission(pg_temp.who(person), person || '@memix.invalid', 'photo_template', 't', repeat(picture, 64), '{"version":1}', 'id', 1, '')
$$;
create function pg_temp.item(picture text) returns uuid language sql as $$ select item from public.sent_log where content_sha256 = repeat(picture, 64) $$;
create function pg_temp.lines(person text) returns bigint language sql as $$ select count(*) from public.sent_log where account = pg_temp.who(person) $$;
create function pg_temp.throws(what text) returns boolean language plpgsql as $$ begin execute what; return false; exception when others then return true; end $$;

select pg_temp.check('the app''s key and a signed-in person have no right on the log', (select count(*)::int from information_schema.role_table_grants where table_name = 'sent_log' and grantee in ('anon', 'authenticated')), 0);
select pg_temp.check('nor on the functions', (select count(*)::int from pg_proc p where p.pronamespace = 'public'::regnamespace and p.proname in ('account_delete', 'add_hub_post', 'add_template_submission', 'sent_log_flag', 'sent_log_gone', 'sent_log_clean', 'sent_by', 'account_files',
  'hub_person_save', 'hub_person_decide', 'hub_person_checked', 'hub_report_person', 'hub_comment')
  and (has_function_privilege('anon', p.oid, 'execute') or has_function_privilege('authenticated', p.oid, 'execute'))), 0);
-- Everyone who signs in gets the role `authenticated`: it must open nothing the app's key doesn't.
select pg_temp.check('signing in opens no table, column or function', (
  select count(*)::int from (
    select table_name::text, column_name::text, privilege_type::text from information_schema.role_column_grants where table_schema = 'public' and grantee = 'authenticated'
    except select table_name::text, column_name::text, privilege_type::text from information_schema.role_column_grants where table_schema = 'public' and grantee = 'anon') g)
  + (select count(*)::int from pg_proc p where p.pronamespace = 'public'::regnamespace and has_function_privilege('authenticated', p.oid, 'execute') and not has_function_privilege('anon', p.oid, 'execute'))
  + (select count(*)::int from pg_policies where 'authenticated' = any (roles) and not 'anon' = any (roles)), 0);

set local role service_role;
select pg_temp.check('nothing is taken without an account', pg_temp.throws($q$ select public.add_hub_post(null, null, repeat('9', 64), '', 'ID', '1-2-3', 'w', 1080, 1080, null, false, null, false, null, 'id', 2, repeat('9', 64)) $q$)
  and pg_temp.throws($q$ select public.add_template_submission(null, null, 'photo_template', 't', repeat('9', 64), '{"version":1}', 'id', 1, '') $q$), true);
select pg_temp.check('a post and a template are taken from an account', array[pg_temp.post('a', '1', 'a'), pg_temp.post('a', '2', 'b'), pg_temp.post('b', '3', 'c'), pg_temp.template('a', 'd'), pg_temp.template('a', 'e'), pg_temp.template('b', 'f')],
  array['added', 'added', 'added', 'added', 'added', 'added']);
select pg_temp.check('each has a line with its account', array[pg_temp.lines('a'), pg_temp.lines('b')], array[4, 2]::bigint[]);
select pg_temp.check('the same picture again makes no second line', array[pg_temp.post('b', '3', 'a'), pg_temp.lines('b')::text], array['duplicate', '2']);

-- One post is live and reported, one template accepted, one post refused.
select public.hub_decide(pg_temp.item('a'), true, null, 'hub/00000000-0000-4000-8000-000000000005.jpg', null, null) \g /dev/null
select public.hub_report(repeat('8', 64), pg_temp.item('a'), 'hate', '') \g /dev/null
update public.template_submissions set status = 'approved' where id = pg_temp.item('d');
select pg_temp.check('a report marks the line', (select flagged_at is not null from public.sent_log where item = pg_temp.item('a')), true);
select pg_temp.check('an accepted template does not', (select flagged_at is null from public.sent_log where item = pg_temp.item('d')), true);
savepoint before_delete;

-- Deleting one post.
select count(*) from public.hub_delete(repeat('2', 64), pg_temp.item('b')) \g /dev/null
select pg_temp.check('deleting a post takes its line', pg_temp.lines('a'), 3::bigint);
rollback to before_delete;

-- A block follows the account to another phone.
update public.hub_members set banned_until = now() + interval '30 days' where key_sha256 = repeat('1', 64);
select pg_temp.check('a blocked person can''t post from a new phone', pg_temp.post('a', '7', '7'), 'limit');
select pg_temp.check('somebody else can', pg_temp.post('b', '7', '7'), 'added');
select public.account_delete(pg_temp.who('a')) \g /dev/null
select pg_temp.check('nor after deleting the account and making it again', pg_temp.post('c', '6', '6', 'a@memix.invalid'), 'limit');
rollback to before_delete;
-- Ten a day from one account, whatever the phone.
select pg_temp.check('ten posts a day from one account', (select array_agg(pg_temp.post('b', phone, phone) order by phone) from unnest(array['0','1','2','4','5','6','7','8','9']) phone) || pg_temp.post('b', '0', 'e'),
  array['added', 'added', 'added', 'added', 'added', 'added', 'added', 'added', 'added', 'limit']);
rollback to before_delete;

-- Usernames and photos (L-77). Ana chose hers before the posts above count, so she posts and comments once more here.
create function pg_temp.save(person text, username text, photo text default null, remove boolean default false) returns text language sql as $$
  select result || coalesce(' ' || right(old_waiting::text, 1), '') || coalesce(' ' || right(old_live, 5), '') from public.hub_person_save(pg_temp.who(person), username, pg_temp.who(photo), remove) $$;
create function pg_temp.person(p text) returns public.hub_people language sql as $$ select * from public.hub_people where account = pg_temp.who(p) $$;
-- What anybody reads with the app's key.
create function pg_temp.seen() returns text language plpgsql as $$
declare said text;
begin
  set local role anon;
  select coalesce(string_agg(username || coalesce(' ' || right(photo_path, 5), ''), ', ' order by username), 'nobody') into said from (select username, photo_path from public.hub_people) p;
  set local role service_role;
  return said;
end $$;
create function pg_temp.say(phone text, ready int, person text default null) returns text language sql as $$
  select result from public.hub_comment(repeat(phone, 64), pg_temp.item('a'), '1-2-3', ready, null, 'id', 'ID', '', pg_temp.who(person)) $$;
savepoint people;
select pg_temp.check('a username and a photo are saved and wait', array[pg_temp.save('a', 'ana_memes', '1'), pg_temp.seen()], array['ok', 'nobody']);
select pg_temp.check('nobody else can have it, not even while it waits', pg_temp.save('b', 'ana_memes'), 'taken');
select pg_temp.check('a new photo gives back the one that waited', pg_temp.save('a', 'ana_memes', '2'), 'ok 1');
select pg_temp.check('a yes to something that was changed meanwhile does nothing', public.hub_person_decide((pg_temp.person('a')).id, true, 'ana_memes', pg_temp.who('1'), 'hub/00000000-0000-4000-8000-000000000006.jpg'), 'gone');
select pg_temp.check('a yes to what is there counts', public.hub_person_decide((pg_temp.person('a')).id, true, 'ana_memes', pg_temp.who('2'), 'hub/00000000-0000-4000-8000-000000000006.jpg'), 'ok');
select pg_temp.check('somebody who shows nothing in the hub can''t be found', pg_temp.seen(), 'nobody');
select pg_temp.check('comments with and without an account', array[pg_temp.say('1', 3, 'a'), pg_temp.say('5', 4)], array['ok', 'ok']);
select pg_temp.check('now everyone sees the username and the photo', pg_temp.seen(), 'ana_memes 6.jpg');
select pg_temp.check('only the comment of the signed-in person has it', (select array_agg(profile is not null order by ready) from public.hub_comments), array[true, false]);
select pg_temp.check('a new post is taken', pg_temp.post('a', '1', '0'), 'added');
select pg_temp.check('and has it too', (select profile from public.hub_posts where id = pg_temp.item('0')), (pg_temp.person('a')).id);
select pg_temp.check('the account behind it stays hidden', pg_temp.throws('set local role anon; select account from public.hub_people'), true);
set local role service_role;
select pg_temp.check('a new username waits while the old one shows', array[pg_temp.save('a', 'ana_lucu'), pg_temp.seen()], array['ok', 'ana_memes 6.jpg']);
select pg_temp.check('a no leaves the old one and is told', array[public.hub_person_decide((pg_temp.person('a')).id, false, 'ana_lucu', null, null), pg_temp.seen(), (pg_temp.person('a')).refused::text], array['ok', 'ana_memes 6.jpg', 'true']);
savepoint before_half;
select pg_temp.check('a yes to the username and a no to the photo', array[pg_temp.save('a', 'ana_baru', '4'), public.hub_person_decide((pg_temp.person('a')).id, true, 'ana_baru', pg_temp.who('4'), null), pg_temp.seen(), (pg_temp.person('a')).refused::text],
  array['ok', 'ok', 'ana_baru 6.jpg', 'true']);
rollback to before_half;
set local role service_role;
select pg_temp.check('taking the photo away works at once', array[pg_temp.save('a', 'ana_memes', null, true), pg_temp.seen()], array['ok 6.jpg', 'ana_memes']);
select pg_temp.check('two reports, or one person''s third, change nothing', (select array_agg(public.hub_report_person(repeat(r, 64), (pg_temp.person('a')).id, '')) from unnest(array['1', '2', '2']) r) || pg_temp.seen(), array['ok', 'ok', 'ok', 'ana_memes']);
select pg_temp.check('three people hide it', array[public.hub_report_person(repeat('3', 64), (pg_temp.person('a')).id, ''), pg_temp.seen()], array['ok', 'nobody']);
select public.hub_person_checked((pg_temp.person('a')).id, true) \g /dev/null
select pg_temp.check('the owner''s yes brings it back', pg_temp.seen(), 'ana_memes');
select array_agg(public.hub_report_person(repeat(r, 64), (pg_temp.person('a')).id, '')) from unnest(array['4', '5', '6']) r \g /dev/null
select pg_temp.check('and reports don''t hide it again', pg_temp.seen(), 'ana_memes');
savepoint before_new;
select pg_temp.check('after a new username is accepted, reports count from nothing', array[pg_temp.save('a', 'ana_baru'), public.hub_person_decide((pg_temp.person('a')).id, true, 'ana_baru', null, null),
  public.hub_report_person(repeat('4', 64), (pg_temp.person('a')).id, ''), public.hub_report_person(repeat('5', 64), (pg_temp.person('a')).id, ''), pg_temp.seen()], array['ok', 'ok', 'ok', 'ok', 'ana_baru']);
select count(*) from public.hub_delete(repeat('4', 64), null) \g /dev/null
select pg_temp.check('who deletes everything isn''t tied to their report any more, and it still counts', array[(select count(*) from public.hub_person_reports where reporter = repeat('4', 64)), (select count(*) from public.hub_person_reports)], array[0, 2]::bigint[]);
select pg_temp.check('and three hide the new one', array[public.hub_report_person(repeat('6', 64), (pg_temp.person('a')).id, ''), pg_temp.seen()], array['ok', 'nobody']);
rollback to before_new;
set local role service_role;
savepoint before_no;
select public.hub_person_checked((pg_temp.person('a')).id, false) \g /dev/null
select pg_temp.check('the owner''s no takes it away', array[pg_temp.seen(), ((pg_temp.person('a')).username is null)::text], array['nobody', 'true']);
rollback to before_no;
select pg_temp.check('five changes a day', array[pg_temp.save('a', 'ana_lima', '3'), pg_temp.save('a', 'ana_enam')], array['ok', 'limit']);
select pg_temp.check('the files of an account hold its waiting photo', public.account_files(pg_temp.who('a')) -> 'photos', jsonb_build_array(pg_temp.who('3')));
select public.account_delete(pg_temp.who('a')) \g /dev/null
select pg_temp.check('deleting the account takes the username and its comments, not those of others', array[(select count(*) from public.hub_people), (select count(*) from public.hub_comments)], array[0, 0]::bigint[]);
rollback to people;
set local role service_role;
select pg_temp.check('a person whose account is deleted leaves other people''s memes and their numbers right', array[pg_temp.save('b', 'budi_receh'), pg_temp.say('5', 4, 'b'), pg_temp.say('6', 4)], array['ok', 'ok', 'ok']);
select public.account_delete(pg_temp.who('b')) \g /dev/null
select pg_temp.check('the meme under it counts one comment less', (select comments from public.hub_posts where id = pg_temp.item('a')), 1);
rollback to before_delete;

select pg_temp.check('an address finds its lines', (select count(*) from public.sent_by('a@memix.invalid')), 4::bigint);
create temp table given as select public.account_files(pg_temp.who('a')) as files, pg_temp.item('b') as waiting_post, pg_temp.item('e') as waiting_template;
select pg_temp.check('the files of an account', (select files from given), (select jsonb_build_object('live', jsonb_build_array('hub/00000000-0000-4000-8000-000000000005.jpg'), 'photos', '[]'::jsonb,
  'posts', jsonb_build_array(waiting_post), 'templates', jsonb_build_array(waiting_template)) from given));
select pg_temp.check('asking for them deletes nothing', array[pg_temp.lines('a'), (select count(*) from public.hub_posts)], array[4, 3]::bigint[]);
select pg_temp.check('somebody without a post has none', public.account_files(pg_temp.who('9')), '{"live": [], "photos": [], "posts": [], "templates": []}'::jsonb);
select public.account_delete(pg_temp.who('a')) \g /dev/null
select pg_temp.check('its posts and waiting templates are gone, the accepted one stays', array[(select count(*) from public.hub_posts), (select count(*) from public.template_submissions)], array[1, 2]::bigint[]);
select pg_temp.check('only the line of the reported post is left', (select array_agg(content_sha256) from public.sent_log where account = pg_temp.who('a') and gone_at is not null), array[repeat('a', 64)]);
select pg_temp.check('and no other line of that account', pg_temp.lines('a'), 1::bigint);
select pg_temp.check('nobody else lost anything', pg_temp.lines('b'), 2::bigint);
reset role;
update public.sent_log set gone_at = now() - interval '89 days' where gone_at is not null;
select public.sent_log_clean() \g /dev/null
select pg_temp.check('after 89 days it is still there', pg_temp.lines('a'), 1::bigint);
update public.sent_log set gone_at = now() - interval '91 days' where gone_at is not null;
select public.sent_log_clean() \g /dev/null
select pg_temp.check('after 90 days it goes too', array[pg_temp.lines('a'), pg_temp.lines('b')], array[0, 2]::bigint[]);
rollback;
