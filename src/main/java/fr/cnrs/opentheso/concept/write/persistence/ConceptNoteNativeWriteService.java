package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.utils.StringUtils;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.DeleteNoteCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpsertNoteCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.StringEscapeUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConceptNoteNativeWriteService {

    private final ConceptNoteWriteRepository conceptNoteWriteRepository;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;

    @Transactional
    public MutationResult upsertNote(UpsertNoteCommand command) {
        if (org.apache.commons.lang3.StringUtils.isBlank(command.value())) {
            return MutationResult.validationError(I18n.tr("java.svc.noteNeDoitPasEtreVide"));
        }
        String lang = normalizeLang(command.lang());
        String cleanedValue = StringUtils.clearNoteFromP(StringUtils.clearValue(command.value()));
        cleanedValue = StringEscapeUtils.unescapeXml(cleanedValue);
        String cleanedSource = StringUtils.clearValue(org.apache.commons.lang3.StringUtils.defaultString(command.source()));
        String storedValue = StringUtils.convertString(cleanedValue);

        var existingId = conceptNoteWriteRepository.findNoteId(
                command.conceptId(), command.thesaurusId(), lang, command.typeCode());
        if (existingId.isPresent()) {
            String previous = conceptNoteWriteRepository.findNoteLexicalValue(
                    command.conceptId(), command.thesaurusId(), lang, command.typeCode()).orElse(null);
            if (!conceptNoteWriteRepository.updateNote(
                    existingId.get(), command.thesaurusId(), cleanedValue, cleanedSource)) {
                return MutationResult.failure(I18n.tr("java.svc.erreurModification"));
            }
            if (!org.apache.commons.lang3.Strings.CS.equals(previous, cleanedValue)) {
                conceptNoteWriteRepository.insertNoteHistory(
                        command.conceptId(), command.thesaurusId(), lang, command.typeCode(),
                        previous, cleanedValue, "update", command.userId());
            }
        } else {
            if (conceptNoteWriteRepository.existsWithValue(
                    command.conceptId(), command.thesaurusId(), lang, command.typeCode(), storedValue)) {
                return MutationResult.validationError(I18n.tr("java.svc.cetteNoteExisteDeja"));
            }
            conceptNoteWriteRepository.insertNote(
                    command.conceptId(), command.thesaurusId(), lang, command.typeCode(),
                    cleanedValue, cleanedSource, command.userId());
            conceptNoteWriteRepository.insertNoteHistory(
                    command.conceptId(), command.thesaurusId(), lang, command.typeCode(),
                    null, cleanedValue, "ADD", command.userId());
        }
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.noteEnregistreeAvecSucces"));
    }

    @Transactional
    public MutationResult deleteNote(DeleteNoteCommand command) {
        if (command.noteId() <= 0) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneNoteSelectionnee"));
        }
        String lang = normalizeLang(command.lang());
        String oldValue = conceptNoteWriteRepository.findNoteLexicalValue(
                command.conceptId(), command.thesaurusId(), lang, command.typeCode())
                .orElse("");
        conceptNoteWriteRepository.deleteNote(command.noteId(), command.thesaurusId());
        conceptNoteWriteRepository.insertNoteHistory(
                command.conceptId(), command.thesaurusId(), lang, command.typeCode(),
                oldValue, null, "delete", command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.noteSupprimeeAvecSucces"));
    }

    private void finalizeMutation(String thesaurusId, String conceptId, int userId, String contributorName) {
        conceptWritePostMutationRepository.touchConcept(thesaurusId, conceptId, userId);
        conceptWritePostMutationRepository.saveContributorDcTerm(
                thesaurusId, conceptId, org.apache.commons.lang3.StringUtils.defaultString(contributorName));
    }

    private String normalizeLang(String lang) {
        return switch (lang) {
            case "en-GB", "en-US" -> "en";
            case "pt-BR", "pt-PT" -> "pt";
            default -> lang;
        };
    }
}
