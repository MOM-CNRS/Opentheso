-- =====================================================================
-- 26.11.16 : index pour les blocs gps et facets de la fiche concept
-- =====================================================================
-- La fiche cherche les points GPS par (id_theso, id_concept) et les facettes
-- d'un concept par (id_thesaurus, id_concept). Sans index, chaque fiche lisait
-- toute la table gps (≈ 70 000 lignes, 2,5 ms) et toute concept_facet.
--
-- Existant, non remplacé :
--   gps            : gps_pkey (id) ; selon les bases, gps_pkey2 (id_concept, id_theso, …)
--   concept_facet  : concept_facettes_pkey (id_facet, id_thesaurus, id_concept)
--                    et idx_concept_facet_facet_thesaurus (id_facet, id_thesaurus),
--                    tous deux commençant par id_facet : inutilisables pour un concept.
--
-- Aucune donnée n'est modifiée.
-- =====================================================================

CREATE INDEX IF NOT EXISTS gps_theso_concept_idx               ON gps (id_theso, id_concept);
CREATE INDEX IF NOT EXISTS concept_facet_thesaurus_concept_idx ON concept_facet (id_thesaurus, id_concept);

ANALYZE gps;
ANALYZE concept_facet;
