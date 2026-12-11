package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.model.ThesaurusPickerRow;
import fr.cnrs.opentheso.concept.search.model.InstanceSearchResponse;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchHit;
import fr.cnrs.opentheso.concept.search.model.ThesaurusBarSearchResponse;
import fr.cnrs.opentheso.concept.service.ConsultationCatalogService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InstanceConceptSearchServiceTest {

    private final ConsultationCatalogService catalog = mock(ConsultationCatalogService.class);
    private final ThesaurusBarSearchService bar = mock(ThesaurusBarSearchService.class);
    private final InstanceSearchPrefilter prefilter = mock(InstanceSearchPrefilter.class);
    private final InstanceConceptSearchService service = new InstanceConceptSearchService(catalog, bar, prefilter);

    {
        // Par défaut, pas de pré-filtre : tous les thésaurus sont cherchés
        when(prefilter.candidates(any(), any())).thenReturn(null);
    }

    private static ThesaurusPickerRow row(String id, String name, boolean priv, List<String> langs) {
        return row(id, name, priv, langs, "");
    }

    private static ThesaurusPickerRow row(String id, String name, boolean priv, List<String> langs, String domain) {
        return row(id, name, priv, langs, domain, "");
    }

    private static ThesaurusPickerRow row(String id, String name, boolean priv, List<String> langs, String domain,
                                          String projects) {
        return new ThesaurusPickerRow(id, name, "public", "", "", 0, null, projects, "", domain, "", langs, priv, false, false);
    }

    private static ThesaurusBarSearchResponse found(int total, String... labels) {
        List<ThesaurusBarSearchHit> hits = java.util.Arrays.stream(labels)
                .map(l -> new ThesaurusBarSearchHit("c-" + l, l, "concept", null, false, null))
                .toList();
        return new ThesaurusBarSearchResponse("amph", "FULL_TEXT", "", total, hits);
    }

    @Test
    void search_skipsPrivateThesauriAndSortsGroupsByTotal() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "Petit", false, List.of("fr")),
                row("th2", "Privé", true, List.of("fr")),
                row("th3", "Grand", false, List.of("fr")),
                row("th4", "Vide", false, List.of("fr"))));
        when(bar.preview(eq("th1"), any(), eq("amph"), eq(5))).thenReturn(found(1, "amphore"));
        when(bar.preview(eq("th3"), any(), eq("amph"), eq(5))).thenReturn(found(12, "amphore", "amphore vinaire"));
        when(bar.preview(eq("th4"), any(), eq("amph"), eq(5))).thenReturn(found(0));

        InstanceSearchResponse response = service.search(" amph ", "", "fr", 0);

        verify(bar, never()).preview(eq("th2"), any(), anyString(), anyInt());
        assertThat(response.searchedCount()).isEqualTo(3);
        assertThat(response.total()).isEqualTo(13);
        assertThat(response.groups()).extracting("thesaurusId").containsExactly("th3", "th1");
        assertThat(response.groups().get(0).hits()).hasSize(2);
    }

    @Test
    void search_asksOnlyTheThesauriKeptByThePrefilter() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "Avec", false, List.of("fr")),
                row("th2", "Sans", false, List.of("fr")),
                row("th3", "Autre", false, List.of("fr"))));
        when(prefilter.candidates(eq("amph"), eq(List.of("th1", "th2", "th3")))).thenReturn(java.util.Set.of("th1"));
        when(bar.preview(eq("th1"), any(), eq("amph"), eq(5))).thenReturn(found(1, "amphore"));

        InstanceSearchResponse response = service.search("amph", "", "fr", 0);

        verify(bar, never()).preview(eq("th2"), any(), anyString(), anyInt());
        verify(bar, never()).preview(eq("th3"), any(), anyString(), anyInt());
        assertThat(response.searchedCount()).isEqualTo(3);
        assertThat(response.groups()).extracting("thesaurusId").containsExactly("th1");
    }

    @Test
    void search_tooShortQueryAsksNothing() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(row("th1", "A", false, List.of())));

        InstanceSearchResponse response = service.search("a", "", "fr", 5);

        verify(bar, never()).preview(anyString(), any(), anyString(), anyInt());
        assertThat(response.groups()).isEmpty();
        assertThat(response.searchedCount()).isEqualTo(1);
    }

    @Test
    void langFor_keepsLanguageOnlyWhenTheThesaurusHasIt() {
        ThesaurusPickerRow th = row("th1", "A", false, List.of("fr", "en"));
        assertThat(InstanceConceptSearchService.langFor(th, "EN")).isEqualTo("EN");
        assertThat(InstanceConceptSearchService.langFor(th, "de")).isNull();
        assertThat(InstanceConceptSearchService.langFor(th, "")).isNull();
    }

    @Test
    void search_domainPrefixKeepsOnlyMatchingThesauriAndIsRemovedFromTheQuery() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "Archéo", false, List.of("fr"), "Archéologie"),
                row("th2", "Géo", false, List.of("fr"), "Géographie"),
                row("th3", "Antiquité", false, List.of("fr"), "science de l'Antiquité")));
        when(bar.preview(eq("th1"), any(), eq("amphore"), eq(5))).thenReturn(found(2, "amphore"));
        when(bar.preview(eq("th3"), any(), eq("amphore"), eq(5))).thenReturn(found(1, "amphore"));

        InstanceSearchResponse byWord = service.search("domaine:ARCHEO amphore", "", "fr", 5);
        verify(bar, never()).preview(eq("th2"), any(), anyString(), anyInt());
        verify(bar, never()).preview(eq("th3"), any(), anyString(), anyInt());
        assertThat(byWord.query()).isEqualTo("amphore");
        assertThat(byWord.domain()).isEqualTo("ARCHEO");
        assertThat(byWord.searchedCount()).isEqualTo(1);
        assertThat(byWord.groups()).extracting("thesaurusId").containsExactly("th1");
        assertThat(byWord.groups().get(0).domain()).isEqualTo("Archéologie");

        InstanceSearchResponse quoted = service.search("amphore domaine:\"science de l'antiquite\"", "", "fr", 5);
        assertThat(quoted.groups()).extracting("thesaurusId").containsExactly("th3");
    }

    @Test
    void extractDomain_withoutPrefixLeavesTheQueryAlone() {
        assertThat(InstanceConceptSearchService.extractFilters(" def:auteur ").query()).isEqualTo("def:auteur");
        assertThat(InstanceConceptSearchService.extractFilters("def:auteur").domain()).isEmpty();
        assertThat(InstanceConceptSearchService.extractFilters("domaine: amphore").domain()).isEqualTo("amphore");
    }

    @Test
    void search_projectPrefixFiltersOnProjectsAndCombinesWithDomain() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "A", false, List.of("fr"), "Archéologie", "projet1, MOM"),
                row("th2", "B", false, List.of("fr"), "Géographie", "projet1"),
                row("th3", "C", false, List.of("fr"), "Archéologie", "projet22")));
        when(bar.preview(anyString(), any(), eq("amphore"), eq(5))).thenReturn(found(1, "amphore"));

        InstanceSearchResponse byProject = service.search("projet:projet1 amphore", "", "fr", 5);
        assertThat(byProject.project()).isEqualTo("projet1");
        assertThat(byProject.groups()).extracting("thesaurusId").containsExactlyInAnyOrder("th1", "th2");

        InstanceSearchResponse both = service.search("amphore projet:projet1 domaine:archeo", "", "fr", 5);
        assertThat(both.query()).isEqualTo("amphore");
        assertThat(both.groups()).extracting("thesaurusId").containsExactly("th1");
        assertThat(both.groups().get(0).projects()).isEqualTo("projet1, MOM");
    }

    @Test
    void extractFilters_unquotedDomainTakesWordsWhileAKnownDomainContainsThem() {
        List<String> domains = List.of("science de l'Antiquité", "Archéologie");
        var f = InstanceConceptSearchService.extractFilters("amphore domaine:science de l'Antiquité", domains, List.of());
        assertThat(f.query()).isEqualTo("amphore");
        assertThat(f.domain()).isEqualTo("science de l'Antiquité");

        var after = InstanceConceptSearchService.extractFilters("domaine:science de l'antiquite amphore", domains, List.of());
        assertThat(after.domain()).isEqualTo("science de l'antiquite");
        assertThat(after.query()).isEqualTo("amphore");

        var stop = InstanceConceptSearchService.extractFilters("domaine:archeo amphore def:vin", domains, List.of());
        assertThat(stop.domain()).isEqualTo("archeo");
        assertThat(stop.query()).isEqualTo("amphore def:vin");

        var spaced = InstanceConceptSearchService.extractFilters("domaine: archeo amphore", domains, List.of());
        assertThat(spaced.domain()).isEqualTo("archeo");
        assertThat(spaced.query()).isEqualTo("amphore");

        var project = InstanceConceptSearchService.extractFilters("amphore projet:Projet MOM", List.of(), List.of("Projet MOM, projet1"));
        assertThat(project.project()).isEqualTo("Projet MOM");
        assertThat(project.query()).isEqualTo("amphore");
    }

    @Test
    void withDefinitions_asksEachThesaurusOnlyForWhatItCanGive() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "Libellés", false, List.of("fr")),
                row("th2", "Les deux", false, List.of("fr")),
                row("th3", "Définitions", false, List.of("fr")),
                row("th4", "Rien", false, List.of("fr"))));
        List<String> ids = List.of("th1", "th2", "th3", "th4");
        when(prefilter.candidates("art", ids)).thenReturn(java.util.Set.of("th1", "th2"));
        when(prefilter.definitionCandidates("art", ids)).thenReturn(java.util.Set.of("th2", "th3"));
        when(bar.preview(eq("th1"), any(), eq("art"), eq(5))).thenReturn(found(1, "art"));
        when(bar.previewWithDefinitions(eq("th2"), any(), eq("art"), eq(5), eq(true))).thenReturn(found(3, "art"));
        when(bar.previewWithDefinitions(eq("th3"), any(), eq("art"), eq(5), eq(false))).thenReturn(found(2, "musée"));

        InstanceSearchResponse response = service.search("art", "fr", "fr", 5, true);

        assertThat(response.groups()).extracting("thesaurusId").containsExactly("th2", "th3", "th1");
        assertThat(response.total()).isEqualTo(6);
    }

    @Test
    void withDefinitions_isIgnoredForTwoLettersOrWithACode() {
        when(catalog.listPickerThesauri(isNull(), eq(false), any())).thenReturn(List.of(
                row("th1", "Seul", false, List.of("fr"))));
        when(bar.preview(eq("th1"), any(), anyString(), eq(5))).thenReturn(found(1, "or"));

        service.search("or", "fr", "fr", 5, true);
        service.search("pref:art", "fr", "fr", 5, true);

        verify(prefilter, never()).definitionCandidates(any(), any());
        verify(bar, never()).previewWithDefinitions(anyString(), any(), anyString(), anyInt(), org.mockito.ArgumentMatchers.anyBoolean());
    }
}
