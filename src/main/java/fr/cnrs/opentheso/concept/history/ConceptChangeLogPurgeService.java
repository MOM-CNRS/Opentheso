package fr.cnrs.opentheso.concept.history;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Purge du journal d'un thésaurus : supprime exactement les lignes affichées par les filtres de la page Journal
 * (leurs identifiants), jamais celles d'un autre thésaurus. Chaque purge est tracée dans le log applicatif.
 */
@Slf4j
@Service
public class ConceptChangeLogPurgeService {

    /** Autant que la page peut en afficher d'un coup. */
    public static final int MAX_IDS = ConceptChangeLogReadService.THESAURUS_LIMIT;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public int purge(String thesaurusId, Collection<Long> ids, Integer userId) {
        if (StringUtils.isBlank(thesaurusId) || ids == null) {
            return 0;
        }
        String joined = ids.stream().filter(Objects::nonNull).distinct().limit(MAX_IDS)
                .map(String::valueOf).collect(Collectors.joining(","));
        if (joined.isEmpty()) {
            return 0;
        }
        int deleted = entityManager.createNativeQuery("""
                        DELETE FROM concept_change_log
                        WHERE id_thesaurus = :thesaurusId
                          AND id = ANY(CAST(string_to_array(CAST(:ids AS text), ',') AS bigint[]))
                        """)
                .setParameter("thesaurusId", thesaurusId.trim())
                .setParameter("ids", joined)
                .executeUpdate();
        log.info("Purge du journal des modifications : {} ligne(s) supprimée(s) du thésaurus {} par l'utilisateur {}",
                deleted, thesaurusId.trim(), userId);
        return deleted;
    }
}
