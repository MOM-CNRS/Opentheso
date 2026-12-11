-- =====================================================================
-- 26.12.13 : logo d'origine des bandeaux haut et bas
-- =====================================================================
-- Image affichée tant qu'aucune image n'a été déposée : 'ministere' ou
-- 'opentheso' (classe Java InstanceMark). La 26.12.15 passe à 'opentheso'.
-- =====================================================================

ALTER TABLE picker_header ADD COLUMN IF NOT EXISTS default_mark varchar(20) NOT NULL DEFAULT 'ministere';
ALTER TABLE picker_footer ADD COLUMN IF NOT EXISTS default_mark varchar(20) NOT NULL DEFAULT 'ministere';
