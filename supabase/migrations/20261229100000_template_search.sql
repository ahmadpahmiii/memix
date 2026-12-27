-- L-28: the search of the Templates tab, for templates of the catalog (the app looks through its own ones itself). Works like search_sounds: words like
-- the names in the five languages and the tags, small typing mistakes included.
--
-- Without this function the app's search shows its own and the saved templates.

-- Loads pg_trgm in this session: until then Postgres doesn't know the setting below and lets only a superuser name it ("permission denied to set
-- parameter"). In 20261111100000_search_sounds_values_only.sql the new index does this.
select extensions.word_similarity('a', 'a');

-- shortcut: no index, a few hundred templates are read in a few ms; add a gin index as sounds_search_trgm has when there are thousands.
create function public.search_templates(q text, region text default 'global', lim int default 30)
returns setof public.templates
language sql stable security invoker
set search_path = ''
set pg_trgm.word_similarity_threshold = '0.4' as $$
  select t.*
  from public.templates t
  where t.is_active
    and t.regions && array[region, 'global']
    -- Nobody types more; without a limit one very long text keeps the database busy for seconds.
    and left(q, 100) operator(extensions.<%) public.sound_search_text(t.title, t.tags)
  order by extensions.word_similarity(left(q, 100), public.sound_search_text(t.title, t.tags)) desc, t.created_at desc, t.id
  limit least(greatest(lim, 1), 100);
$$;

grant execute on function public.search_templates(text, text, integer) to anon, authenticated;
