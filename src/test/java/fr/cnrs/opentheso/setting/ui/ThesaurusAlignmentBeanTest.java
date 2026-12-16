package fr.cnrs.opentheso.setting.ui;

import fr.cnrs.opentheso.concept.alignment.model.AlignmentSourceItem;
import fr.cnrs.opentheso.concept.alignment.service.ConceptAlignmentAdminService;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.setting.service.ThesaurusSettingsPersistService;
import fr.cnrs.opentheso.setting.service.ThesaurusWorkLanguageService;
import fr.cnrs.opentheso.shared.session.ThesaurusSelectionService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusAlignmentBeanTest {

    @Mock
    private ThesaurusSelectionService thesaurusSelectionService;
    @Mock
    private ThesaurusWorkLanguageService thesaurusWorkLanguageService;
    @Mock
    private UserSession userSession;
    @Mock
    private RightsService rightsService;
    @Mock
    private ConceptAlignmentAdminService conceptAlignmentAdminService;

    private ThesaurusAlignmentBean bean;

    @BeforeEach
    void setUp() {
        ThesaurusContext thesaurusContext = new ThesaurusContext(
                thesaurusSelectionService, thesaurusWorkLanguageService);
        ReflectionTestUtils.setField(thesaurusContext, "defaultWorkLanguage", "fr");
        thesaurusContext.selectThesaurus("th17", "Pactols_Lieux", "fr");
        SettingsAccess access = new SettingsAccess(thesaurusContext, userSession, rightsService);
        ThesaurusSettingsPersistService persistService =
                new ThesaurusSettingsPersistService(null, null, conceptAlignmentAdminService, null);
        bean = new ThesaurusAlignmentBean(access, conceptAlignmentAdminService, persistService);
    }

    @Test
    void getAlignmentSources_loadsAllSourcesWithActivationForCurrentThesaurus() {
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of(
                new AlignmentSourceItem(1, "Wikidata", "Wiki", true, true, "wikidata", "https://www.wikidata.org/")
        ));

        assertEquals(1, bean.getAlignmentSources().size());
        assertTrue(bean.getAlignmentSources().get(0).isSelected());
    }

    @Test
    void toggleAlignmentSource_savesImmediately() {
        grantEdit();
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of(
                new AlignmentSourceItem(1, "Wikidata", "Wiki", false, true, "wikidata", "https://www.wikidata.org/")
        ));

        bean.toggleAlignmentSource(1);

        verify(conceptAlignmentAdminService).setSourceSelected("th17", 1, true);
    }

    @Test
    void createAlignmentSource_savesOpenthesoSourceImmediately() {
        grantEdit();
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of());
        when(conceptAlignmentAdminService.validateOpenthesoSource(
                "Pactols", "https://opentheso.example", "th1")).thenReturn(null);
        bean.setNewAlignmentSourceName("Pactols");
        bean.setNewAlignmentSourceUri("https://opentheso.example");
        bean.setNewAlignmentSourceThesaurusId("th1");
        bean.setNewAlignmentSourceDescription("Thésaurus distant");

        bean.createAlignmentSource();

        verify(conceptAlignmentAdminService).addLocalSource(
                "th17", 2, "Pactols",
                "https://opentheso.example/api/search?q=##value##&lang=##lang##&theso=th1",
                "Thésaurus distant", "Opentheso", true);
        assertFalse(bean.isAlignmentDialogOpen());
        assertEquals("Source ajoutée", bean.getAlignmentMessage());
    }

    @Test
    void createAlignmentSource_savesOtherTypeAndKeepsDialogOpenWhenRefused() {
        grantEdit();
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of());
        when(conceptAlignmentAdminService.addLocalSource(
                any(), anyInt(), any(), any(), any(), any(), anyBoolean())).thenReturn("Source déjà existante");
        bean.prepareCreateAlignmentSource();
        bean.setNewAlignmentSourceName("Biblissima");
        bean.setNewAlignmentSourceType("Wikidata_rest");
        bean.setNewAlignmentSourceUri("https://data.biblissima.fr/w/api.php?search=##value##");

        bean.createAlignmentSource();

        verify(conceptAlignmentAdminService).addLocalSource(
                "th17", 2, "Biblissima", "https://data.biblissima.fr/w/api.php?search=##value##",
                "", "Wikidata_rest", true);
        assertTrue(bean.isAlignmentDialogOpen());
        assertTrue(bean.isAlignmentError());
        assertEquals("Source déjà existante", bean.getAlignmentMessage());
        assertEquals("Biblissima", bean.getNewAlignmentSourceName());
        assertTrue(bean.getAlignmentSources().isEmpty());
    }

    @Test
    void createAlignmentSource_keepsDialogOpenWhenServiceRejects() {
        grantEdit();
        when(conceptAlignmentAdminService.validateOpenthesoSource(
                "Pactols", "https://opentheso.example", "th1")).thenReturn("Ping impossible");
        bean.setNewAlignmentSourceName("Pactols");
        bean.setNewAlignmentSourceUri("https://opentheso.example");
        bean.setNewAlignmentSourceThesaurusId("th1");
        bean.prepareCreateAlignmentSource();
        bean.setNewAlignmentSourceName("Pactols");
        bean.setNewAlignmentSourceUri("https://opentheso.example");
        bean.setNewAlignmentSourceThesaurusId("th1");

        bean.createAlignmentSource();

        assertTrue(bean.isAlignmentDialogOpen());
        assertEquals("Ping impossible", bean.getAlignmentMessage());
    }

    @Test
    void prepareEditAlignmentSource_ignoresGlobalSourceForThesaurusAdmin() {
        grantEdit();
        when(userSession.isSuperAdmin()).thenReturn(false);
        AlignmentSourceItem global = new AlignmentSourceItem(
                8, "Wikidata", "", true, true,
                new AlignmentSourceItem.SourceDetails("wikidata", "https://wikidata.org/", "other"));

        bean.prepareEditAlignmentSource(global);

        assertFalse(bean.isAlignmentDialogOpen());
    }

    @Test
    void prepareEditAlignmentSource_opensGlobalSourceWhenSuperAdmin() {
        grantEdit();
        when(userSession.isSuperAdmin()).thenReturn(true);
        AlignmentSourceItem global = new AlignmentSourceItem(
                8, "Wikidata", "", true, true,
                new AlignmentSourceItem.SourceDetails("wikidata", "https://wikidata.org/", "other"));

        bean.prepareEditAlignmentSource(global);

        assertTrue(bean.isAlignmentEditDialog());
        assertEquals("Wikidata", bean.getNewAlignmentSourceName());
    }

    @Test
    void deleteAlignmentSource_savesImmediately() {
        grantEdit();
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of(
                new AlignmentSourceItem(2, "Local", "Opentheso local", true, false, "Opentheso", "https://ex.org/")
        ), List.of());
        when(conceptAlignmentAdminService.removeSourceFromThesaurus("th17", 2)).thenReturn(true);
        bean.prepareDeleteAlignmentSource(bean.getAlignmentSources().get(0));

        bean.deleteAlignmentSource();

        verify(conceptAlignmentAdminService).removeSourceFromThesaurus("th17", 2);
        assertTrue(bean.getAlignmentSources().isEmpty());
        assertFalse(bean.isAlignmentDialogOpen());
        assertEquals("Source supprimée", bean.getAlignmentMessage());
    }

    @Test
    void deleteAlignmentSource_globalSourceIsOnlyRemovedFromThesaurus() {
        grantEdit();
        when(userSession.isSuperAdmin()).thenReturn(true);
        AlignmentSourceItem global = new AlignmentSourceItem(
                8, "Wikidata", "", true, true,
                new AlignmentSourceItem.SourceDetails("wikidata", "https://wikidata.org/", "other"));
        AlignmentSourceItem unassigned = new AlignmentSourceItem(
                8, "Wikidata", "", false, true,
                new AlignmentSourceItem.SourceDetails("wikidata", "https://wikidata.org/", "other"));
        when(conceptAlignmentAdminService.listSourcesForManagement("th17"))
                .thenReturn(List.of(global), List.of(unassigned));
        when(conceptAlignmentAdminService.removeSourceFromThesaurus("th17", 8)).thenReturn(true);
        bean.prepareDeleteAlignmentSource(bean.getAlignmentSources().get(0));
        assertTrue(bean.isDeletingGlobalSource());

        bean.deleteAlignmentSource();

        verify(conceptAlignmentAdminService).removeSourceFromThesaurus("th17", 8);
        assertEquals(1, bean.getAlignmentSources().size());
        assertFalse(bean.getAlignmentSources().get(0).isSelected());
        assertEquals("Source retirée de ce thésaurus", bean.getAlignmentMessage());
        assertFalse(bean.isDeletingGlobalSource());
    }

    @Test
    void deleteAlignmentSource_keepsDialogOpenWhenRefused() {
        grantEdit();
        when(conceptAlignmentAdminService.listSourcesForManagement("th17")).thenReturn(List.of(
                new AlignmentSourceItem(2, "Local", "", true, false, "Opentheso", "https://ex.org/")));
        when(conceptAlignmentAdminService.removeSourceFromThesaurus("th17", 2)).thenReturn(false);
        bean.prepareDeleteAlignmentSource(bean.getAlignmentSources().get(0));

        bean.deleteAlignmentSource();

        assertTrue(bean.isAlignmentDeleteDialog());
        assertTrue(bean.isAlignmentError());
        assertEquals(1, bean.getAlignmentSources().size());
    }

    private void grantEdit() {
        lenient().when(userSession.getCurrentUserId()).thenReturn(2);
        lenient().when(rightsService.canOnThesaurus(2, Permission.MANAGE_THESAURUS, "th17")).thenReturn(true);
    }
}
