package fr.cnrs.opentheso.stats.ui;

import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.stats.policy.ThesaurusStatsAccessPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusStatsBeanTest {

    @Mock
    private UserSession userSession;
    @Mock
    private ThesaurusContext thesaurusContext;
    @Mock
    private ThesaurusStatsAccessPolicy accessPolicy;

    @Test
    void visibilityFollowsPolicyAndIsCachedPerRequest() {
        when(userSession.isLoggedIn()).thenReturn(true);
        when(userSession.getCurrentUserId()).thenReturn(3);
        when(thesaurusContext.resolveThesaurusId()).thenReturn("th1");
        when(accessPolicy.canViewQuality(3, "th1")).thenReturn(true);
        when(accessPolicy.canViewUsage(3, "th1")).thenReturn(false);
        ThesaurusStatsBean bean = new ThesaurusStatsBean(userSession, thesaurusContext, accessPolicy);

        assertTrue(bean.isQualityVisible());
        assertTrue(bean.isQualityVisible());
        assertFalse(bean.isUsageVisible());
        assertTrue(bean.isDetailVisible());
        assertEquals("th1", bean.getThesaurusId());
        verify(accessPolicy, times(1)).canViewQuality(3, "th1");
    }

    @Test
    void anonymousSeesNothing() {
        when(userSession.isLoggedIn()).thenReturn(false);
        ThesaurusStatsBean bean = new ThesaurusStatsBean(userSession, thesaurusContext, accessPolicy);

        assertFalse(bean.isDetailVisible());
        verifyNoInteractions(accessPolicy);
    }
}
