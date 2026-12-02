package fr.cnrs.opentheso.concept.history;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Lecture du journal pour le bloc Historique d'un concept et pour la page Journal d'un thésaurus :
 * les plus récents d'abord, plafonnés ({@value #LIMIT} pour un concept, {@value #THESAURUS_LIMIT} pour un thésaurus).
 * Le libellé d'un concept lié (relation, remplacé par), d'une collection ou d'une facette est donné dans la langue demandée,
 * à défaut son identifiant. Un concept supprimé garde le libellé noté à sa suppression.
 */
@Service
public class ConceptChangeLogReadService {

    static final int LIMIT = 500;
    static final int THESAURUS_LIMIT = 2000;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final String SELECT = """
            SELECT l.id, l.changed_at, l.element, l.lang, l.action, l.old_value, l.new_value, l.detail,
                   COALESCE(u.username, ''), l.item_key, l.origin,
                   CASE
                       WHEN l.element IN ('relation', 'replacedBy') THEN COALESCE((
                           SELECT t.lexical_value FROM preferred_term pt
                           JOIN term t ON t.id_term = pt.id_term AND t.id_thesaurus = pt.id_thesaurus
                           WHERE pt.id_concept = l.item_key AND pt.id_thesaurus = l.id_thesaurus
                           ORDER BY (t.lang = :lang) DESC LIMIT 1), (
                           SELECT d.old_value FROM concept_change_log d
                           WHERE d.id_thesaurus = l.id_thesaurus AND d.id_concept = l.item_key
                             AND d.element = 'concept' AND d.action = 'DELETE'
                           ORDER BY d.id DESC LIMIT 1))
                       WHEN l.element = 'collection' THEN (
                           SELECT g.lexicalvalue FROM concept_group_label g
                           WHERE g.idgroup = l.item_key AND g.idthesaurus = l.id_thesaurus
                           ORDER BY (g.lang = :lang) DESC LIMIT 1)
                       WHEN l.element = 'facet' THEN (
                           SELECT n.lexical_value FROM node_label n
                           WHERE n.id_facet = l.item_key AND n.id_thesaurus = l.id_thesaurus
                           ORDER BY (n.lang = :lang) DESC LIMIT 1)
                   END,
                   l.id_concept,
                   COALESCE((
                       SELECT t.lexical_value FROM preferred_term pt
                       JOIN term t ON t.id_term = pt.id_term AND t.id_thesaurus = pt.id_thesaurus
                       WHERE pt.id_concept = l.id_concept AND pt.id_thesaurus = l.id_thesaurus
                       ORDER BY (t.lang = :lang) DESC LIMIT 1), (
                       SELECT d.old_value FROM concept_change_log d
                       WHERE d.id_thesaurus = l.id_thesaurus AND d.id_concept = l.id_concept
                         AND d.element = 'concept' AND d.action = 'DELETE'
                       ORDER BY d.id DESC LIMIT 1)),
                   NOT EXISTS (SELECT 1 FROM concept c WHERE c.id_concept = l.id_concept AND c.id_thesaurus = l.id_thesaurus)
            FROM concept_change_log l
            LEFT JOIN users u ON u.id_user = l.id_user
            WHERE l.id_thesaurus = :thesaurusId
              AND (CAST(:conceptId AS text) IS NULL OR l.id_concept = CAST(:conceptId AS text))
              AND (CAST(:element AS text) IS NULL OR l.element = CAST(:element AS text))
              AND (CAST(:action AS text) IS NULL OR l.action = CAST(:action AS text))
              AND (CAST(:dateFrom AS text) IS NULL OR l.changed_at >= CAST(CAST(:dateFrom AS text) AS date))
              AND (CAST(:dateTo AS text) IS NULL OR l.changed_at < CAST(CAST(:dateTo AS text) AS date) + 1)
            ORDER BY l.changed_at DESC, l.id DESC
            LIMIT :limit
            """;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<Entry> load(String thesaurusId, String conceptId, String lang) {
        return load(thesaurusId, conceptId, lang, null, null);
    }

    /**
     * Journal d'un concept, éventuellement borné par dates (incluses) : c'est ce qui permet de remonter
     * au-delà des {@value #LIMIT} modifications les plus récentes.
     */
    @Transactional(readOnly = true)
    public List<Entry> load(String thesaurusId, String conceptId, String lang, LocalDate from, LocalDate to) {
        if (StringUtils.isAnyBlank(thesaurusId, conceptId)) {
            return List.of();
        }
        return query(thesaurusId, conceptId.trim(), lang, new Filter(from, to, null, null), LIMIT);
    }

    /**
     * Journal de tout un thésaurus, concepts supprimés compris. L'élément, l'action et les dates sont filtrés
     * par la base pour atteindre les modifications au-delà des {@value #THESAURUS_LIMIT} plus récentes.
     */
    @Transactional(readOnly = true)
    public List<Entry> loadThesaurus(String thesaurusId, String lang, Filter filter) {
        if (StringUtils.isBlank(thesaurusId)) {
            return List.of();
        }
        return query(thesaurusId, null, lang, filter == null ? Filter.NONE : filter, THESAURUS_LIMIT);
    }

    private List<Entry> query(String thesaurusId, String conceptId, String lang, Filter filter, int limit) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(SELECT)
                .setParameter("thesaurusId", thesaurusId.trim())
                .setParameter("conceptId", conceptId)
                .setParameter("lang", StringUtils.defaultIfBlank(lang, "fr"))
                .setParameter("element", StringUtils.trimToNull(filter.element()))
                .setParameter("action", StringUtils.trimToNull(filter.action()))
                .setParameter("dateFrom", filter.from() == null ? null : filter.from().toString())
                .setParameter("dateTo", filter.to() == null ? null : filter.to().toString())
                .setParameter("limit", limit)
                .getResultList();
        return rows.stream().map(ConceptChangeLogReadService::toEntry).toList();
    }

    private static Entry toEntry(Object[] row) {
        return new Entry(
                ((Number) row[0]).longValue(),
                dateText(row[1]),
                str(row[2]), str(row[3]), str(row[4]), str(row[5]), str(row[6]), str(row[7]),
                str(row[8]), str(row[9]), str(row[10]), str(row[11]),
                str(row[12]), str(row[13]), Boolean.TRUE.equals(row[14]));
    }

    private static String dateText(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().format(ISO);
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.format(ISO);
        }
        return String.valueOf(value);
    }

    private static String str(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    /** Filtres appliqués par la base ; {@code null} = pas de filtre. */
    public record Filter(LocalDate from, LocalDate to, String element, String action) {
        static final Filter NONE = new Filter(null, null, null, null);
    }

    /**
     * Une ligne du journal ; {@code targetLabel} est le libellé de l'objet lié (relation, collection…),
     * {@code conceptLabel} celui du concept modifié et {@code conceptDeleted} indique qu'il n'existe plus.
     */
    public record Entry(
            long id, String changedAt, String element, String lang, String action,
            String oldValue, String newValue, String detail, String user,
            String itemKey, String origin, String targetLabel,
            String conceptId, String conceptLabel, boolean conceptDeleted
    ) {
    }
}
