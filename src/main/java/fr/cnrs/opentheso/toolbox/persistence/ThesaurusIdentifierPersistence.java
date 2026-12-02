package fr.cnrs.opentheso.toolbox.persistence;

import fr.cnrs.opentheso.repositories.AlignementPreferencesRepository;
import fr.cnrs.opentheso.repositories.AlignementRepository;
import fr.cnrs.opentheso.repositories.CandidatMessageRepository;
import fr.cnrs.opentheso.repositories.CandidatStatusRepository;
import fr.cnrs.opentheso.repositories.CandidatVoteRepository;
import fr.cnrs.opentheso.repositories.ConceptCandidatRepository;
import fr.cnrs.opentheso.repositories.ConceptDcTermRepository;
import fr.cnrs.opentheso.repositories.ConceptFacetRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupHistoriqueRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelHistoriqueRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupLabelRepository;
import fr.cnrs.opentheso.repositories.ConceptGroupRepository;
import fr.cnrs.opentheso.repositories.ConceptHistoriqueRepository;
import fr.cnrs.opentheso.repositories.ConceptReplacedByRepository;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.ConceptTypeRepository;
import fr.cnrs.opentheso.repositories.CorpusLinkRepository;
import fr.cnrs.opentheso.repositories.ExternalImageRepository;
import fr.cnrs.opentheso.repositories.ExternalResourceRepository;
import fr.cnrs.opentheso.repositories.GpsRepository;
import fr.cnrs.opentheso.repositories.GraphViewExportedConceptBranchRepository;
import fr.cnrs.opentheso.repositories.HierarchicalRelationshipHistoriqueRepository;
import fr.cnrs.opentheso.repositories.HierarchicalRelationshipRepository;
import fr.cnrs.opentheso.repositories.ImagesRepository;
import fr.cnrs.opentheso.repositories.NodeLabelRepository;
import fr.cnrs.opentheso.repositories.NonPreferredTermHistoriqueRepository;
import fr.cnrs.opentheso.repositories.NonPreferredTermRepository;
import fr.cnrs.opentheso.repositories.NoteHistoriqueRepository;
import fr.cnrs.opentheso.repositories.NoteRepository;
import fr.cnrs.opentheso.repositories.PermutedRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.PreferredTermRepository;
import fr.cnrs.opentheso.repositories.PropositionModificationRepository;
import fr.cnrs.opentheso.repositories.PropositionRepository;
import fr.cnrs.opentheso.repositories.RelationGroupRepository;
import fr.cnrs.opentheso.repositories.RoutineMailRepository;
import fr.cnrs.opentheso.repositories.TermHistoriqueRepository;
import fr.cnrs.opentheso.repositories.TermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusAlignementSourceRepository;
import fr.cnrs.opentheso.repositories.ThesaurusArrayRepository;
import fr.cnrs.opentheso.repositories.ThesaurusDcTermRepository;
import fr.cnrs.opentheso.repositories.ThesaurusHomePageRepository;
import fr.cnrs.opentheso.repositories.ThesaurusLabelRepository;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import fr.cnrs.opentheso.repositories.UserGroupThesaurusRepository;
import fr.cnrs.opentheso.repositories.UserRoleOnlyOnRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Change l'identifiant d'un thésaurus dans toutes ses tables.
 * Reprend le renommage de l'ancien {@code ThesaurusService#changeIdOfThesaurus}, complété des tables
 * qu'il oubliait (candidats par terme, sources d'alignement propres, statistiques, versions…).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ThesaurusIdentifierPersistence {

    private final ThesaurusRepository thesaurusRepository;
    private final ThesaurusLabelRepository thesaurusLabelRepository;
    private final ThesaurusHomePageRepository thesaurusHomePageRepository;
    private final UserGroupThesaurusRepository userGroupThesaurusRepository;
    private final UserRoleOnlyOnRepository userRoleOnlyOnRepository;
    private final ThesaurusAlignementSourceRepository thesaurusAlignementSourceRepository;
    private final ThesaurusArrayRepository thesaurusArrayRepository;
    private final NodeLabelRepository nodeLabelRepository;
    private final ThesaurusDcTermRepository thesaurusDcTermRepository;
    private final GraphViewExportedConceptBranchRepository graphViewExportedConceptBranchRepository;
    private final RoutineMailRepository routineMailRepository;
    private final PreferredTermRepository preferredTermRepository;
    private final NonPreferredTermRepository nonPreferredTermRepository;
    private final NonPreferredTermHistoriqueRepository nonPreferredTermHistoriqueRepository;
    private final TermRepository termRepository;
    private final TermHistoriqueRepository termHistoriqueRepository;
    private final ConceptGroupRepository conceptGroupRepository;
    private final ConceptGroupLabelRepository conceptGroupLabelRepository;
    private final ConceptGroupLabelHistoriqueRepository conceptGroupLabelHistoriqueRepository;
    private final ConceptGroupConceptRepository conceptGroupConceptRepository;
    private final RelationGroupRepository relationGroupRepository;
    private final ConceptGroupHistoriqueRepository conceptGroupHistoriqueRepository;
    private final CandidatVoteRepository candidatVoteRepository;
    private final CandidatStatusRepository candidatStatusRepository;
    private final CandidatMessageRepository candidatMessageRepository;
    private final ConceptCandidatRepository conceptCandidatRepository;
    private final PreferencesRepository preferencesRepository;
    private final GpsRepository gpsRepository;
    private final AlignementRepository alignementRepository;
    private final AlignementPreferencesRepository alignementPreferencesRepository;
    private final PropositionRepository propositionRepository;
    private final PropositionModificationRepository propositionModificationRepository;
    private final HierarchicalRelationshipRepository hierarchicalRelationshipRepository;
    private final HierarchicalRelationshipHistoriqueRepository hierarchicalRelationshipHistoriqueRepository;
    private final ImagesRepository imagesRepository;
    private final ExternalResourceRepository externalResourceRepository;
    private final ExternalImageRepository externalImageRepository;
    private final NoteRepository noteRepository;
    private final NoteHistoriqueRepository noteHistoriqueRepository;
    private final PermutedRepository permutedRepository;
    private final ConceptReplacedByRepository conceptReplacedByRepository;
    private final CorpusLinkRepository corpusLinkRepository;
    private final ConceptDcTermRepository conceptDcTermRepository;
    private final ConceptHistoriqueRepository conceptHistoriqueRepository;
    private final ConceptRepository conceptRepository;
    private final ConceptTypeRepository conceptTypeRepository;
    private final ConceptFacetRepository conceptFacetRepository;

    @PersistenceContext
    private EntityManager entityManager;

    /** Tables sans dépôt de renommage ; mise à jour directe, comme la suppression d'un thésaurus. */
    static final String[] OTHER_TABLES_SQL = {
            "UPDATE concept_term_candidat SET id_thesaurus = :newId WHERE id_thesaurus = :oldId",
            "UPDATE term_candidat SET id_thesaurus = :newId WHERE id_thesaurus = :oldId",
            "UPDATE alignement_source SET id_thesaurus_owner = :newId WHERE id_thesaurus_owner = :oldId",
            "UPDATE copyright SET id_thesaurus = :newId WHERE id_thesaurus = :oldId",
            "UPDATE preferences_sparql SET thesaurus = :newId WHERE thesaurus = :oldId",
            // colonne créée entre guillemets : sensible à la casse
            "UPDATE version_history SET \"idThesaurus\" = :newId WHERE \"idThesaurus\" = :oldId",
            "UPDATE stat_log_event SET thesaurus_id = :newId WHERE thesaurus_id = :oldId",
            "UPDATE stat_concept_view_daily SET thesaurus_id = :newId WHERE thesaurus_id = :oldId",
            "UPDATE concept_change_log SET id_thesaurus = :newId WHERE id_thesaurus = :oldId"
    };

    /** @return faux si un thésaurus porte déjà le nouvel identifiant ; rien n'est alors modifié. */
    @Transactional
    public boolean changeIdentifier(String oldId, String newId) {
        if (thesaurusRepository.findById(newId).isPresent()) {
            log.warn("Un thésaurus avec l'id {} existe déjà", newId);
            return false;
        }
        log.debug("Changement de l'id du thésaurus du {} vers {}", oldId, newId);
        renameThesaurusTables(oldId, newId);
        renameTermTables(oldId, newId);
        renameGroupTables(oldId, newId);
        renameCandidateAndPreferenceTables(oldId, newId);
        renameConceptTables(oldId, newId);
        renameOtherTables(oldId, newId);
        return true;
    }

    private void renameThesaurusTables(String oldId, String newId) {
        thesaurusRepository.updateThesaurusId(newId, oldId);
        thesaurusLabelRepository.updateThesaurusId(newId, oldId);
        thesaurusHomePageRepository.updateThesaurusId(newId, oldId);
        userGroupThesaurusRepository.updateThesaurusId(newId, oldId);
        userRoleOnlyOnRepository.updateThesaurusId(newId, oldId);
        thesaurusAlignementSourceRepository.updateThesaurusId(newId, oldId);
        thesaurusArrayRepository.updateThesaurusId(newId, oldId);
        nodeLabelRepository.updateThesaurusId(newId, oldId);
        thesaurusDcTermRepository.updateThesaurusId(newId, oldId);
        graphViewExportedConceptBranchRepository.updateThesaurusId(newId, oldId);
        routineMailRepository.updateThesaurusId(newId, oldId);
    }

    private void renameTermTables(String oldId, String newId) {
        preferredTermRepository.updateThesaurusId(newId, oldId);
        nonPreferredTermRepository.updateThesaurusId(newId, oldId);
        nonPreferredTermHistoriqueRepository.updateThesaurusId(newId, oldId);
        termRepository.updateThesaurusId(newId, oldId);
        termHistoriqueRepository.updateThesaurusId(newId, oldId);
    }

    private void renameGroupTables(String oldId, String newId) {
        conceptGroupRepository.updateThesaurusId(newId, oldId);
        conceptGroupLabelRepository.updateThesaurusId(newId, oldId);
        conceptGroupLabelHistoriqueRepository.updateThesaurusId(newId, oldId);
        conceptGroupConceptRepository.updateThesaurusId(newId, oldId);
        relationGroupRepository.updateThesaurusId(newId, oldId);
        conceptGroupHistoriqueRepository.updateThesaurusId(newId, oldId);
    }

    private void renameCandidateAndPreferenceTables(String oldId, String newId) {
        candidatVoteRepository.updateThesaurusId(newId, oldId);
        candidatStatusRepository.updateThesaurusId(newId, oldId);
        candidatMessageRepository.updateThesaurusId(newId, oldId);
        conceptCandidatRepository.updateThesaurusId(newId, oldId);
        preferencesRepository.updateThesaurusId(newId, oldId);
        gpsRepository.updateThesaurusId(newId, oldId);
        alignementRepository.updateThesaurusId(newId, oldId);
        alignementPreferencesRepository.updateThesaurusId(newId, oldId);
        propositionRepository.updateThesaurusId(newId, oldId);
        propositionModificationRepository.updateThesaurusId(newId, oldId);
    }

    private void renameOtherTables(String oldId, String newId) {
        for (String sql : OTHER_TABLES_SQL) {
            entityManager.createNativeQuery(sql)
                    .setParameter("newId", newId)
                    .setParameter("oldId", oldId)
                    .executeUpdate();
        }
    }

    private void renameConceptTables(String oldId, String newId) {
        hierarchicalRelationshipRepository.updateThesaurusId(newId, oldId);
        hierarchicalRelationshipHistoriqueRepository.updateThesaurusId(newId, oldId);
        imagesRepository.updateThesaurusId(newId, oldId);
        externalResourceRepository.updateThesaurusId(newId, oldId);
        externalImageRepository.updateThesaurusId(newId, oldId);
        noteRepository.updateThesaurusId(newId, oldId);
        noteHistoriqueRepository.updateThesaurusId(newId, oldId);
        permutedRepository.updateThesaurusId(newId, oldId);
        conceptReplacedByRepository.updateThesaurusId(newId, oldId);
        corpusLinkRepository.updateThesaurusId(newId, oldId);
        conceptDcTermRepository.updateThesaurusId(newId, oldId);
        conceptHistoriqueRepository.updateThesaurusId(newId, oldId);
        conceptRepository.updateThesaurusId(newId, oldId);
        conceptTypeRepository.updateThesaurusId(newId, oldId);
        conceptFacetRepository.updateThesaurusId(newId, oldId);
    }
}
