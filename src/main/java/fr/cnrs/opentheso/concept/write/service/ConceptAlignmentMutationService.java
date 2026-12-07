package fr.cnrs.opentheso.concept.write.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.history.ConceptChangeLog;
import fr.cnrs.opentheso.entites.Alignement;
import fr.cnrs.opentheso.models.NodeAlignmentProjection;
import fr.cnrs.opentheso.repositories.AlignementRepository;
import fr.cnrs.opentheso.repositories.AlignementTypeRepository;
import fr.cnrs.opentheso.repositories.GpsRepository;
import fr.cnrs.opentheso.repositories.ImagesRepository;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.concept.alignment.support.AlignmentUrlProbe;
import fr.cnrs.opentheso.concept.write.model.ConceptWriteAlignmentType;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddManualAlignmentCommand;
import fr.cnrs.opentheso.concept.write.model.command.DeleteAlignmentCommand;
import fr.cnrs.opentheso.concept.write.model.command.UpdateAlignmentCommand;
import fr.cnrs.opentheso.concept.write.persistence.ConceptWritePostMutationRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import fr.cnrs.opentheso.shared.time.Dates;

import java.util.List;

/**
 * Gestion (lecture des types + CRUD manuel) des alignements SKOS d'un concept, indépendante
 * du bean/service legacy : ne s'appuie que sur les repositories JPA {@link AlignementRepository}
 * et {@link AlignementTypeRepository}.
 */
@Service
@RequiredArgsConstructor
public class ConceptAlignmentMutationService {

    private static final String URI_ALREADY_ALIGNED = "Cette URI est déjà alignée sur ce concept !";

    private final AlignementRepository alignementRepository;
    private final AlignementTypeRepository alignementTypeRepository;
    private final ConceptWritePostMutationRepository conceptWritePostMutationRepository;
    private final NoteRepository noteRepository;
    private final ImagesRepository imagesRepository;
    private final GpsRepository gpsRepository;
    private final ConceptChangeLog changeLog;

    @Transactional(readOnly = true)
    public List<ConceptWriteAlignmentType> listAlignmentTypes() {
        return alignementTypeRepository.findAll().stream()
                .map(type -> new ConceptWriteAlignmentType(type.getId(), type.getLabel(), type.getLabelSkos()))
                .sorted((a, b) -> Strings.CI.compare(a.getLabel(), b.getLabel()))
                .toList();
    }

    @Transactional
    public MutationResult addManualAlignment(AddManualAlignmentCommand command) {
        String uri = StringUtils.trimToEmpty(command.uri());
        if (StringUtils.isBlank(uri)) {
            return MutationResult.validationError(I18n.tr("java.svc.veuillezSaisirValeur2"));
        }
        if (!AlignmentUrlProbe.isValidFormat(uri)) {
            return MutationResult.validationError(I18n.tr("java.ui.urlNEstPasValide"));
        }
        if (command.typeId() <= 0) {
            return MutationResult.validationError(I18n.tr("java.ui.typeAlignementEstObligatoire"));
        }
        var alignementType = alignementTypeRepository.findById(command.typeId());
        if (alignementType.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.typeAlignementEstIntrouvable"));
        }
        uri = fr.cnrs.opentheso.utils.StringUtils.convertString(uri);
        String source = fr.cnrs.opentheso.utils.StringUtils.convertString(
                StringUtils.trimToEmpty(command.source()));

        if (alignementRepository.existsByConceptThesaurusTypeAndUri(
                command.thesaurusId(), command.conceptId(), command.typeId(), uri)) {
            return MutationResult.duplicate(I18n.tr("java.svc.cetAlignementExisteDejaPourCe"));
        }
        if (alignementRepository.existsByInternalIdThesaurusAndInternalIdConceptAndUriTarget(
                command.thesaurusId(), command.conceptId(), uri)) {
            return MutationResult.duplicate(I18n.tr("java.svc.cetteUriEstDejaAligneeAvec"));
        }

        var now = Dates.nowUtilDate();
        try {
            alignementRepository.save(Alignement.builder()
                    .author(command.userId())
                    .conceptTarget("")
                    .thesaurusTarget(source)
                    .uriTarget(uri)
                    .urlAvailable(true)
                    .alignementType(alignementType.get())
                    .internalIdConcept(command.conceptId())
                    .internalIdThesaurus(command.thesaurusId())
                    .created(now)
                    .modified(now)
                    .build());
        } catch (DataIntegrityViolationException e) {
            return MutationResult.duplicate(URI_ALREADY_ALIGNED);
        }
        changeLog.record(ConceptChangeLog.Change.of(command.thesaurusId(), command.conceptId(),
                ConceptChangeLog.ALIGNMENT, uri, null, "ADD", null, uri,
                alignementType.get().getLabelSkos(), command.userId()));
        return finalizeMutation(
                command.thesaurusId(),
                command.conceptId(),
                command.userId(),
                command.contributorName(),
                I18n.tr("java.ui.alignementAjouteAvecSucces")
        );
    }

    @Transactional
    public MutationResult updateAlignment(UpdateAlignmentCommand command) {
        String uri = StringUtils.trimToEmpty(command.uri());
        if (StringUtils.isBlank(uri)) {
            return MutationResult.validationError(I18n.tr("java.svc.veuillezSaisirValeur2"));
        }
        if (!AlignmentUrlProbe.isValidFormat(uri)) {
            return MutationResult.validationError(I18n.tr("java.ui.urlNEstPasValide"));
        }
        if (command.typeId() <= 0) {
            return MutationResult.validationError(I18n.tr("java.ui.typeAlignementEstObligatoire"));
        }
        var alignement = alignementRepository.findByInternalIdThesaurusAndInternalIdConceptAndId(
                command.thesaurusId(), command.conceptId(), command.alignmentId());
        if (alignement.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.alignementIntrouvable"));
        }
        var alignementType = alignementTypeRepository.findById(command.typeId());
        if (alignementType.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.typeAlignementEstIntrouvable"));
        }

        uri = fr.cnrs.opentheso.utils.StringUtils.convertString(uri);
        String source = fr.cnrs.opentheso.utils.StringUtils.convertString(
                StringUtils.trimToEmpty(command.source()));

        var entity = alignement.get();
        String previousUri = StringUtils.defaultString(entity.getUriTarget());
        String previousType = entity.getAlignementType() == null ? null : entity.getAlignementType().getLabelSkos();
        if (!uri.equals(previousUri)
                && alignementRepository.existsByInternalIdThesaurusAndInternalIdConceptAndUriTarget(
                command.thesaurusId(), command.conceptId(), uri)) {
            return MutationResult.duplicate(URI_ALREADY_ALIGNED);
        }

        entity.setUriTarget(uri);
        entity.setThesaurusTarget(source);
        entity.setAlignementType(alignementType.get());
        entity.setUrlAvailable(true);
        entity.setModified(Dates.nowUtilDate());
        try {
            alignementRepository.save(entity);
        } catch (DataIntegrityViolationException e) {
            return MutationResult.duplicate(URI_ALREADY_ALIGNED);
        }
        String newType = alignementType.get().getLabelSkos();
        if (!uri.equals(previousUri) || !StringUtils.equals(previousType, newType)) {
            changeLog.record(ConceptChangeLog.Change.of(command.thesaurusId(), command.conceptId(),
                    ConceptChangeLog.ALIGNMENT, String.valueOf(command.alignmentId()), null, "UPDATE",
                    typed(previousType, previousUri), typed(newType, uri), newType, command.userId()));
        }
        return finalizeMutation(
                command.thesaurusId(),
                command.conceptId(),
                command.userId(),
                command.contributorName(),
                I18n.tr("java.svc.alignementModifieAvecSucces")
        );
    }

    @Transactional
    public MutationResult deleteAlignment(DeleteAlignmentCommand command) {
        var alignement = alignementRepository.findByInternalIdThesaurusAndInternalIdConceptAndId(
                command.thesaurusId(), command.conceptId(), command.alignmentId());
        if (alignement.isEmpty()) {
            return MutationResult.validationError(I18n.tr("java.svc.alignementIntrouvable"));
        }
        Alignement entity = alignement.get();
        String source = StringUtils.trimToEmpty(entity.getThesaurusTarget());
        alignementRepository.delete(entity);
        changeLog.record(ConceptChangeLog.Change.of(command.thesaurusId(), command.conceptId(),
                ConceptChangeLog.ALIGNMENT, entity.getUriTarget(), null, "DELETE", entity.getUriTarget(), null,
                entity.getAlignementType() == null ? null : entity.getAlignementType().getLabelSkos(),
                command.userId()));
        if (StringUtils.isNotBlank(source)
                && !hasOtherAlignmentOfSource(command.thesaurusId(), command.conceptId(), source)) {
            removeRelatedEnrichments(command.thesaurusId(), command.conceptId(), source);
        }

        return finalizeMutation(
                command.thesaurusId(),
                command.conceptId(),
                command.userId(),
                command.contributorName(),
                I18n.tr("java.svc.alignementSupprimeAvecSucces")
        );
    }

    private boolean hasOtherAlignmentOfSource(String thesaurusId, String conceptId, String source) {
        List<NodeAlignmentProjection> remaining =
                alignementRepository.findAllAlignmentsByConceptAndThesaurus(conceptId, thesaurusId);
        for (NodeAlignmentProjection row : remaining) {
            if (row != null && Strings.CI.equals(source, row.getThesaurus_target())) {
                return true;
            }
        }
        return false;
    }

    private void removeRelatedEnrichments(String thesaurusId, String conceptId, String source) {
        noteRepository.deleteByConceptThesaurusAndNoteSource(conceptId, thesaurusId, source);
        imagesRepository.deleteByIdThesaurusAndIdConceptAndImageCopyrightIgnoreCase(
                thesaurusId, conceptId, source);
        if ("GeoNames".equalsIgnoreCase(source)) {
            gpsRepository.deleteByIdConceptAndIdTheso(conceptId, thesaurusId);
        }
    }

    /** « exactMatch · uri » : un changement de type seul reste visible dans le journal. */
    private static String typed(String type, String uri) {
        return StringUtils.isBlank(type) ? uri : type + " · " + uri;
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
