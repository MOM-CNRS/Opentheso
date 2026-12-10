package fr.cnrs.opentheso.shared.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional(readOnly = true)
public class ConceptTableQueryRepository {

    @PersistenceContext
    private EntityManager em;

    /**
     * Lignes du tableau plat : id, label, notation, status, type code, type label,
     * statut candidat, auteur, date, ARK, création, modification, dernier contributeur.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> findTableConceptRows(
            String thesaurusId,
            String lang,
            boolean includeCandidates,
            int limit
    ) {
        StringBuilder sql = new StringBuilder("""
            SELECT c.id_concept,
                   COALESCE(t.lexical_value, c.id_concept) AS label,
                   COALESCE(c.notation, '') AS notation,
                   COALESCE(c.status, '') AS status,
                   COALESCE(NULLIF(c.concept_type, ''), 'concept') AS concept_type,
                   COALESCE(ctype.type_label, '') AS type_label,
                   COALESCE(cs.id_status, 0) AS candidat_status,
                   COALESCE(u.username, '') AS cand_by,
                   COALESCE(TO_CHAR(cs.date, 'YYYY-MM-DD'), '') AS cand_on,
                   COALESCE(c.id_ark, '') AS ark,
                   COALESCE(TO_CHAR(c.created, 'YYYY-MM-DD'), '') AS created_on,
                   COALESCE(TO_CHAR(c.modified, 'YYYY-MM-DD'), '') AS modified_on,
                   COALESCE(uc.username, '') AS modified_by
            FROM concept c
            LEFT JOIN preferred_term pt
                ON pt.id_concept = c.id_concept
                AND pt.id_thesaurus = c.id_thesaurus
            LEFT JOIN term t
                ON t.id_term = pt.id_term
                AND t.id_thesaurus = c.id_thesaurus
                AND t.lang = :lang
            LEFT JOIN LATERAL (
                SELECT cs2.id_status, cs2.date, cs2.id_user
                FROM candidat_status cs2
                WHERE cs2.id_concept = c.id_concept
                  AND cs2.id_thesaurus = c.id_thesaurus
                ORDER BY cs2.date DESC NULLS LAST
                LIMIT 1
            ) cs ON true
            LEFT JOIN users u ON u.id_user = cs.id_user
            LEFT JOIN users uc ON uc.id_user = c.contributor
            LEFT JOIN LATERAL (
                SELECT COALESCE(
                    CASE
                        WHEN :lang LIKE 'en%' THEN NULLIF(ct2.label_en, '')
                        ELSE NULLIF(ct2.label_fr, '')
                    END,
                    NULLIF(ct2.label_fr, ''),
                    NULLIF(ct2.label_en, ''),
                    ct2.code
                ) AS type_label
                FROM concept_type ct2
                WHERE ct2.code = COALESCE(NULLIF(c.concept_type, ''), 'concept')
                  AND ct2.id_theso IN (:thesaurusId, 'all')
                ORDER BY CASE WHEN ct2.id_theso = :thesaurusId THEN 0 ELSE 1 END
                LIMIT 1
            ) ctype ON true
            WHERE c.id_thesaurus = :thesaurusId
            """);
        if (!includeCandidates) {
            sql.append(" AND c.status != 'CA' ");
        }
        sql.append(" ORDER BY label LIMIT ").append(Math.max(1, limit));
        return em.createNativeQuery(sql.toString())
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter("lang", lang)
                .getResultList();
    }

    /**
     * Arêtes BT du thésaurus : enfant, parent, libellé parent.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> findBroaderEdges(String thesaurusId, String lang) {
        return em.createNativeQuery("""
            SELECT hr.id_concept1 AS child_id,
                   hr.id_concept2 AS parent_id,
                   COALESCE(t.lexical_value, hr.id_concept2) AS parent_label
            FROM hierarchical_relationship hr
            LEFT JOIN preferred_term pt
                ON pt.id_concept = hr.id_concept2
                AND pt.id_thesaurus = hr.id_thesaurus
            LEFT JOIN term t
                ON t.id_term = pt.id_term
                AND t.id_thesaurus = hr.id_thesaurus
                AND t.lang = :lang
            WHERE hr.id_thesaurus = :thesaurusId
              AND hr.role LIKE 'BT%'
            ORDER BY hr.id_concept1, hr.id_concept2
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter("lang", lang)
                .getResultList();
    }

    /**
     * Synonymes (altLabels) de chaque concept du thésaurus dans la langue demandée.
     *
     * @param includeHidden inclure les synonymes cachés (hiddenLabels), réservés aux utilisateurs connectés
     * @return lignes {@code [id_concept, lexical_value, hiden]} triées par concept puis libellé
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> findAltLabels(String thesaurusId, String lang, boolean includeHidden) {
        return em.createNativeQuery("""
            SELECT DISTINCT pt.id_concept, npt.lexical_value, npt.hiden
            FROM non_preferred_term npt
            JOIN preferred_term pt
                ON pt.id_term = npt.id_term
                AND pt.id_thesaurus = npt.id_thesaurus
            WHERE npt.id_thesaurus = :thesaurusId
              AND npt.lang = :lang
              AND (:includeHidden OR npt.hiden = false)
            ORDER BY pt.id_concept, npt.lexical_value
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter("lang", lang)
                .setParameter("includeHidden", includeHidden)
                .getResultList();
    }

    /** Langues dans lesquelles chaque concept a un libellé préférentiel : {@code [id_concept, "fr,en,…"]}. */
    @SuppressWarnings("unchecked")
    public List<Object[]> findPrefLabelLangs(String thesaurusId) {
        return em.createNativeQuery("""
            SELECT pt.id_concept, STRING_AGG(DISTINCT t.lang, ',' ORDER BY t.lang)
            FROM preferred_term pt
            JOIN term t
                ON t.id_term = pt.id_term
                AND t.id_thesaurus = pt.id_thesaurus
            WHERE pt.id_thesaurus = :thesaurusId
              AND COALESCE(t.lexical_value, '') <> ''
            GROUP BY pt.id_concept
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getResultList();
    }

    /** Langues déclarées du thésaurus (libellés du thésaurus), triées. */
    @SuppressWarnings("unchecked")
    public List<String> findThesaurusLangs(String thesaurusId) {
        return em.createNativeQuery("""
            SELECT DISTINCT lang FROM thesaurus_label
            WHERE id_thesaurus = :thesaurusId AND COALESCE(lang, '') <> ''
            ORDER BY lang
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getResultList();
    }

    /**
     * Définition la plus récente de chaque concept dans la langue, sans balises HTML et tronquée à 240 caractères.
     * Les notes anciennes rattachées au terme ({@code id_term}) sont ramenées à leur concept.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> findDefinitions(String thesaurusId, String lang) {
        return em.createNativeQuery("""
            SELECT DISTINCT ON (x.cid) x.cid,
                   LEFT(BTRIM(REGEXP_REPLACE(REGEXP_REPLACE(x.lexicalvalue, '<[^>]+>', ' ', 'g'), '\\s+', ' ', 'g')), 240)
            FROM (
                SELECT COALESCE(NULLIF(n.id_concept, ''), pt.id_concept) AS cid, n.lexicalvalue, n.modified
                FROM note n
                LEFT JOIN preferred_term pt
                    ON pt.id_term = n.id_term
                    AND pt.id_thesaurus = n.id_thesaurus
                WHERE n.id_thesaurus = :thesaurusId
                  AND n.notetypecode = 'definition'
                  AND n.lang = :lang
            ) x
            WHERE x.cid IS NOT NULL
            ORDER BY x.cid, x.modified DESC
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter("lang", lang)
                .getResultList();
    }

    /** Nombre d'alignements par concept : {@code [id_concept, n]}. */
    @SuppressWarnings("unchecked")
    public List<Object[]> findAlignmentCounts(String thesaurusId) {
        return em.createNativeQuery("""
            SELECT internal_id_concept, COUNT(*)
            FROM alignement
            WHERE internal_id_thesaurus = :thesaurusId
              AND internal_id_concept IS NOT NULL
            GROUP BY internal_id_concept
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getResultList();
    }

    /** Collections dont chaque concept est membre direct : {@code [id_concept, id_group]}. */
    @SuppressWarnings("unchecked")
    public List<Object[]> findConceptCollections(String thesaurusId) {
        return em.createNativeQuery("""
            SELECT idconcept, idgroup
            FROM concept_group_concept
            WHERE idthesaurus = :thesaurusId
            """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getResultList();
    }
}
