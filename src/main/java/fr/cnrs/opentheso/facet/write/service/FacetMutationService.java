package fr.cnrs.opentheso.facet.write.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.history.ConceptChangeLog;
import fr.cnrs.opentheso.entites.ConceptFacet;
import fr.cnrs.opentheso.entites.NodeLabel;
import fr.cnrs.opentheso.entites.ThesaurusArray;
import fr.cnrs.opentheso.repositories.ConceptFacetRepository;
import fr.cnrs.opentheso.repositories.NodeLabelRepository;
import fr.cnrs.opentheso.repositories.ThesaurusArrayRepository;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.persistence.BranchConceptSupport;
import fr.cnrs.opentheso.facet.write.model.command.AddFacetMemberCommand;
import fr.cnrs.opentheso.facet.write.model.command.AddFacetTranslationCommand;
import fr.cnrs.opentheso.facet.write.model.command.CreateFacetCommand;
import fr.cnrs.opentheso.facet.write.model.command.DeleteFacetCommand;
import fr.cnrs.opentheso.facet.write.model.command.DeleteFacetTranslationCommand;
import fr.cnrs.opentheso.facet.write.model.command.RemoveAllFacetMembersCommand;
import fr.cnrs.opentheso.facet.write.model.command.RemoveFacetMemberCommand;
import fr.cnrs.opentheso.facet.write.model.command.RenameFacetLabelCommand;
import fr.cnrs.opentheso.facet.write.model.command.UpdateFacetParentCommand;
import fr.cnrs.opentheso.facet.write.model.command.UpdateFacetTranslationCommand;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import fr.cnrs.opentheso.shared.time.Dates;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FacetMutationService {

    private final ThesaurusArrayRepository thesaurusArrayRepository;
    private final ConceptFacetRepository conceptFacetRepository;
    private final NodeLabelRepository nodeLabelRepository;
    private final BranchConceptSupport branchConceptSupport;
    private final ConceptChangeLog changeLog;

    @Transactional
    public MutationResult renamePreferredLabel(RenameFacetLabelCommand command) {
        if (StringUtils.isBlank(command.label())) {
            return MutationResult.validationError(I18n.tr("java.ui.libelleEstObligatoire2"));
        }
        var label = nodeLabelRepository.findByIdFacetAndIdThesaurusAndLang(
                command.facetId(), command.thesaurusId(), command.lang());
        if (label.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.facetteIntrouvable"));
        }
        var entity = label.get();
        entity.setLexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(command.label()));
        entity.setModified(Dates.nowUtilDate());
        nodeLabelRepository.save(entity);
        return MutationResult.ok(I18n.tr("java.svc.facetteBienEteModifiee"));
    }

    @Transactional
    public MutationResult deleteFacet(DeleteFacetCommand command) {
        thesaurusArrayRepository.deleteAllByIdThesaurusAndIdFacet(command.thesaurusId(), command.facetId());
        conceptFacetRepository.deleteAllByIdThesaurusAndIdFacet(command.thesaurusId(), command.facetId());
        nodeLabelRepository.deleteAllByIdThesaurusAndIdFacet(command.thesaurusId(), command.facetId());
        return MutationResult.ok(I18n.tr("java.svc.facetteBienEteSupprimee"));
    }

    @Transactional
    public MutationResult updateParent(UpdateFacetParentCommand command) {
        if (StringUtils.isBlank(command.parentConceptId())) {
            return MutationResult.validationError("Concept parent obligatoire !");
        }
        thesaurusArrayRepository.updateConceptParent(
                command.parentConceptId(),
                command.thesaurusId(),
                command.facetId()
        );
        return MutationResult.ok(I18n.tr("java.svc.conceptParentBienEteModifie"));
    }

    @Transactional
    public MutationResult addMember(AddFacetMemberCommand command) {
        if (StringUtils.isAnyBlank(command.facetId(), command.conceptId())) {
            return MutationResult.validationError(I18n.tr("java.svc.selectionInvalide"));
        }
        List<String> conceptIds = command.applyToBranch()
                ? branchConceptSupport.collectBranchConceptIds(command.thesaurusId(), command.conceptId())
                : List.of(command.conceptId());
        if (CollectionUtils.isEmpty(conceptIds)) {
            return MutationResult.validationError(I18n.tr("java.svc.aucunConceptSelectionne"));
        }
        changeLog.recordMembership(command.thesaurusId(), ConceptChangeLog.FACET,
                command.facetId(), conceptIds, "ADD", null);
        for (String conceptId : conceptIds) {
            conceptFacetRepository.save(ConceptFacet.builder()
                    .idFacet(command.facetId())
                    .idThesaurus(command.thesaurusId())
                    .idConcept(conceptId)
                    .build());
        }
        return MutationResult.ok(command.applyToBranch()
                ? I18n.tr("java.svc.brancheBienEteAjouteeFacette")
                : I18n.tr("java.svc.conceptEteAjouteFacette"));
    }

    @Transactional
    public MutationResult removeMember(RemoveFacetMemberCommand command) {
        List<String> conceptIds = command.applyToBranch()
                ? branchConceptSupport.collectBranchConceptIds(command.thesaurusId(), command.conceptId())
                : List.of(command.conceptId());
        if (CollectionUtils.isEmpty(conceptIds)) {
            return MutationResult.validationError(I18n.tr("java.svc.aucunConceptSelectionne"));
        }
        changeLog.recordMembership(command.thesaurusId(), ConceptChangeLog.FACET,
                command.facetId(), conceptIds, "DELETE", null);
        for (String conceptId : conceptIds) {
            conceptFacetRepository.deleteAllByIdConceptAndIdThesaurusAndIdFacet(
                    conceptId, command.thesaurusId(), command.facetId());
        }
        return MutationResult.ok(command.applyToBranch()
                ? I18n.tr("java.svc.brancheBienEteEnleveeFacette")
                : I18n.tr("java.svc.conceptBienEteEnleveFacette"));
    }

    @Transactional
    public MutationResult addTranslation(AddFacetTranslationCommand command) {
        if (StringUtils.isAnyBlank(command.lang(), command.label())) {
            return MutationResult.validationError(I18n.tr("java.svc.langueLibelleSontObligatoires"));
        }
        if (nodeLabelRepository.findByIdFacetAndIdThesaurusAndLang(
                command.facetId(), command.thesaurusId(), command.lang()).isPresent()) {
            return MutationResult.duplicate(I18n.tr("java.svc.traductionExisteDejaPourCetteLangue"));
        }
        nodeLabelRepository.save(NodeLabel.builder()
                .idFacet(command.facetId())
                .idThesaurus(command.thesaurusId())
                .lang(command.lang())
                .lexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(command.label()))
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
        return MutationResult.ok(I18n.tr("java.svc.traductionAjouteeAvecSucces"));
    }

    @Transactional
    public MutationResult updateTranslation(UpdateFacetTranslationCommand command) {
        if (StringUtils.isAnyBlank(command.lang(), command.label())) {
            return MutationResult.validationError(I18n.tr("java.svc.langueLibelleSontObligatoires"));
        }
        var label = nodeLabelRepository.findByIdFacetAndIdThesaurusAndLang(
                command.facetId(), command.thesaurusId(), command.lang());
        if (label.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.traductionIntrouvable"));
        }
        var entity = label.get();
        entity.setLexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(command.label()));
        entity.setModified(Dates.nowUtilDate());
        nodeLabelRepository.save(entity);
        return MutationResult.ok(I18n.tr("java.svc.traductionModifieeAvecSucces"));
    }

    @Transactional
    public MutationResult deleteTranslation(DeleteFacetTranslationCommand command) {
        if (StringUtils.isBlank(command.lang())) {
            return MutationResult.validationError(I18n.tr("java.ui.langueEstObligatoire"));
        }
        nodeLabelRepository.deleteAllByIdThesaurusAndIdFacetAndLang(
                command.thesaurusId(), command.facetId(), command.lang());
        return MutationResult.ok(I18n.tr("java.svc.traductionSupprimeeAvecSucces"));
    }

    @Transactional
    public MutationResult createFacet(CreateFacetCommand command) {
        if (StringUtils.isAnyBlank(command.label(), command.parentConceptId())) {
            return MutationResult.validationError(I18n.tr("java.svc.libelleConceptParentSontObligatoires"));
        }
        String lexicalValue = fr.cnrs.opentheso.utils.StringUtils.convertString(command.label());
        if (StringUtils.isBlank(lexicalValue)) {
            return MutationResult.validationError(I18n.tr("java.svc.libelleConceptParentSontObligatoires"));
        }
        if (nodeLabelRepository.existsByIdThesaurusAndLexicalValueAndLang(
                command.thesaurusId(), lexicalValue, command.lang())) {
            return MutationResult.duplicate(I18n.tr("java.svc.nomFacetteExisteDeja", lexicalValue));
        }
        String facetId = generateFacetId();
        nodeLabelRepository.save(NodeLabel.builder()
                .idFacet(facetId)
                .idThesaurus(command.thesaurusId())
                .lang(command.lang())
                .lexicalValue(lexicalValue)
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
        thesaurusArrayRepository.save(ThesaurusArray.builder()
                .idThesaurus(command.thesaurusId())
                .idConceptParent(command.parentConceptId())
                .idFacet(facetId)
                .build());
        return MutationResult.ok(I18n.tr("java.ui.facetteBienEteCreee"), facetId);
    }

    private String generateFacetId() {
        Long nextId = thesaurusArrayRepository.getNextFacetSequenceId();
        if (nextId == null) {
            throw new IllegalStateException(I18n.tr("java.svc.impossibleGenererNouvelIdFacette"));
        }
        String facetId = "F" + nextId;
        while (conceptFacetRepository.findByIdFacet(facetId).isPresent()) {
            nextId = thesaurusArrayRepository.getNextFacetSequenceId();
            facetId = "F" + nextId;
        }
        return facetId;
    }
}
