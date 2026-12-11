package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.search.model.ConceptSearchKind;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchMode;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchResult;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchSuggestion;
import fr.cnrs.opentheso.concept.search.model.DuplicateLabelRow;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.service.StatEventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusBarSearchServiceTest {

    @Mock
    private ConceptSearchService conceptSearchService;
    @Mock
    private ConceptSearchHydrationService conceptSearchHydrationService;
    @Mock
    private ConceptSearchReadService conceptSearchReadService;
    @Mock
    private AuthenticatedUserSource authenticatedUserSource;
    @Mock
    private StatEventService statEventService;

    private ThesaurusBarSearchService service;

    @BeforeEach
    void setUp() {
        service = new ThesaurusBarSearchService(
                conceptSearchService, conceptSearchHydrationService, conceptSearchReadService,
                authenticatedUserSource, statEventService);
    }

    @Test
    void duplicates_listEveryConceptOfEachSharedLabelSideBySide() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptSearchReadService.findDuplicateLabelRows("TH1", "fr")).thenReturn(List.of(
                new DuplicateLabelRow("apocalypse", "C1", true, "Apocalypse"),
                new DuplicateLabelRow("apocalypse", "C2", true, "apocalypse"),
                new DuplicateLabelRow("boxe", "C3", true, "boxe"),
                new DuplicateLabelRow("boxe", "C4", false, "boxe")));
        when(conceptSearchHydrationService.hydrateAll(List.of("C1", "C2", "C3", "C4"), "TH1", "fr")).thenReturn(List.of(
                new ConceptSearchResult("TH1", "C1", "Apocalypse", "fr", false, List.of(), List.of("Bible"), List.of()),
                new ConceptSearchResult("TH1", "C2", "apocalypse", "fr", true, List.of(), List.of("genre littéraire"), List.of()),
                new ConceptSearchResult("TH1", "C3", "boxe", "fr", false, List.of(), List.of("sport"), List.of()),
                new ConceptSearchResult("TH1", "C4", "pugilat", "fr", false, List.of("boxe"), List.of("combat"), List.of())));

        var response = service.programmed("TH1", "fr", "duplicates", 0, 24);

        assertEquals(4, response.total());
        assertEquals(List.of("C1", "C2", "C3", "C4"), response.hits().stream().map(h -> h.id()).toList());
        assertEquals("Apocalypse", response.hits().get(1).group());
        assertEquals("genre littéraire", response.hits().get(1).path());
        assertTrue(response.hits().get(1).deprecated());
        // Le synonyme en doublon est montré sur le concept qui le porte (libellé : son préférentiel)
        assertEquals("pugilat", response.hits().get(3).label());
        assertEquals("alt", response.hits().get(3).match());
        assertEquals("boxe", response.hits().get(3).via());
        assertEquals("boxe", response.hits().get(3).group());
    }

    @Test
    void duplicates_pageNeverSplitsAGroup() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptSearchReadService.findDuplicateLabelRows("TH1", "fr")).thenReturn(List.of(
                new DuplicateLabelRow("a", "C1", true, "a"),
                new DuplicateLabelRow("a", "C2", true, "a"),
                new DuplicateLabelRow("a", "C3", false, "a"),
                new DuplicateLabelRow("b", "C4", true, "b"),
                new DuplicateLabelRow("b", "C5", true, "b")));
        when(conceptSearchHydrationService.hydrateAll(anyList(), eq("TH1"), eq("fr"))).thenReturn(List.of());

        var response = service.programmed("TH1", "fr", "duplicates", 0, 2);

        assertEquals(5, response.total());
        assertEquals(List.of("C1", "C2", "C3"), response.hits().stream().map(h -> h.id()).toList());
    }

    @Test
    void duplicates_needAConcreteLanguage() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);

        var response = service.programmed("TH1", "all", "duplicates", 0, 24);

        assertEquals(0, response.total());
        verify(conceptSearchReadService, never()).findDuplicateLabelRows(eq("TH1"), isNull());
    }

    @Test
    void suggest_capsWindowAndKeepsMatchKind() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        List<ConceptSearchSuggestion> all = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            all.add(new ConceptSearchSuggestion("C" + i, "Label " + i, "", ConceptSearchKind.CONCEPT, false));
        }
        all.set(1, new ConceptSearchSuggestion("C1", "Bronze", "âge du bronze", ConceptSearchKind.ALT_LABEL, false));
        when(conceptSearchService.autocomplete("bron", ConceptSearchMode.FULL_TEXT, "TH1", "fr", false))
                .thenReturn(all);
        when(conceptSearchHydrationService.hydrateAll(anyList(), eq("TH1"), eq("fr"))).thenReturn(List.of(
                new ConceptSearchResult("TH1", "C1", "Bronze", "fr", false, List.of("âge du bronze"), List.of("Métal"), List.of())
        ));

        var response = service.suggest("TH1", "fr", " bron ", ConceptSearchMode.FULL_TEXT);

        assertEquals(15, response.total());
        assertEquals(ThesaurusBarSearchService.SUGGEST_LIMIT, response.hits().size());
        assertEquals("alt", response.hits().get(1).kind());
        assertEquals("âge du bronze", response.hits().get(1).via());
        assertEquals("Métal", response.hits().get(1).path());
    }

    @Test
    void suggest_allLanguagesSkipsHydration() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(false);
        when(conceptSearchService.autocomplete("or", ConceptSearchMode.EXACT, "TH1", null, true)).thenReturn(List.of(
                new ConceptSearchSuggestion("C9", "Or", "", ConceptSearchKind.CONCEPT, true)
        ));

        var response = service.suggest("TH1", "all", "or", ConceptSearchMode.EXACT);

        assertEquals(1, response.hits().size());
        assertTrue(response.hits().get(0).deprecated());
        assertEquals("", response.hits().get(0).path());
        verify(conceptSearchHydrationService, never()).hydrateAll(anyList(), eq("TH1"), isNull());
        verify(statEventService, never()).logSearchNoResult(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void suggest_logsWhenNoResult() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptSearchService.autocomplete("xyzzy", ConceptSearchMode.FULL_TEXT, "TH1", "fr", false))
                .thenReturn(List.of());

        service.suggest("TH1", "fr", "xyzzy", ConceptSearchMode.FULL_TEXT);

        verify(statEventService).logSearchNoResult("xyzzy", 0, "TH1", null, "fr");
    }

    @Test
    void search_logsAppliedResults() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptSearchService.autocomplete("bronze", ConceptSearchMode.FULL_TEXT, "TH1", "fr", false))
                .thenReturn(List.of(new ConceptSearchSuggestion("C1", "Bronze", "", ConceptSearchKind.CONCEPT, false)));

        service.search("TH1", "fr", "bronze", ConceptSearchMode.FULL_TEXT, 0, 24);

        verify(statEventService).logSearchApplied("bronze", 1, "TH1", null, "fr");
    }

    @Test
    void search_returnsEmptyWithoutQuery() {
        var response = service.search("TH1", "fr", "  ", ConceptSearchMode.NOTE, 0, 24);

        assertTrue(response.hits().isEmpty());
        assertEquals("NOTE", response.mode());
        verify(conceptSearchService, never()).autocomplete(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyBoolean()
        );
    }

    @Test
    void programmed_hiddenWhenAnonymous() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(false);

        var response = service.programmed("TH1", "fr", "deprecated", 0, 24);

        assertTrue(response.hits().isEmpty());
        verify(conceptSearchService, never()).searchDeprecated("TH1", "fr");
    }

    @Test
    void programmed_pagesDeprecatedConcepts() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptSearchService.searchDeprecated("TH1", "fr")).thenReturn(List.of(
                new ConceptSearchResult("TH1", "A", "Alpha", "fr", true, List.of(), List.of("Racine"), List.of()),
                new ConceptSearchResult("TH1", "B", "Beta", "fr", true, List.of(), List.of(), List.of())
        ));

        var response = service.programmed("TH1", "fr", "deprecated", 1, 1);

        assertEquals(2, response.total());
        assertEquals(1, response.hits().size());
        assertEquals("B", response.hits().get(0).id());
        assertEquals("deprecated", response.title());
    }

    @Test
    void previewWithDefinitions_addsDefinitionsLast_withoutRepeatingAConcept() {
        when(conceptSearchService.autocomplete("art", ConceptSearchMode.FULL_TEXT, "TH1", null, true)).thenReturn(List.of(
                new ConceptSearchSuggestion("C1", "Art", "", ConceptSearchKind.CONCEPT, false),
                new ConceptSearchSuggestion("C1", "Art (en)", "", ConceptSearchKind.CONCEPT, false),
                new ConceptSearchSuggestion("C2", "Beaux-arts", "arts", ConceptSearchKind.ALT_LABEL, false)));
        when(conceptSearchService.autocomplete("art", ConceptSearchMode.NOTE, "TH1", null, true)).thenReturn(List.of(
                new ConceptSearchSuggestion("C2", "Beaux-arts", "", ConceptSearchKind.CONCEPT, false),
                new ConceptSearchSuggestion("C3", "Musée", "", ConceptSearchKind.CONCEPT, false),
                new ConceptSearchSuggestion("C3", "Museum", "", ConceptSearchKind.CONCEPT, false)));

        var response = service.previewWithDefinitions("TH1", "all", " art ", 10, true);

        assertEquals(3, response.total());
        assertEquals(List.of("C1", "C2", "C3"), response.hits().stream().map(h -> h.id()).toList());
        assertEquals(List.of("", "arts", "note"), response.hits().stream().map(h -> h.via()).toList());
    }

    @Test
    void previewWithDefinitions_skipsLabelsThatWouldGiveNothing() {
        when(conceptSearchService.autocomplete("art", ConceptSearchMode.NOTE, "TH1", null, true)).thenReturn(List.of(
                new ConceptSearchSuggestion("C3", "Musée", "", ConceptSearchKind.CONCEPT, false)));

        var response = service.previewWithDefinitions("TH1", null, "art", 10, false);

        assertEquals(1, response.total());
        verify(conceptSearchService, never()).autocomplete("art", ConceptSearchMode.FULL_TEXT, "TH1", null, true);
    }
}
