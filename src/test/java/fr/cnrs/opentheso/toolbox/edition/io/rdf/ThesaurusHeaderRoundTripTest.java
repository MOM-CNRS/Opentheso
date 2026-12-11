package fr.cnrs.opentheso.toolbox.edition.io.rdf;

import fr.cnrs.opentheso.concept.io.rdf.parser.ReadRdf4jDocument;
import fr.cnrs.opentheso.models.nodes.DcElement;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.models.thesaurus.Thesaurus;
import fr.cnrs.opentheso.shared.io.SkosRdfFormatSupport;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Un thésaurus exporté puis réimporté garde son en-tête, ses domaines par langue et ses concepts. */
class ThesaurusHeaderRoundTripTest {

    private static final String DOMAIN_URI = "http://data.europa.eu/8mn/euroscivoc/76da466d-e78f-44b0-990a-db42f87b9454";

    @ParameterizedTest
    @ValueSource(strings = {"rdf", "jsonld", "turtle", "json"})
    void headerAndConceptsSurviveExportThenImport(String formatCode) throws Exception {
        RDFFormat format = SkosRdfFormatSupport.resolveExportFormat(formatCode).rdfFormat();

        SKOSXmlDocument read = read(export(format), format);

        assertNotNull(read.getConceptScheme(), "en-tête du thésaurus");
        assertEquals("https://example.com/?idt=TH1", read.getConceptScheme().getUri());
        assertEquals(Set.of("fr:Pactols", "en:Pactols EN"), labels(read.getConceptScheme()));
        assertEquals(Set.of(
                "subject|Architecture|fr|null", "subject|Architecture|de|null", "subject|classics|null|string",
                "subject|" + DOMAIN_URI + "|null|resource",
                "license|https://creativecommons.org/licenses/by/4.0/|null|resource",
                "created|2020-01-02|null|date"), dcTerms(read));
        assertEquals(2, read.getConceptList().size());
        assertEquals(Set.of("fr:Chat", "en:Cat"), labels(read.getConceptList().get(0)));
        assertEquals(Set.of("fr:Chien"), labels(read.getConceptList().get(1)));
        assertEquals(1, read.getGroupList().size());
    }

    @Test
    void json_acceptsPropertiesWrittenBeforeTheType() throws Exception {
        String jsonLd = """
                {"@context": {"skos": "http://www.w3.org/2004/02/skos/core#"},
                 "@graph": [
                   {"skos:prefLabel": {"@language": "fr", "@value": "Sans type"}, "@id": "http://example.org/x"},
                   {"skos:prefLabel": {"@language": "fr", "@value": "Chat"}, "@id": "http://example.org/c1", "@type": "skos:Concept"}
                 ]}
                """;

        SKOSXmlDocument read = read(jsonLd.getBytes(StandardCharsets.UTF_8), RDFFormat.JSONLD);

        assertEquals(1, read.getConceptList().size());
        assertEquals(Set.of("fr:Chat"), labels(read.getConceptList().get(0)));
    }

    @Test
    void jsonFormatIsCorrectedWhenTheOtherOneWasChosen() throws Exception {
        String jsonLd = new String(export(RDFFormat.JSONLD), StandardCharsets.UTF_8);
        String rdfJson = new String(export(RDFFormat.RDFJSON), StandardCharsets.UTF_8);

        for (RDFFormat chosen : List.of(RDFFormat.JSONLD, RDFFormat.RDFJSON)) {
            assertEquals(RDFFormat.JSONLD, SkosRdfFormatSupport.correctJsonFormat(chosen, jsonLd));
            assertEquals(RDFFormat.RDFJSON, SkosRdfFormatSupport.correctJsonFormat(chosen, rdfJson));
        }
        assertEquals(RDFFormat.TURTLE, SkosRdfFormatSupport.correctJsonFormat(RDFFormat.TURTLE, jsonLd));
    }

    private static Set<String> labels(SKOSResource resource) {
        return resource.getLabelsList().stream()
                .map(label -> label.getLanguage() + ":" + label.getLabel()).collect(Collectors.toSet());
    }

    private static Set<String> dcTerms(SKOSXmlDocument document) {
        return document.getConceptScheme().getThesaurus().getDcElement().stream()
                .map(dc -> dc.getName() + "|" + dc.getValue() + "|" + dc.getLanguage() + "|" + dc.getType())
                .collect(Collectors.toSet());
    }

    private static SKOSXmlDocument read(byte[] content, RDFFormat format) throws Exception {
        return new ReadRdf4jDocument().readRdfFlux(new ByteArrayInputStream(content), format, "fr", new StringBuilder());
    }

    private static byte[] export(RDFFormat format) throws Exception {
        var scheme = new SKOSResource("https://example.com/?idt=TH1", SKOSProperty.CONCEPT_SCHEME);
        scheme.getLabelsList().add(new SKOSLabel("Pactols", "fr", SKOSProperty.PREF_LABEL));
        scheme.getLabelsList().add(new SKOSLabel("Pactols EN", "en", SKOSProperty.PREF_LABEL));
        var thesaurus = new Thesaurus();
        // Ancien champ : ne doit pas s'ajouter aux métadonnées
        thesaurus.setSubject("Architecture, classics");
        thesaurus.setDcElement(List.of(
                // « string » avec une langue : la langue doit être gardée
                new DcElement("subject", "Architecture", "fr", "string"),
                new DcElement("subject", "Architecture", "de", null),
                new DcElement("subject", "classics", null, "string"),
                new DcElement("subject", DOMAIN_URI, null, "resource"),
                new DcElement("license", "https://creativecommons.org/licenses/by/4.0/", null, "resource"),
                new DcElement("created", "2020-01-02", null, "date")));
        scheme.setThesaurus(thesaurus);
        var document = new SKOSXmlDocument();
        document.setConceptScheme(scheme);
        var cat = resource("C1", SKOSProperty.CONCEPT, "Chat");
        cat.getLabelsList().add(new SKOSLabel("Cat", "en", SKOSProperty.PREF_LABEL));
        document.addconcept(cat);
        document.addconcept(resource("C2", SKOSProperty.CONCEPT, "Chien"));
        document.addGroup(resource("G1", SKOSProperty.COLLECTION, "Animaux"));
        var serializer = new ThesaurusSkosSerializer(document);
        var output = new ByteArrayOutputStream();
        Rio.write(serializer.getModel(), output, format);
        serializer.closeCache();
        return output.toByteArray();
    }

    private static SKOSResource resource(String id, int property, String label) throws Exception {
        var resource = new SKOSResource();
        resource.setUri("https://example.com/?idc=" + id + "&idt=TH1");
        resource.setProperty(property);
        resource.getLabelsList().add(new SKOSLabel(label, "fr", SKOSProperty.PREF_LABEL));
        return resource;
    }
}
