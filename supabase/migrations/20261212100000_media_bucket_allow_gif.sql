-- P4-15a: the `media` bucket must accept GIF files, because a catalog sticker pack can hold animated GIFs (spec P4-12).
-- 20261110100000_media_bucket.sql listed no image/gif, so Storage would refuse the upload with a 415. Forward only; nothing
-- else about the bucket changes (public read, no write policy for anon, 10 MB per file). Applying it is an owner step.
update storage.buckets
set allowed_mime_types = array(
  select distinct t from unnest(allowed_mime_types || array['image/gif']) as t order by t)
where id = 'media';
