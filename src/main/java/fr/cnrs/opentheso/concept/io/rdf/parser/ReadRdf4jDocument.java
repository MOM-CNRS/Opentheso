package fr.cnrs.opentheso.concept.io.rdf.parser;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.RDFHandler;
import org.eclipse.rdf4j.rio.RDFHandlerException;
import org.eclipse.rdf4j.rio.RDFParseException;
import org.eclipse.rdf4j.rio.RDFParser;
import org.eclipse.rdf4j.rio.Rio;
import org.eclipse.rdf4j.rio.helpers.BasicParserSettings;

import java.io.IOException;
import java.io.InputStream;


@Slf4j
public class ReadRdf4jDocument {

    public SKOSXmlDocument readRdfFlux(InputStream inputStream, RDFFormat rdfFormat, String defaultLang, StringBuilder error) throws IOException {

        SKOSXmlDocument skosXmlDocument = new SKOSXmlDocument();
        RDFParser parser = Rio.createParser(rdfFormat);
        // Certains exports SKOS mettent du wikicode ([[File:…]]) dans une IRI.
        // RDF4J interrompt alors tout le fichier. On conserve la valeur telle quelle.
        parser.set(BasicParserSettings.VERIFY_URI_SYNTAX, false);

        var reader = new ReadCommunFlux(skosXmlDocument, defaultLang);
        boolean json = RDFFormat.RDFJSON.equals(rdfFormat) || RDFFormat.JSONLD.equals(rdfFormat);
        RDFHandler resources = json ? new GroupBySubjectHandler(reader) : reader;
        // Les notes structurées (rdf:value + dcterms:source) sont rattachées une fois les ressources lues.
        RDFHandler handler = new StructuredNoteHandler(resources, skosXmlDocument, defaultLang);
        parser.setRDFHandler(handler);

        try {
            parser.parse(inputStream, "");
            if (json) {
                // Le lecteur JSON-LD de RDF4J ne signale pas la fin du fichier : sans cela, rien ne serait transmis
                handler.endRDF();
            }
        } catch (RDFParseException | RDFHandlerException ex) {
            error.append(I18n.tr("java.svc.erreurDansContenuFichierSource"));
            log.error(ex.getMessage());
            throw new IOException(ex);
        }

        return skosXmlDocument;
    }
}
