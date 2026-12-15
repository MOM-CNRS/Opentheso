package fr.cnrs.opentheso.concept.io.service;

import fr.cnrs.opentheso.concept.write.persistence.ConceptCreationWriteRepository;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSRelation;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImportIdentifiersTest {

    @Mock
    private ConceptCreationWriteRepository repository;

    private ImportIdentifiers identifiers;
    private SKOSXmlDocument document;

    /**
     * 001 « charme » sous 178096 (existant) ; 024 « charme houblon » sous 001 (dans le fichier),
     * associé à 999 (introuvable).
     */
    @BeforeEach
    void setUp() {
        identifiers = new ImportIdentifiers(repository);
        document = new SKOSXmlDocument();
        SKOSResource charme = new SKOSResource("001", SKOSProperty.CONCEPT);
        charme.addRelation("", "178096", SKOSProperty.BROADER);
        SKOSResource houblon = new SKOSResource("urn:opentheso:csv:024", SKOSProperty.CONCEPT);
        houblon.addRelation("", "001", SKOSProperty.BROADER);
        houblon.addRelation("", "999", SKOSProperty.RELATED);
        houblon.addMatch("https://www.wikidata.org/wiki/Q1367533", SKOSProperty.EXACT_MATCH);
        document.addconcept(charme);
        document.addconcept(houblon);
        document.getEquivalenceUriArkHandle().put("001", "001");
        document.getEquivalenceUriArkHandle().put("urn:opentheso:csv:024", "024");
        lenient().when(repository.existsConcept("th1", "178096")).thenReturn(true);
        lenient().when(repository.existsConcept(eq("th1"), eq("999"))).thenReturn(false);
    }

    @Test
    void plan_sortsLinksIntoInternalExistingAndMissing() {
        var plan = identifiers.plan(document, "th1", true);

        assertEquals(2, plan.concepts());
        assertEquals(1, plan.internalLinks());
        assertEquals(1, plan.existingLinks());
        assertEquals(List.of("999"), plan.missingIds());
        assertEquals(0, plan.alreadyPresent());
        verify(repository, never()).existsConcept("th1", "001");
    }

    @Test
    void plan_countsIdentifiersAlreadyPresentWhenKeepingThem() {
        when(repository.existsConcept("th1", "001")).thenReturn(true);

        var plan = identifiers.plan(document, "th1", false);

        assertEquals(1, plan.alreadyPresent());
    }

    @Test
    void prepare_generatesNewIdsAndDropsUnknownLinks() {
        when(repository.generateConceptId(eq("th1"), isNull())).thenReturn("5001", "5002");

        int removed = identifiers.prepare(document, "th1", true);

        assertEquals(1, removed);
        var map = document.getEquivalenceUriArkHandle();
        assertEquals("5001", map.get("001"));
        assertEquals("5002", map.get("urn:opentheso:csv:024"));
        assertEquals("5002", map.get("024"));
        SKOSResource houblon = document.getConceptList().get(1);
        assertEquals("5002", houblon.getIdentifier());
        assertEquals(List.of("001"), houblon.getRelationsList().stream().map(SKOSRelation::getTargetUri).toList());
        assertEquals(1, houblon.getMatchList().size());
    }

    @Test
    void prepare_keepsFileIdsWhenAsked() {
        identifiers.prepare(document, "th1", false);

        assertEquals("001", document.getEquivalenceUriArkHandle().get("001"));
        verify(repository, never()).generateConceptId(anyString(), isNull());
    }

    @Test
    void idFromUri_readsTheLastSegmentLikeTheImportEngine() {
        assertEquals("178096", ImportIdentifiers.idFromUri("https://pactols.frantiq.fr/opentheso/ark:/26678/178096"));
        assertEquals("abc", ImportIdentifiers.idFromUri("http://ex.org/?idc=abc&idt=TH_1"));
        assertEquals("c1", ImportIdentifiers.idFromUri("http://ex.org/scheme#c1"));
        assertEquals("003", ImportIdentifiers.idFromUri("003"));
    }

    /** Liste tabulée : 003 sous 178096 (existant), 024 sous 003 (dans le fichier) et associé à 999 (introuvable). */
    private List<ImportIdentifiers.LinkedRow> rows() {
        return List.of(
                new ImportIdentifiers.LinkedRow("003", List.of(new java.util.ArrayList<>(List.of("178096")))),
                new ImportIdentifiers.LinkedRow("024", List.of(new java.util.ArrayList<>(List.of("003")),
                        new java.util.ArrayList<>(List.of("999")))));
    }

    @Test
    void planRows_sortsLinksAndCountsPresentIdsWhenKeeping() {
        when(repository.existsConcept("th1", "003")).thenReturn(true);

        var plan = identifiers.planRows(rows(), "th1", false);

        assertEquals(2, plan.concepts());
        assertEquals(1, plan.internalLinks());
        assertEquals(1, plan.existingLinks());
        assertEquals(List.of("999"), plan.missingIds());
        assertEquals(1, plan.alreadyPresent());
    }

    @Test
    void prepareRows_generatesIdsAndRewritesLinksBetweenRows() {
        when(repository.generateConceptId(eq("th1"), isNull())).thenReturn("7001", "7002");
        var rows = rows();

        var newIds = identifiers.prepareRows(rows, "th1", true);

        assertEquals(List.of("7001", "7002"), newIds);
        assertEquals(List.of("178096"), rows.get(0).links().get(0));
        assertEquals(List.of("7001"), rows.get(1).links().get(0));
        assertEquals(List.of(), rows.get(1).links().get(1));
    }

    @Test
    void prepareRows_keepsIdsButStillDropsUnknownLinks() {
        var rows = rows();

        var newIds = identifiers.prepareRows(rows, "th1", false);

        assertEquals(List.of(), newIds);
        assertEquals(List.of("003"), rows.get(1).links().get(0));
        assertEquals(List.of(), rows.get(1).links().get(1));
        verify(repository, never()).generateConceptId(anyString(), isNull());
    }
}
