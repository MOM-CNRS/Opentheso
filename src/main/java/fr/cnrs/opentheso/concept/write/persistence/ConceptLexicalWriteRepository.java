package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.repository.NativeQueryParams;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ConceptLexicalWriteRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<String> findPreferredTermId(String thesaurusId, String conceptId) {
        return entityManager.createNativeQuery("""
                        SELECT id_term
                        FROM preferred_term
                        WHERE id_thesaurus = :thesaurusId
                          AND id_concept = :conceptId
                        LIMIT 1
                        """)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter(NativeQueryParams.CONCEPT_ID, conceptId)
                .getResultStream()
                .map(String.class::cast)
                .findFirst();
    }

    /**
     * Libellé préféré d'un concept ou d'un candidat, dans la langue du thésaurus.
     */
    public boolean existsConceptOrCandidateLabel(String value, String lang, String thesaurusId) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                        SELECT COUNT(*) > 0
                        FROM term t
                        JOIN preferred_term pt
                          ON pt.id_term = t.id_term
                         AND pt.id_thesaurus = t.id_thesaurus
                        JOIN concept c
                          ON c.id_concept = pt.id_concept
                         AND c.id_thesaurus = pt.id_thesaurus
                        WHERE t.id_thesaurus = :thesaurusId
                          AND t.lang = :lang
                          AND f_unaccent(lower(t.lexical_value)) = f_unaccent(lower(:value))
                        """)
                .setParameter(NativeQueryParams.VALUE, value)
                .setParameter("lang", lang)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getSingleResult());
    }

    public boolean existsPrefLabel(String value, String lang, String thesaurusId) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                        SELECT COUNT(*) > 0
                        FROM term
                        WHERE f_unaccent(lower(lexical_value)) = f_unaccent(lower(:value))
                          AND lang = :lang
                          AND id_thesaurus = :thesaurusId
                        """)
                .setParameter(NativeQueryParams.VALUE, value)
                .setParameter("lang", lang)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getSingleResult());
    }

    public boolean existsAltLabel(String value, String lang, String thesaurusId) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                        SELECT COUNT(*) > 0
                        FROM non_preferred_term
                        WHERE f_unaccent(lower(lexical_value)) = f_unaccent(lower(:value))
                          AND id_thesaurus = :thesaurusId
                          AND lang = :lang
                        """)
                .setParameter(NativeQueryParams.VALUE, value)
                .setParameter("lang", lang)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getSingleResult());
    }

    public boolean existsTermIgnoreCase(String value, String lang, String thesaurusId) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                        SELECT COUNT(*) > 0
                        FROM term
                        WHERE translate(lower(lexical_value), '’ʼ‘', repeat(chr(39), 3)) = translate(lower(:value), '’ʼ‘', repeat(chr(39), 3))
                          AND lang = :lang
                          AND id_thesaurus = :thesaurusId
                        """)
                .setParameter(NativeQueryParams.VALUE, value)
                .setParameter("lang", lang)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .getSingleResult());
    }

    public Optional<String> findPreferredLabel(String conceptId, String thesaurusId, String lang) {
        return entityManager.createNativeQuery("""
                        SELECT t.lexical_value
                        FROM preferred_term pt
                        JOIN term t
                          ON pt.id_term = t.id_term
                         AND pt.id_thesaurus = t.id_thesaurus
                        WHERE pt.id_concept = :conceptId
                          AND pt.id_thesaurus = :thesaurusId
                          AND t.lang = :lang
                        LIMIT 1
                        """)
                .setParameter(NativeQueryParams.CONCEPT_ID, conceptId)
                .setParameter(NativeQueryParams.THESAURUS_ID, thesaurusId)
                .setParameter("lang", lang)
                .getResultStream()
                .map(String.class::cast)
                .findFirst();
    }
}
