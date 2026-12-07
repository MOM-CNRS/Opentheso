package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddBroaderRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddCustomRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddNarrowerRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.AddRelatedRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.ApplyNarrowerRelationToBranchCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteBroaderRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteCustomRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteNarrowerRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteRelatedRelationCommand;
import fr.cnrs.opentheso.concept.write.model.command.MoveConceptsUnderCommand;
import fr.cnrs.opentheso.concept.write.model.command.ReparentConceptCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateNarrowerRelationTypeCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ConceptRelationNativeWriteService {

    private static final String RELATION_NOT_ALLOWED = "Relation non permise !";
    private static final String RELATION_ADDED = "Relation ajoutée avec succès";
    private static final String RELATION_DELETED = "Relation supprimée avec succès";
    private static final String NO_RELATION_SELECTED = "Aucune relation n'est sélectionnée !";
    private static final String TOP_CONCEPT_REMOVE_ERROR =
            I18n.tr("java.svc.erreurEnlevantConceptTopconceptVeuillezUtiliser");
    private static final String TOP_CONCEPT_ADD_ERROR =
            I18n.tr("java.svc.erreurPassantConceptTopconceptVeuillezUtiliser");

    private final ConceptRelationWriteRepository conceptRelationWriteRepository;
    private final ConceptCustomRelationWriteRepository conceptCustomRelationWriteRepository;
    private final ConceptLifecycleWriteRepository conceptLifecycleWriteRepository;
    private final ConceptLexicalWriteRepository conceptLexicalWriteRepository;
    private final ConceptRenameWriteRepository conceptRenameWriteRepository;
    private final ConceptTranslationWriteRepository conceptTranslationWriteRepository;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;
    private final BranchConceptSupport branchConceptSupport;

    @Transactional
    public MutationResult reparentConcept(ReparentConceptCommand command) {
        if (StringUtils.isBlank(command.conceptId())) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneSelection2"));
        }
        List<String> toDetach = normalizeDetachIds(command.broaderIdsToDetach());
        String newBroaderId = StringUtils.trimToNull(command.newBroaderId());

        MutationResult invalidTarget = validateNewBroader(command, newBroaderId, toDetach);
        if (invalidTarget != null) {
            return invalidTarget;
        }

        detachBroaders(command, toDetach);
        MutationResult attachError = attachOrPromoteTop(command, newBroaderId);
        if (attachError != null) {
            return attachError;
        }

        return finalizeMutation(
                command.thesaurusId(),
                command.conceptId(),
                command.userId(),
                command.contributorName(),
                I18n.tr("java.svc.conceptDeplaceAvecSucces")
        );
    }

    @Transactional
    public MutationResult moveConceptsUnder(MoveConceptsUnderCommand command) {
        List<String> conceptIds = normalizeMoveIds(command == null ? null : command.conceptIds());
        if (conceptIds.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.ui.aucunConceptDeplacer"));
        }
        String newBroaderId = command == null ? null : StringUtils.trimToNull(command.newBroaderId());
        Set<String> moving = new LinkedHashSet<>();
        for (String conceptId : conceptIds) {
            moving.add(conceptId.toLowerCase(Locale.ROOT));
        }
        int moved = 0;
        int preserved = 0;
        String lastError = null;
        for (String conceptId : conceptIds) {
            if (newBroaderId != null && conceptId.equalsIgnoreCase(newBroaderId)) {
                continue;
            }
            List<String> current = conceptRelationWriteRepository.listBroaderParentConceptIds(
                    conceptId, command.thesaurusId());
            if (hasParentInSelection(current, moving)) {
                preserved++;
                continue;
            }
            if (newBroaderId == null && current.isEmpty()) {
                continue;
            }
            if (newBroaderId != null && current.size() == 1 && current.get(0).equalsIgnoreCase(newBroaderId)) {
                continue;
            }
            MutationResult result = reparentConcept(new ReparentConceptCommand(
                    command.thesaurusId(),
                    conceptId,
                    current,
                    newBroaderId,
                    command.userId(),
                    command.contributorName()
            ));
            if (result != null && result.success()) {
                moved += 1;
            } else if (result != null) {
                lastError = result.message();
            }
        }
        if (moved == 0) {
            return MutationResult.validationError(
                    StringUtils.defaultIfBlank(lastError, I18n.tr("java.svc.aucunConceptDeplace")));
        }
        String message = I18n.tr(moved > 1 ? "java.svc.conceptsMoved.many" : "java.svc.conceptsMoved.one", moved);
        if (preserved > 0) {
            message += I18n.tr("java.svc.hierarchieConservee");
        }
        return MutationResult.ok(message);
    }

    /** Un concept déjà sous un autre concept de la sélection suit sa branche. */
    private static boolean hasParentInSelection(List<String> parents, Set<String> movingLower) {
        if (parents == null || parents.isEmpty()) {
            return false;
        }
        for (String parent : parents) {
            if (StringUtils.isNotBlank(parent)
                    && movingLower.contains(parent.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static List<String> normalizeMoveIds(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String part : raw) {
            if (StringUtils.isNotBlank(part)) {
                ids.add(part.trim());
            }
        }
        return List.copyOf(ids);
    }

    private static List<String> normalizeDetachIds(List<String> broaderIdsToDetach) {
        if (broaderIdsToDetach == null) {
            return List.of();
        }
        return broaderIdsToDetach.stream().filter(StringUtils::isNotBlank).distinct().toList();
    }

    private MutationResult validateNewBroader(
            ReparentConceptCommand command,
            String newBroaderId,
            List<String> toDetach
    ) {
        if (newBroaderId == null) {
            return null;
        }
        if (command.conceptId().equalsIgnoreCase(newBroaderId)) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        List<String> branchIds = branchConceptSupport.collectBranchConceptIds(
                command.thesaurusId(), command.conceptId());
        if (branchIds.contains(newBroaderId)) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        if (conceptRelationWriteRepository.hasRelatedRelation(
                command.conceptId(), newBroaderId, command.thesaurusId())) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        boolean willDetachTarget = toDetach.stream().anyMatch(id -> id.equalsIgnoreCase(newBroaderId));
        if (!willDetachTarget
                && conceptRelationWriteRepository.hasHierarchicalRelation(
                        command.conceptId(), newBroaderId, command.thesaurusId())) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        return null;
    }

    private void detachBroaders(ReparentConceptCommand command, List<String> toDetach) {
        for (String oldBroaderId : toDetach) {
            conceptRelationWriteRepository.deleteBroaderRelation(
                    command.conceptId(), oldBroaderId, command.thesaurusId(), command.userId());
        }
    }

    private MutationResult attachOrPromoteTop(ReparentConceptCommand command, String newBroaderId) {
        if (newBroaderId != null) {
            conceptRelationWriteRepository.addBroaderRelation(
                    command.conceptId(), newBroaderId, command.thesaurusId(), command.userId());
            if (conceptLifecycleWriteRepository.isTopConcept(command.thesaurusId(), command.conceptId())
                    && !conceptLifecycleWriteRepository.setTopConcept(
                            command.thesaurusId(), command.conceptId(), false)) {
                return MutationResult.failure(TOP_CONCEPT_REMOVE_ERROR);
            }
            return null;
        }
        if (!conceptRelationWriteRepository.hasBroaderRelation(command.conceptId(), command.thesaurusId())
                && !conceptLifecycleWriteRepository.setTopConcept(
                        command.thesaurusId(), command.conceptId(), true)) {
            return MutationResult.failure(TOP_CONCEPT_ADD_ERROR);
        }
        return null;
    }

    @Transactional
    public MutationResult addBroaderRelation(AddBroaderRelationCommand command) {
        MutationResult validation = validateHierarchicalRelationCommand(
                command.thesaurusId(), command.conceptId(), command.targetConceptId());
        if (validation != null) {
            return validation;
        }

        conceptRelationWriteRepository.addBroaderRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId());

        if (conceptLifecycleWriteRepository.isTopConcept(command.thesaurusId(), command.conceptId())
                && !conceptLifecycleWriteRepository.setTopConcept(
                        command.thesaurusId(), command.conceptId(), false)) {
            return MutationResult.failure(
                    TOP_CONCEPT_REMOVE_ERROR);
        }

        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_ADDED);
    }

    @Transactional
    public MutationResult addNarrowerRelation(AddNarrowerRelationCommand command) {
        MutationResult validation = validateHierarchicalRelationCommand(
                command.thesaurusId(), command.conceptId(), command.targetConceptId());
        if (validation != null) {
            return validation;
        }

        conceptRelationWriteRepository.addNarrowerRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId());

        if (conceptLifecycleWriteRepository.isTopConcept(command.thesaurusId(), command.targetConceptId())
                && !conceptLifecycleWriteRepository.setTopConcept(
                        command.thesaurusId(), command.targetConceptId(), false)) {
            return MutationResult.failure(
                    TOP_CONCEPT_REMOVE_ERROR);
        }

        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_ADDED);
    }

    @Transactional
    public MutationResult deleteBroaderRelation(DeleteBroaderRelationCommand command) {
        MutationResult validation = validateRelationTarget(command.targetConceptId());
        if (validation != null) {
            return validation;
        }

        conceptRelationWriteRepository.deleteBroaderRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId());

        if (!conceptRelationWriteRepository.hasBroaderRelation(command.conceptId(), command.thesaurusId())
                && !conceptLifecycleWriteRepository.setTopConcept(
                        command.thesaurusId(), command.conceptId(), true)) {
            return MutationResult.failure(
                    TOP_CONCEPT_ADD_ERROR);
        }

        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_DELETED);
    }

    @Transactional
    public MutationResult deleteNarrowerRelation(DeleteNarrowerRelationCommand command) {
        MutationResult validation = validateRelationTarget(command.targetConceptId());
        if (validation != null) {
            return validation;
        }

        conceptRelationWriteRepository.deleteNarrowerRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId());

        if (!conceptRelationWriteRepository.hasBroaderRelation(command.targetConceptId(), command.thesaurusId())
                && !conceptLifecycleWriteRepository.setTopConcept(
                        command.thesaurusId(), command.targetConceptId(), true)) {
            return MutationResult.failure(
                    TOP_CONCEPT_ADD_ERROR);
        }

        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_DELETED);
    }

    @Transactional
    public MutationResult updateNarrowerRelationType(UpdateNarrowerRelationTypeCommand command) {
        if (StringUtils.isAnyBlank(command.targetConceptId(), command.ntRole())) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        String inverseRelation = inverseNtRole(command.ntRole());
        conceptRelationWriteRepository.updateRelationRoles(
                command.conceptId(),
                command.targetConceptId(),
                command.thesaurusId(),
                command.ntRole(),
                inverseRelation,
                command.userId());
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                I18n.tr("java.svc.relationModifieeAvecSucces"));
    }

    @Transactional
    public MutationResult updateHierarchicalRole(
            String thesaurusId,
            String conceptId,
            String targetConceptId,
            String directRole,
            int userId,
            String contributorName
    ) {
        String direct = StringUtils.trimToEmpty(directRole).toUpperCase(Locale.ROOT);
        conceptRelationWriteRepository.updateRelationRoles(
                conceptId,
                targetConceptId,
                thesaurusId,
                direct,
                inverseHierarchicalRole(direct),
                userId);
        return finalizeMutation(thesaurusId, conceptId, userId, contributorName, I18n.tr("java.svc.relationModifieeAvecSucces"));
    }

    @Transactional
    public MutationResult applyNarrowerRelationToBranch(ApplyNarrowerRelationToBranchCommand command) {
        if (StringUtils.isBlank(command.ntRole())) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        String inverseRelation = inverseNtRole(command.ntRole());
        applyRelationToBranchRecursive(
                command.conceptId(),
                command.thesaurusId(),
                command.ntRole(),
                inverseRelation,
                command.userId());
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                I18n.tr("java.svc.relationModifieeAvecSucces"));
    }

    @Transactional
    public MutationResult addRelatedRelation(AddRelatedRelationCommand command) {
        if (StringUtils.isBlank(command.targetConceptId())) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        if (conceptRelationWriteRepository.hasHierarchicalRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId())) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        if (!conceptRelationWriteRepository.addRelatedRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId())) {
            return MutationResult.failure(I18n.tr("java.svc.erreurPendantAjoutRelation"));
        }
        if (command.tagPrefLabel()) {
            applyTagPrefLabel(command);
        }
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_ADDED);
    }

    @Transactional
    public MutationResult deleteRelatedRelation(DeleteRelatedRelationCommand command) {
        MutationResult validation = validateRelationTarget(command.targetConceptId());
        if (validation != null) {
            return validation;
        }
        conceptRelationWriteRepository.deleteRelatedRelation(
                command.conceptId(), command.targetConceptId(), command.thesaurusId(), command.userId());
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_DELETED);
    }

    @Transactional
    public MutationResult addCustomRelation(AddCustomRelationCommand command) {
        if (StringUtils.isBlank(command.targetConceptId())) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        var conceptTypeCode = conceptCustomRelationWriteRepository.findConceptTypeCode(
                command.targetConceptId(), command.thesaurusId());
        if (conceptTypeCode.isEmpty() || StringUtils.isBlank(conceptTypeCode.get())) {
            return MutationResult.validationError(I18n.tr("java.svc.typeConceptNEstPasReconnu"));
        }
        var reciprocal = conceptCustomRelationWriteRepository.findConceptTypeReciprocal(
                conceptTypeCode.get(), command.thesaurusId());
        if (reciprocal.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.typeConceptNEstPasReconnu"));
        }
        conceptRelationWriteRepository.addCustomRelation(
                command.conceptId(),
                command.targetConceptId(),
                command.thesaurusId(),
                conceptTypeCode.get(),
                reciprocal.get(),
                command.userId());
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_ADDED);
    }

    @Transactional
    public MutationResult deleteCustomRelation(DeleteCustomRelationCommand command) {
        if (StringUtils.isAnyBlank(command.targetConceptId(), command.relationCode())) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        conceptRelationWriteRepository.deleteCustomRelation(
                command.conceptId(),
                command.targetConceptId(),
                command.thesaurusId(),
                command.relationCode(),
                command.reciprocal(),
                command.userId());
        return finalizeMutation(command.thesaurusId(), command.conceptId(), command.userId(), command.contributorName(),
                RELATION_DELETED);
    }

    private void applyTagPrefLabel(AddRelatedRelationCommand command) {
        var idTerm = conceptLexicalWriteRepository.findPreferredTermId(
                command.thesaurusId(), command.conceptId()).orElse(null);
        if (idTerm == null || !conceptRenameWriteRepository.existsTermInLang(
                idTerm, command.thesaurusId(), command.lang())) {
            return;
        }
        String currentLabel = conceptLexicalWriteRepository.findPreferredLabel(
                command.conceptId(), command.thesaurusId(), command.lang()).orElse("");
        String taggedValue = conceptLexicalWriteRepository.findPreferredLabel(
                command.targetConceptId(), command.thesaurusId(), command.lang()).orElse("");
        if (StringUtils.isAnyBlank(currentLabel, taggedValue)) {
            return;
        }
        String updatedLabel = fr.cnrs.opentheso.utils.StringUtils.convertString(
                currentLabel + " (" + taggedValue + ")");
        conceptTranslationWriteRepository.updateTranslation(
                idTerm, command.thesaurusId(), command.lang(), updatedLabel, command.userId());
    }

    private void applyRelationToBranchRecursive(
            String parentConceptId,
            String thesaurusId,
            String relation,
            String inverseRelation,
            int userId
    ) {
        for (String childConceptId : conceptRelationWriteRepository.listNarrowerChildConceptIds(
                parentConceptId, thesaurusId)) {
            conceptRelationWriteRepository.updateRelationRoles(
                    parentConceptId, childConceptId, thesaurusId, relation, inverseRelation, userId);
            applyRelationToBranchRecursive(childConceptId, thesaurusId, relation, inverseRelation, userId);
        }
    }

    private static String inverseHierarchicalRole(String role) {
        return switch (StringUtils.defaultString(role)) {
            case "BT" -> "NT";
            case "NT" -> "BT";
            case "BTG" -> "NTG";
            case "NTG" -> "BTG";
            case "BTP" -> "NTP";
            case "NTP" -> "BTP";
            case "BTI" -> "NTI";
            case "NTI" -> "BTI";
            default -> StringUtils.defaultString(role).startsWith("BT") ? "NT" : "BT";
        };
    }

    private String inverseNtRole(String role) {
        return switch (StringUtils.defaultString(role)) {
            case "NT" -> "BT";
            case "NTG" -> "BTG";
            case "NTP" -> "BTP";
            case "NTI" -> "BTI";
            default -> "BT";
        };
    }

    private MutationResult validateHierarchicalRelationCommand(
            String thesaurusId,
            String conceptId,
            String targetConceptId
    ) {
        if (StringUtils.isBlank(targetConceptId)) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneSelection2"));
        }
        if (isHierarchicalRelationInvalid(thesaurusId, conceptId, targetConceptId)) {
            return MutationResult.validationError(RELATION_NOT_ALLOWED);
        }
        return null;
    }

    private MutationResult validateRelationTarget(String targetConceptId) {
        if (StringUtils.isBlank(targetConceptId)) {
            return MutationResult.validationError(NO_RELATION_SELECTED);
        }
        return null;
    }

    private boolean isHierarchicalRelationInvalid(String thesaurusId, String conceptId, String targetConceptId) {
        return conceptId.equalsIgnoreCase(targetConceptId)
                || conceptRelationWriteRepository.hasRelatedRelation(conceptId, targetConceptId, thesaurusId)
                || conceptRelationWriteRepository.hasHierarchicalRelation(conceptId, targetConceptId, thesaurusId);
    }

    private MutationResult finalizeMutation(
            String thesaurusId,
            String conceptId,
            int userId,
            String contributorName,
            String successMessage
    ) {
        conceptWritePostMutationRepository.touchConcept(thesaurusId, conceptId, userId);
        conceptWritePostMutationRepository.saveContributorDcTerm(
                thesaurusId, conceptId, StringUtils.defaultString(contributorName));
        return MutationResult.ok(successMessage);
    }
}
