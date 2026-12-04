package fr.cnrs.opentheso.toolbox.persistence;

import fr.cnrs.opentheso.entites.Concept;
import fr.cnrs.opentheso.entites.HierarchicalRelationship;
import fr.cnrs.opentheso.repositories.ConceptGroupConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.HierarchicalRelationshipRepository;
import fr.cnrs.opentheso.repositories.PreferredTermRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThesaurusMaintenancePersistenceReorganizeTest {

    @Mock private ThesaurusRepository thesaurusRepository;
    @Mock private ConceptRepository conceptRepository;
    @Mock private HierarchicalRelationshipRepository hierarchicalRelationshipRepository;
    @Mock private ConceptGroupRepository conceptGroupRepository;
    @Mock private ConceptGroupConceptRepository conceptGroupConceptRepository;
    @Mock private ConceptGroupLabelRepository conceptGroupLabelRepository;
    @Mock private PreferredTermRepository preferredTermRepository;
    @Mock private TermRepository termRepository;
    @Mock private ToolboxPreferencePersistence toolboxPreferencePersistence;

    private ThesaurusMaintenancePersistence persistence;

    @BeforeEach
    void setUp() {
        persistence = new ThesaurusMaintenancePersistence(
                thesaurusRepository,
                conceptRepository,
                hierarchicalRelationshipRepository,
                conceptGroupRepository,
                conceptGroupConceptRepository,
                conceptGroupLabelRepository,
                preferredTermRepository,
                termRepository,
                toolboxPreferencePersistence
        );
    }
}
