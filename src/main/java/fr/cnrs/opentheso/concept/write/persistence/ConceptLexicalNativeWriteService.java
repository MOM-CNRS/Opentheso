package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteTranslationCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateSynonymCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateTranslationCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConceptLexicalNativeWriteService {

    private static final String DB_COHERENCE_ERROR = "Erreur de cohérence de BDD !";

    private final ConceptLexicalWriteRepository conceptLexicalWriteRepository;
    private final ConceptSynonymWriteRepository conceptSynonymWriteRepository;
    private final ConceptTranslationWriteRepository conceptTranslationWriteRepository;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;

    @Transactional
    public MutationResult addSynonym(AddSynonymCommand command) {
        if (StringUtils.isBlank(command.value())) {
            return MutationResult.validationError(I18n.tr("java.svc.valeurEstObligatoire"));
        }
        if (StringUtils.isBlank(command.lang())) {
            return MutationResult.validationError(I18n.tr("java.svc.pasLangueChoisie"));
        }
        if (!command.forced()) {
            MutationResult duplicate = validateSynonymDuplicate(
                    command.thesaurusId(), command.lang(), command.value());
            if (duplicate != null) {
                return duplicate;
            }
        }
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        conceptSynonymWriteRepository.insertSynonym(
                idTerm, command.thesaurusId(), command.lang(), command.value(), command.hidden(), command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.synonymeAjouteAvecSucces"));
    }

    @Transactional
    public MutationResult updateSynonym(UpdateSynonymCommand command) {
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        if (!Strings.CS.equals(command.oldValue(), command.newValue())) {
            if (!command.forced()) {
                MutationResult duplicate = validateSynonymDuplicate(
                        command.thesaurusId(), command.lang(), command.newValue());
                if (duplicate != null) {
                    return duplicate;
                }
            }
            if (!conceptSynonymWriteRepository.updateSynonym(
                    idTerm, command.thesaurusId(), command.lang(),
                    command.oldValue(), command.newValue(), command.hidden(), command.userId())) {
                return MutationResult.failure(I18n.tr("java.svc.modificationEchoue"));
            }
        } else if (!conceptSynonymWriteRepository.updateSynonymHidden(
                idTerm, command.thesaurusId(), command.lang(),
                command.newValue(), command.hidden(), command.userId())) {
            return MutationResult.failure(I18n.tr("java.svc.modificationEchoue"));
        }
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.synonymeModifieAvecSucces"));
    }

    @Transactional
    public MutationResult deleteSynonym(DeleteSynonymCommand command) {
        if (StringUtils.isAnyBlank(command.lang(), command.value())) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneSelection2"));
        }
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        conceptSynonymWriteRepository.deleteSynonym(
                idTerm, command.thesaurusId(), command.lang(), command.value(), command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.synonymeSupprimeAvecSucces"));
    }

    @Transactional
    public MutationResult addTranslation(AddTranslationCommand command) {
        if (StringUtils.isBlank(command.value())) {
            return MutationResult.validationError(I18n.tr("java.svc.valeurEstObligatoire"));
        }
        if (StringUtils.isBlank(command.lang())) {
            return MutationResult.validationError(I18n.tr("java.ui.aucuneLangueSelectionnee"));
        }
        String convertedValue = fr.cnrs.opentheso.utils.StringUtils.convertString(command.value());
        if (conceptLexicalWriteRepository.existsTermIgnoreCase(
                convertedValue, command.lang(), command.thesaurusId())) {
            return MutationResult.validationError(I18n.tr("java.svc.labelIdentiqueExisteDansCetteLangue"));
        }
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        conceptTranslationWriteRepository.insertTranslation(
                idTerm, command.thesaurusId(), command.lang(), convertedValue, command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.traductionAjouteeAvecSucces"));
    }

    @Transactional
    public MutationResult updateTranslation(UpdateTranslationCommand command) {
        if (StringUtils.isBlank(command.value())) {
            return MutationResult.validationError(I18n.tr("java.svc.veuillezSaisirValeur"));
        }
        String convertedValue = fr.cnrs.opentheso.utils.StringUtils.convertString(command.value());
        if (conceptLexicalWriteRepository.existsTermIgnoreCase(
                convertedValue, command.lang(), command.thesaurusId())) {
            return MutationResult.validationError(I18n.tr("java.svc.labelIdentiqueExisteDansCetteLangue"));
        }
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        conceptTranslationWriteRepository.updateTranslation(
                idTerm, command.thesaurusId(), command.lang(), convertedValue, command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.traductionModifieeAvecSucces"));
    }

    @Transactional
    public MutationResult deleteTranslation(DeleteTranslationCommand command) {
        if (StringUtils.isBlank(command.lang())) {
            return MutationResult.validationError(I18n.tr("java.svc.erreurSelectionTraduction"));
        }
        var idTerm = requirePreferredTermId(command.thesaurusId(), command.conceptId());
        if (idTerm == null) {
            return MutationResult.failure(DB_COHERENCE_ERROR);
        }
        conceptTranslationWriteRepository.deleteTranslation(idTerm, command.thesaurusId(), command.lang());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.traductionSupprimeeAvecSucces"));
    }

    private MutationResult validateSynonymDuplicate(String thesaurusId, String lang, String value) {
        String label = StringUtils.trimToEmpty(value);
        if (conceptLexicalWriteRepository.existsConceptOrCandidateLabel(label, lang, thesaurusId)) {
            return MutationResult.duplicate(I18n.tr("java.svc.labelIdentiqueExisteDeja"));
        }
        return null;
    }

    private String requirePreferredTermId(String thesaurusId, String conceptId) {
        return conceptLexicalWriteRepository.findPreferredTermId(thesaurusId, conceptId).orElse(null);
    }

    private void finalizeMutation(String thesaurusId, String conceptId, int userId, String contributorName) {
        conceptWritePostMutationRepository.touchConcept(thesaurusId, conceptId, userId);
        conceptWritePostMutationRepository.saveContributorDcTerm(
                thesaurusId, conceptId, StringUtils.defaultString(contributorName));
    }
}
