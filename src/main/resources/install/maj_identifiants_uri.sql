-- =====================================================================
-- OPTIONNEL, MANUEL : références URI / ARK -> identifiants locaux
-- (concept_replacedby et note)
-- =====================================================================
-- N'est PAS exécuté par Liquibase. À n'utiliser que sur une installation où
-- install/diagnostic_identifiants_uri.sql montre des valeurs « concept » ou
-- « ark_concept » (notes) ou « resolvables » (concept_replacedby).
-- Sur la base de référence, le diagnostic n'en trouve aucune : inutile.
--
-- Contexte : d'anciens imports ont stocké des URI, des ARK ou des « ?idc=… »
-- à la place de l'identifiant local. Les lectures les retrouvaient avec des
-- LIKE '%/' || id ; une fois ces LIKE retirés du code, ces références ne
-- s'afficheraient plus. Ce script les convertit avant.
--
-- Ce qu'il modifie : seulement des valeurs de RÉFÉRENCE dans note et
-- concept_replacedby, et seulement quand la correspondance est unique.
-- Il ne modifie jamais un identifiant de concept, ni une valeur qui est déjà
-- un identifiant existant (IDs alphanumériques contenant '/', ex. doi:…).
-- Les valeurs ambiguës ou sans correspondance restent telles quelles.
-- Idempotent ; tout ou rien (transaction).
--
-- Utilisation : psql -d <base> -f maj_identifiants_uri.sql
-- =====================================================================

BEGIN;


-- ---------------------------------------------------------------------
-- 1. concept_replacedby
-- ---------------------------------------------------------------------

-- Valeurs qui ne sont pas un id_concept du thésaurus, résolues vers un seul concept.
CREATE TEMP TABLE tmp_replacedby_map AS
WITH vals AS (
    SELECT DISTINCT x.th, x.v
    FROM (
        SELECT id_thesaurus AS th, id_concept1 AS v FROM concept_replacedby
        UNION
        SELECT id_thesaurus, id_concept2 FROM concept_replacedby
    ) x
    WHERE NOT EXISTS (SELECT 1 FROM concept c
                      WHERE c.id_thesaurus = x.th AND c.id_concept = x.v)
)
SELECT vals.th, vals.v, min(c.id_concept) AS id_local
FROM vals
JOIN concept c
    ON c.id_thesaurus = vals.th
   AND (
        c.id_concept = substring(vals.v FROM 'idc=([^&]+)')
     OR (vals.v LIKE '%/%' AND c.id_concept = regexp_replace(vals.v, '^.*/', ''))
     OR (c.id_ark IS NOT NULL AND btrim(c.id_ark) <> '' AND (
            c.id_ark = vals.v
         OR c.id_ark = regexp_replace(vals.v, '^.*ark:/', '')
         OR c.id_ark = 'ark:/' || vals.v
         OR c.id_ark LIKE '%/' || vals.v
         OR vals.v LIKE '%/' || c.id_ark))
   )
GROUP BY vals.th, vals.v
HAVING count(DISTINCT c.id_concept) = 1;

-- Nouvelles paires pour chaque ligne touchée (un côté ou les deux).
CREATE TEMP TABLE tmp_replacedby_new AS
SELECT cr.id_concept1 AS old1,
       cr.id_concept2 AS old2,
       cr.id_thesaurus,
       COALESCE(m1.id_local, cr.id_concept1) AS new1,
       COALESCE(m2.id_local, cr.id_concept2) AS new2,
       cr.modified,
       cr.id_user
FROM concept_replacedby cr
LEFT JOIN tmp_replacedby_map m1 ON m1.th = cr.id_thesaurus AND m1.v = cr.id_concept1
LEFT JOIN tmp_replacedby_map m2 ON m2.th = cr.id_thesaurus AND m2.v = cr.id_concept2
WHERE m1.v IS NOT NULL OR m2.v IS NOT NULL;

-- Supprimer puis réinsérer : la clé primaire (id_concept1, id_concept2, id_thesaurus)
-- peut déjà contenir la paire locale ; ON CONFLICT garde alors la ligne existante.
DELETE FROM concept_replacedby cr
USING tmp_replacedby_new n
WHERE cr.id_thesaurus = n.id_thesaurus
  AND cr.id_concept1 = n.old1
  AND cr.id_concept2 = n.old2;

INSERT INTO concept_replacedby (id_concept1, id_concept2, id_thesaurus, modified, id_user)
SELECT DISTINCT ON (new1, new2, id_thesaurus) new1, new2, id_thesaurus, modified, id_user
FROM tmp_replacedby_new
WHERE new1 <> new2
ORDER BY new1, new2, id_thesaurus, modified DESC
ON CONFLICT DO NOTHING;

DROP TABLE tmp_replacedby_new;
DROP TABLE tmp_replacedby_map;


-- ---------------------------------------------------------------------
-- 2. note : identifier / id_concept / id_term en forme URI
-- ---------------------------------------------------------------------
-- Identifiant extrait : idc=…, idf=… ou fin d'URI après le dernier '/'. Ce sont
-- exactement les formes que la fiche concept retrouve aujourd'hui avec ses LIKE.
-- Il est retenu s'il désigne un concept du thésaurus ; sinon la valeur est
-- cherchée comme ARK d'un seul concept.
-- Les notes de facette ou de collection en forme URI ne sont PAS converties :
-- identifier = '12' ferait apparaître la note de la collection 12 sur la fiche
-- du concept 12 quand les deux IDs coïncident.
-- Chaque colonne garde son rôle : seule sa valeur change.

CREATE TEMP TABLE tmp_note_map AS
WITH nt AS (
    SELECT n.id, n.id_thesaurus AS th, x.col, x.v,
           COALESCE(substring(x.v FROM 'idc=([^&]+)'),
                    substring(x.v FROM 'idf=([^&]+)'),
                    regexp_replace(x.v, '^.*/', '')) AS cand
    FROM note n
    CROSS JOIN LATERAL (VALUES ('identifier', n.identifier),
                               ('id_concept', n.id_concept),
                               ('id_term', n.id_term)) AS x(col, v)
    WHERE (x.v LIKE '%/%' OR x.v LIKE '%idc=%' OR x.v LIKE '%idf=%')
      -- Garde-fou : une valeur qui est DÉJÀ un identifiant existant n'est jamais
      -- réécrite. Les IDs alphanumériques peuvent contenir '/' (ex. th184 :
      -- « doi:10.34817/sv-hyytz8nn » est l'id_concept lui-même).
      AND NOT EXISTS (SELECT 1 FROM concept c
                      WHERE c.id_thesaurus = n.id_thesaurus AND c.id_concept = x.v)
      AND NOT EXISTS (SELECT 1 FROM thesaurus_array ta
                      WHERE ta.id_thesaurus = n.id_thesaurus AND ta.id_facet = x.v)
      AND NOT EXISTS (SELECT 1 FROM concept_group g
                      WHERE g.idthesaurus = n.id_thesaurus AND g.idgroup = x.v)
      AND NOT EXISTS (SELECT 1 FROM term t
                      WHERE t.id_thesaurus = n.id_thesaurus AND t.id_term = x.v)
)
SELECT nt.id, nt.col,
       CASE
           WHEN EXISTS (SELECT 1 FROM concept c
                        WHERE c.id_thesaurus = nt.th AND c.id_concept = nt.cand) THEN nt.cand
           ELSE (SELECT min(c.id_concept) FROM concept c
                 WHERE c.id_thesaurus = nt.th
                   AND c.id_ark IS NOT NULL AND btrim(c.id_ark) <> ''
                   AND c.id_ark IN (nt.v, regexp_replace(nt.v, '^.*ark:/', ''))
                 HAVING count(DISTINCT c.id_concept) = 1)
       END AS new_value
FROM nt;

DELETE FROM tmp_note_map WHERE new_value IS NULL OR btrim(new_value) = '';

UPDATE note n SET identifier = m.new_value
FROM tmp_note_map m
WHERE m.id = n.id AND m.col = 'identifier';

UPDATE note n SET id_concept = m.new_value
FROM tmp_note_map m
WHERE m.id = n.id AND m.col = 'id_concept';

UPDATE note n SET id_term = m.new_value
FROM tmp_note_map m
WHERE m.id = n.id AND m.col = 'id_term';

DROP TABLE tmp_note_map;


COMMIT;
