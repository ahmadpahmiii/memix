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
select pg_temp.check('nor on the functions', (select count(*)::int from pg_proc p where p.pronamespace = 'public'::regnamespace and p.proname in ('account_delete', 'add_hub_post', 'add_template_submission', 'sent_log_flag', 'sent_log_gone', 'sent_log_clean', 'sent_by', 'account_files')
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

select pg_temp.check('an address finds its lines', (select count(*) from public.sent_by('a@memix.invalid')), 4::bigint);
create temp table given as select public.account_files(pg_temp.who('a')) as files, pg_temp.item('b') as waiting_post, pg_temp.item('e') as waiting_template;
select pg_temp.check('the files of an account', (select files from given), (select jsonb_build_object('live', jsonb_build_array('hub/00000000-0000-4000-8000-000000000005.jpg'),
  'posts', jsonb_build_array(waiting_post), 'templates', jsonb_build_array(waiting_template)) from given));
select pg_temp.check('asking for them deletes nothing', array[pg_temp.lines('a'), (select count(*) from public.hub_posts)], array[4, 3]::bigint[]);
select pg_temp.check('somebody without a post has none', public.account_files(pg_temp.who('9')), '{"live": [], "posts": [], "templates": []}'::jsonb);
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
