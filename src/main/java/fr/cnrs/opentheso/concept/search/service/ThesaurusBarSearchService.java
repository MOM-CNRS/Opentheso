package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.search.model.ConceptSearchMode;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchResult;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchSuggestion;
import fr.cnrs.opentheso.concept.search.model.DuplicateLabelRow;
import fr.cnrs.opentheso.concept.search.model.ParsedSearchQuery;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchHit;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchResponse;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.service.StatEventService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ThesaurusBarSearchService {

    public static final int SUGGEST_LIMIT = 12;
    public static final int DEFAULT_PAGE = 24;
    public static final int MAX_PAGE = 80;

    private final ConceptSearchService conceptSearchService;
    private final ConceptSearchHydrationService conceptSearchHydrationService;
    private final ConceptSearchReadService conceptSearchReadService;
    private final AuthenticatedUserSource authenticatedUserSource;
    private final StatEventService statEventService;

    @Transactional(readOnly = true)
    public ThesaurusBarSearchResponse suggest(String thesaurusId, String lang, String query, ConceptSearchMode mode) {
        ThesaurusBarSearchResponse response = page(thesaurusId, lang, query, mode, 0, SUGGEST_LIMIT);
        if (response.total() == 0 && StringUtils.length(response.query()) >= 3) {
            statEventService.logSearchNoResult(response.query(), 0, thesaurusId, null, resolveLang(lang));
        }
        return response;
    }

    @Transactional(readOnly = true)
    public ThesaurusBarSearchResponse search(
            String thesaurusId,
            String lang,
            String query,
            ConceptSearchMode mode,
            int offset,
            int limit
    ) {
        ThesaurusBarSearchResponse response = page(thesaurusId, lang, query, mode, offset, limit);
        if (offset == 0 && StringUtils.isNotBlank(response.query())) {
            if (response.total() == 0) {
                statEventService.logSearchNoResult(
                        response.query(), 0, thesaurusId, null, resolveLang(lang));
            } else {
                statEventService.logSearchApplied(
                        response.query(), response.total(), thesaurusId, null, resolveLang(lang));
            }
        }
        return response;
    }

    public void logSuggestionSelected(String thesaurusId, String lang, String query, String selectedLabel) {
        if (StringUtils.isBlank(thesaurusId) || StringUtils.isBlank(query) || StringUtils.isBlank(selectedLabel)) {
            return;
        }
        statEventService.logSearchResultSelected(
                query.trim(), selectedLabel.trim(), thesaurusId, null, resolveLang(lang));
    }

    @Transactional(readOnly = true)
    public ThesaurusBarSearchResponse programmed(String thesaurusId, String lang, String kind, int offset, int limit) {
        if (!authenticatedUserSource.isLoggedIn() || StringUtils.isBlank(thesaurusId) || StringUtils.isBlank(kind)) {
            return ThesaurusBarSearchResponse.empty("", "PROGRAMMED");
        }
        String resolved = resolveLang(lang);
        if ("duplicates".equals(kind.trim().toLowerCase(Locale.ROOT))) {
            return duplicates(thesaurusId, resolved, offset, limit);
        }
        List<ConceptSearchResult> results = switch (kind.trim().toLowerCase(Locale.ROOT)) {
            case "deprecated" -> conceptSearchService.searchDeprecated(thesaurusId, resolved);
            case "polyhierarchy" -> conceptSearchService.searchPolyhierarchy(thesaurusId, resolved);
            case "multi-groups" -> conceptSearchService.searchMultiGroups(thesaurusId, resolved);
            case "without-groups" -> conceptSearchService.searchWithoutGroups(thesaurusId, resolved);
            case "forbidden" -> conceptSearchService.searchForbiddenRelationships(thesaurusId, resolved);
            default -> List.of();
        };
        int from = Math.max(0, offset);
        int size = clamp(limit, DEFAULT_PAGE);
        int to = Math.min(results.size(), from + size);
        List<ThesaurusBarSearchHit> hits = new ArrayList<>();
        if (from < results.size()) {
            for (ConceptSearchResult result : results.subList(from, to)) {
                hits.add(fromResult(result));
            }
        }
        return new ThesaurusBarSearchResponse("", "PROGRAMMED", kind.trim().toLowerCase(Locale.ROOT), results.size(), hits);
    }

    /**
     * Doublons : chaque concept qui partage un libellé avec un autre, groupés par libellé, pour pouvoir les comparer.
     * Le total compte les lignes (un concept apparaît dans chaque groupe dont il porte le libellé).
     */
    private ThesaurusBarSearchResponse duplicates(String thesaurusId, String lang, int offset, int limit) {
        // Les doublons se comparent dans une langue précise (pas « toutes les langues »)
        if (StringUtils.isBlank(lang)) {
            return new ThesaurusBarSearchResponse("", "PROGRAMMED", "duplicates", 0, List.of());
        }
        List<DuplicateLabelRow> rows = conceptSearchReadService.findDuplicateLabelRows(thesaurusId, lang);
        int from = Math.max(0, offset);
        int to = Math.min(rows.size(), from + clamp(limit, DEFAULT_PAGE));
        // Une page ne coupe pas un groupe : tous les concepts d'un même libellé arrivent ensemble
        while (to > from && to < rows.size() && rows.get(to).key().equals(rows.get(to - 1).key())) {
            to++;
        }
        if (from >= rows.size()) {
            return new ThesaurusBarSearchResponse("", "PROGRAMMED", "duplicates", rows.size(), List.of());
        }
        List<DuplicateLabelRow> pageRows = rows.subList(from, to);
        // Libellé affiché pour le groupe : le premier préférentiel, sinon le premier synonyme (lignes déjà triées)
        Map<String, String> groupLabels = new LinkedHashMap<>();
        for (DuplicateLabelRow row : rows) {
            groupLabels.putIfAbsent(row.key(), row.label());
        }
        Map<String, ConceptSearchResult> concepts = new LinkedHashMap<>();
        for (ConceptSearchResult result : conceptSearchHydrationService.hydrateAll(
                pageRows.stream().map(DuplicateLabelRow::conceptId).distinct().toList(), thesaurusId, lang)) {
            concepts.putIfAbsent(result.conceptId(), result);
        }
        List<ThesaurusBarSearchHit> hits = new ArrayList<>(pageRows.size());
        for (DuplicateLabelRow row : pageRows) {
            ConceptSearchResult concept = concepts.get(row.conceptId());
            hits.add(new ThesaurusBarSearchHit(
                    row.conceptId(),
                    concept == null || StringUtils.isBlank(concept.preferredLabel()) ? row.label() : concept.preferredLabel(),
                    "concept",
                    row.preferred() ? "" : row.label(),
                    concept != null && concept.deprecated(),
                    concept == null ? "" : joinPath(concept.broaderTerms()),
                    groupLabels.get(row.key()),
                    row.preferred() ? "pref" : "alt"));
        }
        return new ThesaurusBarSearchResponse("", "PROGRAMMED", "duplicates", rows.size(), hits);
    }

    /**
     * Aperçu pour la recherche dans toute l'instance : premiers résultats et total, sans journaliser
     * de statistique par thésaurus, en mode visiteur (comme un thésaurus public consulté sans compte).
     */
    @Transactional(readOnly = true)
    public ThesaurusBarSearchResponse preview(String thesaurusId, String lang, String query, int limit) {
        return page(thesaurusId, lang, query, ConceptSearchMode.FULL_TEXT, 0, limit, true, true);
    }

    /**
     * Comme {@link #preview}, avec ensuite les concepts trouvés seulement dans leur définition
     * ({@code via = "note"}). Un concept déjà trouvé par son nom ou un synonyme n'est pas répété.
     *
     * @param labels cherche aussi dans les libellés ({@code false} : on sait qu'ils ne donneraient rien)
     */
    @Transactional(readOnly = true)
    public ThesaurusBarSearchResponse previewWithDefinitions(
            String thesaurusId, String lang, String query, int limit, boolean labels) {
        String trimmed = StringUtils.trimToEmpty(query);
        String resolved = resolveLang(lang);
        List<ConceptSearchSuggestion> all = labels
                ? distinctConcepts(conceptSearchService.autocomplete(
                        trimmed, ConceptSearchMode.FULL_TEXT, thesaurusId, resolved, true))
                : new ArrayList<>();
        Set<String> known = new HashSet<>();
        all.stream().filter(item -> !item.isGroup() && !item.isFacet())
                .forEach(item -> known.add(item.conceptId()));
        int firstDefinition = all.size();
        for (ConceptSearchSuggestion suggestion : conceptSearchService.autocomplete(
                trimmed, ConceptSearchMode.NOTE, thesaurusId, resolved, true)) {
            if (known.add(suggestion.conceptId())) {
                all.add(suggestion);
            }
        }
        List<ConceptSearchSuggestion> window = all.subList(0, Math.min(all.size(), clamp(limit, DEFAULT_PAGE)));
        Map<String, ConceptSearchResult> hydrated = hydrate(window, thesaurusId, resolved);
        List<ThesaurusBarSearchHit> hits = new ArrayList<>(window.size());
        for (int i = 0; i < window.size(); i++) {
            ConceptSearchSuggestion suggestion = window.get(i);
            hits.add(fromSuggestion(suggestion, hydrated.get(suggestion.conceptId()), i >= firstDefinition));
        }
        return new ThesaurusBarSearchResponse(trimmed, ConceptSearchMode.FULL_TEXT.name(), "", all.size(), hits);
    }

    /** Toutes langues : un concept trouvé dans plusieurs langues ne compte qu'une fois. */
    private static List<ConceptSearchSuggestion> distinctConcepts(List<ConceptSearchSuggestion> suggestions) {
        Map<String, ConceptSearchSuggestion> byConcept = new LinkedHashMap<>();
        for (ConceptSearchSuggestion suggestion : suggestions) {
            String key = StringUtils.defaultIfBlank(suggestion.conceptId(), String.valueOf(byConcept.size()));
            byConcept.putIfAbsent(key, suggestion);
        }
        return new ArrayList<>(byConcept.values());
    }

    private ThesaurusBarSearchResponse page(
            String thesaurusId,
            String lang,
            String query,
            ConceptSearchMode mode,
            int offset,
            int limit
    ) {
        return page(thesaurusId, lang, query, mode, offset, limit, !authenticatedUserSource.isLoggedIn(), false);
    }

    private ThesaurusBarSearchResponse page(
            String thesaurusId,
            String lang,
            String query,
            ConceptSearchMode mode,
            int offset,
            int limit,
            boolean anonymous,
            boolean distinctConcepts
    ) {
        ConceptSearchMode active = mode == null ? ConceptSearchMode.FULL_TEXT : mode;
        String trimmed = StringUtils.trimToEmpty(query);
        if (StringUtils.isBlank(thesaurusId) || StringUtils.isBlank(trimmed)) {
            return ThesaurusBarSearchResponse.empty(trimmed, active.name());
        }
        String resolved = resolveLang(lang);
        ParsedSearchQuery parsed = SearchQueryParser.parse(trimmed);
        boolean viaNote = active == ConceptSearchMode.NOTE
                || parsed.clauses().stream().anyMatch(clause -> clause.mode() == ConceptSearchMode.NOTE);
        List<ConceptSearchSuggestion> all = conceptSearchService.autocomplete(
                trimmed,
                active,
                thesaurusId,
                resolved,
                anonymous
        );
        if (distinctConcepts) {
            all = distinctConcepts(all);
        }
        int from = Math.max(0, offset);
        int size = clamp(limit, DEFAULT_PAGE);
        int to = Math.min(all.size(), from + size);
        List<ConceptSearchSuggestion> window = from >= all.size() ? List.of() : all.subList(from, to);
        Map<String, ConceptSearchResult> hydrated = hydrate(window, thesaurusId, resolved);
        List<ThesaurusBarSearchHit> hits = new ArrayList<>(window.size());
        for (ConceptSearchSuggestion suggestion : window) {
            hits.add(fromSuggestion(suggestion, hydrated.get(suggestion.conceptId()), viaNote));
        }
        return new ThesaurusBarSearchResponse(trimmed, active.name(), "", all.size(), hits);
    }

    private Map<String, ConceptSearchResult> hydrate(
            List<ConceptSearchSuggestion> suggestions,
            String thesaurusId,
            String lang
    ) {
        if (StringUtils.isBlank(lang) || suggestions.isEmpty()) {
            return Map.of();
        }
        List<String> ids = suggestions.stream()
                .filter(item -> item.isConcept() || item.isAltLabelMatch())
                .map(ConceptSearchSuggestion::conceptId)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<String, ConceptSearchResult> byId = new LinkedHashMap<>();
        for (ConceptSearchResult result : conceptSearchHydrationService.hydrateAll(ids, thesaurusId, lang)) {
            if (result != null && StringUtils.isNotBlank(result.conceptId())) {
                byId.putIfAbsent(result.conceptId(), result);
            }
        }
        return byId;
    }

    private static ThesaurusBarSearchHit fromSuggestion(
            ConceptSearchSuggestion suggestion,
            ConceptSearchResult hydrated,
            boolean viaNote
    ) {
        String label = StringUtils.defaultIfBlank(
                suggestion.preferredLabel(),
                hydrated == null ? "" : hydrated.preferredLabel()
        );
        String via = "";
        if (suggestion.isAltLabelMatch()) {
            via = StringUtils.defaultString(suggestion.altLabel());
        } else if (viaNote) {
            via = "note";
        }
        boolean deprecated = suggestion.deprecated() || (hydrated != null && hydrated.deprecated());
        String path = hydrated == null ? "" : joinPath(hydrated.broaderTerms());
        return new ThesaurusBarSearchHit(suggestion.conceptId(), label, kindOf(suggestion), via, deprecated, path);
    }

    private static ThesaurusBarSearchHit fromResult(ConceptSearchResult result) {
        return new ThesaurusBarSearchHit(
                result.conceptId(),
                StringUtils.defaultString(result.preferredLabel()),
                "concept",
                "",
                result.deprecated(),
                joinPath(result.broaderTerms())
        );
    }

    private static String kindOf(ConceptSearchSuggestion suggestion) {
        if (suggestion.isGroup()) {
            return "group";
        }
        if (suggestion.isFacet()) {
            return "facet";
        }
        if (suggestion.isAltLabelMatch()) {
            return "alt";
        }
        return "concept";
    }

    private static String joinPath(List<String> broaderTerms) {
        if (broaderTerms == null || broaderTerms.isEmpty()) {
            return "";
        }
        return String.join(" · ", broaderTerms);
    }

    private static String resolveLang(String lang) {
        if (StringUtils.isBlank(lang) || "all".equalsIgnoreCase(lang)) {
            return null;
        }
        return lang;
    }

    private static int clamp(int limit, int fallback) {
        int size = limit > 0 ? limit : fallback;
        return Math.min(size, MAX_PAGE);
    }
}
