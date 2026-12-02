package fr.cnrs.opentheso.concept.history;

import fr.cnrs.opentheso.concept.export.service.ConceptSkosExportService;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.shared.io.SkosRdfFormatSupport.ExportResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConceptDeletionSnapshotTest {

    private ConceptSkosExportService exportService;
    private ConceptDeletionSnapshot snapshot;

    @BeforeEach
    void setUp() throws Exception {
        exportService = mock(ConceptSkosExportService.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        snapshot = new ConceptDeletionSnapshot(exportService, transactionManager);
    }

    @Test
    void keepsTheConceptAloneWithoutTheThesaurusHeader() throws Exception {
        SKOSXmlDocument document = new SKOSXmlDocument();
        document.setConceptScheme(new SKOSResource());
        when(exportService.buildDocument("th1", List.of("c1"), null)).thenReturn(document);
        when(exportService.serialize(any(), eq("th1"), eq(List.of("c1")), eq("rdf")))
                .thenReturn(new ExportResult("<rdf:RDF/>".getBytes(StandardCharsets.UTF_8), "f.rdf", "application/rdf+xml"));

        assertEquals("<rdf:RDF/>", snapshot.skos("th1", "c1"));

        ArgumentCaptor<SKOSXmlDocument> serialized = ArgumentCaptor.forClass(SKOSXmlDocument.class);
        verify(exportService).serialize(serialized.capture(), eq("th1"), eq(List.of("c1")), eq("rdf"));
        assertNull(serialized.getValue().getConceptScheme());
    }

    @Test
    void aFailedExportNeverBlocksTheDeletion() {
        when(exportService.buildDocument(any(), any(), any())).thenThrow(new IllegalStateException("Absence des préférences !"));

        assertNull(snapshot.skos("th1", "c1"));
        assertNull(snapshot.skos("th1", " "));
    }
}
