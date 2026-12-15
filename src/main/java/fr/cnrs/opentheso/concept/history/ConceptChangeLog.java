package fr.cnrs.opentheso.concept.history;

import fr.cnrs.opentheso.shared.ui.I18n;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Journal unique des modifications d'un concept ({@code concept_change_log}).
 * Écrit dans la transaction de la modification : un échec du journal annule la modification.
 * Sans ancienne valeur fournie, une modification reprend la dernière valeur journalisée pour le même élément.
 */
@Slf4j
@Component
// Les anciens services (import par liste tabulée…) écrivent sans transaction ouverte : chaque trace rejoint
// celle de l'appelant s'il y en a une, sinon en ouvre une (sans quoi PostgreSQL refuse l'écriture).
@Transactional
public class ConceptChangeLog {

    public static final String LABEL = "label";
    public static final String SYNONYM = "synonym";
    public static final String NOTE = "note";
    public static final String RELATION = "relation";
    public static final String COLLECTION = "collection";
    public static final String FACET = "facet";
    public static final String ALIGNMENT = "alignment";
    public static final String IMAGE = "image";
    public static final String RESOURCE = "resource";
    public static final String GPS = "gps";
    public static final String STATUS = "status";
    public static final String NOTATION = "notation";
    public static final String REPLACED_BY = "replacedBy";
    /** Le concept lui-même : sa suppression, avec le libellé qu'il portait. */
    public static final String CONCEPT = "concept";

    @PersistenceContext
    private EntityManager entityManager;

    /** Utilisateur de la session quand la commande ne le transporte pas (collections, facettes). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private fr.cnrs.opentheso.shared.session.AuthenticatedUserSource authenticatedUserSource;

    /**
     * Appartenance de concepts à une collection ou une facette, à appeler AVANT la modification :
     * seuls les concepts dont l'appartenance change sont journalisés (pas de doublon pour un concept déjà membre).
     *
     * @param conceptIds concepts visés ; {@code null} pour une suppression = tous les membres actuels
     */
    public void recordMembership(String thesaurusId, String element, String groupId,
                                 java.util.Collection<String> conceptIds, String action, Integer userId) {
        if (StringUtils.isAnyBlank(thesaurusId, groupId) || (conceptIds != null && conceptIds.isEmpty())) {
            return;
        }
        String table;
        String groupCol;
        String thesaurusCol;
        String conceptCol;
        if (COLLECTION.equals(element)) {
            table = "concept_group_concept";
            groupCol = "idgroup";
            thesaurusCol = "idthesaurus";
            conceptCol = "idconcept";
        } else if (FACET.equals(element)) {
            table = "concept_facet";
            groupCol = "id_facet";
            thesaurusCol = "id_thesaurus";
            conceptCol = "id_concept";
        } else {
            throw new IllegalArgumentException(I18n.tr("java.svc.elementAppartenanceInconnu", element));
        }
        String normalized = normalizeAction(action);
        boolean delete = "DELETE".equals(normalized);
        String member = "SELECT 1 FROM %s g WHERE g.%s = :groupId AND g.%s = :thesaurusId AND g.%s = m.c"
                .formatted(table, groupCol, thesaurusCol, conceptCol);
        String source = conceptIds == null
                ? "(SELECT DISTINCT %s AS c FROM %s WHERE %s = :groupId AND %s = :thesaurusId) m"
                        .formatted(conceptCol, table, groupCol, thesaurusCol)
                : "(SELECT DISTINCT unnest(string_to_array(CAST(:ids AS text), chr(31))) AS c) m WHERE " + (delete ? "" : "NOT ") + "EXISTS (" + member + ")";
        var query = entityManager.createNativeQuery("""
                        INSERT INTO concept_change_log (
                            id_thesaurus, id_concept, element, item_key, lang, action,
                            old_value, new_value, detail, id_user, changed_at, origin
                        )
                        SELECT :thesaurusId, m.c, :element, :groupId, NULL, :action,
                               %s, %s, NULL, CAST(:userId AS integer), :changedAt, 'ui'
                        FROM %s
                        """.formatted(delete ? ":groupId" : "NULL", delete ? "NULL" : ":groupId", source))
                .setParameter("thesaurusId", thesaurusId)
                .setParameter("element", element)
                .setParameter("groupId", groupId)
                .setParameter("action", normalized)
                .setParameter("userId", resolveUser(userId))
                .setParameter("changedAt", LocalDateTime.now());
        if (conceptIds != null) {
            query.setParameter("ids", conceptIds.stream().filter(StringUtils::isNotBlank)
                    .map(String::trim).collect(java.util.stream.Collectors.joining("\u001f")));
        }
        query.executeUpdate();
    }

    /** Le journal d'un concept le suit quand il change de thésaurus. */
    public void moveConcept(String conceptId, String sourceThesaurusId, String targetThesaurusId) {
        entityManager.createNativeQuery("""
                        UPDATE concept_change_log SET id_thesaurus = :target
                        WHERE id_thesaurus = :source AND id_concept = :conceptId
                        """)
                .setParameter("target", targetThesaurusId)
                .setParameter("source", sourceThesaurusId)
                .setParameter("conceptId", conceptId)
                .executeUpdate();
    }

    private Integer resolveUser(Integer userId) {
        if (userId != null && userId > 0) {
            return userId;
        }
        if (authenticatedUserSource == null) {
            return null;
        }
        try {
            return authenticatedUserSource.getUserId().orElse(null);
        } catch (RuntimeException outsideRequest) {
            return null;
        }
    }

    /**
     * Suppression d'un concept, à appeler AVANT d'effacer ses données : garde son libellé préféré
     * (langue source du thésaurus d'abord) et, dans {@code detail}, le concept complet en SKOS,
     * puisque la fiche ne pourra plus les montrer. Les lignes déjà au journal pour ce concept sont conservées.
     *
     * @param skos concept au format SKOS (RDF/XML) ; à défaut, son statut
     */
    public void recordConceptDeletion(String thesaurusId, String conceptId, Integer userId, String skos) {
        if (StringUtils.isAnyBlank(thesaurusId, conceptId)) {
            return;
        }
        entityManager.createNativeQuery("""
                        INSERT INTO concept_change_log (
                            id_thesaurus, id_concept, element, item_key, lang, action,
                            old_value, new_value, detail, id_user, changed_at, origin
                        )
                        SELECT c.id_thesaurus, c.id_concept, :element, NULL, lbl.lang, 'DELETE',
                               COALESCE(lbl.lexical_value, c.id_concept), NULL,
                               COALESCE(CAST(:skos AS text), NULLIF(TRIM(c.status), '')),
                               CAST(:userId AS integer), :changedAt, 'ui'
                        FROM concept c
                        LEFT JOIN LATERAL (
                            SELECT t.lexical_value, t.lang
                            FROM preferred_term pt
                            JOIN term t ON t.id_term = pt.id_term AND t.id_thesaurus = pt.id_thesaurus
                            WHERE pt.id_concept = c.id_concept AND pt.id_thesaurus = c.id_thesaurus
                            ORDER BY (t.lang = (SELECT p.source_lang FROM preferences p
                                                WHERE p.id_thesaurus = c.id_thesaurus LIMIT 1)) DESC NULLS LAST,
                                     t.lang
                            LIMIT 1
                        ) lbl ON true
                        WHERE c.id_thesaurus = :thesaurusId AND c.id_concept = :conceptId
                        """)
                .setParameter("element", CONCEPT)
                .setParameter("skos", StringUtils.trimToNull(skos))
                .setParameter("userId", resolveUser(userId))
                .setParameter("changedAt", LocalDateTime.now())
                .setParameter("thesaurusId", thesaurusId.trim())
                .setParameter("conceptId", conceptId.trim())
                .executeUpdate();
    }

    /** Événement sur un concept désigné directement. */
    public void record(Change change) {
        if (change == null || StringUtils.isAnyBlank(change.thesaurusId(), change.conceptId())) {
            return;
        }
        bind(entityManager.createNativeQuery(insertSql("CAST(:conceptId AS varchar)", "")), change)
                .setParameter("conceptId", change.conceptId())
                .executeUpdate();
    }

    /** Événement sur un terme (libellé, traduction, synonyme) : le concept est retrouvé par son terme préféré. */
    public void recordForTerm(String idTerm, Change change) {
        if (change == null || StringUtils.isAnyBlank(change.thesaurusId(), idTerm)) {
            return;
        }
        bind(entityManager.createNativeQuery(insertSql("pt.id_concept",
                        " FROM preferred_term pt WHERE pt.id_term = :idTerm AND pt.id_thesaurus = :thesaurusId")),
                change)
                .setParameter("idTerm", idTerm)
                .executeUpdate();
    }

    private static String insertSql(String conceptExpression, String fromClause) {
        return """
                INSERT INTO concept_change_log (
                    id_thesaurus, id_concept, element, item_key, lang, action,
                    old_value, new_value, detail, id_user, changed_at, origin
                )
                SELECT :thesaurusId, %1$s, :element, CAST(:itemKey AS varchar), CAST(:lang AS varchar), :action,
                       COALESCE(CAST(:oldValue AS text), CASE WHEN :action = 'UPDATE' THEN (
                           SELECT p.new_value FROM concept_change_log p
                           WHERE p.id_thesaurus = :thesaurusId
                             AND p.id_concept = %1$s
                             AND p.element = :element
                             AND p.item_key IS NOT DISTINCT FROM CAST(:itemKey AS varchar)
                             AND p.lang IS NOT DISTINCT FROM CAST(:lang AS varchar)
                           ORDER BY p.id DESC LIMIT 1) END),
                       CAST(:newValue AS text), CAST(:detail AS varchar), CAST(:userId AS integer), :changedAt, :origin
                %2$s
                """.formatted(conceptExpression, fromClause);
    }

    private jakarta.persistence.Query bind(jakarta.persistence.Query query, Change change) {
        return query
                .setParameter("thesaurusId", change.thesaurusId())
                .setParameter("element", change.element())
                .setParameter("itemKey", change.itemKey())
                .setParameter("lang", StringUtils.trimToNull(change.lang()))
                .setParameter("action", normalizeAction(change.action()))
                .setParameter("oldValue", change.oldValue())
                .setParameter("newValue", change.newValue())
                .setParameter("detail", change.detail())
                .setParameter("userId", resolveUser(change.userId()))
                .setParameter("changedAt", LocalDateTime.now())
                .setParameter("origin", StringUtils.defaultIfBlank(change.origin(), "ui"));
    }

    public static String normalizeActionPublic(String action) {
        return normalizeAction(action);
    }

    /** Les anciennes tables mélangeaient New, ADD, update, delete, DEL… */
    static String normalizeAction(String action) {
        String value = StringUtils.trimToEmpty(action).toLowerCase(Locale.ROOT);
        return switch (value) {
            case "new", "add", "insert", "create" -> "ADD";
            case "delete", "del", "remove" -> "DELETE";
            default -> "UPDATE";
        };
    }

    /**
     * @param itemKey  élément précis dans le concept (id du terme, type de note, concept cible) :
     *                 sert à retrouver l'ancienne valeur d'une modification
     */
    public record Change(
            String thesaurusId,
            String conceptId,
            String element,
            String itemKey,
            String lang,
            String action,
            String oldValue,
            String newValue,
            String detail,
            Integer userId,
            String origin
    ) {
        public static Change of(String thesaurusId, String conceptId, String element, String itemKey, String lang,
                                String action, String oldValue, String newValue, String detail, Integer userId) {
            return new Change(thesaurusId, conceptId, element, itemKey, lang, action, oldValue, newValue, detail, userId, "ui");
        }
    }
}
