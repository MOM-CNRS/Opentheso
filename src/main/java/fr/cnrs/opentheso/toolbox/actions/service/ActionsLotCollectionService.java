package fr.cnrs.opentheso.toolbox.actions.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.toolbox.actions.model.ActionsLotMessages;
import fr.cnrs.opentheso.models.nodes.NodeIdValue;
import fr.cnrs.opentheso.toolbox.actions.model.ActionsLotApplyResult;
import fr.cnrs.opentheso.toolbox.actions.model.ActionsLotCollectionCandidate;
import fr.cnrs.opentheso.toolbox.actions.model.ActionsLotImportValidationResult;
import fr.cnrs.opentheso.toolbox.actions.model.ActionsLotLineError;
import fr.cnrs.opentheso.toolbox.edition.support.CsvDelimiterSupport;
import fr.cnrs.opentheso.toolbox.workshop.io.WorkshopCsvReader;
import fr.cnrs.opentheso.toolbox.workshop.persistence.WorkshopBulkImportPersistence;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ActionsLotCollectionService {

    public static final String TEMPLATE = """
            localId,skos:member
            26678/crtcg26jeN4R9,GR1
            """;

    private final WorkshopBulkImportPersistence persistence;

    public ActionsLotImportValidationResult<ActionsLotCollectionCandidate> validate(
            byte[] content,
            int choiceDelimiter,
            String identifierType,
            String thesaurusId
    ) {
        if (content == null || content.length == 0) {
            return ActionsLotImportValidationResult.failure(ActionsLotMessages.NO_FILE);
        }
        if (StringUtils.isBlank(thesaurusId)) {
            return ActionsLotImportValidationResult.failure(ActionsLotMessages.NO_THESAURUS);
        }
        CollectionParse parsed = readCollectionRows(content, choiceDelimiter);
        if (parsed.failure() != null) {
            return parsed.failure();
        }
        return collectCollectionCandidates(parsed.rows(), identifierType, thesaurusId);
    }

    @Transactional
    public ActionsLotApplyResult applyImport(
            List<ActionsLotCollectionCandidate> candidates,
            String thesaurusId
    ) {
        if (StringUtils.isBlank(thesaurusId)) {
            return ActionsLotApplyResult.failure(ActionsLotMessages.NO_THESAURUS);
        }
        if (candidates == null || candidates.isEmpty()) {
            return ActionsLotApplyResult.failure(ActionsLotMessages.NO_VALID_LINE);
        }

        int applied = 0;
        int rejected = 0;
        for (ActionsLotCollectionCandidate candidate : candidates) {
            if (candidate == null || StringUtils.isBlank(candidate.groupId())) {
                rejected++;
                continue;
            }
            try {
                if (persistence.addConceptGroupConcept(candidate.groupId(), candidate.conceptId(), thesaurusId)) {
                    applied++;
                } else {
                    rejected++;
                }
            } catch (Exception ex) {
                rejected++;
            }
        }

        return new ActionsLotApplyResult(
                true,
                I18n.tr("java.svc.importTermineRattachementSAppliqueS", applied),
                candidates.size(),
                applied,
                rejected
        );
    }

    public byte[] templateBytes() {
        return TEMPLATE.getBytes(StandardCharsets.UTF_8);
    }

    private CollectionParse readCollectionRows(byte[] content, int choiceDelimiter) {
        char delimiter = CsvDelimiterSupport.resolveDelimiter(choiceDelimiter);
        WorkshopCsvReader reader = new WorkshopCsvReader(delimiter);
        try {
            try (Reader bodyReader = new InputStreamReader(new ByteArrayInputStream(content), StandardCharsets.UTF_8)) {
                if (!reader.readFileCollection(bodyReader)) {
                    return CollectionParse.fail(
                            I18n.tr("java.svc.lectureCsvImpossibleVerifiezSeparateurTetes2")
                    );
                }
            }
            List<NodeIdValue> rows = reader.getNodeIdValues();
            if (rows == null || rows.isEmpty()) {
                return CollectionParse.fail(
                        I18n.tr("java.svc.aucuneLigneLueVerifiezSeparateurTetes4")
                );
            }
            return CollectionParse.ok(rows);
        } catch (Exception ex) {
            return CollectionParse.fail(I18n.tr("java.svc.erreurLecture", ex.getMessage()));
        }
    }

    private ActionsLotImportValidationResult<ActionsLotCollectionCandidate> collectCollectionCandidates(
            List<NodeIdValue> rows,
            String identifierType,
            String thesaurusId
    ) {
        List<ActionsLotLineError> errors = new ArrayList<>();
        List<ActionsLotCollectionCandidate> valid = new ArrayList<>();
        int line = 1;
        Set<String> localIds = new HashSet<>();
        Set<String> groupIds = new HashSet<>();
        for (NodeIdValue row : rows) {
            if (row == null) {
                continue;
            }
            if (StringUtils.isNotBlank(row.getId())) {
                localIds.add(row.getId().trim());
            }
            if (StringUtils.isNotBlank(row.getValue())) {
                groupIds.add(row.getValue().trim());
            }
        }
        Map<String, String> resolved = persistence.resolveConceptIds(localIds, identifierType, thesaurusId);
        Set<String> existingGroups = persistence.findExistingGroupIdSet(groupIds, thesaurusId);
        for (NodeIdValue row : rows) {
            line++;
            collectCollectionRow(row, line, resolved, existingGroups, errors, valid);
        }
        return new ActionsLotImportValidationResult<>(
                true, null, rows.size(), valid.size(), errors.size(), 0, errors, valid
        );
    }

    private static void collectCollectionRow(
            NodeIdValue row,
            int line,
            Map<String, String> resolved,
            Set<String> existingGroups,
            List<ActionsLotLineError> errors,
            List<ActionsLotCollectionCandidate> valid
    ) {
        if (row == null) {
            return;
        }
        String localId = StringUtils.trimToEmpty(row.getId());
        if (StringUtils.isBlank(localId)) {
            errors.add(new ActionsLotLineError(line, "— (vide)", "localId", "Identifiant obligatoire manquant"));
            return;
        }
        String conceptId = resolved.get(localId);
        if (StringUtils.isBlank(conceptId)) {
            errors.add(new ActionsLotLineError(
                    line, localId, "localId", I18n.tr("java.svc.identifiantIntrouvableDansThesaurus")
            ));
            return;
        }
        String groupId = StringUtils.trimToEmpty(row.getValue());
        if (StringUtils.isBlank(groupId)) {
            errors.add(new ActionsLotLineError(line, localId, "skos:member", "Collection obligatoire manquante"));
            return;
        }
        if (!existingGroups.contains(groupId)) {
            errors.add(new ActionsLotLineError(
                    line, localId, "skos:member", I18n.tr("java.svc.collectionIntrouvableDansThesaurus")
            ));
            return;
        }
        valid.add(new ActionsLotCollectionCandidate(line, localId, conceptId, groupId));
    }

    private record CollectionParse(List<NodeIdValue> rows, ActionsLotImportValidationResult<ActionsLotCollectionCandidate> failure) {
        private static CollectionParse ok(List<NodeIdValue> rows) {
            return new CollectionParse(rows, null);
        }

        private static CollectionParse fail(String message) {
            return new CollectionParse(List.of(), ActionsLotImportValidationResult.failure(message));
        }
    }
}
