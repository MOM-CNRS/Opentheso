package fr.cnrs.opentheso.concept.search.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Recherche dans toute l'instance : thésaurus où la recherche peut trouver quelque chose, en une requête pour
 * tous les thésaurus au lieu d'une par thésaurus.
 * <p>
 * Chaque requête reprend la condition sur le texte de la recherche par thésaurus
 * ({@link ConceptSearchQueryRepository}) sans les autres conditions (langue, statut, jointures) : un thésaurus
 * écarté ici n'aurait rien donné, un thésaurus gardé est ensuite cherché normalement.
 */
@Repository
public class InstanceSearchPrefilterRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public InstanceSearchPrefilterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Thésaurus ayant un libellé (préférentiel et/ou synonyme) qui répond à la recherche plein texte
     * ({@link ConceptSearchQueryRepository#searchPreferredTermsFullText}, {@code searchAltTermsFullText}).
     */
    public Set<String> withLabels(Collection<String> thesaurusIds, String value, boolean preferred, boolean synonyms) {
        if (thesaurusIds == null || thesaurusIds.isEmpty() || (!preferred && !synonyms)) {
            return Set.of();
        }
        List<String> words = ConceptSearchQueryRepository.searchWords(value);
        StringBuilder sql = new StringBuilder();
        if (preferred) {
            sql.append("SELECT t.id_thesaurus FROM term t WHERE t.id_thesaurus IN (:ids)\n")
                    .append(wordConditions("t.lexical_value_norm", words));
        }
        if (synonyms) {
            if (preferred) {
                sql.append("UNION\n");
            }
            sql.append("SELECT npt.id_thesaurus FROM non_preferred_term npt WHERE npt.id_thesaurus IN (:ids)\n")
                    .append(wordConditions("npt.lexical_value_norm", words));
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("ids", thesaurusIds)
                .addValue("value", value);
        for (int i = 0; i < words.size(); i++) {
            params.addValue("w" + i, words.get(i));
        }
        return thesauri(sql.toString(), params);
    }

    /**
     * Thésaurus ayant une collection ou une facette dont le libellé contient le texte
     * ({@link ConceptSearchQueryRepository#searchCollectionsByPrefix}, {@code searchFacetsByPrefix}).
     */
    public Set<String> withGroupOrFacetLabels(Collection<String> thesaurusIds, String value) {
        if (thesaurusIds == null || thesaurusIds.isEmpty()) {
            return Set.of();
        }
        String sql = """
                SELECT g.idthesaurus FROM concept_group_label g
                WHERE g.idthesaurus IN (:ids)
                  AND unaccent(lower(g.lexicalvalue)) LIKE '%' || unaccent(lower(:value)) || '%'
                UNION
                SELECT f.id_thesaurus FROM node_label f
                WHERE f.id_thesaurus IN (:ids)
                  AND unaccent(lower(f.lexical_value)) LIKE '%' || unaccent(lower(:value)) || '%'
                """;
        return thesauri(sql, new MapSqlParameterSource().addValue("ids", thesaurusIds).addValue("value", value));
    }

    /** Thésaurus ayant une définition qui contient tous les mots ({@link ConceptSearchQueryRepository#searchNotes}). */
    public Set<String> withDefinitions(Collection<String> thesaurusIds, String value) {
        List<String> words = ConceptSearchQueryRepository.definitionWords(value);
        if (thesaurusIds == null || thesaurusIds.isEmpty() || words.isEmpty()) {
            return Set.of();
        }
        StringBuilder sql = new StringBuilder("""
                SELECT DISTINCT n.id_thesaurus FROM note n
                WHERE n.notetypecode = 'definition'
                  AND n.id_thesaurus IN (:ids)
                """);
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("ids", thesaurusIds);
        for (int i = 0; i < words.size(); i++) {
            sql.append("  AND f_unaccent(lower(n.lexicalvalue)) LIKE '%' || f_unaccent(lower(:word")
                    .append(i).append(")) || '%'\n");
            params.addValue("word" + i, words.get(i));
        }
        return thesauri(sql.toString(), params);
    }

    /** Même condition que {@code ConceptSearchQueryRepository#wordStartConditions}. */
    static String wordConditions(String column, List<String> words) {
        if (words.isEmpty()) {
            return "  AND " + column + " ILIKE '%' || unaccent(lower(:value)) || '%'\n";
        }
        StringBuilder sql = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            String w = "unaccent(lower(:w" + i + "))";
            sql.append("  AND ").append(column).append(" LIKE '%' || ").append(w).append(" || '%'\n")
               .append("  AND ").append(column).append(" ~ ('\\m' || ").append(w).append(")\n");
        }
        return sql.toString();
    }

    private Set<String> thesauri(String sql, MapSqlParameterSource params) {
        Set<String> result = new HashSet<>();
        jdbc.query(sql, params, rs -> {
            result.add(rs.getString(1));
        });
        return result;
    }
}
