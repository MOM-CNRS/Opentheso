package fr.cnrs.opentheso.stats.api;

import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import fr.cnrs.opentheso.stats.model.DashboardPeriod;
import fr.cnrs.opentheso.stats.model.StatRange;
import fr.cnrs.opentheso.stats.policy.ThesaurusStatsAccessPolicy;
import fr.cnrs.opentheso.stats.service.InstanceDashboardService;
import fr.cnrs.opentheso.stats.service.ThesaurusQualityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusDashboardControllerTest {

    @Mock
    private InstanceDashboardService instanceDashboardService;
    @Mock
    private ThesaurusQualityService thesaurusQualityService;
    @Mock
    private ThesaurusStatsAccessPolicy accessPolicy;
    @Mock
    private AuthenticatedUserSource authenticatedUserSource;

    private ThesaurusDashboardController controller;

    @BeforeEach
    void setUp() {
        controller = new ThesaurusDashboardController(
                instanceDashboardService, thesaurusQualityService, accessPolicy, authenticatedUserSource);
        when(authenticatedUserSource.getUserId()).thenReturn(Optional.of(4));
    }

    @Test
    void overviewChecksUsageRightAndUsesThesaurusScope() {
        controller.overview(90, null, null, " th1 ");

        verify(accessPolicy).requireUsage(4, " th1 ");
        verify(instanceDashboardService).thesaurusOverview(StatRange.of(DashboardPeriod.LAST_3_MONTHS), "th1");
        verify(instanceDashboardService, never()).overview(any(), anyString());
    }

    @Test
    void overviewDeniedWithoutUsageRight() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN)).when(accessPolicy).requireUsage(4, "th1");

        assertThrows(ResponseStatusException.class, () -> controller.overview(30, null, null, "th1"));
        verifyNoInteractions(instanceDashboardService);
    }

    @Test
    void qualityChecksQualityRight() {
        controller.quality("th1");

        verify(accessPolicy).requireQuality(4, "th1");
        verify(thesaurusQualityService).load("th1");
    }

    @Test
    void drawersAreDeniedWithoutQualityRight() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN)).when(accessPolicy).requireQuality(4, "th1");

        assertThrows(ResponseStatusException.class, () -> controller.toTranslate("th1", 2));
        assertThrows(ResponseStatusException.class, () -> controller.missingDefinitions("th1", "fr"));
        verifyNoInteractions(thesaurusQualityService);
    }

    @Test
    void drawersDelegateToQualityService() {
        controller.toTranslate("th1", 2);
        controller.missingDefinitions("th1", "en");

        verify(thesaurusQualityService).conceptsToTranslate("th1", 2);
        verify(thesaurusQualityService).missingDefinitions("th1", "en");
    }
}
