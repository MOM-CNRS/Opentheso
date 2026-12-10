package fr.cnrs.opentheso.candidat.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.history.ConceptChangeLog;
import fr.cnrs.opentheso.entites.CandidatMessages;
import fr.cnrs.opentheso.entites.CandidatStatus;
import fr.cnrs.opentheso.entites.ConceptGroupConcept;
import fr.cnrs.opentheso.entites.HierarchicalRelationship;
import fr.cnrs.opentheso.entites.ImageExterne;
import fr.cnrs.opentheso.entites.NonPreferredTerm;
import fr.cnrs.opentheso.entites.Note;
import fr.cnrs.opentheso.entites.NoteType;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.entites.PreferredTerm;
import fr.cnrs.opentheso.entites.User;
import fr.cnrs.opentheso.models.alignment.AlignementElement;
import fr.cnrs.opentheso.models.alignment.NodeAlignment;
import fr.cnrs.opentheso.models.candidats.CandidatDto;
import fr.cnrs.opentheso.models.candidats.MessageDto;
import fr.cnrs.opentheso.models.candidats.NodeCandidateOld;
import fr.cnrs.opentheso.models.candidats.NodeProposition;
import fr.cnrs.opentheso.models.candidats.NodeTraductionCandidat;
import fr.cnrs.opentheso.models.candidats.TraductionDto;
import fr.cnrs.opentheso.models.candidats.enumeration.VoteType;
import fr.cnrs.opentheso.models.concept.Concept;
import fr.cnrs.opentheso.models.nodes.NodeIdValue;
import fr.cnrs.opentheso.models.nodes.NodeImage;
import fr.cnrs.opentheso.models.notes.NodeNote;
import fr.cnrs.opentheso.models.terms.Term;
import fr.cnrs.opentheso.models.thesaurus.NodeLangTheso;
import fr.cnrs.opentheso.models.users.NodeUser;
import fr.cnrs.opentheso.repositories.AlignementRepository;
import fr.cnrs.opentheso.repositories.AlignementTypeRepository;
import fr.cnrs.opentheso.repositories.CandidatMessageRepository;
import fr.cnrs.opentheso.repositories.CandidatStatusRepository;
import fr.cnrs.opentheso.repositories.CandidatVoteRepository;
import fr.cnrs.opentheso.repositories.ConceptCandidatRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptTermCandidatRepository;
import fr.cnrs.opentheso.repositories.HierarchicalRelationshipRepository;
import fr.cnrs.opentheso.repositories.ImagesRepository;
import fr.cnrs.opentheso.repositories.NonPreferredTermRepository;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.repositories.NoteTypeRepository;
import fr.cnrs.opentheso.repositories.PreferredTermRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.PropositionRepository;
import fr.cnrs.opentheso.repositories.SearchRepository;
import fr.cnrs.opentheso.repositories.StatusRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.repositories.UserRepository;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.utils.ToolsHelper;
import fr.cnrs.opentheso.candidat.model.CandidateProcessOutcome;
import fr.cnrs.opentheso.concept.write.persistence.ConceptDeletionWriteRepository;
import fr.cnrs.opentheso.shared.mail.SystemMailSender;
import fr.cnrs.opentheso.shared.time.Dates;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusPersistence;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class CandidatMutationPersistence {

    private static final String STATUS_CANDIDAT = "candidat";
    private static final String ERROR_PREFIX = "Erreur : ";

    private final ConceptDeletionWriteRepository conceptDeletionWriteRepository;
    private final ToolboxThesaurusPersistence toolboxThesaurusPersistence;
    private final ConceptRepository conceptRepository;
    private final PreferencesRepository preferencesRepository;
    private final CandidatStatusRepository candidatStatusRepository;
    private final StatusRepository statusRepository;
    private final CandidatVoteRepository candidatVoteRepository;
    private final TermRepository termRepository;
    private final PreferredTermRepository preferredTermRepository;
    private final NonPreferredTermRepository nonPreferredTermRepository;
    private final NoteRepository noteRepository;
    private final ConceptChangeLog changeLog;
    private final AlignementRepository alignementRepository;
    private final AlignementTypeRepository alignementTypeRepository;
    private final ConceptGroupConceptRepository conceptGroupConceptRepository;
    private final ConceptGroupLabelRepository conceptGroupLabelRepository;
    private final HierarchicalRelationshipRepository hierarchicalRelationshipRepository;
    private final SearchRepository searchRepository;
    private final UserRepository userRepository;
    private final CandidatMessageRepository candidatMessageRepository;
    private final ConceptCandidatRepository conceptCandidatRepository;
    private final ConceptTermCandidatRepository conceptTermCandidatRepository;
    private final PropositionRepository propositionRepository;
    private final CandidatReadPersistence candidatReadPersistence;
    private final NoteTypeRepository noteTypeRepository;
    private final ImagesRepository imagesRepository;
    private final SystemMailSender systemMailSender;
    private final CandidatVotePersistence candidatVotePersistence;
    private final CandidatLifecyclePersistence candidatLifecyclePersistence;

    @Transactional
    public boolean deleteConcept(String conceptId, String thesaurusId) {
        try {
            // Nettoyage des tables candidat avant le concept (comme le legacy via ConceptService + données CA).
            deleteCandidateMetadata(conceptId, thesaurusId);
            conceptDeletionWriteRepository.deleteConcept(thesaurusId, conceptId);
            return true;
        } catch (Exception ex) {
            log.error("Erreur pendant la suppression du candidat {}", conceptId, ex);
            return false;
        }
    }

    private void deleteCandidateMetadata(String conceptId, String thesaurusId) {
        candidatVoteRepository.deleteAllByIdThesaurusAndIdConcept(thesaurusId, conceptId);
        candidatMessageRepository.deleteAllByIdThesaurusAndIdConcept(thesaurusId, conceptId);
        candidatStatusRepository.deleteByIdConceptAndIdThesaurus(conceptId, thesaurusId);
    }

    public List<NodeLangTheso> loadUsedLanguages(String thesaurusId, String lang) {
        return toolboxThesaurusPersistence.loadUsedLanguages(thesaurusId, lang);
    }

    public boolean deleteAlignment(int alignmentId, String thesaurusId) {
        try {
            return alignementRepository.deleteByIdAndThesaurus(alignmentId, thesaurusId) > 0;
        } catch (Exception e) {
            log.error("Erreur lors de la suppression de l'alignement {}", alignmentId, e);
            return false;
        }
    }

    public List<NodeAlignment> loadAlignments(String conceptId, String thesaurusId) {
        return candidatReadPersistence.loadAlignments(conceptId, thesaurusId);
    }

    public void updateAlignment(AlignementElement element) {
        var alignement = alignementRepository.findById(element.getIdAlignment());
        if (alignement.isEmpty()) {
            return;
        }
        var alignementType = alignementTypeRepository.findById(element.getAlignement_id_type());
        if (alignementType.isEmpty()) {
            return;
        }
        var entity = alignement.get();
        entity.setConceptTarget(fr.cnrs.opentheso.utils.StringUtils.convertString(element.getConceptTarget()));
        entity.setThesaurusTarget(element.getThesaurus_target());
        entity.setUriTarget(fr.cnrs.opentheso.utils.StringUtils.convertString(element.getTargetUri()));
        entity.setAlignementType(alignementType.get());
        entity.setModified(Dates.nowUtilDate());
        alignementRepository.save(entity);
    }

    public boolean preferredLabelExists(String thesaurusId, String preferredLabel) {
        if (StringUtils.isBlank(thesaurusId) || StringUtils.isBlank(preferredLabel)) {
            return false;
        }
        return termRepository.existsPreferredLabel(preferredLabel.trim(), thesaurusId);
    }

    @Transactional
    public boolean saveNewCandidat(
            CandidatDto candidat,
            String thesaurusId,
            String lang,
            int userId,
            String username,
            String thesaurusLang,
            String definition
    ) {
        if (termRepository.existsPrefLabel(candidat.getNomPref().trim(), lang, thesaurusId)) {
            MessageUtils.showWarnMessage(I18n.tr("java.svc.ceLibellePrefereExisteDeja"));
            return false;
        }
        if (nonPreferredTermRepository.isAltLabelExist(candidat.getNomPref().trim(), thesaurusId, lang)) {
            MessageUtils.showWarnMessage(I18n.tr("java.svc.ceLibelleExisteDejaCommeSynonyme"));
            return false;
        }

        var idNewConcept = createCandidateConcept(Concept.builder()
                .idConcept(candidat.getIdConcepte())
                .idThesaurus(thesaurusId)
                .topConcept(false)
                .lang(lang)
                .idUser(userId)
                .userName(username)
                .status("CA")
                .creator(userId)
                .build());
        if (idNewConcept == null) {
            MessageUtils.showErrorMessage(I18n.tr("java.svc.erreurPendantCreationCandidat"));
            return false;
        }
        candidat.setIdConcepte(idNewConcept);

        var termId = addTerm(Term.builder()
                .lang(lang)
                .idThesaurus(thesaurusId)
                .contributor(userId)
                .lexicalValue(candidat.getNomPref().trim())
                .source(STATUS_CANDIDAT)
                .status("D")
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build(), idNewConcept, userId);
        candidat.setIdTerm(termId);
        addNote(idNewConcept, thesaurusLang, thesaurusId, definition, "definition", "", userId);
        return true;
    }

    public void updateCandidateDetails(CandidatDto candidat) {
        conceptGroupConceptRepository.deleteAllByIdThesaurusAndIdConcept(
                candidat.getIdThesaurus(), candidat.getIdConcepte());
        for (NodeIdValue collection : candidat.getCollections()) {
            addCollection(collection.getId(), candidat.getIdThesaurus(), candidat.getIdConcepte());
        }
        deleteAllRelations(candidat.getIdConcepte(), candidat.getIdThesaurus());
        boolean placedUnderParent = false;
        if (!CollectionUtils.isEmpty(candidat.getTermesGenerique())) {
            for (NodeIdValue nodeBT : candidat.getTermesGenerique()) {
                if (nodeBT == null || StringUtils.isBlank(nodeBT.getId()) || !conceptExists(nodeBT.getId(), candidat.getIdThesaurus())) {
                    continue;
                }
                addBroaderRelation(candidat.getIdConcepte(), candidat.getIdThesaurus(), nodeBT.getId());
                placedUnderParent = true;
            }
        }
        conceptRepository.setTopConceptTag(!placedUnderParent, candidat.getIdConcepte(), candidat.getIdThesaurus());
        if (!CollectionUtils.isEmpty(candidat.getTermesAssocies())) {
            candidat.getTermesAssocies().forEach(nodeRT -> {
                if (nodeRT != null && StringUtils.isNotBlank(nodeRT.getId())
                        && conceptExists(nodeRT.getId(), candidat.getIdThesaurus())) {
                    addHierarchicalRelation(candidat.getIdConcepte(), candidat.getIdThesaurus(), "RT", nodeRT.getId());
                }
            });
        }
        nonPreferredTermRepository.deleteByIdThesaurusAndIdTermAndLang(
                candidat.getIdThesaurus(), candidat.getIdTerm(), candidat.getLang());
        if (!candidat.getEmployePourList().isEmpty()) {
            candidat.getEmployePourList().forEach(employe ->
                    addSynonym(employe, candidat.getIdThesaurus(), candidat.getLang(), candidat.getIdTerm()));
        }
    }

    public void updateCandidateLabel(String label, String thesaurusId, String lang, String termId) {
        persistTermLabel(label, thesaurusId, lang, termId);
    }

    public boolean updateCandidateStatus(String thesaurusId, String conceptId, int status) {
        return candidatLifecyclePersistence.updateCandidateStatus(thesaurusId, conceptId, status);
    }

    @Transactional
    public String migrateOldCandidates(String thesaurusId, int userId) {
        StringBuilder messages = new StringBuilder();
        var nodeCandidateOlds = loadOldModuleCandidates(thesaurusId);
        if (nodeCandidateOlds.isEmpty()) {
            return I18n.tr("java.svc.pasAnciensCandidatsRecuperer");
        }
        for (NodeCandidateOld nodeCandidateOld : nodeCandidateOlds) {
            nodeCandidateOld.setNodeTraductions(loadOldModuleTranslations(nodeCandidateOld.getIdCandidate(), thesaurusId));
            var propositions = propositionRepository.findAllByIdConceptAndIdThesaurusOrderByCreated(
                    nodeCandidateOld.getIdCandidate(), thesaurusId);
            if (CollectionUtils.isNotEmpty(propositions)) {
                nodeCandidateOld.setNodePropositions(propositions.stream()
                        .map(element -> NodeProposition.builder()
                                .note(element.getNote())
                                .idUser(element.getIdUser())
                                .build())
                        .toList());
            }
        }

        for (NodeCandidateOld nodeCandidateOld : nodeCandidateOlds) {
            migrateOldCandidate(nodeCandidateOld, thesaurusId, userId, messages);
        }
        return I18n.tr("java.svc.importReussi", messages);
    }

    private void migrateOldCandidate(
            NodeCandidateOld nodeCandidateOld,
            String thesaurusId,
            int userId,
            StringBuilder messages
    ) {
        if (oldCandidateLabelExists(nodeCandidateOld, thesaurusId, messages)) {
            return;
        }
        Concept concept = new Concept();
        concept.setIdConcept(null);
        concept.setIdThesaurus(thesaurusId);
        concept.setTopConcept(false);
        concept.setIdUser(userId);
        concept.setStatus("CA");
        String idNewConcept = createCandidateConcept(concept);
        if (idNewConcept == null) {
            messages.append(ERROR_PREFIX).append(nodeCandidateOld.getIdCandidate());
            return;
        }
        addOldCandidateTerms(nodeCandidateOld, thesaurusId, userId, idNewConcept);
        addOldCandidateMessages(nodeCandidateOld, thesaurusId, idNewConcept);
    }

    private boolean oldCandidateLabelExists(
            NodeCandidateOld nodeCandidateOld,
            String thesaurusId,
            StringBuilder messages
    ) {
        for (NodeTraductionCandidat nodeTraduction : nodeCandidateOld.getNodeTraductions()) {
            if (termRepository.existsPrefLabel(nodeTraduction.getTitle().trim(), nodeTraduction.getIdLang(), thesaurusId)) {
                messages.append("Candidat existe : ").append(nodeTraduction.getTitle());
                return true;
            }
        }
        return false;
    }

    private void addOldCandidateTerms(
            NodeCandidateOld nodeCandidateOld,
            String thesaurusId,
            int userId,
            String idNewConcept
    ) {
        boolean first = true;
        String idNewTerm = null;
        for (NodeTraductionCandidat nodeTraduction : nodeCandidateOld.getNodeTraductions()) {
            if (first) {
                Term terme = new Term();
                terme.setIdThesaurus(thesaurusId);
                terme.setLang(nodeTraduction.getIdLang());
                terme.setContributor(userId);
                terme.setLexicalValue(nodeTraduction.getTitle().trim());
                terme.setSource(STATUS_CANDIDAT);
                terme.setStatus("D");
                idNewTerm = addTerm(terme, idNewConcept, userId);
                first = false;
            } else {
                addTermTranslation(Term.builder()
                        .idTerm(idNewTerm)
                        .idThesaurus(thesaurusId)
                        .lang(nodeTraduction.getIdLang())
                        .lexicalValue(nodeTraduction.getTitle())
                        .source(STATUS_CANDIDAT)
                        .status("D")
                        .build(), userId);
            }
        }
    }

    private void addOldCandidateMessages(NodeCandidateOld nodeCandidateOld, String thesaurusId, String idNewConcept) {
        for (NodeProposition nodeProposition : nodeCandidateOld.getNodePropositions()) {
            candidatMessageRepository.save(CandidatMessages.builder()
                    .value(nodeProposition.getNote())
                    .idUser(nodeProposition.getIdUser())
                    .idThesaurus(thesaurusId)
                    .idConcept(idNewConcept)
                    .date(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(Dates.nowUtilDate()))
                    .build());
        }
    }

    public boolean hasVote(String thesaurusId, String conceptId, int userId, String noteId, VoteType type) {
        return candidatVotePersistence.hasVote(thesaurusId, conceptId, userId, noteId, type);
    }

    public void removeVote(String thesaurusId, String conceptId, int userId, String noteId, VoteType type) {
        candidatVotePersistence.removeVote(thesaurusId, conceptId, userId, noteId, type);
    }

    public void addVote(String thesaurusId, String conceptId, int userId, String noteId, VoteType type) {
        candidatVotePersistence.addVote(thesaurusId, conceptId, userId, noteId, type);
    }

    public List<NodeIdValue> searchCollections(String thesaurusId, String lang, String query) {
        return conceptGroupLabelRepository.searchGroups(thesaurusId, lang, query).stream()
                .map(element -> NodeIdValue.builder()
                        .id((String) element[0])
                        .value((String) element[1])
                        .build())
                .toList();
    }

    public void addCollection(String groupId, String thesaurusId, String conceptId) {
        conceptGroupConceptRepository.save(ConceptGroupConcept.builder()
                .idGroup(groupId)
                .idConcept(conceptId)
                .idThesaurus(thesaurusId)
                .build());
    }

    public void removeCollection(String groupId, String conceptId, String thesaurusId) {
        conceptGroupConceptRepository.deleteByIdGroupAndIdConceptAndIdThesaurus(groupId, conceptId, thesaurusId);
    }

    public List<NodeIdValue> searchRelationTerms(String query, String lang, String thesaurusId) {
        var processedValue = fr.cnrs.opentheso.utils.StringUtils.unaccentLowerString(
                fr.cnrs.opentheso.utils.StringUtils.convertString(query));
        List<NodeIdValue> results = new ArrayList<>();
        for (Object[] row : searchRepository.searchPreferredLabels(processedValue, lang, thesaurusId)) {
            results.add(NodeIdValue.builder().id((String) row[0]).value((String) row[1]).build());
        }
        for (Object[] row : searchRepository.searchAltLabels(processedValue, lang, thesaurusId)) {
            if (results.stream().noneMatch(element -> ((String) row[1]).equalsIgnoreCase(element.getValue()))) {
                results.add(NodeIdValue.builder().id((String) row[0]).value((String) row[1]).build());
            }
        }
        return results;
    }

    public String resolveUserName(int userId) {
        return userRepository.findById(userId).map(User::getUsername).orElse("");
    }

    public boolean termExists(String termId, String thesaurusId, String lang) {
        return termRepository.findByIdTermAndIdThesaurusAndLang(termId, thesaurusId, lang).isPresent();
    }

    public void updateTermLabel(String label, String thesaurusId, String lang, String termId) {
        persistTermLabel(label, thesaurusId, lang, termId);
    }

    public void addTerm(Term term) {
        term.setLexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(term.getLexicalValue()));
        termRepository.save(fr.cnrs.opentheso.entites.Term.builder()
                .idTerm(term.getIdTerm())
                .lexicalValue(term.getLexicalValue())
                .lang(term.getLang())
                .idThesaurus(term.getIdThesaurus())
                .status(term.getStatus())
                .contributor(term.getContributor())
                .creator(term.getCreator())
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
    }

    public void addSynonym(String synonym, String thesaurusId, String lang, String termId) {
        nonPreferredTermRepository.save(NonPreferredTerm.builder()
                .lexicalValue(synonym)
                .lang(lang)
                .idThesaurus(thesaurusId)
                .hiden(false)
                .idTerm(termId)
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
    }

    public void deleteSynonym(String termId, String thesaurusId, String lang, String lexicalValue) {
        nonPreferredTermRepository.deleteByIdThesaurusAndIdTermAndLangAndLexicalValue(
                thesaurusId, termId, lang, lexicalValue);
    }

    public List<NodeNote> loadCandidateNotes(String conceptId, String thesaurusId) {
        return noteRepository.findAllByIdentifierAndIdThesaurus(conceptId, thesaurusId).stream()
                .map(note -> NodeNote.builder()
                        .idNote(note.getId())
                        .noteTypeCode(note.getNoteTypeCode())
                        .idConcept(note.getIdConcept())
                        .lang(note.getLang())
                        .lexicalValue(note.getLexicalValue())
                        .idUser(note.getIdUser())
                        .build())
                .toList();
    }

    private boolean conceptExists(String conceptId, String thesaurusId) {
        return conceptRepository.findByIdConceptAndIdThesaurus(conceptId, thesaurusId).isPresent();
    }

    public void addBroaderRelation(String conceptId, String thesaurusId, String targetConceptId) {
        addHierarchicalRelation(conceptId, thesaurusId, "BT", targetConceptId);
        addHierarchicalRelation(targetConceptId, thesaurusId, "NT", conceptId);
    }

    public List<NodeIdValue> loadBroaderRelations(String conceptId, String thesaurusId, String lang) {
        return loadRelations(conceptId, thesaurusId, lang, "BT");
    }

    public void deleteBroaderRelation(String conceptId, String thesaurusId, String targetConceptId) {
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept1AndIdConcept2AndRole(
                thesaurusId, conceptId, targetConceptId, "BT");
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept1AndIdConcept2AndRole(
                thesaurusId, targetConceptId, conceptId, "NT");
    }

    public void addRelatedTerm(String conceptId, String thesaurusId, String targetConceptId) {
        addHierarchicalRelation(conceptId, thesaurusId, "RT", targetConceptId);
    }

    public List<NodeIdValue> loadRelatedTerms(String conceptId, String thesaurusId, String lang) {
        return loadRelations(conceptId, thesaurusId, lang, "RT");
    }

    public void deleteRelatedTerm(String conceptId, String thesaurusId, String targetConceptId) {
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept1AndIdConcept2AndRole(
                thesaurusId, conceptId, targetConceptId, "RT");
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept1AndIdConcept2AndRole(
                thesaurusId, targetConceptId, conceptId, "RT");
    }

    public CandidateProcessOutcome insertCandidate(CandidatDto candidatDto, String adminMessage, int userId) {
        return candidatLifecyclePersistence.insertCandidate(candidatDto, adminMessage, userId);
    }

    public CandidateProcessOutcome rejectCandidate(CandidatDto candidatDto, String adminMessage, int userId) {
        return candidatLifecyclePersistence.rejectCandidate(candidatDto, adminMessage, userId);
    }

    public List<NoteType> loadNoteTypes() {
        return noteTypeRepository.findAll().stream()
                .sorted(Comparator.comparingInt((NoteType type) -> {
                    if ("definition".equals(type.getCode())) return 0;
                    if ("scopeNote".equals(type.getCode())) return 1;
                    if ("note".equals(type.getCode())) return 2;
                    if ("editorialNote".equals(type.getCode())) return 3;
                    return 4;
                }).thenComparing(NoteType::getCode))
                .toList();
    }

    @Transactional
    public void addOrUpdateCandidateNote(String identifier, String idLang, String idThesaurus, String note,
                                          String noteTypeCode, String noteSource, int idUser) {
        idLang = normalizeIdLang(idLang);
        note = fr.cnrs.opentheso.utils.StringUtils.clearValue(note);
        note = fr.cnrs.opentheso.utils.StringUtils.clearNoteFromP(note);
        note = StringEscapeUtils.unescapeXml(note);

        var existing = noteRepository.findAllByIdentifierAndIdThesaurusAndNoteTypeCodeAndLang(
                identifier, idThesaurus, noteTypeCode, idLang);
        if (!existing.isEmpty()) {
            existing.get(0).setLexicalValue(note);
            existing.get(0).setNoteSource(noteSource);
            noteRepository.save(existing.get(0));
        } else {
            noteRepository.save(Note.builder()
                    .noteTypeCode(noteTypeCode)
                    .idThesaurus(idThesaurus)
                    .lang(idLang)
                    .lexicalValue(note)
                    .identifier(identifier)
                    .noteSource(noteSource)
                    .idUser(idUser)
                    .created(Dates.nowUtilDate())
                    .modified(Dates.nowUtilDate())
                    .build());
        }
        addNoteHistorique(identifier, idLang, idThesaurus, null, note, noteTypeCode, "add", idUser);
    }

    @Transactional
    public boolean updateCandidateNote(UpdateCandidateNoteRequest request) {
        var noteValue = noteRepository.findByIdAndIdThesaurus(request.idNote(), request.idThesaurus());
        if (noteValue.isEmpty()) {
            return false;
        }
        String previous = noteValue.get().getLexicalValue();
        noteValue.get().setLexicalValue(fr.cnrs.opentheso.utils.StringUtils.clearNoteFromP(request.note()));
        noteValue.get().setNoteSource(request.noteSource());
        noteValue.get().setModified(Dates.nowUtilDate());
        noteRepository.save(noteValue.get());
        addNoteHistorique(
                request.idConcept(),
                normalizeIdLang(request.idLang()),
                request.idThesaurus(),
                previous,
                noteValue.get().getLexicalValue(),
                request.noteTypeCode(),
                "update",
                request.idUser()
        );
        return true;
    }

    public record UpdateCandidateNoteRequest(
            int idNote,
            String idConcept,
            String idLang,
            String idThesaurus,
            String note,
            String noteSource,
            String noteTypeCode,
            int idUser
    ) {
    }

    @Transactional
    public void deleteCandidateNote(int idNote, String identifier, String idLang, String idThesaurus,
                                     String noteTypeCode, String oldNote, int idUser) {
        noteRepository.deleteByIdAndIdThesaurus(idNote, idThesaurus);
        addNoteHistorique(identifier, normalizeIdLang(idLang), idThesaurus, oldNote, null, noteTypeCode, "delete", idUser);
        candidatVoteRepository.deleteAllByIdThesaurusAndIdConceptAndIdNote(idThesaurus, identifier, String.valueOf(idNote));
    }

    public boolean isLabelExistIgnoreCase(String label, String thesaurusId, String lang) {
        return termRepository.existsTermIgnoreCase(
                fr.cnrs.opentheso.utils.StringUtils.convertString(label), thesaurusId, lang);
    }

    public void deleteCandidateTranslation(String thesaurusId, String termId, String lang) {
        termRepository.deleteByIdTermAndLangAndIdThesaurus(termId, lang, thesaurusId);
    }

    @Transactional
    public void addCandidateTranslation(Term term, int userId) {
        addTermTranslation(term, userId);
    }

    public List<TraductionDto> loadCandidateTranslations(String conceptId, String thesaurusId, String lang) {
        List<TraductionDto> results = new ArrayList<>();
        for (Object[] row : termRepository.getConceptTranslationsRaw(conceptId, thesaurusId, lang)) {
            results.add(TraductionDto.builder()
                    .langue((String) row[0])
                    .traduction((String) row[1])
                    .codePays((String) row[2])
                    .build());
        }
        return results;
    }

    public List<NodeImage> loadExternalImages(String thesaurusId, String conceptId) {
        return candidatReadPersistence.loadExternalImages(thesaurusId, conceptId);
    }

    public void addExternalImage(String conceptId, String thesaurusId, String imageName, String copyright,
                                  String uri, String creator, int userId) {
        imagesRepository.save(ImageExterne.builder()
                .imageCreator(creator)
                .idUser(userId)
                .idConcept(conceptId)
                .idThesaurus(thesaurusId)
                .imageName(StringUtils.isEmpty(imageName) ? "" : imageName)
                .imageCopyright(copyright)
                .externalUri(uri.trim())
                .build());
    }

    public void deleteExternalImage(String thesaurusId, String conceptId, String uri) {
        if (StringUtils.isEmpty(uri)) {
            imagesRepository.deleteAllByIdThesaurusAndIdConcept(thesaurusId, conceptId);
        } else {
            imagesRepository.deleteByIdThesaurusAndIdConceptAndExternalUri(thesaurusId, conceptId, uri);
        }
    }

    public void sendDiscussionMessage(String conceptId, String thesaurusId, String message, int userId) {
        candidatMessageRepository.save(CandidatMessages.builder()
                .value(message)
                .idConcept(conceptId)
                .idThesaurus(thesaurusId)
                .idUser(userId)
                .date(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(Dates.nowUtilDate()))
                .build());
    }

    public List<NodeUser> loadDiscussionParticipants(String conceptId, String thesaurusId) {
        var messages = candidatMessageRepository.findMessagesByConceptAndThesaurus(conceptId, thesaurusId);
        if (CollectionUtils.isEmpty(messages)) {
            return new ArrayList<>();
        }
        return messages.stream()
                .map(fr.cnrs.opentheso.models.CandidatMessageProjection::getIdUser)
                .distinct()
                .map(idUser -> userRepository.findById(idUser)
                        .map(user -> NodeUser.builder().idUser(idUser).name(user.getUsername()).build())
                        .orElse(NodeUser.builder().idUser(idUser).build()))
                .toList();
    }

    public List<MessageDto> loadDiscussionMessages(String conceptId, String thesaurusId, int currentUserId) {
        var messages = candidatMessageRepository.findMessagesByConceptAndThesaurus(conceptId, thesaurusId);
        if (CollectionUtils.isEmpty(messages)) {
            return List.of();
        }
        return messages.stream()
                .map(message -> MessageDto.builder()
                        .idUser(message.getIdUser())
                        .nom(message.getUsername())
                        .msg(message.getValue())
                        .date(message.getDate())
                        .mine(currentUserId == message.getIdUser())
                        .build())
                .toList();
    }

    /**
     * Données du mail envoyé aux participants quand un message est posté sur un candidat.
     * {@code lang} : langue du mail (celle de l'interface de l'auteur ; repli français).
     */
    public record DiscussionNotification(
            String conceptId,
            String thesaurusId,
            String conceptLabel,
            String thesaurusTitle,
            int authorId,
            String message,
            String candidateUrl,
            String lang
    ) {
    }

    private static final String MAIL_KEY = "mail.candidat.discussion.";

    public void notifyDiscussionParticipants(DiscussionNotification notification) {
        if (notification == null) {
            return;
        }
        String authorName = userRepository.findById(notification.authorId())
                .map(User::getUsername)
                .orElse("");
        String subject = discussionMailSubject(notification);
        String body = discussionMailBody(notification, authorName);
        discussionRecipients(notification.conceptId(), notification.thesaurusId(), notification.authorId())
                .forEach(mail -> sendMailAsync(mail, subject, body));
    }

    /**
     * Adresses des participants à la discussion qui ont activé les alertes mail,
     * sans l'auteur du message (il n'a pas à être prévenu de son propre message).
     */
    List<String> discussionRecipients(String conceptId, String thesaurusId, int authorId) {
        return loadDiscussionParticipants(conceptId, thesaurusId).stream()
                .map(NodeUser::getIdUser)
                .filter(idUser -> idUser != authorId)
                .map(userRepository::findById)
                .flatMap(Optional::stream)
                .filter(user -> Boolean.TRUE.equals(user.getAlertMail()))
                .map(User::getMail)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
    }

    static String discussionMailSubject(DiscussionNotification notification) {
        String label = StringUtils.defaultIfBlank(notification.conceptLabel(), notification.conceptId());
        String prefix = StringUtils.isBlank(notification.thesaurusTitle())
                ? "" : "[" + notification.thesaurusTitle() + "] ";
        return prefix + I18n.trIn(notification.lang(), MAIL_KEY + "subject", label);
    }

    static String discussionMailBody(DiscussionNotification notification, String authorName) {
        String lang = notification.lang();
        String label = escape(StringUtils.defaultIfBlank(notification.conceptLabel(), notification.conceptId()));
        String thesaurus = escape(StringUtils.defaultIfBlank(notification.thesaurusTitle(), notification.thesaurusId()));
        String author = StringUtils.isBlank(authorName)
                ? escape(I18n.trIn(lang, MAIL_KEY + "someone"))
                : "<b>" + escape(authorName) + "</b>";
        String url = escape(StringUtils.defaultString(notification.candidateUrl()));
        boolean rtl = "ar".equalsIgnoreCase(lang);
        StringBuilder html = new StringBuilder()
                .append("<html").append(rtl ? " dir=\"rtl\" lang=\"ar\"" : "").append(">")
                .append("<body style=\"font-family:Arial,Helvetica,sans-serif;font-size:14px;color:#222;line-height:1.5\">")
                .append("<p>").append(escape(I18n.trIn(lang, MAIL_KEY + "hello"))).append("</p>")
                .append("<p>").append(I18n.trIn(lang, MAIL_KEY + "intro",
                        author, "<b>" + label + "</b>", escape(notification.conceptId()), "<b>" + thesaurus + "</b>"))
                .append("</p>");
        if (StringUtils.isNotBlank(notification.message())) {
            html.append("<blockquote style=\"margin:12px 0;padding:10px 14px;")
                    .append(rtl ? "border-right" : "border-left")
                    .append(":3px solid #1f5c3a;background:#f4f6f4;white-space:pre-wrap\">")
                    .append(escape(notification.message().trim()))
                    .append("</blockquote>");
        }
        if (StringUtils.isNotBlank(url)) {
            html.append("<p><a href=\"").append(url)
                    .append("\" style=\"display:inline-block;padding:9px 16px;background:#1f5c3a;color:#fff;text-decoration:none;border-radius:4px\">")
                    .append(escape(I18n.trIn(lang, MAIL_KEY + "button"))).append("</a></p>")
                    .append("<p style=\"font-size:12px;color:#666\">")
                    .append(escape(I18n.trIn(lang, MAIL_KEY + "copyLink"))).append("<br/>")
                    .append("<span dir=\"ltr\">").append(url).append("</span></p>");
        }
        html.append("<p style=\"font-size:12px;color:#666\">")
                .append(escape(I18n.trIn(lang, MAIL_KEY + "footer"))).append("</p>")
                .append("</body></html>");
        return html.toString();
    }

    private static String escape(String value) {
        return StringEscapeUtils.escapeHtml4(StringUtils.defaultString(value));
    }

    public boolean sendMailInvitation(String email) {
        return sendMailAsync(email, "Invitation à une conversation !", "C'est le body du message");
    }

    private boolean sendMailAsync(String recipient, String subject, String body) {
        new Thread(() -> {
            try {
                systemMailSender.sendHtmlMail(recipient, subject, body);
            } catch (Exception ex) {
                log.warn("Envoi de mail échoué vers {}", recipient, ex);
            }
        }).start();
        return true;
    }

    private void addNoteHistorique(String idConcept, String idLang, String idThesaurus, String oldNote, String newNote,
                                    String noteTypeCode, String action, int idUser) {
        changeLog.record(ConceptChangeLog.Change.of(idThesaurus, idConcept, ConceptChangeLog.NOTE, noteTypeCode, idLang,
                action, oldNote, newNote, noteTypeCode, idUser));
    }

    private String normalizeIdLang(String idLang) {
        return switch (idLang) {
            case "en-GB", "en-US" -> "en";
            case "pt-BR", "pt-PT" -> "pt";
            default -> idLang;
        };
    }

    public void generateLocalArkForConcepts(String thesaurusId, List<String> conceptIds, Preferences preferences) {
        if (preferences == null || preferences.getSizeIdArkLocal() == null || preferences.getSizeIdArkLocal() <= 0) {
            log.warn("ARK local ignoré pour {} : taille d'identifiant absente", thesaurusId);
            return;
        }
        for (String conceptId : conceptIds) {
            var concept = conceptRepository.findByIdConceptAndIdThesaurus(conceptId, thesaurusId).orElse(null);
            if (concept == null || StringUtils.isNotEmpty(concept.getIdArk())) {
                continue;
            }
            var idArk = ToolsHelper.getNewId(preferences.getSizeIdArkLocal(), preferences.isUppercaseForArk(), true);
            idArk = preferences.getNaanArkLocal() + "/" + preferences.getPrefixArkLocal() + idArk;
            conceptRepository.setIdArk(idArk, Dates.nowUtilDate(), conceptId, thesaurusId);
        }
    }

    private String createCandidateConcept(Concept concept) {
        concept.setNotation(concept.getNotation() == null ? "" : concept.getNotation());
        concept.setIdArk(concept.getIdArk() == null ? "" : concept.getIdArk());
        var preference = preferencesRepository.findByIdThesaurus(concept.getIdThesaurus()).orElse(null);
        if (concept.getIdConcept() == null) {
            if (preference != null && preference.getIdentifierType() != null && preference.getIdentifierType() == 1) {
                concept.setIdConcept(generateAlphaNumericConceptId());
            } else {
                concept.setIdConcept(generateNumericConceptId());
            }
        }
        if (StringUtils.isEmpty(concept.getIdConcept())) {
            return null;
        }
        conceptRepository.save(fr.cnrs.opentheso.entites.Concept.builder()
                .idConcept(concept.getIdConcept())
                .idThesaurus(concept.getIdThesaurus())
                .idArk(concept.getIdArk())
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .status(concept.getStatus())
                .notation(concept.getNotation())
                .topConcept(concept.isTopConcept())
                .creator(concept.getIdUser())
                .conceptType("concept")
                .contributor(concept.getIdUser())
                .gps(false)
                .idDoi("")
                .idHandle("")
                .build());
        candidatStatusRepository.save(CandidatStatus.builder()
                .idConcept(concept.getIdConcept())
                .idThesaurus(concept.getIdThesaurus())
                .idUser(concept.getIdUser())
                .date(Dates.nowUtilDate())
                .status(statusRepository.findById(1).orElse(null))
                .build());
        return concept.getIdConcept();
    }

    private String addTerm(Term term, String conceptId, int userId) {
        String idTerm = generateNextTermId(term);
        var termSaved = termRepository.save(fr.cnrs.opentheso.entites.Term.builder()
                .idTerm(idTerm)
                .lexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(term.getLexicalValue()))
                .lang(term.getLang())
                .idThesaurus(term.getIdThesaurus())
                .source(term.getSource())
                .status(term.getStatus())
                .contributor(userId)
                .creator(userId)
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
        changeLog.record(ConceptChangeLog.Change.of(termSaved.getIdThesaurus(), conceptId, ConceptChangeLog.LABEL,
                termSaved.getIdTerm(), termSaved.getLang(), "ADD", null, termSaved.getLexicalValue(), null, userId));
        preferredTermRepository.save(PreferredTerm.builder()
                .idConcept(conceptId)
                .idThesaurus(term.getIdThesaurus())
                .idTerm(termSaved.getIdTerm())
                .build());
        return idTerm;
    }

    private void addTermTranslation(Term term, int userId) {
        termRepository.save(fr.cnrs.opentheso.entites.Term.builder()
                .idTerm(term.getIdTerm())
                .lexicalValue(fr.cnrs.opentheso.utils.StringUtils.convertString(term.getLexicalValue()))
                .lang(term.getLang())
                .idThesaurus(term.getIdThesaurus())
                .source(term.getSource())
                .status(term.getStatus())
                .contributor(term.getContributor())
                .creator(term.getCreator())
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
        changeLog.recordForTerm(term.getIdTerm(), ConceptChangeLog.Change.of(term.getIdThesaurus(), null,
                ConceptChangeLog.LABEL, term.getIdTerm(), term.getLang(), "ADD", null,
                fr.cnrs.opentheso.utils.StringUtils.convertString(term.getLexicalValue()), null, userId));
    }

    private void addNote(String identifier, String idLang, String thesaurusId, String note, String noteTypeCode,
                         String noteSource, int userId) {
        if (StringUtils.isBlank(note)) {
            return;
        }
        note = fr.cnrs.opentheso.utils.StringUtils.clearValue(note);
        note = fr.cnrs.opentheso.utils.StringUtils.clearNoteFromP(note);
        note = StringEscapeUtils.unescapeXml(note);
        noteRepository.save(Note.builder()
                .noteTypeCode(noteTypeCode)
                .idThesaurus(thesaurusId)
                .lang(idLang)
                .lexicalValue(note)
                .identifier(identifier)
                .noteSource(noteSource)
                .idUser(userId)
                .created(Dates.nowUtilDate())
                .modified(Dates.nowUtilDate())
                .build());
    }

    private void persistTermLabel(String label, String thesaurusId, String lang, String termId) {
        termRepository.findByIdTermAndIdThesaurusAndLang(termId, thesaurusId, lang).ifPresent(term -> {
            term.setLexicalValue(label);
            termRepository.save(term);
        });
    }

    private void addHierarchicalRelation(String concept1, String thesaurusId, String role, String concept2) {
        hierarchicalRelationshipRepository.save(HierarchicalRelationship.builder()
                .idConcept1(concept1)
                .idConcept2(concept2)
                .idThesaurus(thesaurusId)
                .role(role)
                .build());
    }

    private void deleteAllRelations(String conceptId, String thesaurusId) {
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept1(thesaurusId, conceptId);
        hierarchicalRelationshipRepository.deleteAllByIdThesaurusAndIdConcept2(thesaurusId, conceptId);
    }

    private List<NodeIdValue> loadRelations(String conceptId, String thesaurusId, String lang, String role) {
        List<HierarchicalRelationship> relations = "BT".equals(role)
                ? hierarchicalRelationshipRepository.findAllByIdThesaurusAndIdConcept1AndRoleLike(thesaurusId, conceptId, "BT")
                : hierarchicalRelationshipRepository.findAllByIdThesaurusAndIdConcept1AndRoleLike(thesaurusId, conceptId, "RT");
        return relations.stream()
                .map(relation -> {
                    String targetId = relation.getIdConcept2();
                    String label = termRepository.getLexicalValueOfConcept(targetId, thesaurusId, lang).orElse("");
                    return NodeIdValue.builder().id(targetId).value(label).build();
                })
                .sorted(Comparator.comparing(NodeIdValue::getValue, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<NodeCandidateOld> loadOldModuleCandidates(String thesaurusId) {
        return conceptCandidatRepository.findAllByIdThesaurusAndStatus(thesaurusId, "a").stream()
                .map(candidat -> NodeCandidateOld.builder()
                        .idCandidate(candidat.getIdConcept())
                        .status(candidat.getStatus())
                        .build())
                .toList();
    }

    private List<NodeTraductionCandidat> loadOldModuleTranslations(String idOldCandidat, String thesaurusId) {
        return conceptTermCandidatRepository.getCandidateTranslations(idOldCandidat, thesaurusId).stream()
                .map(proj -> NodeTraductionCandidat.builder()
                        .idLang(proj.getLang())
                        .title(proj.getLang())
                        .build())
                .toList();
    }

    private String generateAlphaNumericConceptId() {
        String id = ToolsHelper.getNewId(15, false, false);
        while (!conceptRepository.findByIdConcept(id).isEmpty()) {
            id = ToolsHelper.getNewId(15, false, false);
        }
        return id;
    }

    private String generateNumericConceptId() {
        Long idNumerique = conceptRepository.getNextConceptNumericId();
        if (idNumerique == null) {
            throw new IllegalStateException("Impossible de récupérer un ID depuis la séquence concept__id_seq");
        }
        long counter = idNumerique;
        String idConcept = String.valueOf(counter);
        while (!conceptRepository.findByIdConcept(idConcept).isEmpty()) {
            idConcept = String.valueOf(++counter);
        }
        return idConcept;
    }

    private String generateNextTermId(Term term) {
        int idTermNum = termRepository.getMaxInternalId();
        String idTerm;
        do {
            idTerm = String.valueOf(++idTermNum);
        } while (termRepository.findByIdTermAndIdThesaurus(idTerm, term.getIdThesaurus()).isPresent());
        term.setIdTerm(idTerm);
        return idTerm;
    }
}
