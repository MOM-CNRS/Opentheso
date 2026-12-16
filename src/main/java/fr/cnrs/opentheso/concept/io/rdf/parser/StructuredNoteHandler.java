package fr.cnrs.opentheso.concept.io.rdf.parser;

import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import org.apache.commons.lang3.StringUtils;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.vocabulary.DC;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.SKOS;
import org.eclipse.rdf4j.rio.RDFHandler;
import org.eclipse.rdf4j.rio.RDFHandlerException;
import org.eclipse.rdf4j.rio.helpers.AbstractRDFHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Notes SKOS structurées : la note est une ressource qui porte son texte ({@code rdf:value}) et sa source.
 * <ul>
 *   <li>nœud anonyme (export Opentheso) : {@code skos:definition [ rdf:value "texte"@fr ; dcterms:source "réf" ]} ;</li>
 *   <li>ressource nommée (AGROVOC / VocBench) : {@code skos:definition agrovoc:xDef_1} puis
 *       {@code agrovoc:xDef_1 rdf:value "texte"@en ; vocbench:hasSource "réf"}.</li>
 * </ul>
 * La source est lue dans {@code dcterms:source}, {@code dc:source} ou {@code vocbench:hasSource}.
 * Les triplets d'une note n'ont pas de type SKOS : {@link ReadCommunFlux} les mêlerait à la ressource en cours
 * (sa source deviendrait une ressource externe du concept). On les met de côté, puis, une fois toutes les
 * ressources lues, on ajoute chaque note à sa ressource avec sa source.
 * Une note nommée décrite avant d'être citée ne peut pas être retenue à temps : ses triplets passent alors aussi
 * au lecteur (comportement d'avant), mais son texte et sa source sont bien rattachés.
 */
class StructuredNoteHandler extends AbstractRDFHandler {

    private static final Map<IRI, Integer> NOTE_PREDICATES = Map.of(
            SKOS.DEFINITION, SKOSProperty.DEFINITION,
            SKOS.SCOPE_NOTE, SKOSProperty.SCOPE_NOTE,
            SKOS.EXAMPLE, SKOSProperty.EXAMPLE,
            SKOS.HISTORY_NOTE, SKOSProperty.HISTORY_NOTE,
            SKOS.EDITORIAL_NOTE, SKOSProperty.EDITORIAL_NOTE,
            SKOS.CHANGE_NOTE, SKOSProperty.CHANGE_NOTE,
            SKOS.NOTE, SKOSProperty.NOTE);

    static final IRI VOCBENCH_HAS_SOURCE =
            org.eclipse.rdf4j.model.impl.SimpleValueFactory.getInstance()
                    .createIRI("http://art.uniroma2.it/ontologies/vocbench#hasSource");

    private final RDFHandler target;
    private final SKOSXmlDocument document;
    private final String defaultLang;
    /** Triplets décrivant une note possible : nœuds anonymes en entier, texte et source des ressources nommées. */
    private final Map<Resource, List<Statement>> noteBodies = new HashMap<>();
    /** Ressources nommées déjà citées comme note : leurs triplets suivants ne vont pas au lecteur. */
    private final java.util.Set<Resource> namedNotes = new java.util.HashSet<>();
    private final List<Statement> structuredNotes = new ArrayList<>();
    private boolean ended;

    StructuredNoteHandler(RDFHandler target, SKOSXmlDocument document, String defaultLang) {
        this.target = target;
        this.document = document;
        this.defaultLang = defaultLang;
    }

    @Override
    public void startRDF() throws RDFHandlerException {
        target.startRDF();
    }

    @Override
    public void handleNamespace(String prefix, String uri) throws RDFHandlerException {
        target.handleNamespace(prefix, uri);
    }

    @Override
    public void handleStatement(Statement st) throws RDFHandlerException {
        Resource subject = st.getSubject();
        if (subject instanceof BNode || namedNotes.contains(subject)) {
            remember(st);
            return;
        }
        if (st.getObject() instanceof Resource note && NOTE_PREDICATES.containsKey(st.getPredicate())) {
            structuredNotes.add(st);
            if (note instanceof IRI) {
                namedNotes.add(note);
            }
            return;
        }
        if (RDF.VALUE.equals(st.getPredicate()) || isSourcePredicate(st.getPredicate())
                || (isDatePredicate(st.getPredicate()) && noteBodies.containsKey(subject))) {
            // Peut-être une note nommée décrite avant d'être citée : on garde de quoi la reconstituer.
            // Ses dates ne sont gardées qu'après son texte, pour ne pas retenir celles de chaque concept.
            remember(st);
        }
        target.handleStatement(st);
    }

    private void remember(Statement st) {
        noteBodies.computeIfAbsent(st.getSubject(), key -> new ArrayList<>()).add(st);
    }

    private static boolean isDatePredicate(IRI predicate) {
        return DCTERMS.CREATED.equals(predicate) || DCTERMS.MODIFIED.equals(predicate);
    }

    private static boolean isSourcePredicate(IRI predicate) {
        return DCTERMS.SOURCE.equals(predicate) || DC.SOURCE.equals(predicate) || VOCBENCH_HAS_SOURCE.equals(predicate);
    }

    /** Peut être appelée deux fois (lecteur JSON-LD) : la seconde ne fait rien. */
    @Override
    public void endRDF() throws RDFHandlerException {
        if (ended) {
            return;
        }
        ended = true;
        target.endRDF();
        attachStructuredNotes();
        noteBodies.clear();
        namedNotes.clear();
        structuredNotes.clear();
    }

    private void attachStructuredNotes() {
        if (structuredNotes.isEmpty()) {
            return;
        }
        Map<String, SKOSResource> byUri = resourcesByUri();
        for (Statement link : structuredNotes) {
            SKOSResource resource = byUri.get(link.getSubject().stringValue());
            List<Statement> body = noteBodies.get((Resource) link.getObject());
            if (resource == null || body == null) {
                continue;
            }
            String source = sourceOf(body);
            java.util.Date created = dateOf(body, DCTERMS.CREATED);
            java.util.Date modified = dateOf(body, DCTERMS.MODIFIED);
            int property = NOTE_PREDICATES.get(link.getPredicate());
            for (Statement st : body) {
                if (RDF.VALUE.equals(st.getPredicate()) && st.getObject() instanceof Literal text
                        && StringUtils.isNotBlank(text.getLabel())) {
                    resource.addDocumentation(text.getLabel(), text.getLanguage().orElse(defaultLang), property, source,
                            created, modified);
                }
            }
        }
    }

    private static java.util.Date dateOf(List<Statement> body, IRI predicate) {
        for (Statement st : body) {
            if (predicate.equals(st.getPredicate())) {
                java.util.Date date = fr.cnrs.opentheso.models.skosapi.SkosStructuredNotes.parseDate(st.getObject().stringValue());
                if (date != null) {
                    return date;
                }
            }
        }
        return null;
    }

    private static String sourceOf(List<Statement> body) {
        for (Statement st : body) {
            if (isSourcePredicate(st.getPredicate()) && StringUtils.isNotBlank(st.getObject().stringValue())) {
                return st.getObject().stringValue().trim();
            }
        }
        return null;
    }

    private Map<String, SKOSResource> resourcesByUri() {
        Map<String, SKOSResource> byUri = new LinkedHashMap<>();
        if (document.getConceptScheme() != null) {
            index(byUri, List.of(document.getConceptScheme()));
        }
        index(byUri, document.getGroupList());
        index(byUri, document.getFacetList());
        index(byUri, document.getConceptList());
        return byUri;
    }

    private static void index(Map<String, SKOSResource> byUri, List<SKOSResource> resources) {
        if (resources == null) {
            return;
        }
        for (SKOSResource resource : resources) {
            if (resource != null && resource.getUri() != null) {
                byUri.putIfAbsent(resource.getUri(), resource);
            }
        }
    }
}
