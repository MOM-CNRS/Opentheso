package fr.cnrs.opentheso.concept.policy;

import fr.cnrs.opentheso.setting.model.ExportUriType;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConceptUriBuilderTest {

    @Test
    void buildConceptUri_usesArkWhenConfigured() {
        var preferences = mock(ThesaurusPreferences.class);
        when(preferences.exportUriType()).thenReturn(ExportUriType.ARK);
        when(preferences.originalUri()).thenReturn("https://ark.example.com");
        when(preferences.cheminSite()).thenReturn("https://site.example.com");

        String uri = ConceptUriBuilder.buildConceptUri(
                preferences,
                "http://localhost/app",
                "C1",
                "TH1",
                "ark:/123",
                "",
                ""
        );

        assertEquals("https://ark.example.com/ark:/123", uri);
    }

    @Test
    void buildConceptUri_usesHandleWhenConfigured() {
        var preferences = mock(ThesaurusPreferences.class);
        when(preferences.exportUriType()).thenReturn(ExportUriType.HANDLE);
        when(preferences.cheminSite()).thenReturn("https://site.example.com");

        String uri = ConceptUriBuilder.buildConceptUri(
                preferences,
                "http://localhost/app",
                "C1",
                "TH1",
                "",
                "12345/abc",
                ""
        );

        assertEquals("https://hdl.handle.net/12345/abc", uri);
    }

    @Test
    void resolvePermanentId_prefersHandleForHandleExport() {
        var preferences = mock(ThesaurusPreferences.class);
        when(preferences.exportUriType()).thenReturn(ExportUriType.HANDLE);

        assertEquals("12345/abc", ConceptUriBuilder.resolvePermanentId(preferences, "ark:/1", "12345/abc", "10.123/xyz"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://site.example.com", "https://site.example.com/", "https://site.example.com//"})
    void trailingSlashOfTheSettingsNeverChangesTheLinks(String base) {
        var preferences = mock(ThesaurusPreferences.class);
        when(preferences.originalUri()).thenReturn(base);
        when(preferences.cheminSite()).thenReturn(base);

        when(preferences.exportUriType()).thenReturn(ExportUriType.URI);
        assertEquals("https://site.example.com/?idc=C1&idt=TH1",
                ConceptUriBuilder.buildConceptUri(preferences, "", "C1", "TH1", "", "", ""));
        assertEquals("https://site.example.com/?idg=G1&idt=TH1",
                ConceptUriBuilder.buildGroupUri(preferences, "", "G1", "TH1", "", ""));

        when(preferences.exportUriType()).thenReturn(ExportUriType.ARK);
        assertEquals("https://site.example.com/66666/abc",
                ConceptUriBuilder.buildConceptUri(preferences, "", "C1", "TH1", "66666/abc", "", ""));
        assertEquals("https://site.example.com/?idc=C1&idt=TH1",
                ConceptUriBuilder.buildConceptUri(preferences, "", "C1", "TH1", "", "", ""));
    }
}
