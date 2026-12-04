package fr.cnrs.opentheso.publichome.persistence;

import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Définition et première image des concepts trouvés : deux requêtes par thésaurus, quelle que soit la page. */
@Repository
public class PublicSearchEnrichmentRepository {

    private static final String DEFINITIONS_SQL = """
            SELECT DISTINCT ON (COALESCE(n.identifier, n.id_concept))
                   COALESCE(n.identifier, n.id_concept) AS concept_id, n.lexicalvalue
            FROM note n
            WHERE n.id_thesaurus = :thesaurusId
              AND n.notetypecode = 'definition'
              AND COALESCE(n.identifier, n.id_concept) IN (:ids)
            ORDER BY COALESCE(n.identifier, n.id_concept),
                     CASE WHEN :lang IS NOT NULL AND LOWER(n.lang) = LOWER(:lang) THEN 0 ELSE 1 END,
                     n.id
            """;

    private static final String IMAGES_SQL = """
            SELECT DISTINCT ON (i.id_concept) i.id_concept, i.external_uri
            FROM external_images i
            WHERE i.id_thesaurus = :thesaurusId
              AND i.id_concept IN (:ids)
              AND COALESCE(TRIM(i.external_uri), '') <> ''
            ORDER BY i.id_concept, i.id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public PublicSearchEnrichmentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Définition dans la langue demandée de préférence, sinon dans une autre langue. */
    public Map<String, String> definitions(String thesaurusId, Collection<String> conceptIds, String lang) {
        if (StringUtils.isBlank(thesaurusId) || conceptIds == null || conceptIds.isEmpty()) {
            return Map.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("thesaurusId", thesaurusId)
                .addValue("ids", conceptIds)
                .addValue("lang", StringUtils.isBlank(lang) ? null : lang, java.sql.Types.VARCHAR);
        Map<String, String> result = new HashMap<>();
        jdbc.query(DEFINITIONS_SQL, params, rs -> {
            result.put(rs.getString("concept_id"), rs.getString("lexicalvalue"));
        });
        return result;
    }

    public Map<String, String> firstImages(String thesaurusId, Collection<String> conceptIds) {
        if (StringUtils.isBlank(thesaurusId) || conceptIds == null || conceptIds.isEmpty()) {
            return Map.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("thesaurusId", thesaurusId)
                .addValue("ids", conceptIds);
        Map<String, String> result = new HashMap<>();
        jdbc.query(IMAGES_SQL, params, rs -> {
            result.put(rs.getString("id_concept"), rs.getString("external_uri"));
        });
        return result;
    }
}
