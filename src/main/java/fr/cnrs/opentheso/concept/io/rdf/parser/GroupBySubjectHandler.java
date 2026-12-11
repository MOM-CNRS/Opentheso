package fr.cnrs.opentheso.concept.io.rdf.parser;

import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.rio.RDFHandler;
import org.eclipse.rdf4j.rio.RDFHandlerException;
import org.eclipse.rdf4j.rio.helpers.AbstractRDFHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * En JSON, l'ordre des propriétés n'a pas de sens : le type d'une ressource peut arriver après ses libellés.
 * {@link ReadCommunFlux} attend, lui, toutes les lignes d'une ressource à la suite, son type en premier.
 * Cette étape les remet dans cet ordre, puis les transmet à la fin de la lecture.
 * Une ressource sans type SKOS connu est ignorée : elle serait sinon mélangée à la ressource précédente.
 */
class GroupBySubjectHandler extends AbstractRDFHandler {

    private final RDFHandler target;
    private final Map<Resource, List<Statement>> bySubject = new LinkedHashMap<>();

    GroupBySubjectHandler(RDFHandler target) {
        this.target = target;
    }

    @Override
    public void handleStatement(Statement st) throws RDFHandlerException {
        bySubject.computeIfAbsent(st.getSubject(), key -> new ArrayList<>()).add(st);
    }

    /** Peut être appelée deux fois : la seconde ne transmet plus rien. */
    @Override
    public void endRDF() throws RDFHandlerException {
        for (List<Statement> statements : bySubject.values()) {
            Statement type = statements.stream().filter(GroupBySubjectHandler::isKnownType).findFirst().orElse(null);
            if (type == null) {
                continue;
            }
            target.handleStatement(type);
            for (Statement st : statements) {
                if (st != type) {
                    target.handleStatement(st);
                }
            }
        }
        bySubject.clear();
        target.endRDF();
    }

    private static boolean isKnownType(Statement st) {
        return RDF.TYPE.equals(st.getPredicate()) && ReadCommunFlux.KNOWN_TYPES.contains(st.getObject().stringValue());
    }
}
