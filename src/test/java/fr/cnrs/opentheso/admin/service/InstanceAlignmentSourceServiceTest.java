package fr.cnrs.opentheso.admin.service;

import fr.cnrs.opentheso.admin.exception.AdminAccessDeniedException;
import fr.cnrs.opentheso.admin.persistence.InstanceAlignmentSourceQueryRepository;
import fr.cnrs.opentheso.concept.alignment.service.ConceptAlignmentAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstanceAlignmentSourceServiceTest {

    @Mock
    private InstanceAlignmentSourceQueryRepository repository;
    @Mock
    private ConceptAlignmentAdminService conceptAlignmentAdminService;

    private InstanceAlignmentSourceService service;

    @BeforeEach
    void setUp() {
        service = new InstanceAlignmentSourceService(repository, conceptAlignmentAdminService);
    }

    @Test
    void everyActionRequiresSuperAdmin() {
        assertThrows(AdminAccessDeniedException.class, () -> service.listAll(false));
        assertThrows(AdminAccessDeniedException.class, () -> service.makeGlobal(false, 3));
        assertThrows(AdminAccessDeniedException.class, () -> service.makeLocal(false, 3, "th1"));
        assertThrows(AdminAccessDeniedException.class, () -> service.delete(false, 3));
        verifyNoInteractions(repository);
    }

    @Test
    void makeGlobal_updatesTheSource() {
        when(repository.makeGlobal(3)).thenReturn(1);

        assertEquals(InstanceAlignmentSourceService.Result.OK, service.makeGlobal(true, 3));
    }

    @Test
    void makeLocal_requiresAnExistingOwnerThesaurus() {
        when(repository.findThesaurusTitles()).thenReturn(Map.of("th1", "Pactols"));

        assertEquals(InstanceAlignmentSourceService.Result.OWNER_REQUIRED, service.makeLocal(true, 3, " "));
        assertEquals(InstanceAlignmentSourceService.Result.OWNER_REQUIRED, service.makeLocal(true, 3, "th404"));
        verify(repository, never()).makeLocal(anyInt(), anyString());
    }

    @Test
    void makeLocal_givesTheSourceToItsOwner() {
        when(repository.findThesaurusTitles()).thenReturn(Map.of("th1", "Pactols"));
        when(repository.exists(3)).thenReturn(true);

        assertEquals(InstanceAlignmentSourceService.Result.OK, service.makeLocal(true, 3, " th1 "));

        verify(repository).makeLocal(3, "th1");
    }

    @Test
    void createGlobal_keepsTheUrlForAnExternalType() {
        when(conceptAlignmentAdminService.addGlobalSource(7, "Biblissima", "https://x?q=##value##", "Réf", "Wikidata_rest"))
                .thenReturn(null);

        assertEquals(null, service.createGlobal(true, 7, "Biblissima", " Wikidata_rest ", " https://x?q=##value## ", "", " Réf "));

        verify(conceptAlignmentAdminService, never()).validateOpenthesoSource(any(), any(), any());
    }

    @Test
    void createGlobal_validatesAndBuildsOpenthesoUrl() {
        when(conceptAlignmentAdminService.validateOpenthesoSource("Pactols", "https://ot.example/", "th1")).thenReturn(null);

        service.createGlobal(true, 7, "Pactols", "", "https://ot.example/", "th1", "");

        verify(conceptAlignmentAdminService).addGlobalSource(7, "Pactols",
                "https://ot.example/api/search?q=##value##&lang=##lang##&theso=th1", "", "Opentheso");
    }

    @Test
    void createGlobal_returnsOpenthesoValidationError() {
        when(conceptAlignmentAdminService.validateOpenthesoSource("Pactols", "https://ot.example", ""))
                .thenReturn("Id obligatoire");

        assertEquals("Id obligatoire", service.createGlobal(true, 7, "Pactols", "Opentheso", "https://ot.example", "", ""));
        verify(conceptAlignmentAdminService, never()).addGlobalSource(anyInt(), any(), any(), any(), any());
    }

    @Test
    void delete_reportsMissingSource() {
        when(repository.delete(3)).thenReturn(0);

        assertEquals(InstanceAlignmentSourceService.Result.NOT_FOUND, service.delete(true, 3));
    }
}
