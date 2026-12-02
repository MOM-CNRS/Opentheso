package fr.cnrs.opentheso.concept.io.rdf;

import fr.cnrs.opentheso.concept.io.model.SkosLotAttachMode;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Requêtes propres à l'import SKOS ponctuel d'un lot de concepts dans un thésaurus existant :
 * détection des identifiants déjà pris et rattachement hiérarchique après écriture.
 */
@Repository
public class ConceptSkosLotPersistence {

    private static final String BROADER_ROLES = "('BT','BTG','BTI','BTP')";
    private static final String NARROWER_ROLES = "('NT','NTG','NTI','NTP')";

    private final NamedParameterJdbcTemplate jdbc;

    public ConceptSkosLotPersistence(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Identifiants du lot déjà présents dans le thésaurus. */
    public Set<String> existingConceptIds(String thesaurusId, Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return new HashSet<>();
        }
        var params = new MapSqlParameterSource()
                .addValue("t", thesaurusId)
                .addValue("ids", ids);
        return new HashSet<>(jdbc.queryForList(
                "SELECT id_concept FROM concept WHERE id_thesaurus = :t AND id_concept IN (:ids)",
                params, String.class));
    }

    /**
     * Rattache les concepts que l'on vient d'importer.
     * <ol>
     *   <li>supprime les relations du lot vers des concepts absents du thésaurus ;</li>
     *   <li>en mode {@code PARENT} / {@code ROOT}, coupe les liens hiérarchiques vers l'extérieur du lot
     *       (le lot devient une branche autonome) ;</li>
     *   <li>en mode {@code PARENT}, place sous le concept cible les têtes du lot (sans générique) ;</li>
     *   <li>ajoute les relations réciproques (NT du générique existant, RT symétrique…) ;</li>
     *   <li>recalcule {@code top_concept} pour les concepts du lot.</li>
     * </ol>
     */
    @Transactional
    public void attachImported(String thesaurusId, Collection<String> importedIds,
                               SkosLotAttachMode mode, String parentId) {
        if (importedIds == null || importedIds.isEmpty()) {
            return;
        }
        var params = new MapSqlParameterSource()
                .addValue("t", thesaurusId)
                .addValue("ids", importedIds)
                .addValue("parent", parentId);

        jdbc.update("""
                DELETE FROM hierarchical_relationship h
                WHERE h.id_thesaurus = :t
                  AND h.id_concept1 IN (:ids)
                  AND NOT EXISTS (SELECT 1 FROM concept c
                                  WHERE c.id_thesaurus = h.id_thesaurus AND c.id_concept = h.id_concept2)
                """, params);

        if (mode != SkosLotAttachMode.FILE) {
            jdbc.update("""
                    DELETE FROM hierarchical_relationship h
                    WHERE h.id_thesaurus = :t
                      AND h.id_concept1 IN (:ids)
                      AND h.id_concept2 NOT IN (:ids)
                      AND (h.role IN %s OR h.role IN %s)
                    """.formatted(BROADER_ROLES, NARROWER_ROLES), params);
        }

        if (mode == SkosLotAttachMode.PARENT && parentId != null && !parentId.isBlank()) {
            jdbc.update("""
                    INSERT INTO hierarchical_relationship (id_concept1, id_thesaurus, role, id_concept2)
                    SELECT c.id_concept, c.id_thesaurus, 'BT', :parent
                    FROM concept c
                    WHERE c.id_thesaurus = :t
                      AND c.id_concept IN (:ids)
                      AND c.id_concept <> :parent
                      AND EXISTS (SELECT 1 FROM concept p WHERE p.id_thesaurus = :t AND p.id_concept = :parent)
                      AND NOT EXISTS (SELECT 1 FROM hierarchical_relationship h
                                      WHERE h.id_thesaurus = c.id_thesaurus
                                        AND h.id_concept1 = c.id_concept
                                        AND h.role IN %s)
                    ON CONFLICT DO NOTHING
                    """.formatted(BROADER_ROLES), params);
        }

        jdbc.update("""
                INSERT INTO hierarchical_relationship (id_concept1, id_thesaurus, role, id_concept2)
                SELECT h.id_concept2, h.id_thesaurus,
                       CASE h.role
                           WHEN 'BT' THEN 'NT'   WHEN 'NT' THEN 'BT'
                           WHEN 'BTG' THEN 'NTG' WHEN 'NTG' THEN 'BTG'
                           WHEN 'BTI' THEN 'NTI' WHEN 'NTI' THEN 'BTI'
                           WHEN 'BTP' THEN 'NTP' WHEN 'NTP' THEN 'BTP'
                           WHEN 'RHP' THEN 'RPO' WHEN 'RPO' THEN 'RHP'
                           ELSE 'RT'
                       END,
                       h.id_concept1
                FROM hierarchical_relationship h
                WHERE h.id_thesaurus = :t
                  AND h.id_concept1 IN (:ids)
                  AND h.role IN ('BT','NT','BTG','NTG','BTI','NTI','BTP','NTP','RT','RHP','RPO')
                ON CONFLICT DO NOTHING
                """, params);

        jdbc.update("""
                UPDATE concept c
                SET top_concept = NOT EXISTS (SELECT 1 FROM hierarchical_relationship h
                                              WHERE h.id_thesaurus = c.id_thesaurus
                                                AND h.id_concept1 = c.id_concept
                                                AND h.role IN %s)
                WHERE c.id_thesaurus = :t AND c.id_concept IN (:ids)
                """.formatted(BROADER_ROLES), params);
    }
}
