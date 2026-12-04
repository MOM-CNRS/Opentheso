package fr.cnrs.opentheso.candidat.service;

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

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CandidatSkosImportServiceTest {

    @Mock
    private ConceptSkosRdfImportEngine conceptSkosRdfImportEngine;
    @Mock
    private ThesaurusPreferencesProvider thesaurusPreferencesProvider;

    private CandidatSkosImportService service;

    @BeforeEach
    void setUp() {
        service = new CandidatSkosImportService(conceptSkosRdfImportEngine, thesaurusPreferencesProvider);
    }
}
