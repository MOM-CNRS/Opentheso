package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.concept.model.ConceptTableRow;
import fr.cnrs.opentheso.concept.model.ConceptTableRowsResponse;
import fr.cnrs.opentheso.concept.service.ConceptTableConsultationService;
import fr.cnrs.opentheso.rights.ThesaurusReadAccess;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TableApiControllerTest {

    @Mock
    private ConceptTableConsultationService conceptTableConsultationService;

    @Mock
    private ThesaurusReadAccess thesaurusReadAccess;

    @Mock
    private AuthenticatedUserSource authenticatedUserSource;

    private TableApiController controller;

    @BeforeEach
    void setUp() {
        controller = new TableApiController(conceptTableConsultationService, thesaurusReadAccess, authenticatedUserSource);
    }

    @Test
    void tableRows_usesQueryParams() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        var expected = new ConceptTableRowsResponse(List.of(
                new ConceptTableRow("C1", "Adobe", "valide", "Normal", "Concept", "N1", "Racine", "", "")
        ), false);
        when(conceptTableConsultationService.loadRows("TH1", "en")).thenReturn(expected);

        var response = controller.tableRows("TH1", "en");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(expected, response.getBody());
        verify(conceptTableConsultationService).loadRows("TH1", "en");
    }

    @Test
    void tableRows_defaultsLangToFr() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);
        when(conceptTableConsultationService.loadRows("TH1", "fr"))
                .thenReturn(new ConceptTableRowsResponse(List.of(), false));

        controller.tableRows("TH1", null);

        verify(conceptTableConsultationService).loadRows("TH1", "fr");
    }

    @Test
    void tableRows_returnsEmptyWhenNoThesaurus() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(true);

        var response = controller.tableRows(" ", null);

        assertTrue(response.getBody().rows().isEmpty());
        verifyNoInteractions(conceptTableConsultationService);
    }

    @Test
    void tableRows_rejectsGuests() {
        when(authenticatedUserSource.isLoggedIn()).thenReturn(false);

        var response = controller.tableRows("TH1", "fr");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNull(response.getBody());
        verifyNoInteractions(conceptTableConsultationService, thesaurusReadAccess);
    }
}
