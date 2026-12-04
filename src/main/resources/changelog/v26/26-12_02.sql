-- =====================================================================
-- 26.12.02 : accueil grand public (réglage de l'instance)
-- =====================================================================
-- public_home_enabled            : les visiteurs arrivent sur l'accueil grand public
--                                  (recherche dans tous les thésaurus publics).
-- public_home_opens_public_fiche : depuis cet accueil, les résultats ouvrent la fiche grand public,
--                                  même si le thésaurus est réglé en vue professionnelle.
-- Désactivé par défaut : l'accueil actuel est conservé à la mise à jour.
-- =====================================================================

ALTER TABLE instance_feature ADD COLUMN IF NOT EXISTS public_home_enabled            BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE instance_feature ADD COLUMN IF NOT EXISTS public_home_opens_public_fiche BOOLEAN NOT NULL DEFAULT TRUE;
