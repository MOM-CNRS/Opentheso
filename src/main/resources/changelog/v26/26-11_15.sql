-- =====================================================================
-- 26.11.15 : index composites sur note
-- =====================================================================
-- La fiche concept cherche les notes par (id_thesaurus, id_concept),
-- (id_thesaurus, identifier) et (id_thesaurus, id_term). Les index existants
-- ne portent que sur une colonne ; ceux-ci résolvent chaque filtre en un seul
-- parcours d'index.
--
-- Uniquement des colonnes d'identifiant : le texte des notes (lexicalvalue)
-- n'entre pas dans ces index, sa taille n'est donc pas limitée.
--
-- concept_replacedby est déjà couvert : clé primaire (id_concept1, id_concept2,
-- id_thesaurus) et concept_replacedby_id_concept2_idx (26-06_06.sql).
--
-- Aucune donnée n'est modifiée. Pour convertir d'éventuelles références en
-- forme URI sur une autre installation : install/maj_identifiants_uri.sql
-- (manuel, après install/diagnostic_identifiants_uri.sql).
-- =====================================================================

CREATE INDEX IF NOT EXISTS note_thesaurus_concept_idx    ON note (id_thesaurus, id_concept);
CREATE INDEX IF NOT EXISTS note_thesaurus_term_idx       ON note (id_thesaurus, id_term);
CREATE INDEX IF NOT EXISTS note_thesaurus_identifier_idx ON note (id_thesaurus, identifier);

ANALYZE note;
