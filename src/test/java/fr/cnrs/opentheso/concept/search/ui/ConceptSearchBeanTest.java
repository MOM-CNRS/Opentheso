package fr.cnrs.opentheso.concept.search.ui;

import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchKind;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchMode;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchResult;
import fr.cnrs.opentheso.concept.search.model.ConceptSearchSuggestion;
import fr.cnrs.opentheso.concept.search.service.ConceptSearchService;
import fr.cnrs.opentheso.concept.session.ConceptNavigationSupport;
import fr.cnrs.opentheso.setting.fixtures.SettingTestFixtures;
import fr.cnrs.opentheso.setting.service.ThesaurusPreferenceService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.stats.service.StatEventService;
import fr.cnrs.opentheso.test.support.PrimeFacesTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.primefaces.event.SelectEvent;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptSearchBeanTest {

    @Mock
    private ConceptSearchService conceptSearchService;
    @Mock
    private ThesaurusContext thesaurusContext;
    @Mock
    private ThesaurusPreferenceService thesaurusPreferenceService;
    @Mock
    private UserSession userSession;
    @Mock
    private LocaleBean localeBean;
    @Mock
    private ConceptNavigationSupport conceptNavigationSupport;
    @Mock
    private StatEventService statEventService;

    private ConceptSearchBean bean;

    @BeforeEach
    void setUp() {
        bean = new ConceptSearchBean(
                conceptSearchService,
                thesaurusContext,
                thesaurusPreferenceService,
                userSession,
                localeBean,
                conceptNavigationSupport,
                statEventService
        );
    }

    @Test
    void syncFromContext_loadsLanguages() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        when(thesaurusContext.resolveWorkLanguage()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("TH1", "fr"))
                .thenReturn(SettingTestFixtures.samplePreferences().languages());

        bean.syncFromContext();

        assertEquals("fr", bean.getSearchLang());
        assertEquals(1, bean.getAvailableLanguages().size());
    }

    @Test
    void clear_resetsSearchState() {
        bean.setSearchValue("chat");
        bean.setResultsVisible(true);
        bean.setSingleResultSelected(true);

        bean.clear();

        assertNull(bean.getSearchValue());
        assertFalse(bean.isResultsVisible());
        assertFalse(bean.isSingleResultSelected());
    }

    @Test
    void onLanguageChange_updatesContextLanguageAndReloadsPage() {
        bean.setSearchLang("en");

        bean.onLanguageChange();

        verify(thesaurusContext).changeWorkLanguage("en");
        verify(conceptNavigationSupport).reloadAfterLanguageChange();
    }

    @Test
    void onLanguageChange_keepsDisplayLanguageWhenAllSelected() {
        bean.setSearchLang("all");

        bean.onLanguageChange();

        verify(thesaurusContext, never()).changeWorkLanguage(org.mockito.ArgumentMatchers.anyString());
        verify(conceptNavigationSupport, never()).reloadAfterLanguageChange();
    }

    @Test
    void complete_returnsEmptyWhenSearchUnavailable() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn(null);

        assertTrue(bean.complete("chat").isEmpty());
    }

    @Test
    void syncFromContext_handlesPreferenceFailure() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        when(thesaurusContext.resolveWorkLanguage()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("TH1", "fr")).thenThrow(new RuntimeException("db"));

        bean.syncFromContext();

        assertTrue(bean.getAvailableLanguages().isEmpty());
    }

    @Test
    void isPreprogrammedSearchAvailable_requiresLoginAndThesaurus() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        when(userSession.isLoggedIn()).thenReturn(true);

        assertTrue(bean.isPreprogrammedSearchAvailable());
    }

    @Test
    void complete_usesExactMatchMode() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        when(userSession.isLoggedIn()).thenReturn(true);
        bean.setExactMatch(true);
        when(conceptSearchService.autocomplete(
                eq("chat"), eq(ConceptSearchMode.EXACT), eq("TH1"), org.mockito.ArgumentMatchers.isNull(), eq(false)
        )).thenReturn(List.of());

        bean.complete("chat");

        verify(conceptSearchService).autocomplete(
                eq("chat"), eq(ConceptSearchMode.EXACT), eq("TH1"), org.mockito.ArgumentMatchers.isNull(), eq(false)
        );
    }
}
