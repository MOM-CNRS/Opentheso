package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.repositories.NodeLabelRepository;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.repositories.ThesaurusArrayRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConceptTransferWriteRepositoryTest {

    @Test
    void facetLabelsAndNotesFollowTheirParentConcept() throws Exception {
        Map<Class<?>, Object> mocks = new HashMap<>();
        var constructor = ConceptTransferWriteRepository.class.getConstructors()[0];
        Object[] args = new Object[constructor.getParameterCount()];
        for (int i = 0; i < args.length; i++) {
            args[i] = mocks.computeIfAbsent(constructor.getParameterTypes()[i], Mockito::mock);
        }
        var repository = (ConceptTransferWriteRepository) constructor.newInstance(args);
        var facets = (ThesaurusArrayRepository) mocks.get(ThesaurusArrayRepository.class);
        var labels = (NodeLabelRepository) mocks.get(NodeLabelRepository.class);
        var notes = (NoteRepository) mocks.get(NoteRepository.class);
        when(facets.findFacetIdsByParent("C1", "th1")).thenReturn(List.of("F7", "F8"));

        repository.moveConceptToAnotherThesaurus("C1", "th1", "th2");

        verify(labels).updateThesaurusByFacet("F7", "th1", "th2");
        verify(labels).updateThesaurusByFacet("F8", "th1", "th2");
        verify(notes).updateThesaurusByConcept("F7", "th1", "th2");
        verify(notes).updateThesaurusByConcept("F8", "th1", "th2");
        // Les facettes sont lues avant d'être déplacées : après, la recherche dans le thésaurus source ne les trouve plus
        InOrder order = inOrder(facets);
        order.verify(facets).findFacetIdsByParent("C1", "th1");
        order.verify(facets).updateThesaurusByParent("C1", "th1", "th2");
    }
}
