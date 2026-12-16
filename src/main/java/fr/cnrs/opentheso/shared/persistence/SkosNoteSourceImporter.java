package fr.cnrs.opentheso.shared.persistence;

import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.models.skosapi.SKOSDocumentation;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.utils.SkosNoteSources;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Import SKOS : les notes des concepts et des facettes sont créées en lot par des fonctions SQL qui ne
 * connaissent ni la source ni les dates de la note (elles mettent la date du jour). Une fois la ressource créée,
 * on renseigne {@code notesource}, {@code created} et {@code modified} des notes qui en ont dans le fichier.
 */
@Component
@RequiredArgsConstructor
public class SkosNoteSourceImporter {

    private final NoteRepository noteRepository;

    public void applySources(String idThesaurus, String identifier, List<SKOSDocumentation> documentations) {
        if (StringUtils.isAnyBlank(idThesaurus, identifier) || documentations == null
                || documentations.stream().noneMatch(SkosNoteSourceImporter::carriesDetails)) {
            return;
        }
        List<Note> candidates = new ArrayList<>(noteRepository.findAllByIdentifierAndIdThesaurus(identifier, idThesaurus));
        List<Note> changed = new ArrayList<>();
        for (SKOSDocumentation doc : documentations) {
            if (!carriesDetails(doc)) {
                continue;
            }
            Note note = SkosNoteSources.match(doc, documentations,
                    candidates.stream().filter(n -> !changed.contains(n)).toList());
            if (note == null) {
                continue;
            }
            if (StringUtils.isNotBlank(doc.getSource()) && StringUtils.isBlank(note.getNoteSource())) {
                note.setNoteSource(doc.getSource().trim());
            }
            if (doc.getCreated() != null) {
                note.setCreated(doc.getCreated());
            }
            if (doc.getModified() != null) {
                note.setModified(doc.getModified());
            }
            changed.add(note);
        }
        if (!changed.isEmpty()) {
            noteRepository.saveAll(changed);
        }
    }

    private static boolean carriesDetails(SKOSDocumentation doc) {
        return doc != null && (StringUtils.isNotBlank(doc.getSource()) || doc.getCreated() != null || doc.getModified() != null);
    }
}
