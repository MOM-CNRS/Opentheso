package fr.cnrs.opentheso.admin.ui;

import fr.cnrs.opentheso.admin.model.InstanceAlignmentSource;
import fr.cnrs.opentheso.admin.service.InstanceAlignmentSourceService;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstanceAlignmentSourcesBeanTest {

    @Mock
    private UserSession userSession;
    @Mock
    private LocaleBean localeBean;
    @Mock
    private InstanceAlignmentSourceService service;

    private InstanceAlignmentSourcesBean bean;

    private static final InstanceAlignmentSource WIKIDATA = new InstanceAlignmentSource(
            1, "Wikidata", "", "Wikidata_sparql", "https://query.wikidata.org", true, null, null, 4);
    private static final InstanceAlignmentSource BIBLISSIMA = new InstanceAlignmentSource(
            2, "Biblissima", "Référentiels", "Wikidata_rest", "https://data.biblissima.fr", false, "th1", "Pactols", 2);

    @BeforeEach
    void setUp() {
        bean = new InstanceAlignmentSourcesBean(userSession, localeBean, service);
        lenient().when(localeBean.getMsg(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(localeBean.getMsg(anyString())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void load_isRefusedWithoutSuperAdmin() {
        when(userSession.canAccessSuperAdminScreen()).thenReturn(false);

        bean.load();

        assertTrue(bean.getSources().isEmpty());
        verifyNoInteractions(service);
    }

    @Test
    void filters_byScopeAndText() {
        loadAsSuperAdmin();

        assertEquals(2, bean.getFilteredSources().size());
        bean.setScope("global");
        assertEquals(List.of(WIKIDATA), bean.getFilteredSources());
        bean.setScope("all");
        bean.setQuery("pactols");
        assertEquals(List.of(BIBLISSIMA), bean.getFilteredSources());
        assertEquals(1, bean.getGlobalCount());
        assertEquals(1, bean.getLocalCount());
    }

    @Test
    void makeLocal_listsThesauriThatLoseTheSource() {
        loadAsSuperAdmin();
        when(service.thesauriUsing(true, 1)).thenReturn(List.of("th1", "th2"));

        bean.openMakeLocal(1);
        bean.setOwnerChoice("th1");

        assertEquals(List.of("Thésaurus 2"), bean.getLosingTitles());
    }

    @Test
    void confirm_makeLocal_keepsDialogOpenWithoutOwner() {
        loadAsSuperAdmin();
        when(service.makeLocal(true, 1, "")).thenReturn(InstanceAlignmentSourceService.Result.OWNER_REQUIRED);
        bean.openMakeLocal(1);

        bean.confirm();

        assertTrue(bean.isDialogOpen());
        assertEquals("admin.alignSources.error.owner", bean.getDialogError());
    }

    @Test
    void create_keepsDialogOpenWithServiceError() {
        loadAsSuperAdmin();
        when(userSession.getCurrentUserId()).thenReturn(7);
        when(service.createGlobal(true, 7, "", "Wikidata_rest", "https://x", "", ""))
                .thenReturn("Le nom de la source est obligatoire !");
        bean.openCreate();
        bean.setNewType("Wikidata_rest");
        bean.setNewUrl("https://x");

        bean.confirm();

        assertTrue(bean.isCreateDialog());
        assertEquals("Le nom de la source est obligatoire !", bean.getDialogError());
        assertEquals("https://x", bean.getNewUrl());
    }

    @Test
    void create_savesGlobalSourceAndClosesDialog() {
        loadAsSuperAdmin();
        when(userSession.getCurrentUserId()).thenReturn(7);
        when(service.createGlobal(true, 7, "Biblissima", "Wikidata_rest", "https://x", "", "")).thenReturn(null);
        bean.openCreate();
        bean.setNewName("Biblissima");
        bean.setNewType("Wikidata_rest");
        bean.setNewUrl("https://x");
        assertFalse(bean.isRemoteThesaurusVisible());

        bean.confirm();

        assertFalse(bean.isDialogOpen());
        assertEquals("admin.alignSources.done.create", bean.getMessage());
        assertEquals("", bean.getNewName());
    }

    @Test
    void knownTypes_areDistinctAndSorted() {
        loadAsSuperAdmin();

        assertEquals(List.of("Wikidata_rest", "Wikidata_sparql"), bean.getKnownTypes());
    }

    @Test
    void confirm_makeGlobal_savesAndReloads() {
        loadAsSuperAdmin();
        when(service.makeGlobal(true, 2)).thenReturn(InstanceAlignmentSourceService.Result.OK);
        bean.openMakeGlobal(2);

        bean.confirm();

        verify(service).makeGlobal(true, 2);
        assertFalse(bean.isDialogOpen());
        assertFalse(bean.isError());
        assertEquals("admin.alignSources.done.global", bean.getMessage());
    }

    @Test
    void usage_listsThesauriSortedByTitleWithTheirIds() {
        loadAsSuperAdmin();
        when(service.thesauriUsing(true, 1)).thenReturn(List.of("th2", "th1", "th9"));

        bean.openUsage(1);

        assertTrue(bean.isUsageDialog());
        assertEquals(List.of(
                new InstanceAlignmentSourcesBean.ThesaurusRef("th1", "Pactols"),
                new InstanceAlignmentSourcesBean.ThesaurusRef("th9", "th9"),
                new InstanceAlignmentSourcesBean.ThesaurusRef("th2", "Thésaurus 2")), bean.getUsedBy());

        bean.confirm();

        assertFalse(bean.isDialogOpen());
        verify(service, never()).delete(anyBoolean(), anyInt());
        verify(service, never()).makeGlobal(anyBoolean(), anyInt());
    }

    private void loadAsSuperAdmin() {
        when(userSession.canAccessSuperAdminScreen()).thenReturn(true);
        when(service.thesaurusTitles(true)).thenReturn(Map.of("th1", "Pactols", "th2", "Thésaurus 2"));
        when(service.listAll(true)).thenReturn(List.of(WIKIDATA, BIBLISSIMA));
        bean.load();
    }
}
