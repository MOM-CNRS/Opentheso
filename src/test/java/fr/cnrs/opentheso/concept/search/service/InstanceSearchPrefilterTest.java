package fr.cnrs.opentheso.concept.search.service;

import fr.cnrs.opentheso.concept.search.repository.InstanceSearchPrefilterRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InstanceSearchPrefilterTest {

    private static final List<String> IDS = List.of("th1", "th2", "th3");

    private final InstanceSearchPrefilterRepository repository = mock(InstanceSearchPrefilterRepository.class);
    private final InstanceSearchPrefilter prefilter = new InstanceSearchPrefilter(repository);

    @Test
    void plainText_keepsThesauriWithALabelOrACollectionOrAFacet() {
        when(repository.withLabels(IDS, "amphore", true, true)).thenReturn(Set.of("th1"));
        when(repository.withGroupOrFacetLabels(IDS, "amphore")).thenReturn(Set.of("th3"));

        assertThat(prefilter.candidates("amphore", IDS)).containsExactlyInAnyOrder("th1", "th3");
    }

    @Test
    void prefCode_looksOnlyAtPreferredLabels() {
        when(repository.withLabels(IDS, "amphore", true, false)).thenReturn(Set.of("th2"));

        assertThat(prefilter.candidates("pref:amphore", IDS)).containsExactly("th2");
        verify(repository, never()).withGroupOrFacetLabels(anyCollection(), anyString());
    }

    @Test
    void altCode_looksOnlyAtSynonyms() {
        when(repository.withLabels(IDS, "amphore", false, true)).thenReturn(Set.of("th2"));

        assertThat(prefilter.candidates("alt:amphore", IDS)).containsExactly("th2");
    }

    @Test
    void defCode_looksAtDefinitions() {
        when(repository.withDefinitions(IDS, "vase à anses")).thenReturn(Set.of("th1"));

        assertThat(prefilter.candidates("def:vase à anses", IDS)).containsExactly("th1");
    }

    @Test
    void textWithACode_isLedByTheText() {
        when(repository.withLabels(IDS, "amphore", true, true)).thenReturn(Set.of("th1"));

        assertThat(prefilter.candidates("amphore def:vin", IDS)).containsExactly("th1");
        verify(repository, never()).withDefinitions(anyCollection(), anyString());
    }

    @Test
    void identifierCode_cannotBeFilteredSoEveryThesaurusIsSearched() {
        assertThat(prefilter.candidates("id:C123", IDS)).isNull();
        verifyNoInteractions(repository);
    }

    @Test
    void databaseError_searchesEveryThesaurus() {
        when(repository.withLabels(anyCollection(), anyString(), anyBoolean(), anyBoolean()))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertThat(prefilter.candidates("amphore", IDS)).isNull();
    }

    @Test
    void nothingToFilter_returnsNull() {
        assertThat(prefilter.candidates("  ", IDS)).isNull();
        assertThat(prefilter.candidates("amphore", List.of())).isNull();
        verifyNoInteractions(repository);
    }

    @Test
    void curlyApostropheIsNormalizedLikeTheSearch() {
        when(repository.withLabels(eq(IDS), eq("l'amphore"), eq(true), eq(true))).thenReturn(Set.of("th1"));
        when(repository.withGroupOrFacetLabels(IDS, "l'amphore")).thenReturn(Set.of());

        assertThat(prefilter.candidates("l’amphore", IDS)).containsExactly("th1");
    }

    @Test
    void definitionCandidates_looksOnlyAtDefinitions_andSearchesEverywhereOnError() {
        when(repository.withDefinitions(IDS, "art")).thenReturn(Set.of("th2"));
        when(repository.withDefinitions(IDS, "eau")).thenThrow(new DataAccessResourceFailureException("down"));

        assertThat(prefilter.definitionCandidates("art", IDS)).containsExactly("th2");
        assertThat(prefilter.definitionCandidates("eau", IDS)).isNull();
    }
}
