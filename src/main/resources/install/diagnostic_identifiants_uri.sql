-- =====================================================================
-- Diagnostic : identifiants en forme URI / ARK dans concept_replacedby et note
-- =====================================================================
-- UNE SEULE requête SELECT : lecture seule, un seul tableau de résultats.
-- À lancer AVANT la migration 26-11_15.sql pour savoir ce qu'elle fera.
--
-- Colonnes : section | controle | valeur | detail
--
-- concept_replacedby (id_concept1 / id_concept2)
--   exactes      : la valeur est déjà un id_concept du thésaurus
--   resolvables  : la valeur désigne un seul concept (URI, ARK, idc=) :
--                  la migration la remplacera par l'id_concept
--   ambigues     : plusieurs concepts possibles : laissées telles quelles
--   non_resolues : aucun concept du thésaurus : laissées telles quelles
--                  (concept supprimé ou extérieur ; déjà invisibles aujourd'hui)
--
-- note (identifier / id_concept / id_term), valeurs contenant '/', 'idc=' ou 'idf='
--   deja_identifiant : la valeur entière est déjà un id de concept, facette,
--                  collection ou terme (IDs alphanumériques contenant '/') :
--                  jamais modifiée
--   concept      : l'identifiant extrait (idc=, idf= ou fin d'URI) est un concept :
--                  la migration le met à la place de l'URI
--   ark_concept  : la valeur est l'ARK d'un seul concept : remplacée par son id
--   facette / collection : note de facette ou de collection en forme URI :
--                  laissée telle quelle (pour information)
--   non_resolu   : rien ne correspond : laissée telle quelle
--                  (ces notes ne s'affichent déjà sur aucune fiche concept)
-- La colonne « valeur » de la section 2 = lignes que la migration modifiera.
-- =====================================================================

WITH
-- concept_replacedby -------------------------------------------------------
rb AS (
    SELECT 'id_concept1' AS col, id_thesaurus AS th, id_concept1 AS v FROM concept_replacedby
    UNION ALL
    SELECT 'id_concept2', id_thesaurus, id_concept2 FROM concept_replacedby
),
rb_vals AS (
    SELECT DISTINCT r.th, r.v
    FROM rb r
    WHERE NOT EXISTS (SELECT 1 FROM concept c
                      WHERE c.id_thesaurus = r.th AND c.id_concept = r.v)
),
rb_res AS (
    SELECT v.th, v.v, count(DISTINCT c.id_concept) AS n
    FROM rb_vals v
    LEFT JOIN concept c
        ON c.id_thesaurus = v.th
       AND (
            c.id_concept = substring(v.v FROM 'idc=([^&]+)')
         OR (v.v LIKE '%/%' AND c.id_concept = regexp_replace(v.v, '^.*/', ''))
         OR (c.id_ark IS NOT NULL AND btrim(c.id_ark) <> '' AND (
                c.id_ark = v.v
             OR c.id_ark = regexp_replace(v.v, '^.*ark:/', '')
             OR c.id_ark = 'ark:/' || v.v
             OR c.id_ark LIKE '%/' || v.v
             OR v.v LIKE '%/' || c.id_ark))
       )
    GROUP BY v.th, v.v
),
s_rb AS (
    SELECT 1 AS ordre, 0 AS rang, '1. concept_replacedby' AS section,
           r.col AS controle,
           count(*) FILTER (WHERE res.n = 1) AS valeur,
           format('lignes=%s ; exactes=%s ; resolvables=%s ; ambigues=%s ; non_resolues=%s',
                  count(*),
                  count(*) FILTER (WHERE res.v IS NULL),
                  count(*) FILTER (WHERE res.n = 1),
                  count(*) FILTER (WHERE res.n > 1),
                  count(*) FILTER (WHERE res.n = 0)) AS detail
    FROM rb r
    LEFT JOIN rb_res res ON res.th = r.th AND res.v = r.v
    GROUP BY r.col
),
s_rb_ex AS (
    SELECT 1, 1, '1. concept_replacedby',
           CASE WHEN n = 1 THEN 'exemple resolvable' WHEN n > 1 THEN 'exemple ambigu'
                ELSE 'exemple non resolu' END || ' (' || th || ')',
           n,
           v
    FROM (
        SELECT th, v, n, row_number() OVER (PARTITION BY LEAST(n, 2) ORDER BY th, v) AS rn
        FROM rb_res
    ) x
    WHERE rn <= 5
),

-- note ---------------------------------------------------------------------
nt AS (
    SELECT n.id, n.id_thesaurus AS th, x.col, x.v
    FROM note n
    CROSS JOIN LATERAL (VALUES ('identifier', n.identifier),
                               ('id_concept', n.id_concept),
                               ('id_term', n.id_term)) AS x(col, v)
    WHERE x.v LIKE '%/%' OR x.v LIKE '%idc=%' OR x.v LIKE '%idf=%'
),
nt_cand AS (
    SELECT nt.*,
           -- même extraction que la migration 26-11_15.sql
           COALESCE(substring(v FROM 'idc=([^&]+)'),
                    substring(v FROM 'idf=([^&]+)'),
                    regexp_replace(v, '^.*/', '')) AS cand
    FROM nt
),
nt_class AS (
    SELECT u.col, u.th, u.v,
           CASE
               -- déjà un identifiant existant (IDs alphanumériques avec '/') : jamais modifié
               WHEN EXISTS (SELECT 1 FROM concept c
                            WHERE c.id_thesaurus = u.th AND c.id_concept = u.v)
                 OR EXISTS (SELECT 1 FROM thesaurus_array ta
                            WHERE ta.id_thesaurus = u.th AND ta.id_facet = u.v)
                 OR EXISTS (SELECT 1 FROM concept_group g
                            WHERE g.idthesaurus = u.th AND g.idgroup = u.v)
                 OR EXISTS (SELECT 1 FROM term t
                            WHERE t.id_thesaurus = u.th AND t.id_term = u.v) THEN 'deja_identifiant'
               -- convertis par la migration (même ordre que la migration)
               WHEN EXISTS (SELECT 1 FROM concept c
                            WHERE c.id_thesaurus = u.th AND c.id_concept = u.cand) THEN 'concept'
               WHEN (SELECT count(DISTINCT c.id_concept) FROM concept c
                     WHERE c.id_thesaurus = u.th
                       AND c.id_ark IS NOT NULL AND btrim(c.id_ark) <> ''
                       AND c.id_ark IN (u.v, regexp_replace(u.v, '^.*ark:/', ''))) = 1 THEN 'ark_concept'
               -- pour information, laissés tels quels
               WHEN EXISTS (SELECT 1 FROM thesaurus_array ta
                            WHERE ta.id_thesaurus = u.th AND ta.id_facet = u.cand) THEN 'facette'
               WHEN EXISTS (SELECT 1 FROM concept_group g
                            WHERE g.idthesaurus = u.th
                              AND g.idgroup = lower(COALESCE(substring(u.v FROM 'idg=([^&]+)'), u.cand))) THEN 'collection'
               ELSE 'non_resolu'
           END AS cible
    FROM nt_cand u
),
s_nt AS (
    SELECT 2, 0, '2. note (valeurs URI)', col,
           count(*) FILTER (WHERE cible IN ('concept', 'ark_concept')),
           format('uri=%s ; deja_identifiant=%s ; concept=%s ; facette=%s ; collection=%s ; ark_concept=%s ; non_resolu=%s',
                  count(*),
                  count(*) FILTER (WHERE cible = 'deja_identifiant'),
                  count(*) FILTER (WHERE cible = 'concept'),
                  count(*) FILTER (WHERE cible = 'facette'),
                  count(*) FILTER (WHERE cible = 'collection'),
                  count(*) FILTER (WHERE cible = 'ark_concept'),
                  count(*) FILTER (WHERE cible = 'non_resolu'))
    FROM nt_class
    GROUP BY col
),
s_nt_total AS (
    SELECT 2, 0, '2. note (valeurs URI)', 'TOTAL notes concernées',
           count(DISTINCT id),
           format('sur %s notes', (SELECT count(*) FROM note))
    FROM nt
),
s_nt_ex AS (
    SELECT 2, 1, '2. note (valeurs URI)',
           'exemple ' || cible || ' (' || th || ', ' || col || ')',
           NULL::bigint,
           v
    FROM (
        SELECT nt_class.*, row_number() OVER (PARTITION BY cible ORDER BY th, v) AS rn
        FROM nt_class
    ) x
    WHERE rn <= 5
)

SELECT section, controle, valeur, detail
FROM (
    SELECT * FROM s_rb
    UNION ALL SELECT * FROM s_rb_ex
    UNION ALL SELECT * FROM s_nt_total
    UNION ALL SELECT * FROM s_nt
    UNION ALL SELECT * FROM s_nt_ex
) rapport
ORDER BY ordre, rang, controle;
