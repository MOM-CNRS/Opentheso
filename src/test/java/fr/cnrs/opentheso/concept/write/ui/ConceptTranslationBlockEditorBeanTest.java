package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptLabel;
import fr.cnrs.opentheso.concept.model.ConceptSummary;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteLanguage;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateTranslationCommand;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.service.ConceptLexicalMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptWriteMetadataService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptTranslationBlockEditorBeanTest {

    @Mock
    private ThesaurusViewBean thesaurusViewBean;
    @Mock
    private ConceptLexicalMutationService conceptLexicalMutationService;
    @Mock
    private ConceptWriteMetadataService conceptWriteMetadataService;
    @Mock
    private ConceptWritePolicy conceptWritePolicy;
    @Mock
    private UserSession userSession;
    @Mock
    private ConceptSelectionContext conceptSelectionContext;

    private ConceptTranslationBlockEditorBean bean;
    private String ficheEditCard;

    @BeforeEach
    void setUp() {
        bean = new ConceptTranslationBlockEditorBean(
                thesaurusViewBean,
                conceptLexicalMutationService,
                conceptWriteMetadataService,
                conceptWritePolicy,
                userSession,
                conceptSelectionContext
        );
        lenient().when(conceptWritePolicy.canMutateLexicalContent(eq(userSession), anyBoolean())).thenReturn(true);
        lenient().when(thesaurusViewBean.getId()).thenReturn("TH1");
        lenient().when(thesaurusViewBean.getSelectedLang()).thenReturn("fr");
        lenient().when(thesaurusViewBean.isSelectedConceptDeprecated()).thenReturn(false);
        lenient().when(userSession.getCurrentUserId()).thenReturn(7);
        lenient().when(userSession.getCurrentUsername()).thenReturn("alice");
        lenient().when(conceptWriteMetadataService.listUsedLanguages("TH1", "fr")).thenReturn(List.of(
                new ConceptWriteLanguage("fr", "Français"),
                new ConceptWriteLanguage("en", "English"),
                new ConceptWriteLanguage("de", "Deutsch")
        ));
        lenient().doAnswer(invocation -> {
            ficheEditCard = invocation.getArgument(0);
            return null;
        }).when(thesaurusViewBean).setFicheEditCard(nullable(String.class));
        lenient().when(thesaurusViewBean.getFicheEditCard()).thenAnswer(invocation -> ficheEditCard);
    }

    @Test
    void save_skipsWhenNotAuthorized() {
        when(conceptWritePolicy.canMutateLexicalContent(userSession, false)).thenReturn(false);
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of()));

        bean.startEditing();
        bean.save();

        verify(conceptLexicalMutationService, never()).addTranslation(any());
        assertFalse(bean.isEditable());
    }

    @Test
    void isEditing_resetsWhenAnotherConceptIsOpened() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of()));
        bean.startEditing();
        assertTrue(bean.isEditing());

        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail("C2", List.of()));

        assertFalse(bean.isEditing());
    }

    @Test
    void addRow_usesFirstFreeLanguage() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false))));
        bean.startEditing();

        bean.addRow();

        assertEquals(2, bean.getRows().size());
        assertEquals("de", bean.getRows().get(1).getLang());
        assertFalse(bean.getRows().get(1).isExisting());
        assertFalse(bean.isCanAddRow());
    }

    @Test
    void save_addsUpdatesRemovesAndDiffsAlts() {
        when(conceptWriteMetadataService.listUsedLanguages("TH1", "fr")).thenReturn(List.of(
                new ConceptWriteLanguage("fr", "Français"),
                new ConceptWriteLanguage("en", "English"),
                new ConceptWriteLanguage("es", "Español"),
                new ConceptWriteLanguage("de", "Deutsch")
        ));
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false),
                new ConceptLabel("en", "Kitty", false, false),
                new ConceptLabel("de", "Katze", true, false)
        )));
        when(conceptLexicalMutationService.deleteTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.updateTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.deleteSynonym(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.addSynonym(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.addTranslation(any())).thenReturn(MutationResult.ok("ok"));
        bean.startEditing();
        bean.getRows().get(0).setValue("Feline");
        bean.getRows().get(0).setAlts("Puss");
        bean.removeRow(1);
        bean.addRow();
        bean.getRows().get(1).setValue("Gato");

        bean.save();

        ArgumentCaptor<UpdateTranslationCommand> updated =
                ArgumentCaptor.forClass(UpdateTranslationCommand.class);
        verify(conceptLexicalMutationService).updateTranslation(updated.capture());
        assertEquals("en", updated.getValue().lang());
        assertEquals("Feline", updated.getValue().value());

        ArgumentCaptor<DeleteSynonymCommand> removedAlt =
                ArgumentCaptor.forClass(DeleteSynonymCommand.class);
        verify(conceptLexicalMutationService).deleteSynonym(removedAlt.capture());
        assertEquals("Kitty", removedAlt.getValue().value());

        ArgumentCaptor<AddSynonymCommand> addedAlt =
                ArgumentCaptor.forClass(AddSynonymCommand.class);
        verify(conceptLexicalMutationService).addSynonym(addedAlt.capture());
        assertEquals("Puss", addedAlt.getValue().value());
        assertEquals("en", addedAlt.getValue().lang());

        ArgumentCaptor<DeleteTranslationCommand> removed =
                ArgumentCaptor.forClass(DeleteTranslationCommand.class);
        verify(conceptLexicalMutationService).deleteTranslation(removed.capture());
        assertEquals("de", removed.getValue().lang());

        ArgumentCaptor<AddTranslationCommand> added =
                ArgumentCaptor.forClass(AddTranslationCommand.class);
        verify(conceptLexicalMutationService).addTranslation(added.capture());
        assertEquals("es", added.getValue().lang());
        assertEquals("Gato", added.getValue().value());

        assertFalse(bean.isEditing());
        assertEquals("Traductions enregistrées", bean.getFlashMessage());
        verify(thesaurusViewBean).reloadSelectedConcept();
    }

    @Test
    void save_appliesPayloadAndSkipsBlankValues() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false),
                new ConceptLabel("de", "Katze", true, false)
        )));
        when(conceptLexicalMutationService.deleteTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.updateTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.addTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(conceptLexicalMutationService.addSynonym(any())).thenReturn(MutationResult.ok("ok"));
        bean.startEditing();
        bean.setTranslationsPayload("en\tFeline\tPuss\nde\t\nes\tGato\t");

        bean.save();

        ArgumentCaptor<UpdateTranslationCommand> updated =
                ArgumentCaptor.forClass(UpdateTranslationCommand.class);
        verify(conceptLexicalMutationService).updateTranslation(updated.capture());
        assertEquals("en", updated.getValue().lang());
        assertEquals("Feline", updated.getValue().value());

        ArgumentCaptor<AddSynonymCommand> addedAlt =
                ArgumentCaptor.forClass(AddSynonymCommand.class);
        verify(conceptLexicalMutationService).addSynonym(addedAlt.capture());
        assertEquals("Puss", addedAlt.getValue().value());

        ArgumentCaptor<DeleteTranslationCommand> removed =
                ArgumentCaptor.forClass(DeleteTranslationCommand.class);
        verify(conceptLexicalMutationService).deleteTranslation(removed.capture());
        assertEquals("de", removed.getValue().lang());

        ArgumentCaptor<AddTranslationCommand> added =
                ArgumentCaptor.forClass(AddTranslationCommand.class);
        verify(conceptLexicalMutationService).addTranslation(added.capture());
        assertEquals("es", added.getValue().lang());
        assertEquals("Gato", added.getValue().value());
        assertFalse(bean.isEditing());
    }

    @Test
    void saveField_altsOnlyTouchesThatLanguage() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false),
                new ConceptLabel("en", "Kitty", false, false),
                new ConceptLabel("de", "Katze", true, false))));
        when(conceptLexicalMutationService.addSynonym(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditingField("en", "alts");
        assertTrue(bean.isFieldMode());
        assertTrue(bean.isFieldEditing("en", "alts"));
        assertFalse(bean.isFieldEditing("de", "alts"));
        assertEquals("[\"Kitty\"]", bean.getFieldAltsJson());

        bean.setFieldAltsJson("[\"Kitty\",\"Puss\"]");
        bean.saveField();

        ArgumentCaptor<AddSynonymCommand> added = ArgumentCaptor.forClass(AddSynonymCommand.class);
        verify(conceptLexicalMutationService).addSynonym(added.capture());
        assertEquals("en", added.getValue().lang());
        assertEquals("Puss", added.getValue().value());
        verify(conceptLexicalMutationService, never()).deleteSynonym(any());
        verify(conceptLexicalMutationService, never()).updateTranslation(any());
        verify(conceptLexicalMutationService, never()).deleteTranslation(any());
        assertFalse(bean.isEditing());
    }

    @Test
    void saveField_altEditedInPlaceIsUpdated() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false),
                new ConceptLabel("en", "Kitty", false, false),
                new ConceptLabel("de", "Katze", true, false))));
        when(conceptLexicalMutationService.updateSynonym(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditingField("en", "alts");
        bean.setFieldAltsJson("[\"Kitten\"]");
        bean.setFieldRenamesJson("{\"Kitty\":\"Kitten\"}");
        bean.saveField();

        ArgumentCaptor<UpdateSynonymCommand> updated = ArgumentCaptor.forClass(UpdateSynonymCommand.class);
        verify(conceptLexicalMutationService).updateSynonym(updated.capture());
        assertEquals("en", updated.getValue().lang());
        assertEquals("Kitty", updated.getValue().oldValue());
        assertEquals("Kitten", updated.getValue().newValue());
        assertFalse(updated.getValue().hidden());
        verify(conceptLexicalMutationService, never()).addSynonym(any());
        verify(conceptLexicalMutationService, never()).deleteSynonym(any());
        assertFalse(bean.isEditing());
    }

    @Test
    void saveField_prefRenamesAndRefusesBlank() {
        when(thesaurusViewBean.getSelectedConcept()).thenReturn(detail(List.of(
                new ConceptLabel("en", "Cat", true, false))));
        when(conceptLexicalMutationService.updateTranslation(any())).thenReturn(MutationResult.ok("ok"));

        bean.startEditingField("en", "pref");
        assertEquals("Cat", bean.getFieldValue());
        bean.setFieldValue("  ");
        bean.saveField();
        assertTrue(bean.isEditing());
        assertFalse(bean.getErrorMessage().isEmpty());
        verify(conceptLexicalMutationService, never()).deleteTranslation(any());

        bean.setFieldValue("Tomcat");
        bean.saveField();

        ArgumentCaptor<UpdateTranslationCommand> updated = ArgumentCaptor.forClass(UpdateTranslationCommand.class);
        verify(conceptLexicalMutationService).updateTranslation(updated.capture());
        assertEquals("en", updated.getValue().lang());
        assertFalse(bean.isEditing());
    }

    private static ConceptDetail detail(List<ConceptLabel> translations) {
        return detail("C1", translations);
    }

    private static ConceptDetail detail(String id, List<ConceptLabel> translations) {
        var summary = new ConceptSummary(id, "TH1", "Chat", "fr", "D", "", "concept", "", "", "", "");
        return new ConceptDetail(
                summary,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                translations,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
    }
}
