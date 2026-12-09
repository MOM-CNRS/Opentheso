-- The unique key included the full Dublin Core value. A long description
-- exceeds the btree row limit and aborts the thesaurus import.

ALTER TABLE public.thesaurus_dcterms DROP CONSTRAINT IF EXISTS thesaurus_dcterms_uniquekey;
DROP INDEX IF EXISTS public.thesaurus_dcterms_uniquekey;

-- Some databases already hold duplicated rows (same thesaurus, name and value):
-- keep the oldest one, otherwise the unique index cannot be created.
DELETE FROM public.thesaurus_dcterms t
USING public.thesaurus_dcterms d
WHERE t.id_thesaurus = d.id_thesaurus
  AND t.name = d.name
  AND md5(t.value) = md5(d.value)
  AND t.id > d.id;

CREATE UNIQUE INDEX thesaurus_dcterms_uniquekey
    ON public.thesaurus_dcterms (id_thesaurus, name, md5(value));
