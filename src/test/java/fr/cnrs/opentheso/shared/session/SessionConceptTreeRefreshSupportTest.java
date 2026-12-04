package fr.cnrs.opentheso.shared.session;

import fr.cnrs.opentheso.concept.session.ConceptNavigationSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;


import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionConceptTreeRefreshSupportTest {

    private ConceptTreeRefreshState refreshState;

    @Mock
    private ObjectProvider<ConceptNavigationSupport> conceptNavigationSupportProvider;
    @Mock
    private ConceptNavigationSupport conceptNavigationSupport;

    private SessionConceptTreeRefreshSupport support;

    @BeforeEach
    void setUp() {
        refreshState = new ConceptTreeRefreshState();
        support = new SessionConceptTreeRefreshSupport(refreshState, conceptNavigationSupportProvider);
    }

    @Test
    void refreshConceptTree_marksPendingWhenBrowseUnavailable() {
        when(conceptNavigationSupportProvider.getIfAvailable()).thenReturn(null);

        support.refreshConceptTree();

        assertTrue(refreshState.consumeRefresh());
    }

    @Test
    void refreshConceptTree_invalidatesBrowseWhenAvailable() {
        when(conceptNavigationSupportProvider.getIfAvailable()).thenReturn(conceptNavigationSupport);

        support.refreshConceptTree();

        verify(conceptNavigationSupport).invalidateConceptTree();
        assertFalse(refreshState.consumeRefresh());
    }
}
