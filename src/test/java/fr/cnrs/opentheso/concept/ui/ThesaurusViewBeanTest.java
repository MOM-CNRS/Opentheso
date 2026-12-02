package fr.cnrs.opentheso.concept.ui;

import fr.cnrs.opentheso.concept.model.ConceptHierarchicalRelation;
import fr.cnrs.opentheso.concept.model.ConceptLabel;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.model.ConceptLinkItem;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.model.ConceptSummary;
import fr.cnrs.opentheso.concept.model.ConceptTreeNodeData;
import fr.cnrs.opentheso.concept.model.FacetDetailOverview;
import fr.cnrs.opentheso.concept.model.GroupTranslationItem;
import fr.cnrs.opentheso.concept.model.ThesaurusHomeOverview;
import fr.cnrs.opentheso.concept.model.ThesaurusMetadataItem;
import fr.cnrs.opentheso.concept.service.ConceptFullReadService;
import fr.cnrs.opentheso.concept.service.ConceptReadService;
import fr.cnrs.opentheso.concept.service.ThesaurusHomeReadService;
import fr.cnrs.opentheso.concept.service.ThesaurusHomeWriteService;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.repositories.ConceptDcTermRepository;
import fr.cnrs.opentheso.stats.service.ConsultationViewLogger;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.setting.model.ThesaurusLanguage;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.setting.service.ThesaurusPreferenceService;
import fr.cnrs.opentheso.setting.service.ThesaurusSearchLanguageSync;
import fr.cnrs.opentheso.setting.service.ThesaurusWorkLanguageService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.session.ThesaurusSelectionService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.toolbox.policy.ToolboxAccessPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusViewBeanTest {

    @Mock
    private ThesaurusHomeReadService thesaurusHomeReadService;
    @Mock
    private ThesaurusPreferenceService thesaurusPreferenceService;
    @Mock
    private ThesaurusWorkLanguageService thesaurusWorkLanguageService;
    @Mock
    private ThesaurusHomeWriteService thesaurusHomeWriteService;
    @Mock
    private ConceptReadService conceptReadService;
    @Mock
    private ConceptFullReadService conceptFullReadService;
    @Mock
    private UserSession userSession;
    @Mock
    private RightsService rightsService;
    @Mock
    private ThesaurusSelectionService thesaurusSelectionService;
    @Mock
    private LocaleBean localeBean;
    @Mock
    private ToolboxAccessPolicy toolboxAccessPolicy;
    @Mock
    private ConceptSelectionContext conceptSelectionContext;
    @Mock
    private ThesaurusSearchLanguageSync thesaurusSearchLanguageSync;
    @Mock
    private ConsultationShellBean consultationShellBean;
    @Mock
    private fr.cnrs.opentheso.proposition.ui.PropositionBean propositionBean;
    @Mock
    private ConceptDcTermRepository conceptDcTermRepository;
    @Mock
    private ConsultationViewLogger consultationViewLogger;
    @Mock
    private ObjectProvider<ThesaurusBrowseBean> thesaurusBrowseBean;

    private ThesaurusContext thesaurusContext;
    private ThesaurusViewBean bean;

    @BeforeEach
    void setUp() {
        // La fiche est lue via loadDetailWithSource (détail + snapshot, pour le total des NT) :
        // on délègue aux stubs loadDetail existants.
        org.mockito.Mockito.lenient()
                .when(conceptReadService.loadDetailWithSource(any(), any(), any(), anyBoolean()))
                .thenAnswer(inv -> conceptReadService.loadDetail(
                                inv.getArgument(0), inv.getArgument(1), inv.getArgument(2), (boolean) inv.getArgument(3))
                        .map(detail -> new fr.cnrs.opentheso.concept.service.ConceptReadService
                                .ConceptDetailLoadResult(detail, null)));
        thesaurusContext = new ThesaurusContext(thesaurusSelectionService, thesaurusWorkLanguageService);
        ReflectionTestUtils.setField(thesaurusContext, "defaultWorkLanguage", "fr");
        bean = new ThesaurusViewBean(
                thesaurusContext,
                thesaurusHomeReadService,
                thesaurusPreferenceService,
                thesaurusHomeWriteService,
                conceptReadService,
                conceptFullReadService,
                userSession,
                rightsService,
                localeBean,
                toolboxAccessPolicy,
                conceptSelectionContext,
                thesaurusSearchLanguageSync,
                consultationShellBean,
                propositionBean,
                conceptDcTermRepository,
                consultationViewLogger,
                thesaurusBrowseBean
        );
        lenient().when(conceptDcTermRepository.findAllByIdThesaurusAndIdConcept(any(), any()))
                .thenReturn(List.of());
    }

    @Test
    void doesNotSeedContextWhenEmpty() {
        assertNull(bean.getId());
        assertEquals("", bean.getTitle());
        assertFalse(bean.isIdentityCardVisible());
        assertFalse(bean.isStatisticsBlockVisible());
        verify(thesaurusSelectionService, never()).resolve(anyString());
        verify(thesaurusHomeReadService, never()).loadOverview(any(), any(), any());
    }

    @Test
    void reusesAlreadySelectedThesaurus() {
        thesaurusContext.selectThesaurus("TH2", "Autre thésaurus", "en");
        when(thesaurusHomeReadService.loadOverview("TH2", "en", "Autre thésaurus"))
                .thenReturn(overview("Autre thésaurus", 12, "Projet B"));

        assertEquals("TH2", bean.getId());
        assertEquals("Autre thésaurus", bean.getTitle());
        assertEquals(12, bean.getConceptCount());
        verify(thesaurusWorkLanguageService, never()).resolveForThesaurus("th17");
    }

    @Test
    void loadsThesaurusLanguagesFromContextAndKeepsWorkLanguage() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("de", "Allemand"),
                language("en", "Anglais"),
                language("fr", "Français")
        ));

        List<ThesaurusLanguage> languages = bean.getLanguages();

        assertEquals(3, languages.size());
        assertEquals("fr", bean.getSelectedLang());
        assertEquals("Français", languages.get(2).getValue());
        verify(thesaurusPreferenceService).loadUsedLanguages("th17", "fr");
        assertEquals("Français", bean.getSelectedLangLabel());
        assertEquals("FR", bean.getSelectedLangCode());
        assertEquals("🇫🇷", bean.getSelectedLangFlag());
        assertTrue(bean.currentWorkLangIs("fr"));
        assertTrue(bean.currentWorkLangIs("FR"));
        assertFalse(bean.currentWorkLangIs("en"));
        assertTrue(bean.isWorkLanguageSwitchable());
    }

    @Test
    void singleLanguageIsNotSwitchable() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("fr", "Français")
        ));

        assertEquals("fr", bean.getSelectedLang());
        assertEquals("Français", bean.getSelectedLangLabel());
        assertFalse(bean.isWorkLanguageSwitchable());
    }

    @Test
    void fallsBackToFirstLanguageWhenWorkLanguageIsMissing() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "it");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("de", "Allemand"),
                language("en", "Anglais")
        ));

        assertEquals("de", bean.getSelectedLang());
        assertEquals("de", thesaurusContext.resolveWorkLanguage());
    }

    @Test
    void onLanguageChange_writesWorkLanguageToContext() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("fr", "Français", "Pactols_Lieux"),
                language("en", "Anglais", "Pactols_Places")
        ));

        bean.setSelectedLang("en");
        bean.onLanguageChange();

        assertEquals("en", thesaurusContext.resolveWorkLanguage());
        assertEquals("Pactols_Places", thesaurusContext.getCurrentThesaurusTitle());
    }

    @Test
    void onLanguageChange_reloadsOpenConceptInNewLanguage() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("fr", "Français", "Pactols_Lieux"),
                language("en", "Anglais", "Pactols_Places")
        ));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));
        when(conceptReadService.loadDetail("th17", "c1", "en", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Places", "C")));

        bean.openTreeNode("c1", "concept");
        bean.setSelectedLang("en");
        bean.onLanguageChange();

        verify(conceptReadService).loadDetail("th17", "c1", "en", true);
        assertEquals("Places", bean.getSelectedConcept().getSummary().getPreferredLabel());
        assertEquals("Pactols_Places", bean.getTitle());
    }

    @Test
    void openConceptInTranslationLanguage_reloadsSameConceptInSelectedLang() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("fr", "Français", "Pactols_Lieux"),
                language("en", "Anglais", "Pactols_Places")
        ));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));
        when(conceptReadService.loadDetail("th17", "c1", "en", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Places", "C")));

        bean.openTreeNode("c1", "concept");
        bean.openConceptInTranslationLanguage("en");

        verify(thesaurusSearchLanguageSync).applyConsultationLanguageFromConceptTranslation("en");
        verify(conceptReadService).loadDetail("th17", "c1", "en", true);
        assertEquals("en", bean.getSelectedLang());
        assertEquals("Places", bean.getSelectedConcept().getSummary().getPreferredLabel());
        assertEquals("Pactols_Places", bean.getTitle());
    }

    @Test
    void openConceptInTranslationLanguage_ignoresBlankOrAll() {
        bean.openConceptInTranslationLanguage(" ");
        bean.openConceptInTranslationLanguage("all");

        verify(thesaurusSearchLanguageSync, never()).applyConsultationLanguageFromConceptTranslation(anyString());
    }

    @Test
    void alignmentSourcesUrl_keepsCurrentConceptForReturn() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));

        bean.openTreeNode("c1", "concept");

        assertEquals("setting/preference.xhtml?section=align&idc=c1", bean.getAlignmentSourcesUrl());
        assertEquals("thesaurus/consultation.xhtml?id=c1", bean.getSettingsReturnUrl());
        assertEquals("Retour au concept", bean.getSettingsReturnTitle());
    }

    @Test
    void settingsReturnUrl_fallsBackToHomeWhenNoConcept() {
        when(conceptSelectionContext.getConceptId()).thenReturn(null);

        assertEquals("setting/preference.xhtml?section=align", bean.getAlignmentSourcesUrl());
        assertEquals("index.xhtml", bean.getSettingsReturnUrl());
        assertEquals("Retour à l'accueil thésaurus", bean.getSettingsReturnTitle());
    }

    @Test
    void revealCurrentConceptInTree_expandsSessionConceptWithoutOpeningIt() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptSelectionContext.getConceptId()).thenReturn("c1");
        when(conceptReadService.loadBreadcrumbPaths("th17", "c1", "fr")).thenReturn(List.of());
        when(conceptReadService.loadBreadcrumb("th17", "c1", "fr")).thenReturn(List.of());

        bean.revealCurrentConceptInTree();

        assertEquals("c1", bean.getRevealedConceptId());
        verify(conceptReadService, never()).loadDetail(any(), any(), any(), any(Boolean.class));
    }

    @Test
    void restoreOpenedConcept_reopensConceptFromId() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true))
                .thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));
        when(conceptReadService.loadBreadcrumbPaths("th17", "c1", "fr")).thenReturn(List.of());
        when(conceptReadService.loadBreadcrumb("th17", "c1", "fr")).thenReturn(List.of());

        bean.restoreOpenedConcept("c1", "concept");

        assertTrue(bean.isConceptSelected());
        assertEquals("c1", bean.getSelectedId());
        assertEquals("c1", bean.getRevealedConceptId());
    }

    @Test
    void restoreOpenedConcept_skipsWhenNothingRequested() {
        bean.restoreOpenedConcept("", "");

        verify(conceptReadService, never()).loadDetail(any(), any(), any(), any(Boolean.class));
        assertFalse(bean.isDetailRequested());
    }

    @Test
    void notesOfType_keepsSelectedLanguageUntilToggle() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(
                language("fr", "Français"),
                language("en", "Anglais")
        ));
        ReflectionTestUtils.setField(bean, "selectedConcept", conceptDetailWithNotes(
                new ConceptNote("1", "definition", "fr", "Chat"),
                new ConceptNote("2", "definition", "en", "Cat")
        ));
        bean.setSelectedLang("fr");

        assertEquals(1, bean.notesOfType("definition").size());
        assertEquals("Chat", bean.notesOfType("definition").get(0).value());
        assertTrue(bean.isHasDisplayedNotes());
        assertTrue(bean.isNoteLanguageToggleVisible());
        assertFalse(bean.isShowAllNoteLanguages());

        bean.toggleNoteLanguages();

        assertTrue(bean.isShowAllNoteLanguages());
        assertTrue(bean.isHasDisplayedNotes());
        assertEquals(2, bean.notesOfType("definition").size());
    }

    @Test
    void loadsTreeRootsFromDatabase() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("c1", "Lieux", "", "concept", true),
                new ConceptTreeNodeData("c2", "Feuille", "N1", "file", false)
        ));

        List<ThesaurusTreeNode> roots = bean.getTreeRoots();

        assertEquals(2, roots.size());
        assertEquals("c1", roots.get(0).getId());
        assertEquals("Lieux", roots.get(0).getLabel());
        assertTrue(roots.get(0).isHasChildren());
        assertFalse(roots.get(0).isExpanded());
        assertEquals("valide", roots.get(0).getStatus());
        assertEquals("file", roots.get(1).getNodeType());
        verify(conceptReadService).loadTreeRootNodes("th17", "fr", false);
    }

    @Test
    void mapsCandidateNodesLikeTjarou() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("ark:/12148/ctj0u1", "Tjarou", "", "candidat", false)
        ));
        when(conceptReadService.loadCandidateMeta("th17", List.of("ark:/12148/ctj0u1")))
                .thenReturn(Collections.singletonList(new Object[]{"ark:/12148/ctj0u1", "anais.mauriceau", "2026-09-29"}));

        ThesaurusTreeNode node = bean.getTreeRoots().get(0);

        assertEquals("Tjarou", node.getLabel());
        assertEquals("candidat", node.getStatus());
        assertTrue(node.isCandidate());
        assertEquals("anais.mauriceau", node.getCandidateBy());
        assertEquals("2026-09-29", node.getCandidateOn());
    }

    @Test
    void toggleTreeNode_loadsChildrenOnExpand() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("c1", "Lieux", "", "concept", true)
        ));
        when(conceptReadService.loadTreeChildNodes("c1", "concept", "th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("c1a", "Enfant", "", "file", false)
        ));

        bean.toggleTreeNode("Lieux");

        ThesaurusTreeNode root = bean.getTreeRoots().get(0);
        assertTrue(root.isExpanded());
        assertEquals(1, root.getChildren().size());
        assertEquals("c1a", root.getChildren().get(0).getId());
        assertEquals(1, root.getChildren().get(0).getDepth());
        verify(conceptReadService).loadTreeChildNodes("c1", "concept", "th17", "fr", false);
    }

    @Test
    void loadsHomePageHtmlFromDatabase() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(thesaurusHomeReadService.loadOverview("th17", "fr", "Pactols_Lieux"))
                .thenReturn(overview("Pactols_Lieux", 10, "FRANTIQ", "<p>Description Pactols</p>"));

        assertTrue(bean.isHomePageHtmlPresent());
        assertEquals("<p>Description Pactols</p>", bean.getHomePageHtml());
        assertEquals("FRANTIQ", bean.getProjectName());
        assertTrue(bean.isPermalinkPresent());
        assertTrue(bean.isIdentityPresent());
        assertTrue(bean.isIdentityCardVisible());
        assertTrue(bean.isLastModifiedConceptsPresent());
        assertTrue(bean.isMetadataPresent());
        assertEquals("13 décembre 2023", bean.getLastModifiedExact());
        assertEquals("13 décembre 2023", bean.getLastModifiedLabel());
        bean.getConceptCount();
        bean.getPermalinkUrl();
        verify(thesaurusHomeReadService, times(1)).loadOverview("th17", "fr", "Pactols_Lieux");
    }

    @Test
    void refreshHomeOverview_reloadsCachedHome() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(thesaurusHomeReadService.loadOverview("th17", "fr", "Pactols_Lieux"))
                .thenReturn(overview("Pactols_Lieux", 10, "FRANTIQ", "<p>Ancien</p>"))
                .thenReturn(overview("Pactols_Lieux", 10, "FRANTIQ", "<p>Nouveau</p>"));

        assertEquals("<p>Ancien</p>", bean.getHomePageHtml());
        bean.refreshHomeOverview();
        assertEquals("<p>Nouveau</p>", bean.getHomePageHtml());
        verify(thesaurusHomeReadService, times(2)).loadOverview("th17", "fr", "Pactols_Lieux");
    }

    @Test
    void canEdit_requiresAdminOnThesaurus() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);

        assertTrue(bean.isCanEdit());
    }

    @Test
    void canEdit_deniesAnonymous() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(null);

        assertFalse(bean.isCanEdit());
    }

    @Test
    void canEdit_isCachedForTheView() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);

        assertTrue(bean.isCanEdit());
        assertTrue(bean.isCanEdit());

        verify(rightsService, times(1)).canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17");
    }

    @Test
    void conceptActionsVisible_requiresManagerOnThesaurus() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MUTATE_CONCEPT_STRUCTURE, "th17")).thenReturn(true);

        assertTrue(bean.isConceptActionsVisible());
    }

    @Test
    void conceptActionsVisible_deniesAnonymous() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(null);

        assertFalse(bean.isConceptActionsVisible());
    }

    @Test
    void startEditing_loadsHtmlWhenAllowed() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);
        when(thesaurusHomeWriteService.loadHtml("th17", "fr")).thenReturn("<p>actuel</p>");

        bean.startEditing();

        assertTrue(bean.isEditing());
        assertEquals("<p>actuel</p>", bean.getHomeHtml());
    }

    @Test
    void saveHomeHtml_persistsWhenAllowed() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);
        when(thesaurusHomeWriteService.saveHtml("th17", "fr", "<p>nouveau</p>")).thenReturn(true);

        bean.setHomeHtml("<p>nouveau</p>");
        bean.saveHomeHtml();

        assertFalse(bean.isEditing());
        assertEquals("Description enregistrée.", bean.getSaveMessage());
        verify(thesaurusHomeWriteService).saveHtml("th17", "fr", "<p>nouveau</p>");
    }

    @Test
    void saveHomeHtml_rejectsWhenNotAllowed() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(false);

        bean.setHomeHtml("<p>hack</p>");
        bean.saveHomeHtml();

        assertTrue(bean.isSaveError());
        verify(thesaurusHomeWriteService, never()).saveHtml("th17", "fr", "<p>hack</p>");
    }

    @Test
    void openTreeNode_loadsConceptForm() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true)).thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));

        bean.openTreeNode("c1", "concept");

        assertTrue(bean.isConceptSelected());
        assertFalse(bean.isCandidateSelected());
        assertFalse(bean.isFacetSelected());
        assertEquals("concept", bean.getSelectedKind());
        assertEquals("valide", bean.getConceptDisplayStatus());
        assertEquals("Lieux", bean.getSelectedConcept().getSummary().getPreferredLabel());
        assertEquals(0, bean.getBranchConceptCount());
        verify(conceptReadService).loadDetail("th17", "c1", "fr", true);
        verify(conceptReadService, never()).countBranchConcepts(any(), any());
        verify(conceptSelectionContext).update(eq("th17"), any(ConceptDetail.class));
        verify(propositionBean).clearConsultation();
        verify(propositionBean, never()).refreshBadgeCount();
        verify(consultationViewLogger).logConcept("Lieux", "fr", "c1", "Pactols_Lieux", "th17", "fr");
        verify(consultationViewLogger, never()).logCandidate(any(), any(), any(), any(), any(), any());
    }

    @Test
    void openTreeNode_revealsRelationValuesTenAtATime() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true)).thenReturn(Optional.of(
                conceptDetail("c1", "Lieux", "C", relations("bt", 25, "BT"), relations("nt", 8, "NT"), relations("rt", 12, "RT"))
        ));

        bean.openTreeNode("c1", "concept");

        assertEquals(10, bean.getVisibleBroaders().size());
        assertEquals("bt 0", bean.getVisibleBroaders().get(0).getLabel());
        assertTrue(bean.isBroaderMoreVisible());
        assertEquals(8, bean.getVisibleNarrowers().size());
        assertFalse(bean.isNarrowerMoreVisible());
        assertEquals(10, bean.getVisibleRelateds().size());
        assertTrue(bean.isRelatedMoreVisible());

        assertEquals("rel-term", bean.relationTermClass("bt", 0));
        assertEquals("", bean.relationTermDelay("bt", 9));
        bean.showMoreBroaders();
        assertEquals(20, bean.getVisibleBroaders().size());
        assertEquals("rel-term", bean.relationTermClass("bt", 9));
        assertEquals("rel-term is-new", bean.relationTermClass("bt", 10));
        assertEquals("animation-delay:0ms", bean.relationTermDelay("bt", 10));
        assertEquals("animation-delay:42ms", bean.relationTermDelay("bt", 11));
        bean.showMoreBroaders();
        assertEquals(25, bean.getVisibleBroaders().size());
        assertFalse(bean.isBroaderMoreVisible());

        bean.showMoreRelateds();
        assertEquals(12, bean.getVisibleRelateds().size());
        assertFalse(bean.isRelatedMoreVisible());
        verify(conceptFullReadService, never()).loadMoreNarrowers(any(), any(), any(), anyInt(), anyBoolean());

        when(conceptReadService.loadDetail("th17", "c2", "fr", true)).thenReturn(Optional.of(
                conceptDetail("c2", "Autre", "C", relations("bt", 2, "BT"), List.of(), List.of())
        ));
        bean.openTreeNode("c2", "concept");
        assertEquals(2, bean.getVisibleBroaders().size());
        assertFalse(bean.isBroaderMoreVisible());
        assertTrue(bean.getVisibleNarrowers().isEmpty());
    }

    @Test
    void showMoreNarrowers_appendsTheNextBatchPastTheFirstPage() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptFullReadService.hasMoreFromBatch(any())).thenAnswer(invocation -> {
            Object batch = invocation.getArgument(0);
            return batch instanceof List<?> values && values.size() > ConceptFullReadService.NARROWER_PAGE_SIZE;
        });
        when(conceptFullReadService.nextNarrowerOffset(anyInt())).thenAnswer(invocation ->
                invocation.getArgument(0, Integer.class) + ConceptFullReadService.NARROWER_PAGE_SIZE + 1);
        when(conceptFullReadService.loadMoreNarrowers("th17", "c1", "fr", 41, false)).thenReturn(List.of(
                new ConceptHierarchicalRelation("uri-a", "n41", "Suite 41", "NT"),
                new ConceptHierarchicalRelation("uri-b", "n42", "Suite 42", "NT")
        ));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true)).thenReturn(Optional.of(
                conceptDetail("c1", "Lieux", "C", List.of(), relations("nt", 41, "NT"), List.of())
        ));

        bean.openTreeNode("c1", "concept");

        assertEquals(20, bean.getVisibleNarrowers().size());
        assertTrue(bean.isNarrowerMoreVisible());
        bean.showMoreNarrowers();
        assertEquals(40, bean.getVisibleNarrowers().size());
        verify(conceptFullReadService, never()).loadMoreNarrowers(anyString(), anyString(), anyString(), anyInt(), anyBoolean());

        bean.showMoreNarrowers();

        assertEquals(43, bean.getVisibleNarrowers().size());
        assertEquals("Suite 41", bean.getVisibleNarrowers().get(41).getLabel());
        assertFalse(bean.isNarrowerMoreVisible());
        verify(conceptFullReadService).loadMoreNarrowers("th17", "c1", "fr", 41, false);
    }

    @Test
    void reloadSelectedConcept_reopensCurrentNode() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c1", "fr", true)).thenReturn(Optional.of(conceptDetail("c1", "Lieux", "C")));

        bean.openTreeNode("c1", "concept");
        bean.reloadSelectedConcept();

        verify(conceptReadService, times(2)).loadDetail("th17", "c1", "fr", true);
        assertTrue(bean.isConceptSelected());
        assertEquals("c1", bean.getSelectedId());
    }

    @Test
    void preferredTranslations_followMaquetteGrouping() {
        ConceptDetail detail = new ConceptDetail(
                new ConceptSummary("c1", "th17", "Bronze", "fr", "C", "", "concept", "", "", "", ""),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(
                        new ConceptLabel("en", "Bronze", true, false),
                        new ConceptLabel("en", "Bronze metal", false, false),
                        new ConceptLabel("de", "Bronze", true, false),
                        new ConceptLabel("en", "bronz", false, true)
                ),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
        ReflectionTestUtils.setField(bean, "selectedConcept", detail);

        assertEquals(2, bean.getPreferredTranslations().size());
        assertEquals("Bronze metal", bean.altTranslationsLabel("en"));
        assertEquals("", bean.altTranslationsLabel("de"));

        var items = bean.getTranslationViewItems();
        assertEquals(2, items.size());
        assertEquals("en", items.get(0).getLang());
        assertEquals("Bronze metal", items.get(0).getAlts());
        assertFalse(items.get(0).isTodo());
        assertEquals("de", items.get(1).getLang());
        assertFalse(items.get(1).isTodo());
    }

    @Test
    void translationViewItems_skipWorkLanguageAndMarkBlankAsTodo() {
        ConceptDetail detail = new ConceptDetail(
                new ConceptSummary("c1", "th17", "Bronze", "fr", "C", "", "concept", "", "", "", ""),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(
                        new ConceptLabel("fr", "Bronze", true, false),
                        new ConceptLabel("en", "", true, false)
                ),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
        ReflectionTestUtils.setField(bean, "selectedConcept", detail);
        ReflectionTestUtils.setField(bean, "selectedLang", "fr");

        var items = bean.getTranslationViewItems();
        assertEquals(1, items.size());
        assertEquals("en", items.get(0).getLang());
        assertTrue(items.get(0).isTodo());
        assertEquals("rtl", bean.textDirection("ar"));
        assertEquals("ltr", bean.textDirection("en"));
    }

    @Test
    void facetTranslationViewItems_markBlankAsTodoAndSkipWorkLanguage() {
        ReflectionTestUtils.setField(bean, "selectedLang", "fr");
        ReflectionTestUtils.setField(bean, "selectedFacet", new FacetDetailOverview(
                "f1", "Techniques", "fr", "c1", "Adobe",
                List.of(),
                List.of(
                        new GroupTranslationItem("fr", "Techniques"),
                        new GroupTranslationItem("en", "Techniques"),
                        new GroupTranslationItem("de", ""),
                        new GroupTranslationItem("", "Ignoré")
                ),
                List.of()
        ));

        var items = bean.getFacetTranslationViewItems();
        assertEquals(2, items.size());
        assertEquals("en", items.get(0).getLang());
        assertFalse(items.get(0).isTodo());
        assertEquals("de", items.get(1).getLang());
        assertTrue(items.get(1).isTodo());
    }

    @Test
    void flagEmoji_mapsLanguageToRegionalIndicator() {
        assertEquals("🇫🇷", bean.flagEmoji("fr"));
        assertEquals("🇬🇧", bean.flagEmoji("en"));
        assertEquals("🏳️", bean.flagEmoji(""));
    }

    @Test
    void openTreeNode_loadsCandidateFormFromStatus() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "ctj0u1", "fr", true))
                .thenReturn(Optional.of(conceptDetail("ctj0u1", "Tjarou", "CA")));
        when(conceptReadService.loadCandidateMeta("th17", List.of("ctj0u1")))
                .thenReturn(Collections.singletonList(new Object[]{"ctj0u1", "anais.mauriceau", "2026-09-29"}));

        bean.openTreeNode("ctj0u1", "file");

        assertTrue(bean.isCandidateSelected());
        assertEquals("candidat", bean.getSelectedKind());
        assertEquals("candidat", bean.getConceptDisplayStatus());
        assertEquals("Tjarou", bean.getCandidateTitle());
        assertEquals("anais.mauriceau", bean.getCandidateBy());
        assertEquals("2026-09-29", bean.getCandidateOn());
        assertFalse(bean.isRejectedSelected());
        verify(consultationViewLogger).logCandidate("Tjarou", "fr", "ctj0u1", "Pactols_Lieux", "th17", "fr");
        verify(consultationViewLogger, never()).logConcept(any(), any(), any(), any(), any(), any());
    }

    @Test
    void openTreeNode_addsRejectedBadgeBesideCandidate() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "crej01", "fr", true))
                .thenReturn(Optional.of(conceptDetail("crej01", "Bronze blanc", "CA")));
        when(conceptReadService.loadCandidateMeta("th17", List.of("crej01")))
                .thenReturn(Collections.singletonList(new Object[]{"crej01", "a.costa", "2026-02-20", 3}));

        bean.openTreeNode("crej01", "rejete");

        assertTrue(bean.isCandidateSelected());
        assertTrue(bean.isRejectedSelected());
        assertEquals("rejete", bean.getConceptDisplayStatus());
    }

    @Test
    void mapsRejectedNodesAsCandidatesWithRejectedFlag() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("crej01", "Bronze blanc", "", "rejete", false)
        ));
        when(conceptReadService.loadCandidateMeta("th17", List.of("crej01")))
                .thenReturn(Collections.singletonList(new Object[]{"crej01", "a.costa", "2026-02-20", 3}));

        ThesaurusTreeNode node = bean.getTreeRoots().get(0);

        assertTrue(node.isCandidate());
        assertTrue(node.isRejected());
        assertEquals("rejete", node.getStatus());
    }

    @Test
    void openTreeNode_marksDeprecatedStatusForMaquette() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadDetail("th17", "c-dep", "fr", true))
                .thenReturn(Optional.of(conceptDetail("c-dep", "Ancien terme", "DEP")));

        bean.openTreeNode("c-dep", "concept");

        assertTrue(bean.isSelectedConceptDeprecated());
        assertEquals("deprecie", bean.getConceptDisplayStatus());
    }

    @Test
    void openTreeNode_loadsFacetForm() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadFacetDetail("th17", "f1", "fr")).thenReturn(Optional.of(
                new FacetDetailOverview("f1", "Techniques", "fr", "c1", "Adobe", List.of(), List.of(), List.of())
        ));

        bean.openTreeNode("f1", "facet");

        assertTrue(bean.isFacetSelected());
        assertEquals("facet", bean.getSelectedKind());
        assertEquals("Techniques", bean.getSelectedFacet().getLabel());
        assertNull(bean.getSelectedConcept());
        verify(conceptReadService).loadFacetDetail("th17", "f1", "fr");
        verify(conceptSelectionContext).clear();
        verify(consultationViewLogger).logFacet("Techniques", "fr", "f1", "Pactols_Lieux", "th17", "fr");
    }

    @Test
    void openTreeNode_logsFacetThroughConceptView() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        FacetDetailOverview facet = new FacetDetailOverview(
                "f1", "Techniques", "fr", "c1", "Adobe", List.of(), List.of(), List.of());
        when(conceptReadService.loadFacetDetail("th17", "f1", "fr")).thenReturn(Optional.of(facet));
        ThesaurusBrowseBean browse = mock(ThesaurusBrowseBean.class);
        when(thesaurusBrowseBean.getIfAvailable()).thenReturn(browse);

        bean.openTreeNode("f1", "facet");

        verify(browse).logConceptView(facet);
        verify(consultationViewLogger, never()).logFacet(any(), any(), any(), any(), any(), any());
    }

    @Test
    void breadcrumbEnabled_followsThesaurusPreference() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        ThesaurusPreferences preferences = mock(ThesaurusPreferences.class);
        when(preferences.breadcrumb()).thenReturn(true);
        when(thesaurusPreferenceService.loadPreferencesOrNull("th17", "fr")).thenReturn(preferences);

        assertTrue(bean.isBreadcrumbEnabled());
    }

    @Test
    void breadcrumbEnabled_isHiddenWhenPreferenceIsOff() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        ThesaurusPreferences preferences = mock(ThesaurusPreferences.class);
        when(preferences.breadcrumb()).thenReturn(false);
        when(thesaurusPreferenceService.loadPreferencesOrNull("th17", "fr")).thenReturn(preferences);

        assertFalse(bean.isBreadcrumbEnabled());
    }

    @Test
    void customRelationVisible_followsThesaurusPreference() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        ThesaurusPreferences preferences = mock(ThesaurusPreferences.class);
        when(preferences.useCustomRelation()).thenReturn(true);
        when(thesaurusPreferenceService.loadPreferencesOrNull("th17", "fr")).thenReturn(preferences);

        assertTrue(bean.isCustomRelationVisible());
    }

    @Test
    void sortByNotation_followsThesaurusPreference() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        ThesaurusPreferences preferences = mock(ThesaurusPreferences.class);
        when(preferences.sortByNotation()).thenReturn(true);
        when(thesaurusPreferenceService.loadPreferencesOrNull("th17", "fr")).thenReturn(preferences);

        assertTrue(bean.isSortByNotation());
    }

    @Test
    void sortByNotation_defaultsToAlphabeticWhenPreferenceIsOff() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        ThesaurusPreferences preferences = mock(ThesaurusPreferences.class);
        when(preferences.sortByNotation()).thenReturn(false);
        when(thesaurusPreferenceService.loadPreferencesOrNull("th17", "fr")).thenReturn(preferences);

        assertFalse(bean.isSortByNotation());
    }

    @Test
    void setNotationSort_reloadsTreeWithNotationOrder() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", true)).thenReturn(List.of(
                new ConceptTreeNodeData("c1", "Zèbre", "02", "concept", false),
                new ConceptTreeNodeData("c2", "Abeille", "01", "file", false)
        ));

        bean.setNotationSort();
        List<ThesaurusTreeNode> roots = bean.getTreeRoots();

        assertTrue(bean.isSortByNotation());
        assertEquals("c1", roots.get(0).getId());
        verify(conceptReadService).loadTreeRootNodes("th17", "fr", true);
    }

    @Test
    void applyPreferenceTreeSort_reloadsFromSavedPreference() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", true)).thenReturn(List.of(
                new ConceptTreeNodeData("c2", "Abeille", "01", "file", false)
        ));

        bean.applyPreferenceTreeSort(true);

        assertTrue(bean.isSortByNotation());
        assertEquals("c2", bean.getTreeRoots().get(0).getId());
        verify(conceptReadService).loadTreeRootNodes("th17", "fr", true);
    }

    @Test
    void cancelEditing_clearsDraft() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);
        when(thesaurusHomeWriteService.loadHtml("th17", "fr")).thenReturn("<p>actuel</p>");

        bean.startEditing();
        bean.cancelEditing();

        assertFalse(bean.isEditing());
        assertNull(bean.getHomeHtml());
        assertFalse(bean.isSaveError());
    }

    @Test
    void saveHomeHtml_reportsFailure() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);
        when(thesaurusHomeWriteService.saveHtml("th17", "fr", "<p>nouveau</p>")).thenReturn(false);

        bean.setHomeHtml("<p>nouveau</p>");
        bean.saveHomeHtml();

        assertTrue(bean.isSaveError());
        assertEquals("L'enregistrement a échoué.", bean.getSaveMessage());
    }

    @Test
    void reloadTree_invalidatesCachedRoots() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(localeBean.getIdLangue()).thenReturn("fr");
        when(thesaurusPreferenceService.loadUsedLanguages("th17", "fr")).thenReturn(List.of(language("fr", "Français")));
        when(conceptReadService.loadTreeRootNodes("th17", "fr", false)).thenReturn(List.of(
                new ConceptTreeNodeData("c1", "Lieux", "", "concept", false)
        ));

        assertEquals(1, bean.getTreeRoots().size());
        bean.reloadTree();
        assertEquals(1, bean.getTreeRoots().size());
        verify(conceptReadService, times(2)).loadTreeRootNodes("th17", "fr", false);
    }

    @Test
    void workshopAndMaintenanceAreHiddenWithoutRights() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(toolboxAccessPolicy.canAccessWorkshop(userSession)).thenReturn(false);
        when(toolboxAccessPolicy.canAccessMaintenance(userSession, "th17")).thenReturn(false);
        when(toolboxAccessPolicy.canViewStatistics(userSession)).thenReturn(true);
        when(userSession.getCurrentUserId()).thenReturn(null);
        when(userSession.isLoggedIn()).thenReturn(false);

        assertTrue(bean.isIdentityCardVisible());
        assertFalse(bean.isWorkshopVisible());
        assertFalse(bean.isMaintenanceVisible());
        assertFalse(bean.isSettingsVisible());
        assertTrue(bean.isStatisticsDetailVisible());
        assertFalse(bean.isStatisticsBlockVisible());
    }

    @Test
    void statisticsBlockIsVisibleWhenLoggedIn() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(userSession.isLoggedIn()).thenReturn(true);

        assertTrue(bean.isIdentityCardVisible());
        assertTrue(bean.isStatisticsBlockVisible());
    }

    @Test
    void workshopAndMaintenanceAreVisibleWithRights() {
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        when(toolboxAccessPolicy.canAccessWorkshop(userSession)).thenReturn(true);
        when(toolboxAccessPolicy.canAccessMaintenance(userSession, "th17")).thenReturn(true);
        when(userSession.getCurrentUserId()).thenReturn(9);
        when(rightsService.canOnThesaurus(9, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);

        assertTrue(bean.isWorkshopVisible());
        assertTrue(bean.isMaintenanceVisible());
        assertTrue(bean.isSettingsVisible());
    }

    private static ThesaurusLanguage language(String code, String label) {
        return language(code, label, "");
    }

    private static ThesaurusLanguage language(String code, String label, String title) {
        return new ThesaurusLanguage(1L, code, "", title, label);
    }

    private static ThesaurusHomeOverview overview(String title, int count, String project) {
        return overview(title, count, project, "<p>Bienvenue</p>");
    }

    private static ThesaurusHomeOverview overview(String title, int count, String project, String html) {
        return new ThesaurusHomeOverview(
                title,
                count,
                project,
                "13 décembre 2023",
                "13 décembre 2023",
                "http://localhost/opentheso/?idt=th17",
                "localhost/opentheso/?idt=th17",
                List.of(new ConceptLinkItem("c1", "Lieux")),
                List.of(new ThesaurusMetadataItem(1, "title", title, "fr", "string")),
                html
        );
    }

    @Test
    void markTreeNodeInserted_updatesLoadedCandidateWithoutCollapsingParent() {
        ThesaurusTreeNode parent = new ThesaurusTreeNode();
        parent.setId("parent");
        parent.setNodeType("concept");
        parent.setStatus("valide");
        parent.setExpanded(true);
        parent.setChildrenLoaded(true);
        parent.setHasChildren(true);
        parent.setPath("Parent");

        ThesaurusTreeNode candidate = new ThesaurusTreeNode();
        candidate.setId("c1");
        candidate.setNodeType("candidat");
        candidate.setStatus("candidat");
        candidate.setCandidateBy("Ada");
        candidate.setCandidateOn("2026-01-01");
        candidate.setHasChildren(false);
        candidate.setPath("Parent/Candidat");
        parent.getChildren().add(candidate);

        ReflectionTestUtils.setField(bean, "treeRoots", new java.util.ArrayList<>(List.of(parent)));

        bean.markTreeNodeInserted("c1");

        assertEquals("insere", candidate.getStatus());
        assertEquals("file", candidate.getNodeType());
        assertEquals("", candidate.getCandidateBy());
        assertFalse(candidate.isCandidate());
        assertTrue(parent.isExpanded());
    }

    @Test
    void markTreeNodeInserted_reloadsTreeWhenNodeIsNotLoaded() {
        ThesaurusTreeNode other = new ThesaurusTreeNode();
        other.setId("other");
        other.setStatus("valide");
        ReflectionTestUtils.setField(bean, "treeRoots", new java.util.ArrayList<>(List.of(other)));

        bean.markTreeNodeInserted("missing");

        assertNull(ReflectionTestUtils.getField(bean, "treeRoots"));
    }

    @Test
    void markSelectedAsConcept_leavesCandidateMode() {
        ReflectionTestUtils.setField(bean, "selectedConcept", conceptDetail("c1", "Lieux", "CA"));
        ReflectionTestUtils.setField(bean, "selectedKind", "candidat");
        ReflectionTestUtils.setField(bean, "candidateRejected", true);

        bean.markSelectedAsConcept();

        assertTrue(bean.isConceptSelected());
        assertFalse(bean.isCandidateSelected());
        assertFalse(bean.isRejectedSelected());
    }

    private static ConceptDetail conceptDetailWithNotes(ConceptNote... notes) {
        return new ConceptDetail(
                new ConceptSummary("c1", "th17", "Lieux", "fr", "C", "", "concept", "", "", "", ""),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(notes),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
    }

    private static ConceptDetail conceptDetail(String id, String label, String status) {
        return conceptDetail(id, label, status, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }

    private static ConceptDetail conceptDetail(
            String id,
            String label,
            String status,
            List<ConceptRelation> broaders,
            List<ConceptRelation> narrowers,
            List<ConceptRelation> relateds
    ) {
        return new ConceptDetail(
                new ConceptSummary(id, "th17", label, "fr", status, "", "concept", "", "", "", ""),
                Collections.emptyList(),
                broaders,
                narrowers,
                relateds,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
    }

    private static List<ConceptRelation> relations(String prefix, int count, String role) {
        var values = new java.util.ArrayList<ConceptRelation>();
        for (int index = 0; index < count; index++) {
            values.add(new ConceptRelation(prefix + index, prefix + " " + index, "", role));
        }
        return values;
    }

    @Test
    void relationNatureLabel_dependsOnDisplayedSide() {
        when(localeBean.getMsg("concept.rel.nature.bt.part")).thenReturn("partie de");
        when(localeBean.getMsg("concept.rel.nature.nt.part")).thenReturn("partie");

        assertEquals("partie de", bean.relationNatureLabel("bt", "BTP"));
        assertEquals("partie", bean.relationNatureLabel("nt", "NTP"));
        assertEquals("", bean.relationNatureLabel("bt", "BT"));
        assertEquals("", bean.relationNatureLabel("rt", "RT"));
    }
}
