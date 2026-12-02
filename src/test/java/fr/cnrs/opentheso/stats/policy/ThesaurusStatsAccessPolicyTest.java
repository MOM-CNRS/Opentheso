package fr.cnrs.opentheso.stats.policy;

import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.rights.ThesaurusReadAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusStatsAccessPolicyTest {

    @Mock
    private RightsService rightsService;
    @Mock
    private ThesaurusReadAccess thesaurusReadAccess;

    private ThesaurusStatsAccessPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new ThesaurusStatsAccessPolicy(rightsService, thesaurusReadAccess);
    }

    @Test
    void managerSeesQualityButNotUsage() {
        when(rightsService.canOnThesaurus(5, Permission.MANAGE_THESAURUS_STRUCTURE, "th1")).thenReturn(true);
        when(rightsService.canOnThesaurus(5, Permission.MANAGE_THESAURUS, "th1")).thenReturn(false);
        when(thesaurusReadAccess.canRead("th1")).thenReturn(true);

        assertTrue(policy.canViewQuality(5, " th1 "));
        assertFalse(policy.canViewUsage(5, "th1"));
        assertDoesNotThrow(() -> policy.requireQuality(5, "th1"));
        assertThrows(ResponseStatusException.class, () -> policy.requireUsage(5, "th1"));
    }

    @Test
    void thesaurusAdminSeesUsage() {
        when(rightsService.canOnThesaurus(5, Permission.MANAGE_THESAURUS, "th1")).thenReturn(true);
        when(thesaurusReadAccess.canRead("th1")).thenReturn(true);

        assertTrue(policy.canViewUsage(5, "th1"));
    }

    @Test
    void unreadableThesaurusIsDenied() {
        when(rightsService.canOnThesaurus(5, Permission.MANAGE_THESAURUS, "th1")).thenReturn(true);
        when(thesaurusReadAccess.canRead("th1")).thenReturn(false);

        assertFalse(policy.canViewUsage(5, "th1"));
    }

    @Test
    void anonymousOrMissingThesaurusIsDenied() {
        assertFalse(policy.canViewQuality(null, "th1"));
        assertFalse(policy.canViewQuality(0, "th1"));
        assertFalse(policy.canViewUsage(5, " "));
        assertThrows(ResponseStatusException.class, () -> policy.requireQuality(null, "th1"));
        verifyNoInteractions(rightsService, thesaurusReadAccess);
    }
}
