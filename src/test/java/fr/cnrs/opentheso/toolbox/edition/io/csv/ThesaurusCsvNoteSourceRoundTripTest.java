package fr.cnrs.opentheso.toolbox.edition.io.csv;

import fr.cnrs.opentheso.models.thesaurus.NodeLangTheso;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.toolbox.edition.model.ThesaurusCsvConceptLabel;
import fr.cnrs.opentheso.toolbox.edition.model.ThesaurusCsvConceptObject;
import fr.cnrs.opentheso.toolbox.edition.persistence.ThesaurusEditionCsvExportPersistence;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La source des notes survit à un export puis un import CSV (colonnes source(skos:…)@langue). */
class ThesaurusCsvNoteSourceRoundTripTest {

    @Test
    void sourcesAreWrittenNextToTheirNotesAndReadBack() throws Exception {
        SKOSResource concept = concept("C1", "Chat");
        concept.addDocumentation("Petit félin.", "fr", SKOSProperty.DEFINITION, "Larousse, 2020");
        concept.addDocumentation("Félin domestique.", "fr", SKOSProperty.DEFINITION);
        concept.addDocumentation("Small feline.", "en", SKOSProperty.DEFINITION, "https://en.wikipedia.org/wiki/Cat");
        concept.addDocumentation("Note sans source.", "fr", SKOSProperty.SCOPE_NOTE);

        String csv = export(concept);
        String header = csv.lines().findFirst().orElseThrow();

        assertTrue(header.contains("skos:definition@en;source(skos:definition)@fr;source(skos:definition)@en;skos:scopeNote@fr"),
                header);
        assertFalse(header.contains("source(skos:scopeNote)"), "pas de colonne pour un type de note sans source");

        ThesaurusCsvConceptObject read = read(csv).stream()
                .filter(c -> "C1".equals(c.getIdConcept())).findFirst().orElseThrow();
        assertEquals(java.util.Set.of(
                        "fr|Petit félin.|Larousse, 2020",
                        "fr|Félin domestique.|null",
                        "en|Small feline.|https://en.wikipedia.org/wiki/Cat"),
                read.getDefinitions().stream().map(ThesaurusCsvNoteSourceRoundTripTest::note).collect(Collectors.toSet()));
        assertEquals("fr|Note sans source.|null", note(read.getScopeNotes().get(0)));

        List<SKOSDocumentation> docs = ThesaurusCsvImportEngine.noteDocumentations(read);
        assertEquals("Larousse, 2020", docs.stream()
                .filter(doc -> "Petit félin.".equals(doc.getText())).findFirst().orElseThrow().getSource());
    }

    @Test
    void csvWithoutSourcesKeepsItsUsualColumns() throws Exception {
        SKOSResource concept = concept("C1", "Chat");
        concept.addDocumentation("Petit félin.", "fr", SKOSProperty.DEFINITION);

        assertFalse(export(concept).lines().findFirst().orElseThrow().contains("source("));
    }

    @Test
    void readerKeepsLanguagesFromSourceColumns() throws Exception {
        String csv = """
                URI;rdf:type;identifier;skos:prefLabel@fr;skos:definition@fr;source(skos:definition)@fr
                http://h/?idt=th1&idc=C1;skos:Concept;C1;chat;déf. A##déf. B;##Dico
                """;
        ThesaurusCsvReader reader = new ThesaurusCsvReader(';');
        assertTrue(reader.setLangs(reader(csv)));
        assertEquals(List.of("fr"), reader.getLangs());
        assertTrue(reader.readFile(reader(csv), false));

        assertEquals(List.of("fr|déf. A|null", "fr|déf. B|Dico"),
                reader.getConceptObjects().get(0).getDefinitions().stream()
                        .map(ThesaurusCsvNoteSourceRoundTripTest::note).toList());
    }

    private static String note(ThesaurusCsvConceptLabel label) {
        return label.getLang() + "|" + label.getLabel() + "|" + label.getSource();
    }

    private static SKOSResource concept(String id, String label) throws Exception {
        SKOSResource resource = new SKOSResource();
        resource.setUri("http://h/?idt=th1&idc=" + id);
        resource.setProperty(SKOSProperty.CONCEPT);
        resource.addIdentifier(id, SKOSProperty.IDENTIFIER);
        resource.getLabelsList().add(new SKOSLabel(label, "fr", SKOSProperty.PREF_LABEL));
        return resource;
    }

    private static String export(SKOSResource concept) {
        SKOSXmlDocument document = new SKOSXmlDocument();
        document.addconcept(concept);
        NodeLangTheso fr = new NodeLangTheso();
        fr.setCode("fr");
        NodeLangTheso en = new NodeLangTheso();
        en.setCode("en");
        byte[] csv = new ThesaurusCsvWriter(Mockito.mock(ThesaurusEditionCsvExportPersistence.class))
                .writeCsv(document, List.of(fr, en), ';');
        return new String(csv, StandardCharsets.UTF_8);
    }

    private static List<ThesaurusCsvConceptObject> read(String csv) throws Exception {
        ThesaurusCsvReader reader = new ThesaurusCsvReader(';');
        assertTrue(reader.setLangs(reader(csv)));
        assertEquals(java.util.Set.of("fr", "en"), reader.getLangs().stream().collect(Collectors.toSet()));
        assertTrue(reader.readFile(reader(csv), false));
        return reader.getConceptObjects();
    }

    private static InputStreamReader reader(String csv) {
        return new InputStreamReader(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }
}
