package fr.cnrs.opentheso.toolbox.edition.io.rdf;

import fr.cnrs.opentheso.concept.io.rdf.parser.ReadRdf4jDocument;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.shared.io.SkosRdfFormatSupport;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.SKOS;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La source d'une note survit à un export puis un import SKOS (note structurée rdf:value + dcterms:source). */
class NoteSourceRoundTripTest {

    private static final String CONCEPT_URI = "https://example.com/?idc=C1&idt=TH1";

    @ParameterizedTest
    @ValueSource(strings = {"rdf", "jsonld", "turtle", "json"})
    void definitionSourceSurvivesExportThenImport(String formatCode) throws Exception {
        RDFFormat format = SkosRdfFormatSupport.resolveExportFormat(formatCode).rdfFormat();

        SKOSXmlDocument read = read(export(format), format);

        assertEquals(1, read.getConceptList().size());
        SKOSResource concept = read.getConceptList().get(0);
        assertEquals(Set.of(
                "30|fr|Petit félin domestique.|Larousse, 2020",
                "30|en|Small domesticated feline.|https://en.wikipedia.org/wiki/Cat",
                "31|fr|Sans source.|null"), notes(concept));
        assertTrue(concept.getDcRelations().isEmpty(), "la source d'une note n'est pas une ressource externe du concept");
        assertEquals(Set.of("fr:Chat"), concept.getLabelsList().stream()
                .map(label -> label.getLanguage() + ":" + label.getLabel()).collect(Collectors.toSet()));
    }

    @Test
    void sourcedNoteIsStructuredAndPlainNoteStaysALiteral() throws Exception {
        Model model = Rio.parse(new ByteArrayInputStream(export(RDFFormat.TURTLE)), "", RDFFormat.TURTLE);
        IRI concept = org.eclipse.rdf4j.model.impl.SimpleValueFactory.getInstance().createIRI(CONCEPT_URI);

        var definitions = model.filter(concept, SKOS.DEFINITION, null).objects();
        assertEquals(2, definitions.size());
        definitions.forEach(node -> {
            assertInstanceOf(BNode.class, node);
            assertEquals(1, model.filter((BNode) node, RDF.VALUE, null).size());
            assertEquals(1, model.filter((BNode) node, DCTERMS.SOURCE, null).size());
        });
        assertTrue(model.filter(null, DCTERMS.SOURCE, null).objects().stream()
                .anyMatch(value -> value instanceof IRI), "une source http est une IRI");
        var scopeNotes = model.filter(concept, SKOS.SCOPE_NOTE, null).objects();
        assertEquals(1, scopeNotes.size());
        assertTrue(scopeNotes.iterator().next().isLiteral());
    }

    @Test
    void readsStructuredNotesWrittenByOtherTools() throws Exception {
        String turtle = """
                @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
                @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
                @prefix dc: <http://purl.org/dc/elements/1.1/> .
                <http://example.org/c1> skos:definition [ rdf:value "Définition"@fr ; dc:source "Dictionnaire" ] .
                <http://example.org/c1> a skos:Concept ; skos:prefLabel "Chose"@fr .
                """;

        SKOSXmlDocument read = read(turtle.getBytes(StandardCharsets.UTF_8), RDFFormat.TURTLE);

        assertEquals(Set.of("30|fr|Définition|Dictionnaire"), notes(read.getConceptList().get(0)));
    }

    /** Format AGROVOC / VocBench : définition nommée (IRI) avec rdf:value et vocbench:hasSource. */
    private static final String AGROVOC_TURTLE = """
            @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
            @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
            @prefix dct: <http://purl.org/dc/terms/> .
            @prefix vb: <http://art.uniroma2.it/ontologies/vocbench#> .
            @prefix agrovoc: <http://aims.fao.org/aos/agrovoc/> .
            agrovoc:c_8373 a skos:Concept ; skos:prefLabel "blé"@fr ;
                skos:definition agrovoc:xDef_1, agrovoc:xDef_2 .
            agrovoc:xDef_1 rdf:value "Grains de Triticum aestivum."@fr ;
                vb:hasSource "CODEX STAN 199-1995, FAO, 1995" ;
                dct:created "2020-01-01" .
            agrovoc:xDef_2 rdf:value "Buğday tanesi."@tr ;
                dct:source <http://terim.tuba.gov.tr/> .
            """;

    @ParameterizedTest
    @ValueSource(strings = {"turtle", "rdf", "jsonld"})
    void readsNamedDefinitionsWithVocbenchOrDctermsSource(String formatCode) throws Exception {
        RDFFormat format = SkosRdfFormatSupport.resolveExportFormat(formatCode).rdfFormat();
        Model model = Rio.parse(new ByteArrayInputStream(AGROVOC_TURTLE.getBytes(StandardCharsets.UTF_8)), "", RDFFormat.TURTLE);
        var output = new ByteArrayOutputStream();
        Rio.write(model, output, format);

        SKOSXmlDocument read = read(output.toByteArray(), format);

        assertEquals(1, read.getConceptList().size());
        SKOSResource concept = read.getConceptList().get(0);
        assertEquals(Set.of(
                "30|fr|Grains de Triticum aestivum.|CODEX STAN 199-1995, FAO, 1995",
                "30|tr|Buğday tanesi.|http://terim.tuba.gov.tr/"), notes(concept));
        assertEquals(Set.of("fr:blé"), concept.getLabelsList().stream()
                .map(label -> label.getLanguage() + ":" + label.getLabel()).collect(Collectors.toSet()));
    }

    @Test
    void namedDefinitionCitedBeforeItsDescriptionDoesNotLeakIntoTheConcept() throws Exception {
        SKOSXmlDocument read = read(AGROVOC_TURTLE.getBytes(StandardCharsets.UTF_8), RDFFormat.TURTLE);

        SKOSResource concept = read.getConceptList().get(0);
        assertTrue(concept.getDcRelations().isEmpty(), "la source d'une définition n'est pas une ressource du concept");
        assertTrue(concept.getDateList().isEmpty(), "la date de la définition n'est pas celle du concept");
    }

    @Test
    void namedDefinitionDescribedBeforeBeingCitedKeepsItsSource() throws Exception {
        String turtle = """
                @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
                @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
                @prefix vb: <http://art.uniroma2.it/ontologies/vocbench#> .
                <http://ex.org/def1> rdf:value "Définition"@fr ; vb:hasSource "Dico" .
                <http://ex.org/c1> a skos:Concept ; skos:prefLabel "chose"@fr ; skos:definition <http://ex.org/def1> .
                """;

        SKOSXmlDocument read = read(turtle.getBytes(StandardCharsets.UTF_8), RDFFormat.TURTLE);

        assertEquals(Set.of("30|fr|Définition|Dico"), notes(read.getConceptList().get(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"rdf", "jsonld", "turtle", "json"})
    void noteDatesSurviveExportThenImport(String formatCode) throws Exception {
        RDFFormat format = SkosRdfFormatSupport.resolveExportFormat(formatCode).rdfFormat();

        SKOSResource concept = read(export(format), format).getConceptList().get(0);

        SKOSDocumentation fr = documentation(concept, "fr", SKOSProperty.DEFINITION);
        assertEquals(day("2024-01-15"), fr.getCreated());
        assertEquals(day("2025-03-02"), fr.getModified());
        assertTrue(concept.getDateList().isEmpty(), "les dates de la note ne sont pas celles du concept");
        SKOSDocumentation en = documentation(concept, "en", SKOSProperty.DEFINITION);
        assertNull(en.getCreated());
    }

    @Test
    void sourcedNoteCarriesItsDatesAsXsdDate() throws Exception {
        Model model = Rio.parse(new ByteArrayInputStream(export(RDFFormat.TURTLE)), "", RDFFormat.TURTLE);

        var created = model.filter(null, DCTERMS.CREATED, null).objects();
        assertEquals(1, created.size());
        var literal = (org.eclipse.rdf4j.model.Literal) created.iterator().next();
        assertEquals("2024-01-15", literal.getLabel());
        assertEquals(org.eclipse.rdf4j.model.vocabulary.XSD.DATE, literal.getDatatype());
    }

    @Test
    void readsDatesOfNamedAgrovocDefinitions() throws Exception {
        SKOSResource concept = read(AGROVOC_TURTLE.getBytes(StandardCharsets.UTF_8), RDFFormat.TURTLE)
                .getConceptList().get(0);

        assertEquals(day("2020-01-01"), documentation(concept, "fr", SKOSProperty.DEFINITION).getCreated());
        assertNull(documentation(concept, "tr", SKOSProperty.DEFINITION).getCreated());
    }

    @Test
    void plainNotesOptionWritesEveryNoteAsALiteral() throws Exception {
        Model model = Rio.parse(new ByteArrayInputStream(export(RDFFormat.TURTLE, true)), "", RDFFormat.TURTLE);

        assertTrue(model.filter(null, SKOS.DEFINITION, null).objects().stream().allMatch(value -> value.isLiteral()));
        assertTrue(model.filter(null, DCTERMS.SOURCE, null).isEmpty());
        assertTrue(model.filter(null, DCTERMS.CREATED, null).isEmpty());
    }

    @Test
    void apiPlainModeWritesLiteralsUntilCleared() throws Exception {
        fr.cnrs.opentheso.models.skosapi.SkosNotesMode.setPlain(true);
        try {
            Model model = Rio.parse(new ByteArrayInputStream(export(RDFFormat.TURTLE)), "", RDFFormat.TURTLE);
            assertTrue(model.filter(null, SKOS.DEFINITION, null).objects().stream().allMatch(value -> value.isLiteral()));
        } finally {
            fr.cnrs.opentheso.models.skosapi.SkosNotesMode.clear();
        }
        Model structured = Rio.parse(new ByteArrayInputStream(export(RDFFormat.TURTLE)), "", RDFFormat.TURTLE);
        assertEquals(2, structured.filter(null, DCTERMS.SOURCE, null).size());
    }

    private static SKOSDocumentation documentation(SKOSResource resource, String lang, int property) {
        return resource.getDocumentationsList().stream()
                .filter(doc -> lang.equals(doc.getLanguage()) && doc.getProperty() == property)
                .findFirst().orElseThrow();
    }

    private static java.util.Date day(String isoDate) {
        return java.util.Date.from(java.time.LocalDate.parse(isoDate)
                .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
    }

    private static Set<String> notes(SKOSResource resource) {
        return resource.getDocumentationsList().stream()
                .map(NoteSourceRoundTripTest::note)
                .collect(Collectors.toSet());
    }

    private static String note(SKOSDocumentation doc) {
        return doc.getProperty() + "|" + doc.getLanguage() + "|" + doc.getText() + "|" + doc.getSource();
    }

    private static SKOSXmlDocument read(byte[] content, RDFFormat format) throws Exception {
        return new ReadRdf4jDocument().readRdfFlux(new ByteArrayInputStream(content), format, "fr", new StringBuilder());
    }

    private static byte[] export(RDFFormat format) throws Exception {
        return export(format, false);
    }

    private static byte[] export(RDFFormat format, boolean plainNotes) throws Exception {
        var scheme = new SKOSResource("https://example.com/?idt=TH1", SKOSProperty.CONCEPT_SCHEME);
        scheme.getLabelsList().add(new SKOSLabel("Thésaurus", "fr", SKOSProperty.PREF_LABEL));
        var document = new SKOSXmlDocument();
        document.setConceptScheme(scheme);
        var concept = new SKOSResource();
        concept.setUri(CONCEPT_URI);
        concept.setProperty(SKOSProperty.CONCEPT);
        concept.getLabelsList().add(new SKOSLabel("Chat", "fr", SKOSProperty.PREF_LABEL));
        concept.addDocumentation("Petit félin domestique.", "fr", SKOSProperty.DEFINITION, "Larousse, 2020",
                day("2024-01-15"), day("2025-03-02"));
        concept.addDocumentation("Small domesticated feline.", "en", SKOSProperty.DEFINITION,
                "https://en.wikipedia.org/wiki/Cat");
        concept.addDocumentation("Sans source.", "fr", SKOSProperty.SCOPE_NOTE, "  ");
        document.addconcept(concept);
        document.setPlainNotes(plainNotes);
        var serializer = new ThesaurusSkosSerializer(document);
        var output = new ByteArrayOutputStream();
        Rio.write(serializer.getModel(), output, format);
        serializer.closeCache();
        return output.toByteArray();
    }
}
