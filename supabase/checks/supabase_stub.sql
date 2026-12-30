-- What a Supabase project has and an empty Postgres doesn't, as far as the migrations need it: the API roles, the extensions schema, the storage tables.
do $$ declare r text; begin
  foreach r in array array['anon', 'authenticated', 'service_role'] loop
    if not exists (select 1 from pg_roles where rolname = r) then execute format('create role %I nologin', r); end if;
  end loop;
  alter role service_role bypassrls;
end $$;
create schema extensions;
create schema storage;
create table storage.buckets (id text primary key, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
create table storage.objects (id uuid primary key default gen_random_uuid(), bucket_id text, name text);
grant usage on schema public, extensions to anon, authenticated, service_role;
-- As on the live project, where the API roles got every privilege on a new table: only row level security, or a revoke in the migration, holds them back.
alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
