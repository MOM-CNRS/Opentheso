package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.concept.write.model.command.UpsertNoteCommand;
import fr.cnrs.opentheso.concept.write.service.ConceptNoteMutationService;
import org.mockito.ArgumentCaptor;

import fr.cnrs.opentheso.concept.model.ConceptSummary;
import fr.cnrs.opentheso.concept.session.ConceptNavigationSupport;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteCollection;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteNtRelationType;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.persistence.BranchConceptSupport;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptLifecycleMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptWriteMetadataService;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.service.ConceptWriteSearchService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptLifecycleEditorBeanCreateTest {

    @Mock
    private ConceptLifecycleMutationService conceptLifecycleMutationService;
    @Mock
    private ConceptSelectionContext conceptSelectionContext;
    @Mock
    private ConceptNavigationSupport conceptNavigationSupport;
    @Mock
    private ThesaurusContext thesaurusContext;
    @Mock
    private UserSession userSession;
    @Mock
    private ConceptWritePolicy conceptWritePolicy;
    @Mock
    private ConceptWriteSearchService conceptWriteSearchService;
    @Mock
    private ConceptWriteMetadataService conceptWriteMetadataService;
    @Mock
    private BranchConceptSupport branchConceptSupport;
    @Mock
    private ThesaurusViewBean thesaurusViewBean;

    @Mock
    private ConceptNoteMutationService conceptNoteMutationService;

    private ConceptLifecycleEditorBean bean;

    @BeforeEach
    void setUp() {
        bean = new ConceptLifecycleEditorBean(
                conceptLifecycleMutationService,
                conceptSelectionContext,
                conceptNavigationSupport,
                thesaurusContext,
                userSession,
                conceptWritePolicy,
                conceptWriteSearchService,
                conceptWriteMetadataService,
                branchConceptSupport,
                null,
                thesaurusViewBean,
                conceptNoteMutationService
        );
        lenient().when(conceptWritePolicy.canMutateActiveConcept(any(), anyBoolean())).thenReturn(true);
        lenient().when(conceptWritePolicy.canMutateConcept(userSession)).thenReturn(true);
        lenient().when(conceptSelectionContext.hasSelection()).thenReturn(true);
        lenient().when(conceptSelectionContext.getConceptId()).thenReturn("C1");
        lenient().when(conceptSelectionContext.getSummary()).thenReturn(
                new ConceptSummary("C1", "TH1", "France", "fr", "DA", null, "concept", null, null, null, null));
        lenient().when(conceptSelectionContext.getDefaultGroupId()).thenReturn("G1");
        lenient().when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        lenient().when(thesaurusContext.resolveWorkLanguage()).thenReturn("fr");
        lenient().when(userSession.getCurrentUserId()).thenReturn(1);
        lenient().when(userSession.getCurrentUsername()).thenReturn("alice");
        lenient().when(conceptWriteMetadataService.listCollections("TH1", "fr"))
                .thenReturn(List.of(new ConceptWriteCollection("G1", "Géographie")));
        lenient().when(conceptWriteMetadataService.listNtRelationTypes())
                .thenReturn(List.of(new ConceptWriteNtRelationType("NT", "Terme spécifique", "Narrower term")));
    }

    @Test
    void prepare_loadsParentAndDefaults() {
        bean.prepareAddChild();

        assertEquals("France", bean.getCurrentPreferredLabel());
        assertEquals("NT", bean.getSelectedNarrowerRelationType());
        assertEquals("G1", bean.getSelectedGroupId());
        assertEquals(1, bean.getNtRelationTypes().size());
        assertFalse(bean.isCreateDirty());
        assertFalse(bean.isCreateReady());
    }

    @Test
    void submit_withoutLabel_keepsDialogOpen() {
        bean.prepareAddChild();

        bean.submitAddChild();

        assertEquals("Le libellé est obligatoire", bean.getCreateErrorMessage());
        verify(conceptLifecycleMutationService, never()).addChildConcept(any());
    }

    @Test
    void submit_duplicate_asksForForce() {
        bean.prepareAddChild();
        bean.setPreferredLabel("Alsace");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.duplicate("un prefLabel existe déjà avec ce nom !"));

        bean.submitAddChild();

        assertTrue(bean.isDuplicateLabelWarning());
        assertFalse(bean.isCreateDirty());
        verify(conceptNavigationSupport, never()).openConcept(any());
    }

    @Test
    void submit_createsAndStaysOnParent() {
        bean.prepareAddChild();
        bean.setPreferredLabel("Alsace");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C2"));

        bean.submitAddChild();

        assertTrue(bean.isCreateDirty());
        assertEquals(1, bean.getCreatedCount());
        assertEquals("C2", bean.getLastCreatedId());
        assertEquals("Alsace", bean.getLastCreatedLabel());
        assertEquals("", bean.getPreferredLabel());
        assertTrue(bean.getCreateFlashMessage().contains("Alsace"));
        verify(conceptNavigationSupport, never()).openConcept(any());
        verify(conceptNavigationSupport, never()).invalidateConceptTree();
    }

    @Test
    void submit_savesTheDraftDefinitionOnTheNewConcept() {
        when(thesaurusContext.resolveThesaurusId()).thenReturn("TH1");
        when(thesaurusContext.resolveWorkLanguage()).thenReturn("fr");
        when(userSession.getCurrentUsername()).thenReturn("alice");
        when(conceptNoteMutationService.upsertNote(any())).thenReturn(MutationResult.ok("ok"));
        bean.prepareAddChild();
        bean.setPreferredLabel("Alsace");
        bean.setDefinition("  Région de l'est de la France  ");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C2"));

        bean.submitAddChild();

        ArgumentCaptor<UpsertNoteCommand> note = ArgumentCaptor.forClass(UpsertNoteCommand.class);
        verify(conceptNoteMutationService).upsertNote(note.capture());
        assertEquals("TH1", note.getValue().thesaurusId());
        assertEquals("C2", note.getValue().conceptId());
        assertEquals("fr", note.getValue().lang());
        assertEquals("definition", note.getValue().typeCode());
        assertEquals("Région de l'est de la France", note.getValue().value());
        assertEquals("", bean.getDefinition());
    }

    @Test
    void submit_withoutDefinition_writesNoNote() {
        bean.prepareAddChild();
        bean.setPreferredLabel("Alsace");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C2"));

        bean.submitAddChild();

        verify(conceptNoteMutationService, never()).upsertNote(any());
    }

    @Test
    void submit_withoutPermission_returnsError() {
        when(conceptWritePolicy.canMutateActiveConcept(any(), anyBoolean())).thenReturn(false);
        bean.prepareAddChild();
        bean.setPreferredLabel("Alsace");

        bean.submitAddChild();

        assertEquals("Action non autorisée", bean.getCreateErrorMessage());
        verify(conceptLifecycleMutationService, never()).addChildConcept(any());
    }

    @Test
    void prepareTop_resetsFormWithoutParent() {
        bean.prepareAddTopConcept();

        assertTrue(bean.isAddAsTopConcept());
        assertEquals("", bean.getPreferredLabel());
        assertEquals("", bean.getCurrentPreferredLabel());
        assertFalse(bean.isCreateDirty());
        assertFalse(bean.isCreateReady());
    }

    @Test
    void prepareChild_clearsTopFlag() {
        bean.prepareAddTopConcept();
        bean.prepareAddChild();

        assertFalse(bean.isAddAsTopConcept());
        assertEquals("France", bean.getCurrentPreferredLabel());
    }

    @Test
    void submitTop_withoutLabel_keepsDialogOpen() {
        bean.prepareAddTopConcept();

        bean.submitAddTopConcept();

        assertEquals("Le libellé est obligatoire", bean.getCreateErrorMessage());
        verify(conceptLifecycleMutationService, never()).addTopConcept(any());
    }

    @Test
    void prepareDraft_withParent_createsChild() {
        bean.setCreateParentId("C1");
        bean.setCreateParentLabel("France");
        bean.prepareConceptDraft();

        assertFalse(bean.isAddAsTopConcept());
        assertEquals("France", bean.getCurrentPreferredLabel());
        assertEquals("C1", bean.getCreateParentId());
    }

    @Test
    void prepareDraft_withoutParent_createsTop() {
        bean.prepareConceptDraft();

        assertTrue(bean.isAddAsTopConcept());
        assertEquals("", bean.getCurrentPreferredLabel());
    }

    @Test
    void submitDraft_usesExplicitParent() {
        bean.setCreateParentId("C1");
        bean.setCreateParentLabel("France");
        bean.prepareConceptDraft();
        bean.setPreferredLabel("Alsace");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C2"));

        bean.createConceptDraft();

        assertTrue(bean.isCreated());
        assertEquals("C2", bean.getLastCreatedId());
        assertFalse(bean.isChainNext());
        verify(conceptLifecycleMutationService).addChildConcept(any());
        verify(conceptNavigationSupport).invalidateConceptTree();
        verify(thesaurusViewBean).reloadTree();
        verify(thesaurusViewBean).setRevealId("C2");
        verify(thesaurusViewBean).revealInTree();
    }

    @Test
    void submitDraftChain_keepsParent() {
        bean.setCreateParentId("C1");
        bean.setCreateParentLabel("France");
        bean.prepareConceptDraft();
        bean.setPreferredLabel("Alsace");
        when(conceptLifecycleMutationService.addChildConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C2"));

        bean.createConceptDraftAndContinue();

        assertTrue(bean.isCreated());
        assertTrue(bean.isChainNext());
        assertEquals("C1", bean.getCreateParentId());
    }

    @Test
    void submitTop_createsAndKeepsDialog() {
        bean.prepareAddTopConcept();
        bean.setPreferredLabel("Europe");
        when(conceptLifecycleMutationService.addTopConcept(any()))
                .thenReturn(MutationResult.ok("Le concept a bien été ajouté", "C9"));

        bean.submitAddTopConcept();

        assertTrue(bean.isCreateDirty());
        assertEquals(1, bean.getCreatedCount());
        assertEquals("C9", bean.getLastCreatedId());
        assertEquals("Europe", bean.getLastCreatedLabel());
        assertEquals("", bean.getPreferredLabel());
        assertTrue(bean.getCreateFlashMessage().contains("Europe"));
        verify(conceptNavigationSupport, never()).openConcept(any());
    }
}
