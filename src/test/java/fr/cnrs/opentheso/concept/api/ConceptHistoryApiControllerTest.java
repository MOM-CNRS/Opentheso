package fr.cnrs.opentheso.concept.api;

import fr.cnrs.opentheso.concept.history.ConceptChangeLogPurgeService;
import fr.cnrs.opentheso.concept.history.ConceptChangeLogReadService;
import org.springframework.mock.web.MockHttpServletRequest;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConceptHistoryApiControllerTest {

    private ConceptChangeLogReadService readService;
    private RightsService rightsService;
    private AuthenticatedUserSource users;
    private ConceptHistoryApiController controller;
    private ConceptChangeLogPurgeService purgeService;

    @BeforeEach
    void setUp() {
        readService = mock(ConceptChangeLogReadService.class);
        rightsService = mock(RightsService.class);
        users = mock(AuthenticatedUserSource.class);
        purgeService = mock(ConceptChangeLogPurgeService.class);
        controller = new ConceptHistoryApiController(readService, purgeService, rightsService, users);
        when(readService.load(any(), any(), any(), any(), any())).thenReturn(List.of());
    }

    @Test
    void anonymousVisitorIsRefused() {
        when(users.getUserId()).thenReturn(Optional.empty());

        assertEquals(401, controller.history("th1", "c1", "fr", null, null).getStatusCode().value());
        verify(readService, never()).load(any(), any(), any(), any(), any());
    }

    @Test
    void contributorOrManagerIsRefused() {
        when(users.getUserId()).thenReturn(Optional.of(7));
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(false);

        assertEquals(403, controller.history("th1", "c1", "fr", null, null).getStatusCode().value());
        verify(readService, never()).load(any(), any(), any(), any(), any());
    }

    @Test
    void thesaurusAdminAndSuperAdminSeeTheHistory() {
        when(users.getUserId()).thenReturn(Optional.of(7));
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(true);
        assertEquals(200, controller.history("th1", "c1", "fr", null, null).getStatusCode().value());

        when(users.getUserId()).thenReturn(Optional.of(1));
        when(rightsService.can(1, Permission.SUPER_ADMIN)).thenReturn(true);
        assertEquals(200, controller.history("th9", "c1", "fr", null, null).getStatusCode().value());
    }

    @Test
    void missingIdentifiersAreABadRequest() {
        assertEquals(400, controller.history("th1", "", "fr", null, null).getStatusCode().value());
    }

    @Test
    void datesBoundTheJournalAndAnInvalidDateIsABadRequest() {
        when(users.getUserId()).thenReturn(Optional.of(1));
        when(rightsService.can(1, Permission.SUPER_ADMIN)).thenReturn(true);

        assertEquals(200, controller.history("th1", "c1", "fr", "2024-01-01", "2024-12-31").getStatusCode().value());
        verify(readService).load("th1", "c1", "fr", java.time.LocalDate.of(2024, 1, 1), java.time.LocalDate.of(2024, 12, 31));

        assertEquals(400, controller.history("th1", "c1", "fr", "31/12/2024", null).getStatusCode().value());
    }

    @Test
    void thesaurusJournalIsReservedToAdminsAndPassesTheFilters() {
        when(users.getUserId()).thenReturn(Optional.of(7));
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(false);
        assertEquals(403, controller.thesaurusHistory("th1", "fr", null, null, null, null).getStatusCode().value());
        verify(readService, never()).loadThesaurus(any(), any(), any());

        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(true);
        assertEquals(200, controller.thesaurusHistory("th1", "fr", "2024-01-01", null, "concept", "DELETE")
                .getStatusCode().value());
        verify(readService).loadThesaurus("th1", "fr", new ConceptChangeLogReadService.Filter(
                java.time.LocalDate.of(2024, 1, 1), null, "concept", "DELETE"));

        assertEquals(400, controller.thesaurusHistory("th1", "fr", null, null, "x' OR 1=1", null).getStatusCode().value());
        assertEquals(400, controller.thesaurusHistory("", "fr", null, null, null, null).getStatusCode().value());
    }

    @Test
    void purgeIsReservedToThesaurusAdminsAndSameOrigin() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Host", "localhost:8099");
        request.addHeader("Origin", "http://localhost:8099");
        ConceptHistoryApiController.PurgeRequest body = new ConceptHistoryApiController.PurgeRequest("th1", List.of(4L, 5L));

        when(users.getUserId()).thenReturn(Optional.empty());
        assertEquals(401, controller.purgeThesaurusHistory(body, request).getStatusCode().value());

        when(users.getUserId()).thenReturn(Optional.of(7));
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(false);
        assertEquals(403, controller.purgeThesaurusHistory(body, request).getStatusCode().value());
        verify(purgeService, never()).purge(any(), any(), any());

        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "th1")).thenReturn(true);
        when(purgeService.purge("th1", List.of(4L, 5L), 7)).thenReturn(2);
        var ok = controller.purgeThesaurusHistory(body, request);
        assertEquals(200, ok.getStatusCode().value());
        assertEquals(2, ok.getBody().get("deleted"));

        MockHttpServletRequest foreign = new MockHttpServletRequest();
        foreign.addHeader("Host", "localhost:8099");
        foreign.addHeader("Origin", "https://evil.example");
        assertEquals(403, controller.purgeThesaurusHistory(body, foreign).getStatusCode().value());

        assertEquals(400, controller.purgeThesaurusHistory(
                new ConceptHistoryApiController.PurgeRequest("th1", List.of()), request).getStatusCode().value());

        MockHttpServletRequest proxied = new MockHttpServletRequest();
        proxied.addHeader("Host", "tomcat:8080");
        proxied.addHeader("X-Forwarded-Host", "opentheso.example.org");
        proxied.addHeader("Origin", "https://opentheso.example.org");
        assertEquals(true, ConceptHistoryApiController.sameOrigin(proxied));
    }
}
