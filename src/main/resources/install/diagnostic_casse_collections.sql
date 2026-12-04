-- =====================================================================
-- Diagnostic de la casse des identifiants de collection (idgroup)
-- =====================================================================
-- UNE SEULE requête SELECT, donc en lecture seule : elle ne modifie rien.
-- Elle renvoie UN SEUL tableau de résultats, lisible dans psql, DBeaver
-- ou pgAdmin (ces outils n'affichent souvent que le dernier résultat
-- d'un script à plusieurs requêtes).
--
-- Colonnes : section | controle | valeur | detail
--   1. Résumé        : IDs non minuscules par table/colonne (valeur)
--   2. Par thésaurus : collections non minuscules + exemples
--   3. BLOQUANT      : collections distinctes ne différant que par la casse
--   4. Doublons      : clés en conflit après lower() (valeur) et lignes en trop
--   5. Références    : lignes retrouvées SEULEMENT grâce à LOWER (valeur)
--   6. idconcept     : membres retrouvant leur concept seulement grâce à LOWER
--   7. proposition   : nature de proposition.id_group
-- Une table vide n'apparaît pas dans la section 1.
-- =====================================================================

WITH
g AS (
    SELECT idthesaurus, idgroup FROM concept_group
),
gl AS (
    SELECT DISTINCT idthesaurus, lower(idgroup) AS lid FROM concept_group
),
ids AS (
    SELECT 'concept_group.idgroup' AS ref, idthesaurus::text AS th, idgroup::text AS gid FROM concept_group
    UNION ALL SELECT 'concept_group_concept.idgroup', idthesaurus, idgroup FROM concept_group_concept
    UNION ALL SELECT 'concept_group_label.idgroup', idthesaurus, idgroup FROM concept_group_label
    UNION ALL SELECT 'relation_group.id_group1', id_thesaurus, id_group1 FROM relation_group
    UNION ALL SELECT 'relation_group.id_group2', id_thesaurus, id_group2 FROM relation_group
    UNION ALL SELECT 'concept_group_historique.idgroup', idthesaurus, idgroup FROM concept_group_historique
    UNION ALL SELECT 'concept_group_label_historique.idgroup', idthesaurus, idgroup FROM concept_group_label_historique
    UNION ALL SELECT 'concept_historique.id_group', id_thesaurus, id_group FROM concept_historique
    UNION ALL SELECT 'permuted.id_group', id_thesaurus, id_group FROM permuted
    UNION ALL SELECT 'proposition.id_group', id_thesaurus, id_group FROM proposition
),

-- 1. Résumé ------------------------------------------------------------
s1 AS (
    SELECT 1 AS ordre, 0 AS rang, '1. Résumé (non minuscules)' AS section,
           ref AS controle,
           count(*) FILTER (WHERE gid <> lower(gid)) AS valeur,
           format('lignes=%s ; ids distincts non minuscules=%s ; espaces début/fin=%s',
                  count(*),
                  count(DISTINCT gid) FILTER (WHERE gid <> lower(gid)),
                  count(*) FILTER (WHERE gid <> btrim(gid))) AS detail
    FROM ids
    GROUP BY ref
),

-- 2. Par thésaurus -------------------------------------------------------
s2 AS (
    SELECT 2, 0, '2. Collections non minuscules par thésaurus',
           'thésaurus ' || idthesaurus,
           count(*) FILTER (WHERE idgroup <> lower(idgroup)),
           format('collections=%s ; exemples : %s',
                  count(*),
                  array_to_string((array_agg(idgroup ORDER BY idgroup)
                                   FILTER (WHERE idgroup <> lower(idgroup)))[1:10], ', '))
    FROM concept_group
    GROUP BY idthesaurus
    HAVING count(*) FILTER (WHERE idgroup <> lower(idgroup)) > 0
),

-- 3. BLOQUANT : collisions ---------------------------------------------
c3 AS (
    SELECT idthesaurus, lower(idgroup) AS lid,
           array_agg(idgroup ORDER BY idgroup) AS variantes, count(*) AS nb
    FROM concept_group
    GROUP BY idthesaurus, lower(idgroup)
    HAVING count(*) > 1
),
s3 AS (
    SELECT 3, 0, '3. BLOQUANT : collisions de casse',
           'TOTAL',
           count(*),
           CASE WHEN count(*) = 0 THEN 'OK : aucune collision'
                ELSE 'À arbitrer à la main avant toute migration' END
    FROM c3
    UNION ALL
    SELECT 3, 1, '3. BLOQUANT : collisions de casse',
           idthesaurus || ' / ' || lid,
           nb,
           'variantes : ' || array_to_string(variantes, ', ')
    FROM c3
),

-- 4. Doublons après lower() ---------------------------------------------
d_cgc AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM concept_group_concept
        GROUP BY lower(idgroup), idthesaurus, idconcept
        HAVING count(DISTINCT idgroup) > 1) x
),
d_rg AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM relation_group
        GROUP BY lower(id_group1), id_thesaurus, relation, lower(id_group2)
        HAVING count(DISTINCT (id_group1, id_group2)) > 1) x
),
d_cgl AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM concept_group_label
        GROUP BY lower(idgroup), idthesaurus, lang
        HAVING count(DISTINCT idgroup) > 1) x
),
d_cgh AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM concept_group_historique
        GROUP BY lower(idgroup), idthesaurus, modified, id_user
        HAVING count(DISTINCT idgroup) > 1) x
),
d_ch AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM concept_historique
        GROUP BY id_concept, id_thesaurus, lower(id_group), id_user, modified
        HAVING count(DISTINCT id_group) > 1) x
),
d_pm AS (
    SELECT count(*) AS cles, COALESCE(sum(nb - 1), 0) AS trop FROM (
        SELECT count(*) AS nb FROM permuted
        GROUP BY ord, id_concept, lower(id_group), id_thesaurus, id_lang, lexical_value, ispreferredterm
        HAVING count(DISTINCT id_group) > 1) x
),
d_cgc_detail AS (
    SELECT idthesaurus, idconcept, lower(idgroup) AS lid,
           array_agg(idgroup ORDER BY idgroup) AS variantes
    FROM concept_group_concept
    GROUP BY lower(idgroup), idthesaurus, idconcept
    HAVING count(DISTINCT idgroup) > 1
    ORDER BY idthesaurus, idconcept
    LIMIT 50
),
s4 AS (
    SELECT 4, 0, '4. Doublons après lower()', 'concept_group_concept', cles,
           format('lignes en trop=%s ; clé (idgroup, idthesaurus, idconcept)', trop) FROM d_cgc
    UNION ALL
    SELECT 4, 0, '4. Doublons après lower()', 'relation_group', cles,
           format('lignes en trop=%s ; clé (id_group1, id_thesaurus, relation, id_group2)', trop) FROM d_rg
    UNION ALL
    SELECT 4, 0, '4. Doublons après lower()', 'concept_group_label', cles,
           format('lignes en trop=%s ; deux libellés même langue (idgroup, idthesaurus, lang)', trop) FROM d_cgl
    UNION ALL
    SELECT 4, 0, '4. Doublons après lower()', 'concept_group_historique', cles,
           format('lignes en trop=%s ; clé (idgroup, idthesaurus, modified, id_user)', trop) FROM d_cgh
    UNION ALL
    SELECT 4, 0, '4. Doublons après lower()', 'concept_historique', cles,
           format('lignes en trop=%s ; clé (id_concept, id_thesaurus, id_group, id_user, modified)', trop) FROM d_ch
    UNION ALL
    SELECT 4, 0, '4. Doublons après lower()', 'permuted', cles,
           format('lignes en trop=%s ; clé primaire permuted', trop) FROM d_pm
    UNION ALL
    SELECT 4, 1, '4. Doublons après lower()',
           'membre ' || idthesaurus || ' / ' || idconcept,
           array_length(variantes, 1)::bigint,
           'variantes : ' || array_to_string(variantes, ', ')
    FROM d_cgc_detail
),

-- 5. Références vers concept_group --------------------------------------
r5 AS (
    SELECT i.ref,
           count(*) FILTER (WHERE g.idgroup IS NOT NULL) AS exactes,
           count(*) FILTER (WHERE g.idgroup IS NULL AND gl.lid IS NOT NULL) AS sauvees,
           count(*) FILTER (WHERE gl.lid IS NULL) AS orphelines
    FROM ids i
    LEFT JOIN g ON g.idthesaurus = i.th AND g.idgroup = i.gid
    LEFT JOIN gl ON gl.idthesaurus = i.th AND gl.lid = lower(i.gid)
    WHERE i.ref IN ('concept_group_concept.idgroup', 'concept_group_label.idgroup',
                    'relation_group.id_group1', 'relation_group.id_group2',
                    'permuted.id_group', 'proposition.id_group')
      AND i.gid IS NOT NULL AND btrim(i.gid) <> ''
    GROUP BY i.ref
),
r5_exemples AS (
    SELECT cgc.idthesaurus, cgc.idgroup AS id_membre, cg.idgroup AS id_collection,
           count(*) AS nb_concepts
    FROM concept_group_concept cgc
    JOIN concept_group cg
        ON cg.idthesaurus = cgc.idthesaurus
       AND lower(cg.idgroup) = lower(cgc.idgroup)
       AND cg.idgroup <> cgc.idgroup
    GROUP BY cgc.idthesaurus, cgc.idgroup, cg.idgroup
    ORDER BY nb_concepts DESC
    LIMIT 20
),
s5 AS (
    SELECT 5, 0, '5. Références sauvées par LOWER', ref, sauvees,
           format('exactes=%s ; orphelines (aucune collection)=%s', exactes, orphelines)
    FROM r5
    UNION ALL
    SELECT 5, 1, '5. Références sauvées par LOWER',
           'exemple ' || idthesaurus,
           nb_concepts,
           format('membres en "%s" alors que la collection est "%s"', id_membre, id_collection)
    FROM r5_exemples
),

-- 6. idconcept -----------------------------------------------------------
cl AS (
    SELECT DISTINCT id_thesaurus, lower(id_concept) AS lid FROM concept
),
s6 AS (
    SELECT 6, 0, '6. idconcept des membres de collection',
           'concept_group_concept.idconcept',
           count(*) FILTER (WHERE c.id_concept IS NULL AND cl.lid IS NOT NULL),
           format('exactes=%s ; orphelines=%s ; si valeur=0, LOWER(cgc.idconcept) peut être retiré',
                  count(*) FILTER (WHERE c.id_concept IS NOT NULL),
                  count(*) FILTER (WHERE cl.lid IS NULL))
    FROM concept_group_concept cgc
    LEFT JOIN concept c ON c.id_thesaurus = cgc.idthesaurus AND c.id_concept = cgc.idconcept
    LEFT JOIN cl ON cl.id_thesaurus = cgc.idthesaurus AND cl.lid = lower(cgc.idconcept)
),

-- 7. proposition.id_group ------------------------------------------------
p7 AS (
    SELECT p.id_group,
           count(*) AS nb,
           bool_or(EXISTS (
               SELECT 1 FROM concept_group cg
               WHERE cg.idthesaurus = p.id_thesaurus
                 AND lower(cg.idgroup) = lower(p.id_group)
           )) AS collection
    FROM proposition p
    WHERE p.id_group IS NOT NULL AND btrim(p.id_group) <> ''
    GROUP BY p.id_group
    ORDER BY nb DESC
    LIMIT 20
),
s7 AS (
    SELECT 7, 0, '7. Valeurs de proposition.id_group',
           'id_group = ' || id_group,
           nb,
           CASE WHEN collection THEN 'correspond à une collection'
                ELSE 'ne correspond à aucune collection' END
    FROM p7
)

SELECT section, controle, valeur, detail
FROM (
    SELECT * FROM s1
    UNION ALL SELECT * FROM s2
    UNION ALL SELECT * FROM s3
    UNION ALL SELECT * FROM s4
    UNION ALL SELECT * FROM s5
    UNION ALL SELECT * FROM s6
    UNION ALL SELECT * FROM s7
) rapport
ORDER BY ordre, rang, valeur DESC, controle;
