package fr.cnrs.opentheso.candidat.service;

import fr.cnrs.opentheso.concept.io.service.ImportIdentifiers;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.concept.io.rdf.ConceptSkosRdfImportEngine;
import fr.cnrs.opentheso.shared.session.ThesaurusPreferencesProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CandidatSkosImportServiceTest {

    @Mock
    private ConceptSkosRdfImportEngine conceptSkosRdfImportEngine;
    @Mock
    private ThesaurusPreferencesProvider thesaurusPreferencesProvider;
    @Mock
    private ImportIdentifiers candidatImportIdentifiers;

    private CandidatSkosImportService service;

    @BeforeEach
    void setUp() {
        service = new CandidatSkosImportService(conceptSkosRdfImportEngine, thesaurusPreferencesProvider,
                candidatImportIdentifiers);
    }

    @Test
    void loadCsvFile_convertsRowsToSkosResources() throws Exception {
        String csv = "URI;identifier;skos:prefLabel@fr;skos:altLabel@fr;skos:definition@fr;skos:broader\n"
                + "http://ex.org/c1;c1;Amphore;Amphora##Jarre;Vase à deux anses;\n"
                + "http://ex.org/c2;;Amphore vinaire;;;c1\n"
                + ";;Sans identifiant;;;\n";

        var result = service.loadCsvFile(csv.getBytes(StandardCharsets.UTF_8), ';');

        assertEquals(2, result.totalConcepts());
        assertEquals(1, result.ignoredRows());
        assertFalse(result.noLabels());
        SKOSResource first = result.document().getConceptList().get(0);
        assertEquals("http://ex.org/c1", first.getUri());
        assertEquals("c1", result.document().getEquivalenceUriArkHandle().get("http://ex.org/c1"));
        assertEquals("Amphore", CandidatSkosImportService.preferredLabel(first, "fr"));
        assertEquals(2, first.getLabelsList().stream().filter(l -> l.getProperty() == SKOSProperty.ALT_LABEL).count());
        assertEquals(1, first.getDocumentationsList().stream().filter(d -> d.getProperty() == SKOSProperty.DEFINITION).count());
        SKOSResource second = result.document().getConceptList().get(1);
        assertEquals(1, second.getRelationsList().size());
        assertEquals(SKOSProperty.BROADER, second.getRelationsList().get(0).getProperty());
        assertEquals("c1", second.getRelationsList().get(0).getTargetUri());
    }

    @Test
    void loadCsvFile_ignoresTheExcelByteOrderMark() throws Exception {
        String csv = "\uFEFFURI;skos:prefLabel@fr;skos:broader\r\n001;Anacardiacée;178096\r\n003;charme;178096\r\n024;charme houblon;003\r\n";

        var result = service.loadCsvFile(csv.getBytes(StandardCharsets.UTF_8), ';');

        assertEquals(3, result.totalConcepts());
        assertEquals(0, result.ignoredRows());
        assertEquals("003", result.document().getEquivalenceUriArkHandle().get("003"));
        assertEquals("003", result.document().getConceptList().get(2).getRelationsList().get(0).getTargetUri());
    }

    @Test
    void loadCsvFile_flagsAWrongSeparator() throws Exception {
        String csv = "URI;skos:prefLabel@fr\nc1;Amphore\n";

        var result = service.loadCsvFile(csv.getBytes(StandardCharsets.UTF_8), ',');

        assertTrue(result.noLabels() || result.totalConcepts() == 0);
    }

    @Test
    void importCandidates_countsCreatedAndAlreadyPresent() throws Exception {
        SKOSXmlDocument document = new SKOSXmlDocument();
        SKOSResource created = new SKOSResource("http://ex.org/c1", SKOSProperty.CONCEPT);
        SKOSResource existing = new SKOSResource("http://ex.org/c2", SKOSProperty.CONCEPT);
        document.addconcept(created);
        document.addconcept(existing);
        Preferences preferences = new Preferences();
        when(thesaurusPreferencesProvider.findPreferences("th1")).thenReturn(Optional.of(preferences));
        when(conceptSkosRdfImportEngine.importCandidate(created, "th1")).thenReturn(true);
        when(conceptSkosRdfImportEngine.importCandidate(existing, "th1")).thenReturn(false);

        var result = service.importCandidates(document, "th1", 7, "fr", false);

        assertEquals(1, result.created());
        assertEquals(1, result.skipped());
        verify(conceptSkosRdfImportEngine).configureImport("yyyy-MM-dd", 7, -1, "fr", preferences);
        verify(candidatImportIdentifiers).prepare(document, "th1", false);
        verify(conceptSkosRdfImportEngine).setImportDocument(document);
        verify(conceptSkosRdfImportEngine, times(2)).importCandidate(any(), eq("th1"));
    }

    @Test
    void importCandidates_needsThesaurusPreferences() {
        SKOSXmlDocument document = new SKOSXmlDocument();
        document.addconcept(new SKOSResource("http://ex.org/c1", SKOSProperty.CONCEPT));
        when(thesaurusPreferencesProvider.findPreferences("th1")).thenReturn(Optional.empty());

        assertThrows(java.io.IOException.class, () -> service.importCandidates(document, "th1", 7, "fr", false));
        verify(conceptSkosRdfImportEngine, never()).setImportDocument(any());
    }

    @Test
    void preferredLabel_fallsBackToAnotherLanguage() {
        SKOSResource resource = new SKOSResource("http://ex.org/c1", SKOSProperty.CONCEPT);
        resource.addLabel("Amphora", "en", SKOSProperty.PREF_LABEL);

        assertEquals("Amphora", CandidatSkosImportService.preferredLabel(resource, "fr"));
    }
}
