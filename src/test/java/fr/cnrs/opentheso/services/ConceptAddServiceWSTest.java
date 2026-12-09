package fr.cnrs.opentheso.services;

import fr.cnrs.opentheso.models.skos.SkosConceptDto;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import fr.cnrs.opentheso.services.mappers.SkosConceptMapper;
import fr.cnrs.opentheso.ws.openapi.exception.RelatedConceptNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConceptAddServiceWSTest {

    @Mock
    private ThesaurusRepository thesaurusRepository;
    @Mock
    private ConceptRepository conceptRepository;
    @Mock
    private SkosConceptMapper skosConceptMapper;
    @Mock
    private PreferenceService preferenceService;
    @Mock
    private RelationService relationService;

    @InjectMocks
    private ConceptAddServiceWS service;

    @Test
    void conceptIdCandidates_acceptsIdentifierUriAndIdcParameter() {
        assertEquals(List.of("13150"), ConceptAddServiceWS.conceptIdCandidates("13150"));
        assertEquals(List.of("https://host/opentheso/concept/C_001/", "C_001"),
                ConceptAddServiceWS.conceptIdCandidates("https://host/opentheso/concept/C_001/"));
        assertEquals(List.of("https://host/?idc=13150&idt=th1", "13150"),
                ConceptAddServiceWS.conceptIdCandidates("https://host/?idc=13150&idt=th1"));
    }

    @Test
    void createConcept_rejectsAnUnknownBroaderBeforeWritingAnything() {
        SkosConceptDto dto = new SkosConceptDto();
        dto.setPrefLabel("fr", "Nouveau");
        dto.addRelation("broader", "https://host/opentheso/concept/C_999");
        when(skosConceptMapper.finalizeMapping(dto)).thenReturn(dto);
        when(thesaurusRepository.existsById("th1")).thenReturn(true);
        when(conceptRepository.existsByIdConceptAndIdThesaurus(anyString(), any())).thenReturn(false);

        assertThrows(RelatedConceptNotFoundException.class, () -> service.createConcept(dto, "th1", 1));

        verifyNoInteractions(preferenceService, relationService);
        verify(conceptRepository, never()).findArkIds(any(), any());
    }

    @Test
    void createConcept_resolvesAnArkTarget() {
        SkosConceptDto dto = new SkosConceptDto();
        dto.setPrefLabel("fr", "Nouveau");
        dto.addRelation("related", "https://ark.example.org/ark:/26678/pcrt42");
        when(skosConceptMapper.finalizeMapping(dto)).thenReturn(dto);
        when(thesaurusRepository.existsById("th1")).thenReturn(true);
        when(conceptRepository.existsByIdConceptAndIdThesaurus(anyString(), any())).thenReturn(false);
        when(conceptRepository.findArkIds(any(), any())).thenReturn(List.<Object[]>of(new Object[]{"26678/pcrt42", "C_042"}));

        // La suite de l'enregistrement n'est pas simulée : on s'arrête à la lecture des préférences.
        assertThrows(RuntimeException.class, () -> service.createConcept(dto, "th1", 1));

        assertEquals(List.of("C_042"), dto.getRelations("related"));
    }
}
