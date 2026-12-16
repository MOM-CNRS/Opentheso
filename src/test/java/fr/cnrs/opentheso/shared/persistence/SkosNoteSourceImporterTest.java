package fr.cnrs.opentheso.shared.persistence;

import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.models.skosapi.SKOSProperty;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.repositories.NoteRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkosNoteSourceImporterTest {

    private final NoteRepository repository = mock(NoteRepository.class);
    private final SkosNoteSourceImporter importer = new SkosNoteSourceImporter(repository);

    @Test
    void appliesSourceAndDatesFromTheFile() {
        Note stored = note("definition", "fr", "Grains de blé.");
        when(repository.findAllByIdentifierAndIdThesaurus("C1", "TH1")).thenReturn(List.of(stored));
        var resource = new SKOSResource();
        resource.addDocumentation("Grains de blé.", "fr", SKOSProperty.DEFINITION, "FAO",
                day("2020-01-01"), day("2023-06-30"));

        importer.applySources("TH1", "C1", resource.getDocumentationsList());

        assertEquals("FAO", stored.getNoteSource());
        assertEquals(day("2020-01-01"), stored.getCreated());
        assertEquals(day("2023-06-30"), stored.getModified());
        verify(repository).saveAll(List.of(stored));
    }

    @Test
    void datesAloneAreEnoughToUpdateTheNote() {
        Note stored = note("scopeNote", "en", "Usage.");
        when(repository.findAllByIdentifierAndIdThesaurus("C1", "TH1")).thenReturn(List.of(stored));
        var resource = new SKOSResource();
        resource.addDocumentation("Usage.", "en", SKOSProperty.SCOPE_NOTE, null, day("2019-05-05"), null);

        importer.applySources("TH1", "C1", resource.getDocumentationsList());

        assertEquals(day("2019-05-05"), stored.getCreated());
        assertEquals(day("2024-12-01"), stored.getModified(), "pas de date de modification dans le fichier : inchangée");
    }

    @Test
    void plainNotesDoNotTouchTheDatabase() {
        var resource = new SKOSResource();
        resource.addDocumentation("Texte.", "fr", SKOSProperty.NOTE);
        List<SKOSDocumentation> docs = resource.getDocumentationsList();

        importer.applySources("TH1", "C1", docs);

        verify(repository, never()).findAllByIdentifierAndIdThesaurus(any(), any());
    }

    private static Note note(String type, String lang, String text) {
        return Note.builder().noteTypeCode(type).lang(lang).lexicalValue(text).identifier("C1").idThesaurus("TH1")
                .created(day("2024-12-01")).modified(day("2024-12-01")).build();
    }

    private static Date day(String iso) {
        return Date.from(LocalDate.parse(iso).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
