package fr.cnrs.opentheso.toolbox.ui;

import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.concept.ui.ConsultationShellBean;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.toolbox.fixtures.ToolboxTestFixtures;
import fr.cnrs.opentheso.sync.ui.ThesaurusSyncBean;
import fr.cnrs.opentheso.toolbox.edition.ui.ThesaurusEditionCsvImportBean;
import fr.cnrs.opentheso.toolbox.edition.ui.ThesaurusEditionCsvStructuredImportBean;
import fr.cnrs.opentheso.toolbox.edition.ui.ThesaurusEditionSkosImportBean;
import fr.cnrs.opentheso.toolbox.export.ui.ThesaurusExportBean;
import fr.cnrs.opentheso.toolbox.model.EditionView;
import fr.cnrs.opentheso.toolbox.policy.ToolboxAccessPolicy;
import fr.cnrs.opentheso.toolbox.service.EditionThesaurusService;
import fr.cnrs.opentheso.test.support.PrimeFacesTestSupport;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EditionBeanTest {

    @Mock
    private UserSession userSession;
    @Mock
    private ToolboxAccessPolicy toolboxAccessPolicy;
    @Mock
    private ThesaurusContext thesaurusContext;
    @Mock
    private LocaleBean localeBean;
    @Mock
    private EditionThesaurusService editionThesaurusService;
    @Mock
    private ConsultationShellBean consultationShellBean;
    @Mock
    private NewThesaurusBean newThesaurusBean;
    @Mock
    private ModifyThesaurusBean modifyThesaurusBean;
    @Mock
    private ThesaurusExportBean thesaurusExportBean;
    @Mock
    private ThesaurusEditionSkosImportBean skosImportBean;
    @Mock
    private ThesaurusEditionCsvImportBean csvImportBean;
    @Mock
    private ThesaurusEditionCsvStructuredImportBean csvStructuredImportBean;
    @Mock
    private ThesaurusSyncBean thesaurusSyncBean;
    @Mock
    private FacesContext facesContext;

    private EditionBean bean;

    @BeforeEach
    void setUp() {
        bean = new EditionBean(
                new EditionSessionCollaborators(
                        userSession,
                        toolboxAccessPolicy,
                        thesaurusContext,
                        localeBean,
                        editionThesaurusService,
                        consultationShellBean
                ),
                new EditionChildBeans(
                        newThesaurusBean,
                        modifyThesaurusBean,
                        thesaurusExportBean,
                        skosImportBean,
                        csvImportBean,
                        csvStructuredImportBean,
                        thesaurusSyncBean
                )
        );
    }

    @Test
    void load_listsThesauriWhenAccessGranted() {
        stubListAccess();
        when(editionThesaurusService.listAdminThesauri(2, false))
                .thenReturn(List.of(ToolboxTestFixtures.sampleThesaurus()));

        bean.load();

        assertEquals(1, bean.getThesaurusList().size());
        assertTrue(bean.isScreenAvailable());
        assertEquals(EditionView.LIST, bean.getCurrentView());
        verify(thesaurusContext).syncFromViewParams();
        verify(consultationShellBean).refreshHeaderCatalog();
    }

    @Test
    void load_clearsListWhenAccessDenied() {
        when(toolboxAccessPolicy.canAccessEditionScreen(userSession)).thenReturn(false);

        bean.load();

        assertTrue(bean.getThesaurusList().isEmpty());
        verify(editionThesaurusService, never()).listAdminThesauri(anyInt(), anyBoolean());
    }

    @Test
    void showList_refreshesThesaurusList() {
        stubListAccess();
        bean.setCurrentView(EditionView.NEW);
        when(editionThesaurusService.listAdminThesauri(2, false))
                .thenReturn(List.of(ToolboxTestFixtures.sampleThesaurus()));

        bean.showList();

        assertEquals(EditionView.LIST, bean.getCurrentView());
        assertEquals(1, bean.getThesaurusList().size());
        assertNull(bean.getSelectedThesaurusForAction());
        verify(consultationShellBean).refreshHeaderCatalog();
    }

    @Test
    void showList_skipsRefreshWhenAccessDenied() {
        bean.setCurrentView(EditionView.NEW);

        bean.showList();

        verify(editionThesaurusService, never()).listAdminThesauri(anyInt(), anyBoolean());
    }

    @Test
    void showExport_withEnum_setsView() {
        var thesaurus = ToolboxTestFixtures.sampleThesaurus();

        bean.showExport(thesaurus, EditionView.EXPORT_PDF);

        assertEquals(EditionView.EXPORT_PDF, bean.getCurrentView());
        assertTrue(bean.isExportView());
    }

    @Test
    void showExport_withName_setsView() {
        var thesaurus = ToolboxTestFixtures.sampleThesaurus();

        bean.showExport(thesaurus, "EXPORT_CSV");

        assertEquals(EditionView.EXPORT_CSV, bean.getCurrentView());
        assertTrue(bean.isExportView());
    }

    @Test
    void prepareDelete_setsDeleteState() {
        var thesaurus = ToolboxTestFixtures.sampleThesaurus();

        bean.prepareDelete(thesaurus);

        assertEquals("TH1", bean.getThesaurusIdToDelete());
        assertEquals("Thésaurus test", bean.getThesaurusTitleToDelete());
        assertFalse(bean.isDeletePerennialIdentifiers());
    }

    @Test
    void deleteThesaurus_clearsSelectedThesaurusWhenDeleted() {
        stubListAccess();
        bean.setThesaurusIdToDelete("TH1");
        when(thesaurusContext.matchesCurrentThesaurus("TH1")).thenReturn(true);

        try (MockedStatic<MessageUtils> messages = mockStatic(MessageUtils.class);
             var primeFaces = PrimeFacesTestSupport.open()) {
            bean.deleteThesaurus();
        }

        verify(editionThesaurusService).deleteThesaurus("TH1", false);
        verify(thesaurusContext).clearSelection();
    }

    @Test
    void deleteThesaurus_skipsWhenIdMissing() {
        stubScreenAccess();

        bean.deleteThesaurus();

        verify(editionThesaurusService, never()).deleteThesaurus(anyString(), anyBoolean());
    }

    @Test
    void deleteThesaurus_showsErrorWhenServiceFails() {
        stubScreenAccess();
        bean.setThesaurusIdToDelete("TH1");
        doThrow(new InvalidToolboxDataException("erreur")).when(editionThesaurusService)
                .deleteThesaurus("TH1", false);

        try (MockedStatic<MessageUtils> messages = mockStatic(MessageUtils.class)) {
            bean.deleteThesaurus();
        }

        verify(editionThesaurusService).deleteThesaurus("TH1", false);
    }

    private void stubScreenAccess() {
        when(toolboxAccessPolicy.canAccessEditionScreen(userSession)).thenReturn(true);
    }

    private void stubListAccess() {
        stubScreenAccess();
        when(userSession.getCurrentUserId()).thenReturn(2);
        when(userSession.isSuperAdmin()).thenReturn(false);
    }

    private void stubCreateAccess() {
        when(toolboxAccessPolicy.canCreateOrImportThesaurus(userSession)).thenReturn(true);
    }
}
