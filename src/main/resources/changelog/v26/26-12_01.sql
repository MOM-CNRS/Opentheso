-- =====================================================================
-- 26.12.01 : fiche concept affichée aux visiteurs (public / pro)
-- =====================================================================
-- public_view_mode  : 'pro' (fiche complète, comportement historique) ou
--                     'public' (fiche grand public).
-- allow_view_switch : les visiteurs peuvent passer d'une vue à l'autre.
-- Les thésaurus existants gardent la fiche pro : rien ne change à la mise à jour.
-- =====================================================================

ALTER TABLE preferences ADD COLUMN IF NOT EXISTS public_view_mode  VARCHAR(16) DEFAULT 'pro';
ALTER TABLE preferences ADD COLUMN IF NOT EXISTS allow_view_switch BOOLEAN     DEFAULT TRUE;

UPDATE preferences SET public_view_mode  = 'pro' WHERE public_view_mode  IS NULL;
UPDATE preferences SET allow_view_switch = TRUE  WHERE allow_view_switch IS NULL;
