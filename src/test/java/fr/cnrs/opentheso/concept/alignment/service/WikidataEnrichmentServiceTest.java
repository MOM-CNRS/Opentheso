package fr.cnrs.opentheso.concept.alignment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cnrs.opentheso.candidat.alignment.persistence.CandidatAutoAlignmentPersistence;
import fr.cnrs.opentheso.concept.alignment.model.WikidataEnrichItem;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteLanguage;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddConceptImageCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.ReplaceGpsCoordinatesCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpsertNoteCommand;
import fr.cnrs.opentheso.concept.write.service.ConceptLexicalMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptMediaMutationService;
import fr.cnrs.opentheso.concept.write.service.ConceptNoteMutationService;
import fr.cnrs.opentheso.models.notes.NodeNote;
import fr.cnrs.opentheso.models.terms.NodeTermTraduction;
import fr.cnrs.opentheso.models.terms.NodeEM;
import fr.cnrs.opentheso.repositories.GpsRepository;
import fr.cnrs.opentheso.repositories.NonPreferredTermRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WikidataEnrichmentServiceTest {

    private static final String ENTITY = """
            {"id":"Q178401",
             "labels":{"fr":{"language":"fr","value":"amphore"},
                       "en":{"language":"en","value":"amphora"},
                       "de":{"language":"de","value":"Amphora"}},
             "aliases":{"fr":[{"language":"fr","value":"Amphore"},{"language":"fr","value":"vase à anses"},
                              {"language":"fr","value":"jarre"}],
                        "en":[{"language":"en","value":"amphorae"}]},
             "descriptions":{"fr":{"language":"fr","value":"récipient à deux anses"},
                             "en":{"language":"en","value":"type of container"}},
             "claims":{
               "P18":[{"mainsnak":{"datavalue":{"value":"Amphorae stacking.jpg"}}}],
               "P625":[{"mainsnak":{"datavalue":{"value":{"latitude":45.7675,"longitude":4.835,
                        "globe":"http://www.wikidata.org/entity/Q2"}}}}]}}
            """;

    @Mock private WikidataClient wikidataClient;
    @Mock private CandidatAutoAlignmentPersistence localData;
    @Mock private GpsRepository gpsRepository;
    @Mock private ConceptLexicalMutationService lexical;
    @Mock private ConceptNoteMutationService notes;
    @Mock private ConceptMediaMutationService media;
    @Mock private NonPreferredTermRepository nonPreferredTermRepository;
    @Mock private TermRepository termRepository;

    private WikidataEnrichmentService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new WikidataEnrichmentService(wikidataClient, localData, gpsRepository, lexical, notes, media,
                nonPreferredTermRepository, termRepository);
        when(wikidataClient.fetchEntity("Q178401")).thenReturn(new ObjectMapper().readTree(ENTITY));
        when(wikidataClient.fetchCommonsInfo(anyCollection())).thenReturn(Map.of("Amphorae stacking.jpg",
                new WikidataClient.CommonsFileInfo("https://thumb/x.jpg", "https://commons/File:x",
                        "Ad Meskens", "CC BY-SA 3.0", "https://creativecommons.org/licenses/by-sa/3.0")));
        when(lexical.listUsedLanguages("TH1", "fr")).thenReturn(List.of(
                new ConceptWriteLanguage("fr", "français"),
                new ConceptWriteLanguage("en", "anglais"),
                new ConceptWriteLanguage("de", "allemand")));
        when(localData.loadTranslations("TH1", "C1")).thenReturn(List.of(new NodeTermTraduction("Amphore", "de")));
        when(localData.loadNotes("C1", "TH1")).thenReturn(List.of(NodeNote.builder()
                .noteTypeCode("definition").lang("fr").lexicalValue("Vase antique").build()));
        when(localData.loadImages("C1", "TH1")).thenReturn(List.of());
        when(gpsRepository.findByIdConceptAndIdThesoOrderByPosition("C1", "TH1")).thenReturn(List.of());
    }

    @Test
    void prepare_classesNewAndDifferent_withoutTouchingWorkLanguageLabel() throws Exception {
        var e = service.prepare("TH1", "C1", "fr", "https://www.wikidata.org/entity/Q178401");

        assertEquals("Q178401", e.getEntityId());
        assertEquals(2, e.getLabels().size(), "fr (langue de travail) n'est jamais proposée en traduction");
        WikidataEnrichItem en = e.getLabels().stream().filter(i -> "en".equals(i.getLang())).findFirst().orElseThrow();
        WikidataEnrichItem de = e.getLabels().stream().filter(i -> "de".equals(i.getLang())).findFirst().orElseThrow();
        assertTrue(en.isSelected());
        assertFalse(en.isDiff());
        assertTrue(de.isDiff());
        assertEquals(WikidataEnrichItem.KEEP, de.getAction());
        assertFalse(de.isRequested(), "une valeur existante n'est jamais remplacée par défaut");

        assertEquals(2, e.getDefinitions().size());
        assertTrue(e.getDefinitions().stream().anyMatch(i -> "fr".equals(i.getLang()) && i.isDiff()));
        assertEquals(1, e.getImages().size());
        assertTrue(e.getImages().get(0).isSelected());
        assertEquals("© Ad Meskens — CC BY-SA 3.0 — Wikimedia Commons", e.getImages().get(0).getCopyright());
        assertEquals(1, e.getGps().size());
        assertTrue(e.getGps().get(0).isRequested());
    }

    @Test
    void apply_writesOnlyRequestedLines_withSourceAndCopyright() throws Exception {
        var e = service.prepare("TH1", "C1", "fr", "https://www.wikidata.org/wiki/Q178401");
        e.getLabels().stream().filter(i -> "de".equals(i.getLang())).findFirst().orElseThrow()
                .setAction(WikidataEnrichItem.SYNONYM);
        e.getDefinitions().stream().filter(i -> "fr".equals(i.getLang())).findFirst().orElseThrow()
                .setAction(WikidataEnrichItem.APPEND);
        when(lexical.addTranslation(any())).thenReturn(MutationResult.ok("ok"));
        when(lexical.addSynonym(any())).thenReturn(MutationResult.ok("ok"));
        when(notes.upsertNote(any())).thenReturn(MutationResult.ok("ok"));
        when(media.addImage(any())).thenReturn(MutationResult.ok("ok"));
        when(media.replaceGpsCoordinates(any())).thenReturn(MutationResult.ok("ok"));

        var result = service.apply("TH1", "C1", e, 7, "admin");

        assertEquals(6, result.total());
        var tr = ArgumentCaptor.forClass(AddTranslationCommand.class);
        verify(lexical).addTranslation(tr.capture());
        assertEquals("en", tr.getValue().lang());
        var syn = ArgumentCaptor.forClass(AddSynonymCommand.class);
        verify(lexical).addSynonym(syn.capture());
        assertEquals("Amphora", syn.getValue().value());
        verify(lexical, never()).updateTranslation(any());

        var note = ArgumentCaptor.forClass(UpsertNoteCommand.class);
        verify(notes, org.mockito.Mockito.times(2)).upsertNote(note.capture());
        var fr = note.getAllValues().stream().filter(c -> "fr".equals(c.lang())).findFirst().orElseThrow();
        assertEquals("Vase antique\nrécipient à deux anses (Wikidata, Q178401)", fr.value());
        assertEquals("http://www.wikidata.org/entity/Q178401", fr.source());

        var img = ArgumentCaptor.forClass(AddConceptImageCommand.class);
        verify(media).addImage(img.capture());
        assertEquals(WikidataClient.COMMONS_FILE_PATH + "Amphorae_stacking.jpg", img.getValue().uri());
        assertEquals("Ad Meskens", img.getValue().creator());

        var gps = ArgumentCaptor.forClass(ReplaceGpsCoordinatesCommand.class);
        verify(media).replaceGpsCoordinates(gps.capture());
        assertEquals("points(45.7675 4.835)", gps.getValue().coordinatesText());
    }

    @Test
    void prepare_withAliases_proposesOnlyMissingForms() throws Exception {
        NodeEM jarre = new NodeEM();
        jarre.setLexicalValue("Jarre");
        jarre.setLang("fr");
        when(nonPreferredTermRepository.findAllNodeEMByConcept("C1", "TH1")).thenReturn(List.of(jarre));
        when(termRepository.getLexicalValueOfConcept("C1", "TH1", "fr")).thenReturn(Optional.of("amphore"));

        var e = service.prepare("TH1", "C1", "fr", "https://www.wikidata.org/entity/Q178401", true);

        // « Amphore » = libellé préféré, « jarre » = synonyme existant (casse ignorée) : non proposés.
        assertEquals(List.of("fr:vase à anses", "en:amphorae"),
                e.getAliases().stream().map(i -> i.getLang() + ":" + i.getRemoteValue()).toList());
        assertTrue(e.getAliases().stream().allMatch(i -> !i.isDiff() && i.isSelected()));
    }

    @Test
    void prepare_withoutAliases_leavesAliasesEmpty() throws Exception {
        var e = service.prepare("TH1", "C1", "fr", "https://www.wikidata.org/entity/Q178401");
        assertTrue(e.getAliases().isEmpty());
    }
}
