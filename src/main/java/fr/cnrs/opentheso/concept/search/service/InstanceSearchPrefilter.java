package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.search.model.ParsedSearchQuery;
import fr.cnrs.opentheso.concept.search.model.SearchClause;
import fr.cnrs.opentheso.concept.search.repository.InstanceSearchPrefilterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Recherche dans toute l'instance : avant de chercher thésaurus par thésaurus, écarte en quelques requêtes ceux
 * où la recherche ne peut rien trouver. Les thésaurus gardés sont cherchés comme avant : résultats, totaux et
 * classement ne changent pas, seul le nombre de thésaurus interrogés baisse.
 * <p>
 * Suit le chemin de {@link ConceptSearchEngine#autocomplete} : sans code, la recherche plein texte (libellés,
 * synonymes, collections, facettes) ; avec des codes, la recherche de la clause qui mène le classement
 * (les autres clauses ne font que restreindre ses résultats).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InstanceSearchPrefilter {

    private final InstanceSearchPrefilterRepository repository;

    /**
     * @return les thésaurus à chercher parmi {@code thesaurusIds}, ou {@code null} si on ne peut pas trier
     * (tous les thésaurus sont alors cherchés)
     */
    public Set<String> candidates(String query, Collection<String> thesaurusIds) {
        if (thesaurusIds == null || thesaurusIds.isEmpty() || StringUtils.isBlank(query)) {
            return null;
        }
        try {
            return find(query, thesaurusIds);
        } catch (DataAccessException e) {
            log.warn("Pré-filtre de la recherche indisponible, tous les thésaurus sont cherchés : {}", e.getMessage());
            return null;
        }
    }

    /**
     * Thésaurus ayant une définition qui répond au texte (sans code), ou {@code null} si on ne peut pas trier.
     */
    public Set<String> definitionCandidates(String text, Collection<String> thesaurusIds) {
        if (thesaurusIds == null || thesaurusIds.isEmpty() || StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return repository.withDefinitions(thesaurusIds, normalize(text));
        } catch (DataAccessException e) {
            log.warn("Pré-filtre des définitions indisponible, tous les thésaurus sont cherchés : {}", e.getMessage());
            return null;
        }
    }

    private Set<String> find(String query, Collection<String> thesaurusIds) {
        ParsedSearchQuery parsed = SearchQueryParser.parse(query);
        if (!parsed.hasOperators()) {
            // ConceptSearchEngine#autocomplete puis #autocompleteClause : le texte est normalisé deux fois
            String value = normalize(normalize(query));
            if (StringUtils.isBlank(value)) {
                return Set.of();
            }
            Set<String> found = new HashSet<>(repository.withLabels(thesaurusIds, value, true, true));
            found.addAll(repository.withGroupOrFacetLabels(thesaurusIds, value));
            return found;
        }
        if (parsed.isBlank()) {
            return Set.of();
        }
        SearchClause lead = ConceptSearchEngine.leadClause(parsed.clauses());
        String value = normalize(lead.value());
        if (StringUtils.isBlank(value)) {
            return Set.of();
        }
        // Avec des codes, collections et facettes sont écartées des résultats
        return switch (lead.mode()) {
            case FULL_TEXT -> repository.withLabels(thesaurusIds, value, true, true);
            case PREFERRED -> repository.withLabels(thesaurusIds, value, true, false);
            case SYNONYM -> repository.withLabels(thesaurusIds, value, false, true);
            case NOTE -> repository.withDefinitions(thesaurusIds, value);
            default -> null;
        };
    }

    /** Comme {@code ConceptSearchEngine#normalizeQuery}. */
    private static String normalize(String query) {
        String converted = fr.cnrs.opentheso.utils.StringUtils.convertString(query);
        return converted == null ? "" : converted.trim();
    }
}
