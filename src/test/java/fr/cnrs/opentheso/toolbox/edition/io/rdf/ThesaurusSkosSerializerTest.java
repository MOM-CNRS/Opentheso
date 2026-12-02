package fr.cnrs.opentheso.toolbox.edition.io.rdf;

import fr.cnrs.opentheso.models.skosapi.SKOSGPSCoordinates;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.toolbox.edition.io.rdf.parser.ConceptReader;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThesaurusSkosSerializerTest {

    @Test
    void serializer_producesNonEmptyRdfXmlModel() throws Exception {
        var document = new SKOSXmlDocument();
        var scheme = new SKOSResource("https://example.com/?idt=TH1", SKOSProperty.CONCEPT_SCHEME);
        scheme.getLabelsList().add(new SKOSLabel("Animaux", "fr", SKOSProperty.PREF_LABEL));
        document.setConceptScheme(scheme);

        var concept = new SKOSResource();
        concept.setUri("https://example.com/?idc=C1&idt=TH1");
        concept.setProperty(SKOSProperty.CONCEPT);
        concept.getLabelsList().add(new SKOSLabel("Chat", "fr", SKOSProperty.PREF_LABEL));
        document.addconcept(concept);

        ThesaurusSkosSerializer serializer = new ThesaurusSkosSerializer(document);
        Model model = serializer.getModel();

        assertFalse(model.isEmpty());

        try (var out = new ByteArrayOutputStream()) {
            Rio.write(model, out, RDFFormat.RDFXML);
            assertTrue(out.size() > 0);
        } finally {
            serializer.closeCache();
        }
    }

    @Test
    void gps_isWrittenAsWikidataP625AndReadBack() {
        var document = new SKOSXmlDocument();
        var concept = new SKOSResource();
        concept.setUri("https://example.com/?idc=C1&idt=TH1");
        concept.setProperty(SKOSProperty.CONCEPT);
        concept.getGpsCoordinates().add(new SKOSGPSCoordinates("48.85", "2.35", 0, "line"));
        concept.getGpsCoordinates().add(new SKOSGPSCoordinates("48.9", "2.4", 0, "line"));
        concept.getGpsCoordinates().add(new SKOSGPSCoordinates("45.1", "5.2", 1, "point"));
        document.addconcept(concept);

        ThesaurusSkosSerializer serializer = new ThesaurusSkosSerializer(document);
        try {
            List<Statement> gps = serializer.getModel().stream()
                    .filter(st -> st.getPredicate().getLocalName().equals("P625"))
                    .toList();
            assertEquals(1, gps.size());
            IRI predicate = gps.get(0).getPredicate();
            Literal literal = (Literal) gps.get(0).getObject();
            assertEquals("http://www.wikidata.org/prop/direct/", predicate.getNamespace());
            assertEquals("http://www.opengis.net/ont/geosparql#wktLiteral", literal.getDatatype().stringValue());

            var reread = new SKOSResource();
            new ConceptReader().readGeneric(new SKOSXmlDocument(), reread, predicate, literal, null);
            assertEquals(concept.getGpsCoordinates(), reread.getGpsCoordinates());
        } finally {
            serializer.closeCache();
        }
    }
}
