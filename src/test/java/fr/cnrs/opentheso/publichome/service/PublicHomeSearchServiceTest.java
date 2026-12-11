package fr.cnrs.opentheso.publichome.service;

import fr.cnrs.opentheso.concept.search.model.InstanceSearchGroup;
import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchHit;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import fr.cnrs.opentheso.publichome.model.PublicSearchHit;
import fr.cnrs.opentheso.publichome.model.PublicSearchResponse;
import fr.cnrs.opentheso.publichome.persistence.PublicSearchEnrichmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicHomeSearchServiceTest {

    @Mock private InstanceConceptSearchService instanceSearch;
    @Mock private PublicSearchEnrichmentRepository enrichment;

    private PublicHomeSearchService service() {
        return new PublicHomeSearchService(instanceSearch, enrichment);
    }

    private static InstanceSearchResponse response() {
        return new InstanceSearchResponse("amphore", "", "", 7, 3, List.of(
                new InstanceSearchGroup("TH1", "Démo", "Archéologie", "", 5, List.of(
                        new ThesaurusBarSearchHit("C2", "Amphore vinaire", "concept", "", false, "Vase · Amphore"),
                        new ThesaurusBarSearchHit("C9", "Dolium", "concept", "note", false, "Vase"),
                        new ThesaurusBarSearchHit("G1", "Céramique", "group", "", false, ""),
                        new ThesaurusBarSearchHit("C1", "Amphore", "concept", "", false, "Vase"))),
                new InstanceSearchGroup("TH2", "Musée", "Art", "", 2, List.of(
                        new ThesaurusBarSearchHit("M1", "Amphoriskos", "alt", "petite amphore", false, ""),
                        new ThesaurusBarSearchHit("M2", "Amphore", "concept", "", true, "")))));
    }

    @Test
    void flattensAndRanks_exactFirst_thenNameSynonymDefinition_deprecatedLast() {
        when(instanceSearch.search("amphore", "fr", "fr", 10, true)).thenReturn(response());
        when(enrichment.definitions(eq("TH1"), anyCollection(), eq("fr"))).thenReturn(Map.of("C1", "<p>Grand <b>vase</b> à deux anses</p>"));
        when(enrichment.firstImages(eq("TH1"), anyCollection())).thenReturn(Map.of("C1", "https://img/1.jpg"));
        when(enrichment.definitions(eq("TH2"), anyCollection(), eq("fr"))).thenReturn(Map.of());
        when(enrichment.firstImages(eq("TH2"), anyCollection())).thenReturn(Map.of());

        PublicSearchResponse result = service().search("amphore", "all", "fr", "fr", List.of(), "", 10);

        assertEquals(List.of("C1", "C2", "M1", "C9", "M2"), result.hits().stream().map(PublicSearchHit::conceptId).toList(),
                "identique d'abord, puis nom, synonyme, définition ; collection écartée ; déprécié en dernier");
        PublicSearchHit amphore = result.hits().get(0);
        assertEquals("Grand vase à deux anses", amphore.definition(), "texte brut");
        assertEquals("https://img/1.jpg", amphore.image());
        assertEquals("Démo", amphore.thesaurusName());
        assertEquals("alt", result.hits().get(2).match());
        assertEquals("petite amphore", result.hits().get(2).via());
        assertEquals("def", result.hits().get(3).match());
        assertEquals(7, result.total());
        assertEquals(2, result.thesauri().size());
        assertTrue(result.truncated(), "TH1 annonce 5 résultats pour 4 lus");
    }

    @Test
    void thesaurusFilter_keepsCountsOfAllThesauri_butOnlySelectedHits() {
        when(instanceSearch.search("amphore", "all", "fr", 10, true)).thenReturn(response());
        when(enrichment.definitions(eq("TH2"), anyCollection(), eq(null))).thenReturn(Map.of());
        when(enrichment.firstImages(eq("TH2"), anyCollection())).thenReturn(Map.of());

        PublicSearchResponse result = service().search("amphore", "all", "all", "fr", List.of("TH2"), "", 10);

        assertEquals(List.of("M1", "M2"), result.hits().stream().map(PublicSearchHit::conceptId).toList());
        assertEquals(2, result.thesauri().size(), "le filtre garde la liste complète pour les cases à cocher");
        assertEquals(2, result.total());
        verify(enrichment, never()).definitions(eq("TH1"), anyCollection(), eq(null));
    }

    @Test
    void compose_translatesScopeAndDomainIntoSearchCodes() {
        assertEquals("pref:amphore", PublicHomeSearchService.compose("amphore", "pref", ""));
        assertEquals("def:vase à deux anses", PublicHomeSearchService.compose(" vase  à deux anses ", "def", null));
        assertEquals("alt:x domaine:\"Histoire de l'art\"", PublicHomeSearchService.compose("x", "alt", "Histoire de l'art"));
        assertEquals("def:anse", PublicHomeSearchService.compose("def:anse", "pref", ""), "un code tapé l'emporte");
        assertEquals("amphore", PublicHomeSearchService.compose("amphore", "all", ""));
        assertEquals("a domaine:\"Archeo\"", PublicHomeSearchService.compose("a", "", "Arch\"eo"), "pas de guillemet injecté");
    }

    @Test
    void snippet_cutsLongDefinitionsOnAWord() {
        String longText = "mot ".repeat(100);
        String cut = PublicHomeSearchService.snippet(longText);
        assertTrue(cut.length() <= PublicHomeSearchService.DEFINITION_MAX + 1);
        assertTrue(cut.endsWith("…"));
        assertFalse(cut.contains("  "));
        assertEquals("", PublicHomeSearchService.snippet(null));
    }

    @Test
    void plainText_dropsCodes() {
        assertEquals("amphore", PublicHomeSearchService.plainText("pref:Amphore"));
        assertEquals("ecuelle a anses", PublicHomeSearchService.plainText("Écuelle à anses"));
    }

    @Test
    void noGroups_emptyResponse() {
        when(instanceSearch.search("zz", null, "fr", 10, true))
                .thenReturn(InstanceSearchResponse.empty("zz", "", "", 3));
        PublicSearchResponse result = service().search("zz", "all", null, "fr", null, null, 10);
        assertTrue(result.hits().isEmpty());
        assertEquals(3, result.searchedCount());
    }

    @Test
    void definitionsAreAddedOnlyWhenSearchingEverywhere() {
        when(instanceSearch.search("pref:art", "fr", "fr", 10, false))
                .thenReturn(InstanceSearchResponse.empty("pref:art", "", "", 3));
        service().search("art", "pref", "fr", "fr", null, null, 10);
        verify(instanceSearch).search("pref:art", "fr", "fr", 10, false);
    }
}
