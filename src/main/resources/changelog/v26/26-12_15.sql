-- =====================================================================
-- 26.12.15 : accueil grand public et identité Opentheso par défaut
-- =====================================================================
-- Exécuté une seule fois sur toutes les instances, neuves ou mises à jour.
-- Une image déposée par l'instance est conservée, et son bandeau reste affiché.
-- Tout se change ensuite dans Administration de l'instance.
-- =====================================================================

-- Accueil grand public affiché par défaut
INSERT INTO instance_feature (id, public_home_enabled) VALUES (1, TRUE)
ON CONFLICT (id) DO UPDATE SET public_home_enabled = TRUE;

-- Bandeau du haut masqué, sauf si l'instance y a mis sa propre image
UPDATE picker_header SET visible = FALSE WHERE id = 1 AND image IS NULL;

-- Logo Opentheso à la place de celui du ministère, en haut et en bas
UPDATE picker_header SET default_mark = 'opentheso' WHERE id = 1;
UPDATE picker_footer SET default_mark = 'opentheso' WHERE id = 1;

-- Nom et lien du ministère remplacés s'ils accompagnaient ce logo
UPDATE picker_header
SET link_label = 'Opentheso', link_url = 'https://opentheso.hypotheses.org'
WHERE id = 1 AND image IS NULL AND link_url LIKE '%culture.gouv.fr%';

UPDATE picker_footer
SET brand_label = 'Opentheso', brand_url = 'https://opentheso.hypotheses.org'
WHERE id = 1 AND image IS NULL AND brand_url LIKE '%culture.gouv.fr%';
