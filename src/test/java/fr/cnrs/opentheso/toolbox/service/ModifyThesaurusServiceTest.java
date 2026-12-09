package fr.cnrs.opentheso.toolbox.service;

import fr.cnrs.opentheso.entites.ThesaurusDcTerm;
import fr.cnrs.opentheso.models.thesaurus.Thesaurus;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.toolbox.persistence.ThesaurusIdentifierPersistence;
import fr.cnrs.opentheso.repositories.ThesaurusDcTermRepository;
import fr.cnrs.opentheso.toolbox.persistence.ThesaurusLifecyclePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusArkPersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusPersistence;
import fr.cnrs.opentheso.shared.repository.EditionQueryRepository;
import fr.cnrs.opentheso.shared.repository.ThesaurusSettingsQueryRepository;
import fr.cnrs.opentheso.shared.repository.projection.EditionCollectionRow;
import fr.cnrs.opentheso.shared.repository.projection.EditionThesaurusDetailsRow;
import fr.cnrs.opentheso.shared.repository.projection.ThesaurusLanguageRow;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.toolbox.model.EditionCollectionNode;
import fr.cnrs.opentheso.toolbox.model.EditionMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModifyThesaurusServiceTest {

    @Mock
    private EditionQueryRepository editionQueryRepository;
    @Mock
    private ThesaurusSettingsQueryRepository thesaurusSettingsQueryRepository;
    @Mock
    private ToolboxPreferencePersistence toolboxPreferencePersistence;
    @Mock
    private ToolboxThesaurusPersistence toolboxThesaurusPersistence;
    @Mock
    private ToolboxThesaurusArkPersistence toolboxThesaurusArkPersistence;
    @Mock
    private ThesaurusLifecyclePersistence thesaurusLifecyclePersistence;
    @Mock
    private ThesaurusDcTermRepository thesaurusDcTermRepository;
    @Mock
    private TermRepository termRepository;
    @Mock
    private ThesaurusIdentifierPersistence thesaurusIdentifierPersistence;

    private ModifyThesaurusService service;

    @BeforeEach
    void setUp() {
        service = new ModifyThesaurusService(
                editionQueryRepository,
                thesaurusSettingsQueryRepository,
                toolboxPreferencePersistence,
                toolboxThesaurusPersistence,
                toolboxThesaurusArkPersistence,
                thesaurusLifecyclePersistence,
                thesaurusDcTermRepository,
                termRepository,
                thesaurusIdentifierPersistence
        );
        ReflectionTestUtils.setField(service, "workLanguage", "fr");
    }

    @Test
    void changeSubject_rewritesLabelsAndReplacesTheDublinCoreSubject() {
        var oldSubject = fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder()
                .id(7L).idThesaurus("th3").name("subject").value("Archéo").build();
        var creator = fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder()
                .id(8L).idThesaurus("th3").name("creator").value("admin").build();
        when(thesaurusDcTermRepository.findAllByIdThesaurus("th3")).thenReturn(java.util.List.of(oldSubject, creator));

        service.changeSubject("th3", "  Archéologie  ", "fr");

        org.mockito.Mockito.verify(toolboxThesaurusPersistence).updateSubject("th3", "Archéologie");
        org.mockito.Mockito.verify(thesaurusDcTermRepository).deleteDcElementThesaurus(7, "th3");
        org.mockito.Mockito.verify(thesaurusDcTermRepository, org.mockito.Mockito.never()).deleteDcElementThesaurus(8, "th3");
        var saved = org.mockito.ArgumentCaptor.forClass(fr.cnrs.opentheso.entites.ThesaurusDcTerm.class);
        org.mockito.Mockito.verify(thesaurusDcTermRepository).save(saved.capture());
        org.junit.jupiter.api.Assertions.assertEquals("subject", saved.getValue().getName());
        org.junit.jupiter.api.Assertions.assertEquals("Archéologie", saved.getValue().getValue());
    }

    @Test
    void changeSubject_savesOneLanguageFreeSubjectPerDomain() {
        when(thesaurusDcTermRepository.findAllByIdThesaurus("th3")).thenReturn(java.util.List.of());

        service.changeSubject("th3", "Archéologie ; Architecture, archéologie,  ", "ar");

        org.mockito.Mockito.verify(toolboxThesaurusPersistence).updateSubject("th3", "Archéologie, Architecture");
        var saved = org.mockito.ArgumentCaptor.forClass(fr.cnrs.opentheso.entites.ThesaurusDcTerm.class);
        org.mockito.Mockito.verify(thesaurusDcTermRepository, times(2)).save(saved.capture());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("Archéologie", "Architecture"),
                saved.getAllValues().stream().map(fr.cnrs.opentheso.entites.ThesaurusDcTerm::getValue).toList());
        org.junit.jupiter.api.Assertions.assertTrue(saved.getAllValues().stream().allMatch(term -> term.getLanguage() == null));
    }

    @Test
    void loadSubject_joinsTheDublinCoreSubjectsInInputOrder() {
        when(thesaurusDcTermRepository.findAllByIdThesaurus("th3")).thenReturn(java.util.List.of(
                fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder().id(9L).idThesaurus("th3").name("subject").value("Architecture").language("fr").build(),
                fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder().id(4L).idThesaurus("th3").name("subject").value("Archéologie").build(),
                fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder().id(5L).idThesaurus("th3").name("creator").value("admin").build()));

        org.junit.jupiter.api.Assertions.assertEquals("Archéologie, Architecture", service.loadSubject("th3", "fr"));
        org.mockito.Mockito.verify(toolboxThesaurusPersistence, never()).findSubject(any(), any());
    }

    @Test
    void deleteMetadata_ofASubjectResyncsTheLabels() {
        var subject = fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder().id(4L).idThesaurus("th3").name("subject").value("Archéologie").build();
        when(thesaurusDcTermRepository.findById(4)).thenReturn(java.util.Optional.of(subject));
        when(thesaurusDcTermRepository.findAllByIdThesaurus("th3")).thenReturn(java.util.List.of());

        service.deleteMetadata("th3", 4);

        org.mockito.Mockito.verify(thesaurusDcTermRepository).deleteDcElementThesaurus(4, "th3");
        org.mockito.Mockito.verify(toolboxThesaurusPersistence).updateSubject("th3", "");
    }

    @Test
    void changeSubject_emptiedDomainRemovesTheDublinCoreSubject() {
        when(thesaurusDcTermRepository.findAllByIdThesaurus("th3")).thenReturn(java.util.List.of(
                fr.cnrs.opentheso.entites.ThesaurusDcTerm.builder().id(7L).idThesaurus("th3").name("subject").value("Archéo").build()));

        service.changeSubject("th3", " ", "fr");

        org.mockito.Mockito.verify(toolboxThesaurusPersistence).updateSubject("th3", "");
        org.mockito.Mockito.verify(thesaurusDcTermRepository).deleteDcElementThesaurus(7, "th3");
        org.mockito.Mockito.verify(thesaurusDcTermRepository, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void changeIdentifier_renamesWhenTheNewIdIsFree() {
        when(thesaurusIdentifierPersistence.changeIdentifier("th60", "pactols")).thenReturn(true);

        service.changeIdentifier("th60", " pactols ");

        verify(thesaurusIdentifierPersistence).changeIdentifier("th60", "pactols");
    }

    @Test
    void changeIdentifier_refusesAnIdAlreadyUsed() {
        when(thesaurusIdentifierPersistence.changeIdentifier("th60", "th17")).thenReturn(false);

        assertThrows(InvalidToolboxDataException.class, () -> service.changeIdentifier("th60", "th17"));
    }

    @Test
    void changeIdentifier_keepsTheCurrentId() {
        service.changeIdentifier("th60", "th60");

        verify(thesaurusIdentifierPersistence, never()).changeIdentifier(any(), any());
    }

    @Test
    void loadDetails_returnsMappedDetails() {
        when(editionQueryRepository.findThesaurusDetails("TH1", "fr"))
                .thenReturn(Optional.of(new EditionThesaurusDetailsRow("TH1", "Titre", "ark/1", false, "fr")));

        var details = service.loadDetails("TH1");

        assertEquals("TH1", details.id());
        assertEquals("Titre", details.title());
        assertEquals("ark/1", details.arkId());
        assertFalse(details.privateThesaurus());
    }

    @Test
    void loadDetails_throwsWhenMissing() {
        when(editionQueryRepository.findThesaurusDetails("TH1", "fr")).thenReturn(Optional.empty());

        assertThrows(InvalidToolboxDataException.class, () -> service.loadDetails("TH1"));
    }

    @Test
    void changeSourceLanguage_validatesBlankLanguage() {
        assertThrows(InvalidToolboxDataException.class, () -> service.changeSourceLanguage("TH1", " "));
    }

    @Test
    void changeThesaurusId_returnsNewIdOnSuccess() {
        when(thesaurusLifecyclePersistence.changeThesaurusId("TH1", "TH2")).thenReturn(true);

        assertEquals("TH2", service.changeThesaurusId("TH1", "TH2"));
    }

    @Test
    void addLanguage_delegatesToThesaurusService() {
        service.addLanguage("TH1", "Label FR", "fr", "admin");

        ArgumentCaptor<Thesaurus> captor = ArgumentCaptor.forClass(Thesaurus.class);
        verify(toolboxThesaurusPersistence).addTranslation(captor.capture());
        assertEquals("TH1", captor.getValue().getId_thesaurus());
        assertEquals("fr", captor.getValue().getLanguage());
        assertEquals("Label FR", captor.getValue().getTitle());
    }

    @Test
    void updateCollectionsVisibility_delegatesBulkUpdate() {
        service.updateCollectionsVisibility("TH1", List.of("G1", "G2"), true);

        verify(editionQueryRepository).updateCollectionsVisibility("TH1", List.of("G1", "G2"), true);
    }

    @Test
    void buildCollectionTree_buildsHierarchyInMemory() {
        var rows = List.of(
                new EditionCollectionRow("root", "Racine", false, null),
                new EditionCollectionRow("child", "Enfant", true, "root")
        );

        var tree = service.buildCollectionTree(rows);

        assertEquals(1, tree.getChildren().size());
        EditionCollectionNode root = tree.getChildren().get(0).getData();
        assertEquals("root", root.getId());
        assertEquals(1, tree.getChildren().get(0).getChildren().size());
        assertEquals("child", tree.getChildren().get(0).getChildren().get(0).getData().getId());
    }

    @Test
    void saveMetadata_createsNewRowWhenIdIsMinusOne() {
        EditionMetadata metadata = EditionMetadata.emptyRow();
        metadata.setName("title");
        metadata.setValue("valeur");
        when(thesaurusDcTermRepository.save(any(ThesaurusDcTerm.class)))
                .thenAnswer(invocation -> {
                    ThesaurusDcTerm term = invocation.getArgument(0);
                    term.setId(12L);
                    return term;
                });

        service.saveMetadata("TH1", metadata);

        verify(thesaurusDcTermRepository).save(any(ThesaurusDcTerm.class));
        assertEquals(12, metadata.getId());
    }

    @Test
    void loadLanguages_usesSourceLanguageFromPreferences() {
        when(toolboxPreferencePersistence.getWorkLanguage("TH1")).thenReturn("en");
        when(thesaurusSettingsQueryRepository.findUsedLanguages("TH1", "en"))
                .thenReturn(List.of(new ThesaurusLanguageRow(1L, "en", "gb", "Thesaurus EN", "English")));

        var languages = service.loadLanguages("TH1");

        assertEquals(1, languages.size());
        assertEquals("en", languages.get(0).code());
        verify(thesaurusSettingsQueryRepository).findUsedLanguages("TH1", "en");
    }

    @Test
    void loadAllLanguages_mapsRows() {
        when(editionQueryRepository.findAllLanguages())
                .thenReturn(List.of(new fr.cnrs.opentheso.shared.repository.projection.LanguageOptionRow(
                        "fr", "fr", "Français", "French")));

        var options = service.loadAllLanguages();

        assertEquals(1, options.size());
        assertEquals("fr", options.get(0).code());
    }

    @Test
    void loadMetadata_dedupesCreatedModifiedKeepingNewest() {
        when(thesaurusDcTermRepository.findAllByIdThesaurus("TH1")).thenReturn(List.of(
                ThesaurusDcTerm.builder().id(1L).name("created").value("2020-01-01").build(),
                ThesaurusDcTerm.builder().id(2L).name("created").value("2024-01-01").build(),
                ThesaurusDcTerm.builder().id(3L).name("title").value("Pays").build()
        ));

        var metadata = service.loadMetadata("TH1");

        assertEquals(2, metadata.size());
        assertTrue(metadata.stream().anyMatch(item -> "title".equals(item.getName())));
        assertEquals("2024-01-01", metadata.stream()
                .filter(item -> "created".equals(item.getName()))
                .findFirst().orElseThrow().getValue());
    }

    @Test
    void loadCollectionTree_usesWorkLanguageFallback() {
        when(toolboxPreferencePersistence.getWorkLanguage("TH1")).thenReturn(" ");
        when(editionQueryRepository.findCollections("TH1", "fr")).thenReturn(List.of(
                new EditionCollectionRow("root", "Racine", false, null)
        ));

        var tree = service.loadCollectionTree("TH1");

        assertEquals(1, tree.getChildren().size());
    }

    @Test
    void changeVisibilityAndMasterRole_delegate() {
        when(toolboxPreferencePersistence.isMaster("TH1")).thenReturn(true);
        service.changeVisibility("TH1", true);
        service.updateMasterRole("TH1", false);
        service.updateMasterLink("TH1", "http://master", "THX", "key");
        service.deleteMetadata("TH1", 4);

        verify(toolboxThesaurusPersistence).setVisibility("TH1", true);
        verify(toolboxPreferencePersistence).updateMasterRole("TH1", false);
        verify(toolboxPreferencePersistence).updateMasterLink("TH1", "http://master", "THX", "key");
        verify(thesaurusDcTermRepository).deleteDcElementThesaurus(4, "TH1");
        assertTrue(service.isMasterThesaurus("TH1"));
    }

    @Test
    void generateArkId_delegates() {
        when(toolboxThesaurusArkPersistence.generateArkIdForThesaurus("TH1")).thenReturn("ark:/1");
        assertEquals("ark:/1", service.generateArkId("TH1"));
    }

    @Test
    void updateLanguage_throwsWhenPersistenceFails() {
        when(toolboxThesaurusPersistence.updateTranslation(any())).thenReturn(false);
        assertThrows(InvalidToolboxDataException.class,
                () -> service.updateLanguage("TH1", "fr", "Titre", "admin"));
    }

    @Test
    void changeSourceLanguage_throwsWhenPersistenceFails() {
        when(toolboxPreferencePersistence.setWorkLanguage("en", "TH1")).thenReturn(false);
        assertThrows(InvalidToolboxDataException.class, () -> service.changeSourceLanguage("TH1", "en"));
    }

    @Test
    void loadDcmiCatalog_isNotEmpty() {
        assertFalse(service.loadDcmiResources().isEmpty());
        assertFalse(service.loadDcmiTypes().isEmpty());
    }

    @Test
    void saveMetadata_updatesExistingRow() {
        EditionMetadata metadata = new EditionMetadata();
        metadata.setId(5);
        metadata.setName("title");
        metadata.setValue("Pays");
        ThesaurusDcTerm existing = ThesaurusDcTerm.builder().id(5L).name("old").value("x").build();
        when(thesaurusDcTermRepository.findById(5)).thenReturn(Optional.of(existing));

        service.saveMetadata("TH1", metadata);

        verify(thesaurusDcTermRepository).save(existing);
        assertEquals("Pays", existing.getValue());
    }

    @Test
    void updateLanguages_addsPossibleLanguageAndKeepsPrincipal() {
        when(toolboxThesaurusPersistence.listLanguageCodes("TH1")).thenReturn(List.of("fr"));
        when(toolboxThesaurusPersistence.updateTranslation(any())).thenReturn(true);
        when(toolboxPreferencePersistence.setWorkLanguage("en", "TH1")).thenReturn(true);

        service.updateLanguages("TH1", "en", List.of("fr", "en"), "Titre", "admin");

        verify(toolboxThesaurusPersistence).addTranslation(any());
        verify(toolboxPreferencePersistence).setWorkLanguage("en", "TH1");
        verify(toolboxThesaurusPersistence, never()).deleteTranslation(any(), any());
    }

    @Test
    void updateLanguages_updatesExistingExtraLanguageTitle() {
        when(toolboxThesaurusPersistence.listLanguageCodes("TH1")).thenReturn(List.of("fr", "en"));
        when(toolboxThesaurusPersistence.updateTranslation(any())).thenReturn(true);
        when(toolboxPreferencePersistence.setWorkLanguage("fr", "TH1")).thenReturn(true);

        service.updateLanguages("TH1", "fr", List.of("fr", "en"), "Titre", "admin", Map.of("en", "English name"));

        ArgumentCaptor<Thesaurus> captor = ArgumentCaptor.forClass(Thesaurus.class);
        verify(toolboxThesaurusPersistence, times(2)).updateTranslation(captor.capture());
        verify(toolboxThesaurusPersistence, never()).addTranslation(any());
        assertEquals("English name", captor.getAllValues().stream()
                .filter(row -> "en".equals(row.getLanguage()))
                .findFirst()
                .orElseThrow()
                .getTitle());
        assertEquals("Titre", captor.getAllValues().stream()
                .filter(row -> "fr".equals(row.getLanguage()))
                .findFirst()
                .orElseThrow()
                .getTitle());
    }

    @Test
    void updateLanguages_refusesToDropLanguageUsedByTerms() {
        when(toolboxThesaurusPersistence.listLanguageCodes("TH1")).thenReturn(List.of("fr", "de"));
        when(termRepository.existsByIdThesaurusAndLang("TH1", "de")).thenReturn(true);

        assertThrows(InvalidToolboxDataException.class,
                () -> service.updateLanguages("TH1", "fr", List.of("fr"), "Titre", "admin"));
        verify(toolboxThesaurusPersistence, never()).deleteTranslation(any(), any());
    }

    @Test
    void deleteLanguage_validatesBlankCode() {
        assertThrows(InvalidToolboxDataException.class, () -> service.deleteLanguage("TH1", ""));
        verify(toolboxThesaurusPersistence, never()).deleteTranslation(any(), any());
    }
}
