package fr.cnrs.opentheso.concept.mapper;

import fr.cnrs.opentheso.concept.model.ConceptFullSnapshot;
import fr.cnrs.opentheso.concept.model.ConceptHeaderRow;
import fr.cnrs.opentheso.concept.model.ConceptHierarchicalRelation;
import fr.cnrs.opentheso.concept.model.ConceptResourceStatus;
import fr.cnrs.opentheso.concept.model.ConceptSnapshotNote;
import fr.cnrs.opentheso.concept.model.ConceptTermLabel;
import fr.cnrs.opentheso.concept.model.ConceptTreeRow;
import fr.cnrs.opentheso.concept.model.ConceptUriLabel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConceptMapperTest {

    @Test
    void toConceptNode_mapsConceptWithChildren() {
        var node = ConceptMapper.toConceptNode(new ConceptTreeRow("C3", "", "Branch", "C", true));

        assertEquals("concept", node.nodeType());
        assertTrue(node.hasChildren());
    }

    @Test
    void toConceptNode_mapsDeprecatedStatus() {
        var node = ConceptMapper.toConceptNode(new ConceptTreeRow("C1", "N1", "Label", "DEP", false));

        assertEquals("deprecated", node.nodeType());
        assertEquals("C1", node.nodeId());
    }

    @Test
    void toConceptNode_mapsActiveDescriptorStatusAsFile() {
        var node = ConceptMapper.toConceptNode(new ConceptTreeRow("C1", "N1", "Label", "D", false));

        assertEquals("file", node.nodeType());
        assertEquals("C1", node.nodeId());
    }

    @Test
    void toConceptNode_mapsDefaultConceptStatusAsFile() {
        var node = ConceptMapper.toConceptNode(new ConceptTreeRow("C1", "N1", "Label", "V", false));

        assertEquals("file", node.nodeType());
    }

    @Test
    void toConceptNode_mapsLeafConceptAsFile() {
        var node = ConceptMapper.toConceptNode(new ConceptTreeRow("C2", "", "Leaf", "C", false));

        assertEquals("file", node.nodeType());
        assertTrue(!node.hasChildren());
    }

    @Test
    void toSummary_mapsHeaderRow() {
        var summary = ConceptMapper.toSummary(new ConceptHeaderRow(
                "C1", "TH1", "Preferred", "fr", "C", "ark:/123", "concept", "N1",
                "01/01/2024", "02/01/2024", "admin"
        ));

        assertEquals("C1", summary.conceptId());
        assertEquals("Preferred", summary.preferredLabel());
        assertEquals("ark:/123", summary.arkId());
        assertEquals("N1", summary.notation());
        assertEquals("admin", summary.creatorName());
    }

    @Test
    void toDetailFromFullConcept_keepsNotesFromEveryLanguage() {
        ConceptFullSnapshot fullConcept = new ConceptFullSnapshot();
        fullConcept.setIdentifier("C1");
        fullConcept.setResourceStatus(ConceptResourceStatus.CONCEPT);
        fullConcept.setPrefLabel(new ConceptTermLabel("fr", "Preferred", "T1", 1));
        fullConcept.setDefinitions(List.of(
                new ConceptSnapshotNote(1, "fr", "Une définition", ""),
                new ConceptSnapshotNote(2, "en", "A definition", "")
        ));

        var detail = ConceptMapper.toDetailFromFullConcept(fullConcept, "TH1", "fr", List.of());

        assertEquals(2, detail.notes().size());
        assertEquals("en", detail.notes().get(1).lang());
    }
}
