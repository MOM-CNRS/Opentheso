package fr.cnrs.opentheso.sync.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.User;
import fr.cnrs.opentheso.models.candidats.CandidatDto;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.candidat.service.CandidatMutationService;
import fr.cnrs.opentheso.concept.service.ConceptFullReadService;
import fr.cnrs.opentheso.proposition.model.PropositionDraft;
import fr.cnrs.opentheso.proposition.model.PropositionSubmission;
import fr.cnrs.opentheso.proposition.service.PropositionDraftService;
import fr.cnrs.opentheso.proposition.service.PropositionMutationService;
import fr.cnrs.opentheso.sync.model.SyncBatchRequest;
import fr.cnrs.opentheso.sync.model.SyncBatchResponse;
import fr.cnrs.opentheso.sync.model.SyncConceptPayload;
import fr.cnrs.opentheso.sync.model.SyncConceptResult;
import fr.cnrs.opentheso.sync.model.SyncFieldChanges;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ThesaurusSyncReceiveService {

    private final ToolboxPreferencePersistence toolboxPreferencePersistence;
    private final ConceptRepository conceptRepository;
    private final ConceptFullReadService conceptFullReadService;
    private final ThesaurusSyncConceptDiffService conceptDiffService;
    private final PropositionMutationService propositionMutationService;
    private final PropositionDraftService propositionDraftService;
    private final CandidatMutationService candidatMutationService;

    @Transactional
    public SyncBatchResponse receiveBatch(String masterThesaurusId, SyncBatchRequest request, User user) {
        if (!toolboxPreferencePersistence.isMaster(masterThesaurusId)) {
            throw new IllegalStateException(I18n.tr("java.svc.thesaurusCibleNEstPasConfigure"));
        }
        return applyIncoming(
                masterThesaurusId,
                request,
                user,
                "Synchronisation depuis le thésaurus copie");
    }

    /**
     * Applique un lot reçu sur le thésaurus local (copie ou maître).
     * Utilisé par le pull maître → copie, sans exiger {@code is_master}.
     */
    @Transactional
    public SyncBatchResponse applyIncoming(String thesaurusId, SyncBatchRequest request, User user) {
        return applyIncoming(
                thesaurusId,
                request,
                user,
                "Synchronisation depuis le thésaurus maître");
    }

    private SyncBatchResponse applyIncoming(
            String thesaurusId,
            SyncBatchRequest request,
            User user,
            String defaultCommentPrefix
    ) {
        if (request == null || request.concepts() == null || request.concepts().isEmpty()) {
            return SyncBatchResponse.from(List.of());
        }
        String workLang = StringUtils.defaultIfBlank(
                toolboxPreferencePersistence.getWorkLanguage(thesaurusId), "fr");
        String authorName = StringUtils.defaultIfBlank(
                request.authorName(),
                user != null ? user.getUsername() : "sync");
        String authorEmail = StringUtils.defaultIfBlank(
                request.authorEmail(),
                user != null ? user.getMail() : "");
        String comment = StringUtils.defaultIfBlank(
                request.comment(),
                defaultCommentPrefix
                        + (StringUtils.isNotBlank(request.sourceThesaurusId())
                        ? " " + request.sourceThesaurusId()
                        : ""));
        boolean createCandidates = request.shouldCreateCandidates();
        List<SyncConceptResult> results = new ArrayList<>();
        for (SyncConceptPayload concept : request.concepts()) {
            results.add(processOne(new ProcessOneRequest(
                    thesaurusId,
                    workLang,
                    concept,
                    authorName,
                    authorEmail,
                    comment,
                    createCandidates,
                    user
            )));
        }
        return SyncBatchResponse.from(results);
    }

    private SyncConceptResult processOne(ProcessOneRequest request) {
        SyncConceptPayload incoming = request.incoming();
        if (incoming == null || StringUtils.isBlank(incoming.identifier())) {
            return SyncConceptResult.error(null, "Concept sans identifiant");
        }
        try {
            Optional<String> matchedId = resolveMasterConceptId(request.masterThesaurusId(), incoming);
            if (matchedId.isEmpty()) {
                if (!request.createCandidates()) {
                    return SyncConceptResult.skipped(
                            incoming.identifier(),
                            null,
                            I18n.tr("java.svc.creationCandidatDesactivee"));
                }
                return createCandidate(request.masterThesaurusId(), request.workLang(), incoming, request.user());
            }
            return createPropositionIfNeeded(
                    request.masterThesaurusId(),
                    matchedId.get(),
                    request.workLang(),
                    incoming,
                    request.authorName(),
                    request.authorEmail(),
                    request.comment()
            );
        } catch (Exception ex) {
            log.warn("Sync concept {} failed: {}", incoming.identifier(), ex.getMessage());
            return SyncConceptResult.error(incoming.identifier(),
                    StringUtils.defaultIfBlank(ex.getMessage(), I18n.tr("java.ui.erreurSynchronisation")));
        }
    }

    private record ProcessOneRequest(
            String masterThesaurusId,
            String workLang,
            SyncConceptPayload incoming,
            String authorName,
            String authorEmail,
            String comment,
            boolean createCandidates,
            User user
    ) {
    }

    private Optional<String> resolveMasterConceptId(String masterThesaurusId, SyncConceptPayload incoming) {
        if (conceptRepository.existsByIdConceptAndIdThesaurus(incoming.identifier(), masterThesaurusId)) {
            return Optional.of(incoming.identifier());
        }
        if (StringUtils.isNotBlank(incoming.permanentId())) {
            return conceptRepository.findConceptIdByArkIgnoreCase(incoming.permanentId(), masterThesaurusId);
        }
        return Optional.empty();
    }

    private SyncConceptResult createPropositionIfNeeded(
            String masterThesaurusId,
            String conceptId,
            String workLang,
            SyncConceptPayload incoming,
            String authorName,
            String authorEmail,
            String comment
    ) {
        var masterSnapshot = conceptFullReadService
                .loadFullConcept(masterThesaurusId, conceptId, workLang, 0, true)
                .orElse(null);
        if (masterSnapshot == null) {
            return SyncConceptResult.error(incoming.identifier(), I18n.tr("java.svc.conceptMaitreIntrouvableApresMatching"));
        }

        PropositionDraft draft = conceptDiffService.diff(incoming, masterSnapshot, workLang);
        draft.setThesaurusId(masterThesaurusId);
        draft.setConceptId(conceptId);
        if (draft.isEmpty()) {
            return SyncConceptResult.skipped(incoming.identifier(), conceptId, I18n.tr("java.svc.aucunEcartDetecte"));
        }

        String conceptLabel = resolveConceptLabel(incoming, workLang, conceptId);
        Optional<Integer> propositionId = propositionMutationService.submitDraft(new PropositionSubmission(
                masterThesaurusId,
                null,
                conceptId,
                conceptLabel,
                workLang,
                authorName,
                authorEmail,
                comment,
                true,
                true
        ));
        if (propositionId.isEmpty()) {
            return SyncConceptResult.skipped(
                    incoming.identifier(),
                    conceptId,
                    I18n.tr("java.svc.impossibleCreerPropositionDonneesInsuffisantes"));
        }
        propositionDraftService.saveDraftDetails(propositionId.get(), draft);
        return SyncConceptResult.proposition(
                incoming.identifier(),
                conceptId,
                propositionId.get(),
                conceptLabel,
                SyncFieldChanges.fromDraft(draft)
        );
    }

    private SyncConceptResult createCandidate(
            String masterThesaurusId,
            String workLang,
            SyncConceptPayload incoming,
            User user
    ) {
        String prefLabel = resolveConceptLabel(incoming, workLang, null);
        if (StringUtils.isBlank(prefLabel)) {
            return SyncConceptResult.error(incoming.identifier(), I18n.tr("java.svc.impossibleCreerCandidatSansLibellePrefere"));
        }
        String definition = firstNote(incoming.definitions(), workLang);
        CandidatDto candidat = new CandidatDto(prefLabel);
        candidat.setIdConcepte(incoming.identifier());
        boolean created = candidatMutationService.saveNewCandidat(
                candidat,
                masterThesaurusId,
                workLang,
                user != null ? user.getId() : 1,
                user != null ? user.getUsername() : "sync",
                workLang,
                definition
        );
        if (!created) {
            return SyncConceptResult.error(
                    incoming.identifier(),
                    I18n.tr("java.svc.creationCandidatRefuseeLibelleDejaPresent"));
        }
        return SyncConceptResult.candidate(incoming.identifier(), candidat.getIdConcepte(), prefLabel);
    }

    private static String resolveConceptLabel(SyncConceptPayload incoming, String workLang, String fallback) {
        Map<String, String> prefs = incoming.prefLabels();
        if (prefs != null) {
            if (StringUtils.isNotBlank(prefs.get(workLang))) {
                return prefs.get(workLang);
            }
            for (String value : prefs.values()) {
                if (StringUtils.isNotBlank(value)) {
                    return value;
                }
            }
        }
        return fallback;
    }

    private static String firstNote(Map<String, List<String>> notes, String workLang) {
        if (notes == null || notes.isEmpty()) {
            return null;
        }
        if (notes.containsKey(workLang) && notes.get(workLang) != null && !notes.get(workLang).isEmpty()) {
            return notes.get(workLang).get(0);
        }
        for (List<String> values : notes.values()) {
            if (values != null && !values.isEmpty() && StringUtils.isNotBlank(values.get(0))) {
                return values.get(0);
            }
        }
        return null;
    }
}
