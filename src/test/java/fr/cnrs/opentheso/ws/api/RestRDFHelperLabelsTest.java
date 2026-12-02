package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.models.concept.Concept;
import fr.cnrs.opentheso.models.terms.Term;
import fr.cnrs.opentheso.models.concept.NodeConcept;
import fr.cnrs.opentheso.models.terms.NodeEM;
import fr.cnrs.opentheso.services.ConceptService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** GET /openapi/v1/concept/{th}/{id}/labels : les libellés cachés ne sont pas publiés dans altLabel. */
@ExtendWith(MockitoExtension.class)
class RestRDFHelperLabelsTest {

    @Mock
    private ConceptService conceptService;

    @InjectMocks
    private RestRDFHelper restRDFHelper;

    @Test
    void getInfosOfConcept_leavesHiddenLabelsOut() {
        NodeConcept node = new NodeConcept();
        Concept concept = new Concept();
        concept.setIdConcept("39750");
        node.setConcept(concept);
        Term term = new Term();
        term.setLexicalValue("amphore");
        node.setTerm(term);
        node.setNodeEM(List.of(
                NodeEM.builder().lexicalValue("amphore33").hiden(false).build(),
                NodeEM.builder().lexicalValue("label caché").hiden(true).build()));
        node.setNodeRT(List.of());
        node.setNodeTermTraductions(List.of());
        node.setNodeAlignments(List.of());
        node.setNodeNotesTerm(List.of());
        when(conceptService.getConceptOldVersion("39750", "th238", "fr", -1, -1)).thenReturn(node);

        String json = restRDFHelper.getInfosOfConcept("th238", "39750", "fr");

        assertTrue(json.contains("\"altLabel\":[\"amphore33\"]"), json);
        assertFalse(json.contains("label caché"), json);
    }
}
