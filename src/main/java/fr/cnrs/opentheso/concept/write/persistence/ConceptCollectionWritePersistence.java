package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.history.ConceptChangeLog;
import fr.cnrs.opentheso.entites.ConceptGroupConcept;
import fr.cnrs.opentheso.repositories.ConceptGroupConceptRepository;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddConceptToCollectionCommand;
import fr.cnrs.opentheso.concept.write.model.command.RemoveConceptFromCollectionCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ConceptCollectionWritePersistence {

    private final ConceptGroupConceptRepository conceptGroupConceptRepository;
    private final BranchConceptSupport branchConceptSupport;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;
    private final ConceptChangeLog changeLog;

    public MutationResult addToCollection(AddConceptToCollectionCommand command) {
        if (StringUtils.isBlank(command.collectionId())) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneSelection"));
        }
        List<String> conceptIds = command.applyToBranch()
                ? branchConceptSupport.collectBranchConceptIds(command.thesaurusId(), command.conceptId())
                : List.of(command.conceptId());
        if (CollectionUtils.isEmpty(conceptIds)) {
            return MutationResult.validationError(I18n.tr("java.svc.aucunConceptSelectionne2"));
        }
        changeLog.recordMembership(command.thesaurusId(), ConceptChangeLog.COLLECTION,
                command.collectionId().toLowerCase(), conceptIds, "ADD", command.userId());
        for (String conceptId : conceptIds) {
            conceptGroupConceptRepository.save(ConceptGroupConcept.builder()
                    .idGroup(command.collectionId().toLowerCase())
                    .idThesaurus(command.thesaurusId())
                    .idConcept(conceptId)
                    .build());
        }
        touchConcept(command);
        return MutationResult.ok(command.applyToBranch()
                ? I18n.tr("java.svc.brancheBienEteAjouteeCollection")
                : I18n.tr("java.svc.conceptEteAjouteCollection"));
    }

    public MutationResult removeFromCollection(RemoveConceptFromCollectionCommand command) {
        if (StringUtils.isBlank(command.collectionId())) {
            return MutationResult.validationError(I18n.tr("java.svc.aucuneSelection"));
        }
        List<String> conceptIds = command.applyToBranch()
                ? branchConceptSupport.collectBranchConceptIds(command.thesaurusId(), command.conceptId())
                : List.of(command.conceptId());
        if (CollectionUtils.isEmpty(conceptIds)) {
            return MutationResult.validationError(I18n.tr("java.svc.aucunConceptSelectionne2"));
        }
        changeLog.recordMembership(command.thesaurusId(), ConceptChangeLog.COLLECTION,
                command.collectionId().toLowerCase(), conceptIds, "DELETE", command.userId());
        for (String conceptId : conceptIds) {
            conceptGroupConceptRepository.deleteByIdGroupAndIdConceptAndIdThesaurus(
                    command.collectionId().toLowerCase(),
                    conceptId,
                    command.thesaurusId()
            );
        }
        return MutationResult.ok(command.applyToBranch()
                ? I18n.tr("java.svc.brancheBienEteEnleveeCollection")
                : I18n.tr("java.svc.conceptBienEteEnleveCollection"));
    }

    private void touchConcept(AddConceptToCollectionCommand command) {
        conceptWritePostMutationRepository.touchConcept(
                command.thesaurusId(),
                command.conceptId(),
                command.userId()
        );
        if (StringUtils.isNotBlank(command.contributorName())) {
            conceptWritePostMutationRepository.saveContributorDcTerm(
                    command.thesaurusId(),
                    command.conceptId(),
                    command.contributorName()
            );
        }
    }
}
