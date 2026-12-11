package fr.cnrs.opentheso.candidat.policy;

import fr.cnrs.opentheso.rights.AuthTarget;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CandidatAccessPolicyTest {

    @Mock
    private RightsService rightsService;
    @Mock
    private UserSession userSession;

    private CandidatAccessPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new CandidatAccessPolicy(rightsService);
    }

    @Test
    void canAccessModule_delegatesToRightsService() {
        when(rightsService.can(userSession, Permission.ACCESS_CANDIDAT)).thenReturn(true);

        assertTrue(policy.canAccessModule(userSession));
        verify(rightsService).can(userSession, Permission.ACCESS_CANDIDAT);
    }

    @Test
    void canAccessModule_withThesaurus_usesScopedTarget() {
        when(rightsService.can(userSession, Permission.ACCESS_CANDIDAT, AuthTarget.thesaurus("TH1")))
                .thenReturn(true);

        assertTrue(policy.canAccessModule(userSession, "TH1"));
    }

    @Test
    void hasSelectedThesaurus_checksBlankValue() {
        assertFalse(policy.hasSelectedThesaurus(null));
        assertFalse(policy.hasSelectedThesaurus(" "));
        assertTrue(policy.hasSelectedThesaurus("TH1"));
    }

    @Test
    void canCreate_requiresLoginAndContributeRight() {
        when(userSession.isLoggedIn()).thenReturn(true);
        when(rightsService.can(userSession, Permission.ACCESS_CANDIDAT, AuthTarget.thesaurus("TH1")))
                .thenReturn(true);

        assertTrue(policy.canCreate(userSession, "TH1"));
        assertTrue(policy.canVote(userSession, "TH1"));
        assertTrue(policy.canDiscuss(userSession, "TH1"));
    }

    @Test
    void canProcess_allowsAdminOnOwnCandidate() {
        when(userSession.isLoggedIn()).thenReturn(true);
        when(userSession.getCurrentUserId()).thenReturn(7);
        when(rightsService.can(7, Permission.SUPER_ADMIN)).thenReturn(false);
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "TH1")).thenReturn(true);

        assertTrue(policy.canProcess(userSession, "TH1"));
        assertTrue(policy.canReactivate(userSession, "TH1"));
        assertTrue(policy.canDelete(userSession, "TH1"));
        assertTrue(policy.canImport(userSession, "TH1"));
    }

    @Test
    void canExport_isReservedToThesaurusAdmins() {
        when(userSession.isLoggedIn()).thenReturn(true);
        when(userSession.getCurrentUserId()).thenReturn(7);
        when(rightsService.can(7, Permission.SUPER_ADMIN)).thenReturn(false);
        lenient().when(rightsService.can(userSession, Permission.ACCESS_CANDIDAT, AuthTarget.thesaurus("TH1")))
                .thenReturn(true);
        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "TH1")).thenReturn(false);

        assertFalse(policy.canExport(userSession, "TH1"));

        when(rightsService.canOnThesaurus(7, Permission.MANAGE_THESAURUS, "TH1")).thenReturn(true);
        assertTrue(policy.canExport(userSession, "TH1"));
    }

    @Test
    void canViewBoard_opensTheReadOnlyViewToContributors() {
        when(userSession.isLoggedIn()).thenReturn(true);
        when(rightsService.can(userSession, Permission.ACCESS_CANDIDAT, AuthTarget.thesaurus("TH1")))
                .thenReturn(true);

        assertTrue(policy.canViewBoard(userSession, "TH1"));
        assertFalse(policy.canViewBoard(userSession, " "));

        when(userSession.isLoggedIn()).thenReturn(false);
        assertFalse(policy.canViewBoard(userSession, "TH1"));
    }
}
