package fr.cnrs.opentheso.concept.io.service;

import fr.cnrs.opentheso.concept.io.rdf.parser.ReadRdf4jDocument;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConceptSkosImportServiceTest {

    private static final String TURTLE = """
            @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
            <https://ex.org/?idc=100&idt=th1> a skos:Concept ;
                skos:prefLabel "France"@fr ;
                skos:narrower <https://ex.org/?idc=101&idt=th1> .
            <https://ex.org/?idc=101&idt=th1> a skos:Concept ;
                skos:prefLabel "Lyon"@fr ;
                skos:broader <https://ex.org/?idc=100&idt=th1> .
            """;

    @Test
    void detectFormat_byExtensionThenContent() {
        assertEquals(RDFFormat.TURTLE, ConceptSkosImportService.detectFormat("a.ttl", "<?xml"));
        assertEquals(RDFFormat.RDFXML, ConceptSkosImportService.detectFormat("a.rdf", "@prefix"));
        assertEquals(RDFFormat.JSONLD, ConceptSkosImportService.detectFormat("a.jsonld", ""));
        assertEquals(RDFFormat.RDFXML, ConceptSkosImportService.detectFormat("", "<?xml version=\"1.0\"?><rdf:RDF/>"));
        assertEquals(RDFFormat.RDFXML, ConceptSkosImportService.detectFormat("", "<rdf:RDF xmlns:rdf=\"x\">"));
        assertEquals(RDFFormat.JSONLD, ConceptSkosImportService.detectFormat("", "{ \"@context\": {} }"));
        assertEquals(RDFFormat.JSONLD, ConceptSkosImportService.detectFormat("", "[ { \"@id\": \"x\" } ]"));
        assertEquals(RDFFormat.RDFJSON, ConceptSkosImportService.detectFormat("", "{ \"https://ex.org/1\": {} }"));
        assertEquals(RDFFormat.TURTLE, ConceptSkosImportService.detectFormat("", "@prefix skos: <x> ."));
        assertEquals(RDFFormat.TURTLE, ConceptSkosImportService.detectFormat("", "<https://ex.org/1> a <x> ."));
    }

    @Test
    void turtleSnippetWithoutConceptScheme_isReadAsConcepts() throws Exception {
        var error = new StringBuilder();
        var document = new ReadRdf4jDocument().readRdfFlux(
                new ByteArrayInputStream(TURTLE.getBytes(StandardCharsets.UTF_8)), RDFFormat.TURTLE, "fr", error);
        assertNotNull(document);
        assertEquals(2, document.getConceptList().size(), error.toString());
        var lyon = document.getConceptList().stream()
                .filter(r -> r.getUri().contains("idc=101"))
                .findFirst().orElseThrow();
        assertTrue(lyon.getRelationsList().stream().anyMatch(r -> r.getProperty() == SKOSProperty.BROADER));
    }
}
