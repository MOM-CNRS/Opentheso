package fr.cnrs.opentheso.concept.service;

import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.candidat.model.CandidatStatusCode;
import fr.cnrs.opentheso.concept.model.ConceptTableCollection;
import fr.cnrs.opentheso.concept.model.ConceptTableRow;
import fr.cnrs.opentheso.shared.repository.CollectionTreeQueryRepository;
import fr.cnrs.opentheso.shared.repository.ConceptTableQueryRepository;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptTableConsultationServiceTest {

    @Mock
    private ConceptTableQueryRepository conceptTableQueryRepository;
    @Mock
    private CollectionTreeQueryRepository collectionTreeQueryRepository;
    @Mock
    private AuthenticatedUserSource authenticatedUserSource;
    @Mock
    private PreferencesRepository preferencesRepository;

    private ConceptTableConsultationService service;

    @BeforeEach
    void setUp() {
        service = new ConceptTableConsultationService(
                conceptTableQueryRepository, collectionTreeQueryRepository, authenticatedUserSource, preferencesRepository);
        lenient().when(preferencesRepository.findByIdThesaurus(any())).thenReturn(Optional.empty());
    }

    @Test
    void loadRows_mapsConceptAndBroaderPath() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(false);
        when(conceptTableQueryRepository.findTableConceptRows("TH1", "fr", false, ConceptTableConsultationService.MAX_ROWS + 1)).thenReturn(List.<Object[]>of(
                new Object[]{"C2", "Adobe miniature", "GEN-2", "C", "concept", "Concept", 0, "", ""},
                new Object[]{"C1", "Adobe", "GEN-1", "C", "concept", "", 0, "", ""}
        ));
        when(conceptTableQueryRepository.findBroaderEdges("TH1", "fr")).thenReturn(List.<Object[]>of(
                new Object[]{"C2", "C1", "Adobe"},
                new Object[]{"C1", "ROOT", "Technique"}
        ));

        var response = service.loadRows("TH1", "fr");

        assertFalse(response.truncated());
        assertEquals(2, response.rows().size());
        ConceptTableRow child = response.rows().get(0);
        assertEquals("C2", child.id());
        assertEquals("valide", child.status());
        assertEquals("Normal", child.statusLabel());
        assertEquals("Concept", child.type());
        assertEquals("Technique › Adobe", child.path());
        assertEquals("Technique", response.rows().get(1).path());
        verify(conceptTableQueryRepository).findTableConceptRows(eq("TH1"), eq("fr"), eq(false), anyInt());
    }

    @Test
    void loadRows_includesCandidatesWhenLoggedIn() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptTableQueryRepository.findTableConceptRows("TH1", "fr", true, ConceptTableConsultationService.MAX_ROWS + 1)).thenReturn(List.<Object[]>of(
                new Object[]{"CA1", "Aiguille", "", "CA", "concept", "Concept", CandidatStatusCode.PENDING, "c.roussel", "2026-06-30"}
        ));
        when(conceptTableQueryRepository.findBroaderEdges("TH1", "fr")).thenReturn(List.of());

        ConceptTableRow row = service.loadRows("TH1", "fr").rows().get(0);

        assertEquals("candidat", row.status());
        assertEquals("Candidat", row.statusLabel());
        assertEquals("c.roussel", row.candidateBy());
        assertEquals("2026-06-30", row.candidateOn());
        verify(conceptTableQueryRepository).findTableConceptRows("TH1", "fr", true, ConceptTableConsultationService.MAX_ROWS + 1);
    }

    @Test
    void loadRows_mapsRejectedAndDeprecated() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptTableQueryRepository.findTableConceptRows(eq("TH1"), eq("fr"), anyBoolean(), anyInt())).thenReturn(List.<Object[]>of(
                new Object[]{"R1", "Rejeté", "", "CA", "concept", "Concept", CandidatStatusCode.REJECTED, "", ""},
                new Object[]{"D1", "Vieux", "N1", "DEP", "concept", "Concept", 0, "", ""}
        ));
        when(conceptTableQueryRepository.findBroaderEdges("TH1", "fr")).thenReturn(List.of());

        var rows = service.loadRows("TH1", "fr").rows();
        assertEquals("rejete", rows.get(0).status());
        assertEquals("Rejeté", rows.get(0).statusLabel());
        assertEquals("deprecie", rows.get(1).status());
        assertEquals("Déprécié", rows.get(1).statusLabel());
    }

    @Test
    void loadRows_returnsEmptyWhenThesaurusMissing() {
        assertTrue(service.loadRows(" ", "fr").rows().isEmpty());
    }

    @Test
    void pathFor_stopsOnCycle() {
        String path = ConceptTableConsultationService.pathFor(
                "A",
                Map.of("A", "B", "B", "A"),
                Map.of("A", "Alpha", "B", "Beta")
        );
        assertEquals("Alpha › Beta", path);
    }

    @Test
    void uiStatus_acceptedCandidateIsInserted() {
        assertEquals("insere", ConceptTableConsultationService.uiStatus("CA", CandidatStatusCode.ACCEPTED));
        assertEquals("insere", ConceptTableConsultationService.uiStatus("D", CandidatStatusCode.ACCEPTED));
        assertEquals("deprecie", ConceptTableConsultationService.uiStatus("DEP", CandidatStatusCode.ACCEPTED));
        assertEquals("Inséré", ConceptTableConsultationService.statusLabel("insere"));
    }

    @Test
    void loadRows_addsTrackingColumnsAndSplitsHiddenSynonyms() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptTableQueryRepository.findTableConceptRows("TH1", "fr", true, ConceptTableConsultationService.MAX_ROWS + 1)).thenReturn(List.<Object[]>of(
                new Object[]{"C1", "Adobe", "", "C", "concept", "", 0, "", "",
                        "ark:/1/c1", "2020-01-02", "2024-03-15", "jdupont"}
        ));
        when(conceptTableQueryRepository.findAltLabels("TH1", "fr", true)).thenReturn(List.<Object[]>of(
                new Object[]{"C1", "brique crue", false},
                new Object[]{"C1", "pisé", false},
                new Object[]{"C1", "adob", true}
        ));
        when(conceptTableQueryRepository.findThesaurusLangs("TH1")).thenReturn(List.of("de", "en", "fr"));
        when(conceptTableQueryRepository.findPrefLabelLangs("TH1")).thenReturn(List.<Object[]>of(new Object[]{"C1", "en,fr"}));
        when(conceptTableQueryRepository.findDefinitions("TH1", "fr")).thenReturn(List.<Object[]>of(new Object[]{"C1", "Brique de terre crue."}));
        when(conceptTableQueryRepository.findAlignmentCounts("TH1")).thenReturn(List.<Object[]>of(new Object[]{"C1", 3L}));

        ConceptTableRow row = service.loadRows("TH1", "fr").rows().get(0);

        assertEquals("brique crue · pisé", row.altLabels());
        assertEquals("adob", row.hiddenLabels());
        assertEquals("ark:/1/c1", row.ark());
        assertEquals("2020-01-02", row.created());
        assertEquals("2024-03-15", row.modified());
        assertEquals("jdupont", row.modifiedBy());
        assertEquals("2/3", row.translations());
        assertEquals("de", row.missingLangs());
        assertEquals("Brique de terre crue.", row.definition());
        assertEquals(3, row.alignments());
    }

    @Test
    void translations_withoutThesaurusLanguagesStayEmpty() {
        assertEquals("", ConceptTableConsultationService.translations("fr", List.of()));
        assertEquals("", ConceptTableConsultationService.missingLangs("fr", List.of()));
        assertEquals("0/2", ConceptTableConsultationService.translations(null, List.of("en", "fr")));
        assertEquals("en, fr", ConceptTableConsultationService.missingLangs(null, List.of("en", "fr")));
    }

    @Test
    void loadRows_listsEveryCollectionOnASingleRow() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptTableQueryRepository.findTableConceptRows("TH1", "fr", true, ConceptTableConsultationService.MAX_ROWS + 1)).thenReturn(List.<Object[]>of(
                new Object[]{"C1", "Adobe", "", "C", "concept", "", 0, "", ""},
                new Object[]{"C2", "Brique", "", "C", "concept", "", 0, "", ""}
        ));
        when(collectionTreeQueryRepository.findAllGroups("TH1", "fr", true)).thenReturn(List.<Object[]>of(
                new Object[]{"G1", "Techniques", ""},
                new Object[]{"G2", "Élevage", ""},
                new Object[]{"G3", "Inutilisée", ""}
        ));
        // Casse différente et lien en double, comme dans certaines bases
        when(conceptTableQueryRepository.findConceptCollections("TH1")).thenReturn(List.<Object[]>of(
                new Object[]{"C1", "g1"}, new Object[]{"C1", "G2"}, new Object[]{"C1", "G1"},
                new Object[]{"C1", "supprimee"}
        ));

        var response = service.loadRows("TH1", "fr");

        assertEquals(2, response.rows().size());
        assertEquals(List.of("G2", "G1"), response.rows().get(0).collections());
        assertEquals(List.of(), response.rows().get(1).collections());
        assertEquals(List.of(new ConceptTableCollection("G2", "Élevage"), new ConceptTableCollection("G1", "Techniques")),
                response.collections());
    }

    @Test
    void loadRows_hidesPrivateCollectionsFromGuests() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(false);

        service.loadRows("TH1", "fr");

        verify(collectionTreeQueryRepository).findAllGroups("TH1", "fr", false);
    }

    @Test
    void row_jsonOmitsEmptyFields() throws Exception {
        String json = new ObjectMapper().writeValueAsString(
                new ConceptTableRow("C1", "Adobe", "valide", "Normal", "Concept", "", "", "", ""));

        assertFalse(json.contains("notation"), json);
        assertFalse(json.contains("collections"), json);
        assertTrue(json.contains("\"label\":\"Adobe\""), json);
    }
}
