package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.history.ConceptChangeLog;
import fr.cnrs.opentheso.candidat.model.CandidatStatusCode;
import fr.cnrs.opentheso.candidat.persistence.CandidatLifecyclePersistence;
import fr.cnrs.opentheso.concept.policy.ConceptStatusPolicy;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddReplacedByCommand;
import fr.cnrs.opentheso.concept.write.model.command.ApproveConceptCommand;
import fr.cnrs.opentheso.concept.write.model.command.ChangeConceptsStatusCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteReplacedByCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeprecateConceptCommand;
import fr.cnrs.opentheso.concept.write.model.command.RenamePreferredLabelCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConceptLifecycleNativeWriteService {

    private static final String STATUS_DEPRECATED = "DEP";
    private static final String STATUS_ACTIVE = "D";

    private final ConceptLifecycleWriteRepository conceptLifecycleWriteRepository;
    private final ConceptChangeLog changeLog;
    private final ConceptRenameWriteRepository conceptRenameWriteRepository;
    private final ConceptLexicalWriteRepository conceptLexicalWriteRepository;
    private final ConceptTranslationWriteRepository conceptTranslationWriteRepository;
    private final ConceptRelationWriteRepository conceptRelationWriteRepository;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;
    private final CandidatLifecyclePersistence candidatLifecyclePersistence;

    @Transactional
    public MutationResult renamePreferredLabel(RenamePreferredLabelCommand command) {
        if (StringUtils.isBlank(command.label())) {
            return MutationResult.validationError(I18n.tr("java.svc.labelEstObligatoire"));
        }
        String trimmedLabel = command.label().trim();
        String normalizedLabel = fr.cnrs.opentheso.utils.StringUtils.convertString(trimmedLabel);

        if (!command.forced()) {
            var existing = conceptRenameWriteRepository.findTermByLexicalValue(
                    normalizedLabel, command.lang(), command.thesaurusId());
            if (existing.isPresent() && !isSameConceptTerm(existing.get(), command)) {
                return MutationResult.duplicate(
                        I18n.tr("java.svc.labelExisteDejaVoulezVousContinuer", existing.get().lexicalValue()));
            }
        }

        var idTerm = conceptLexicalWriteRepository.findPreferredTermId(
                command.thesaurusId(), command.conceptId()).orElse(null);

        if (idTerm == null) {
            conceptRenameWriteRepository.createPreferredTermForConcept(
                    command.conceptId(),
                    command.thesaurusId(),
                    command.lang(),
                    normalizedLabel,
                    StringUtils.defaultString(command.source()),
                    command.userId());
        } else if (conceptRenameWriteRepository.existsTermInLang(idTerm, command.thesaurusId(), command.lang())) {
            conceptTranslationWriteRepository.updateTranslation(
                    idTerm, command.thesaurusId(), command.lang(), normalizedLabel, command.userId());
        } else {
            conceptTranslationWriteRepository.insertTranslation(
                    idTerm, command.thesaurusId(), command.lang(), normalizedLabel, command.userId());
        }

        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.conceptBienEteModifie"));
    }

    @Transactional
    public MutationResult deprecateConcept(DeprecateConceptCommand command) {
        if (!applyStatusChange(command.thesaurusId(), command.conceptId(), STATUS_DEPRECATED, command.userId())) {
            return MutationResult.failure(I18n.tr("java.svc.conceptNPasEteDeprecie"));
        }
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.conceptEstMaintenantObsolete"));
    }

    @Transactional
    public MutationResult changeConceptsStatus(ChangeConceptsStatusCommand command) {
        if (command == null || StringUtils.isBlank(command.thesaurusId())) {
            return MutationResult.validationError(I18n.tr("java.svc.thesaurusManquant"));
        }
        if (!command.approve() && !command.reject() && !command.deprecate()) {
            return MutationResult.validationError(I18n.tr("java.ui.choisissezStatut"));
        }
        List<String> conceptIds = uniqueIds(command.conceptIds());
        if (conceptIds.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.ui.aucunConceptDansSelection"));
        }
        int applied = 0;
        for (String conceptId : conceptIds) {
            if (applyBulkStatus(command, conceptId)) {
                applied++;
            }
        }
        if (applied == 0) {
            if (command.approve()) {
                return MutationResult.validationError(I18n.tr("java.svc.aucunCandidatValiderDansSelection"));
            }
            if (command.reject()) {
                return MutationResult.validationError(I18n.tr("java.svc.aucunCandidatRefuserDansSelection"));
            }
            return MutationResult.validationError(I18n.tr("java.svc.aucunConceptActifRendreObsolete"));
        }
        if (command.approve()) {
            return MutationResult.ok(I18n.tr(applied > 1 ? "java.svc.candidatesValidated.many" : "java.svc.candidatesValidated.one", applied));
        }
        if (command.reject()) {
            return MutationResult.ok(I18n.tr(applied > 1 ? "java.svc.candidatesRejected.many" : "java.svc.candidatesRejected.one", applied));
        }
        return MutationResult.ok(I18n.tr(applied > 1 ? "java.svc.conceptsDeprecated.many" : "java.svc.conceptsDeprecated.one", applied));
    }

    @Transactional
    public MutationResult approveConcept(ApproveConceptCommand command) {
        List<String> replacementConceptIds = conceptLifecycleWriteRepository.listReplacementConceptIds(
                command.conceptId(), command.thesaurusId());

        if (!applyStatusChange(command.thesaurusId(), command.conceptId(), STATUS_ACTIVE, command.userId())) {
            return MutationResult.failure(I18n.tr("java.svc.conceptNPasEteApprouve"));
        }
        for (String replacementConceptId : replacementConceptIds) {
            logReplacedBy(command.thesaurusId(), command.conceptId(), replacementConceptId, "DELETE", command.userId());
        }
        conceptLifecycleWriteRepository.deleteAllReplacedByForConcept(
                command.conceptId(), command.thesaurusId());

        if (command.addReplacedByRelations()) {
            for (String replacementConceptId : replacementConceptIds) {
                conceptRelationWriteRepository.addRelatedRelation(
                        command.conceptId(), replacementConceptId, command.thesaurusId(), command.userId());
            }
        }

        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.conceptNEstPlusObsoleteMaintenant"));
    }

    @Transactional
    public MutationResult addReplacedBy(AddReplacedByCommand command) {
        if (StringUtils.isBlank(command.targetConceptId())) {
            return MutationResult.validationError(I18n.tr("write.noSelection"));
        }
        conceptLifecycleWriteRepository.insertReplacedBy(
                command.conceptId(),
                command.targetConceptId(),
                command.thesaurusId(),
                command.userId());
        logReplacedBy(command.thesaurusId(), command.conceptId(), command.targetConceptId(), "ADD", command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.relationAjouteeAvecSucces"));
    }

    @Transactional
    public MutationResult deleteReplacedBy(DeleteReplacedByCommand command) {
        if (StringUtils.isBlank(command.targetConceptId())) {
            return MutationResult.validationError(I18n.tr("write.noSelection"));
        }
        conceptLifecycleWriteRepository.deleteReplacedBy(
                command.conceptId(), command.targetConceptId(), command.thesaurusId());
        logReplacedBy(command.thesaurusId(), command.conceptId(), command.targetConceptId(), "DELETE", command.userId());
        finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName());
        return MutationResult.ok(I18n.tr("java.svc.relationSupprimeeAvecSucces"));
    }

    private boolean applyBulkStatus(ChangeConceptsStatusCommand command, String conceptId) {
        var snapshot = conceptLifecycleWriteRepository.loadConceptSnapshot(command.thesaurusId(), conceptId);
        if (snapshot.isEmpty()) {
            return false;
        }
        String current = StringUtils.trimToEmpty(snapshot.get().status());
        if (command.approve()) {
            if (!isCandidateStatus(current)) {
                return false;
            }
            if (!applyStatusChange(command.thesaurusId(), conceptId, STATUS_ACTIVE, command.userId())) {
                return false;
            }
            candidatLifecyclePersistence.updateCandidateStatus(
                    command.thesaurusId(), conceptId, CandidatStatusCode.ACCEPTED);
            finalizeMutation(command.thesaurusId(), conceptId, command.userId(), command.contributorName());
            return true;
        }
        if (command.reject()) {
            if (!isCandidateStatus(current)) {
                return false;
            }
            if (!candidatLifecyclePersistence.rejectIfPending(command.thesaurusId(), conceptId)) {
                return false;
            }
            changeLog.record(ConceptChangeLog.Change.of(command.thesaurusId(), conceptId, ConceptChangeLog.STATUS,
                    null, null, "UPDATE", current, "RJ", null, command.userId()));
            finalizeMutation(command.thesaurusId(), conceptId, command.userId(), command.contributorName());
            return true;
        }
        if (isCandidateStatus(current) || ConceptStatusPolicy.isDeprecated(current)) {
            return false;
        }
        if (!applyStatusChange(command.thesaurusId(), conceptId, STATUS_DEPRECATED, command.userId())) {
            return false;
        }
        finalizeMutation(command.thesaurusId(), conceptId, command.userId(), command.contributorName());
        return true;
    }

    private static boolean isCandidateStatus(String status) {
        return "CA".equalsIgnoreCase(status) || "candidat".equalsIgnoreCase(status);
    }

    private static List<String> uniqueIds(List<String> raw) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (raw == null) {
            return List.of();
        }
        for (String part : raw) {
            if (StringUtils.isNotBlank(part)) {
                ids.add(part.trim());
            }
        }
        return List.copyOf(ids);
    }

    private boolean applyStatusChange(String thesaurusId, String conceptId, String status, int userId) {
        try {
            var before = conceptLifecycleWriteRepository.loadConceptSnapshot(thesaurusId, conceptId);
            if (before.isEmpty()
                    || !conceptLifecycleWriteRepository.updateConceptStatus(thesaurusId, conceptId, status)) {
                return false;
            }
            String previous = StringUtils.trimToEmpty(before.get().status());
            if (!previous.equals(status)) {
                changeLog.record(ConceptChangeLog.Change.of(thesaurusId, conceptId, ConceptChangeLog.STATUS,
                        null, null, "UPDATE", previous, status, null, userId));
            }
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private void logReplacedBy(String thesaurusId, String conceptId, String targetId, String action, int userId) {
        boolean delete = "DELETE".equals(action);
        changeLog.record(ConceptChangeLog.Change.of(thesaurusId, conceptId, ConceptChangeLog.REPLACED_BY, targetId,
                null, action, delete ? targetId : null, delete ? null : targetId, null, userId));
    }

    private boolean isSameConceptTerm(
            ConceptRenameWriteRepository.TermReference found,
            RenamePreferredLabelCommand command
    ) {
        return conceptRenameWriteRepository.findTermInternalIdForConcept(
                        command.conceptId(), command.thesaurusId(), command.lang())
                .map(currentId -> currentId.equals(found.internalId()))
                .orElse(false);
    }

    private void finalizeMutation(String thesaurusId, String conceptId, int userId, String contributorName) {
        conceptWritePostMutationRepository.touchConcept(thesaurusId, conceptId, userId);
        conceptWritePostMutationRepository.saveContributorDcTerm(
                thesaurusId, conceptId, StringUtils.defaultString(contributorName));
    }
}
