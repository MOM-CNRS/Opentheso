package fr.cnrs.opentheso.stats.api;

import fr.cnrs.opentheso.admin.exception.AdminAccessDeniedException;
import fr.cnrs.opentheso.admin.policy.SuperAdminAccessPolicy;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.model.DashboardPeriod;
import fr.cnrs.opentheso.stats.model.StatRange;
import fr.cnrs.opentheso.stats.model.InstanceDashboardFilters;
import fr.cnrs.opentheso.stats.service.InstanceDashboardService;
import fr.cnrs.opentheso.stats.service.ThesaurusQualityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstanceDashboardControllerTest {

    @Mock
    private InstanceDashboardService instanceDashboardService;
    @Mock
    private ThesaurusQualityService thesaurusQualityService;
    @Mock
    private SuperAdminAccessPolicy superAdminAccessPolicy;
    @Mock
    private AuthenticatedUserSource authenticatedUserSource;

    private InstanceDashboardController controller;

    @BeforeEach
    void setUp() {
        controller = new InstanceDashboardController(
                instanceDashboardService,
                thesaurusQualityService,
                superAdminAccessPolicy,
                authenticatedUserSource
        );
        when(authenticatedUserSource.getUserId()).thenReturn(Optional.of(9));
    }

    @Test
    void filtersRequireSuperAdmin() {
        var filters = new InstanceDashboardFilters(List.of());
        when(instanceDashboardService.filters()).thenReturn(filters);

        assertSame(filters, controller.filters());
        verify(superAdminAccessPolicy).requireSuperAdmin(9);
    }

    @Test
    void overviewUsesPeriodDays() {
        controller.overview(7, null, null, null);
        verify(instanceDashboardService).overview(StatRange.of(DashboardPeriod.LAST_7_DAYS), null);
    }

    @Test
    void overviewUsesChosenDates() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 3, 31);
        controller.overview(7, from, to, null);
        verify(instanceDashboardService).overview(new StatRange(from, to, 89), null);
    }

    @Test
    void invertedDatesAreRejected() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> controller.overview(null, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 1, 1), null));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void apiCallsCsvIsAnAttachment() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.apiCallsCsv(null, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), response);
        verify(superAdminAccessPolicy).requireSuperAdmin(9);
        verify(instanceDashboardService).writeApiCallsCsv(
                eq(new StatRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), 30)), any());
        assertEquals("attachment; filename=\"appels-api_2026-01-01_2026-01-31.csv\"",
                response.getHeader("Content-Disposition"));
    }

    @Test
    void deniedAdminIsPropagated() {
        doThrow(new AdminAccessDeniedException()).when(superAdminAccessPolicy).requireSuperAdmin(9);
        assertThrows(AdminAccessDeniedException.class, () -> controller.overview(30, null, null, null));
    }
}
