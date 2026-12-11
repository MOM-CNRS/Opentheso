-- =====================================================================
-- 26.12.16 : le même texte Dublin Core est accepté dans plusieurs langues
-- =====================================================================
-- « Architecture » s'écrit de la même façon en français et en allemand : la clé
-- unique (thésaurus, nom, valeur) refusait la deuxième langue. La langue y est ajoutée.
-- La nouvelle clé est plus souple que l'ancienne : aucune ligne n'est à supprimer.
-- =====================================================================

ALTER TABLE public.thesaurus_dcterms DROP CONSTRAINT IF EXISTS thesaurus_dcterms_uniquekey;
DROP INDEX IF EXISTS public.thesaurus_dcterms_uniquekey;

CREATE UNIQUE INDEX thesaurus_dcterms_uniquekey
    ON public.thesaurus_dcterms (id_thesaurus, name, md5(value), COALESCE(language, ''));
