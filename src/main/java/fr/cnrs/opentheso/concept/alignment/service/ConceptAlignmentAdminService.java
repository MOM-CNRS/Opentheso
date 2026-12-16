package fr.cnrs.opentheso.concept.alignment.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.ThesaurusAlignementSource;
import fr.cnrs.opentheso.models.alignment.AlignementSource;
import fr.cnrs.opentheso.models.alignment.NodeAlignment;
import fr.cnrs.opentheso.repositories.AlignementRepository;
import fr.cnrs.opentheso.repositories.AlignementSourceRepository;
import fr.cnrs.opentheso.repositories.ThesaurusAlignementSourceRepository;
import fr.cnrs.opentheso.candidat.alignment.AlignmentAutoExternalSearch;
import fr.cnrs.opentheso.candidat.alignment.persistence.CandidatAutoAlignmentPersistence;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentAdminRow;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentProposition;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentSourceItem;
import fr.cnrs.opentheso.concept.alignment.support.AlignmentUrlProbe;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.search.repository.ConceptSearchQueryRepository;
import fr.cnrs.opentheso.concept.write.model.MutationResult;
import fr.cnrs.opentheso.concept.write.model.command.AddManualAlignmentCommand;
import fr.cnrs.opentheso.concept.write.persistence.BranchConceptSupport;
import fr.cnrs.opentheso.concept.write.service.ConceptAlignmentMutationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConceptAlignmentAdminService {

    public static final int BRANCH_LIMIT = 2000;
    private static final int COMPARISON_HIT_LIMIT = 3;
    private static final String SOURCE_NAME_REQUIRED = "Le nom de la source est obligatoire !";
    private static final String SOURCE_URL_REQUIRED = "L'URL est obligatoire !";
    private static final String SOURCE_NOT_FOUND = "Source introuvable";
    private static final String SOURCE_DB_ERROR = "Erreur côté base de données !";

    private final BranchConceptSupport branchConceptSupport;
    private final ConceptSearchQueryRepository conceptSearchQueryRepository;
    private final AlignementRepository alignementRepository;
    private final AlignementSourceRepository alignementSourceRepository;
    private final ThesaurusAlignementSourceRepository thesaurusAlignementSourceRepository;
    private final AlignmentAutoExternalSearch alignmentAutoExternalSearch;
    private final ConceptAlignmentMutationService conceptAlignmentMutationService;
    private final CandidatAutoAlignmentPersistence candidatAutoAlignmentPersistence;
    private final AlignmentPropositionEnricher alignmentPropositionEnricher;

    @Transactional(readOnly = true)
    public List<AlignmentAdminRow> loadBranchSummary(String thesaurusId, String rootConceptId, String lang) {
        if (StringUtils.isAnyBlank(thesaurusId, rootConceptId, lang)) {
            return List.of();
        }
        List<String> branchIds = limitBranch(branchConceptSupport.collectBranchConceptIds(thesaurusId, rootConceptId));
        if (branchIds.isEmpty()) {
            return List.of();
        }
        Map<String, String> labels = conceptSearchQueryRepository.findPreferredLabelsByIds(branchIds, thesaurusId, lang);
        Map<String, List<AlignmentAdminRow>> alignmentsByConcept = loadAlignmentsGrouped(thesaurusId, branchIds, labels);

        List<AlignmentAdminRow> rows = new ArrayList<>();
        for (String conceptId : branchIds) {
            String label = labels.getOrDefault(conceptId, conceptId);
            List<AlignmentAdminRow> conceptRows = alignmentsByConcept.getOrDefault(conceptId, List.of());
            rows.addAll(conceptRows);
            // Placeholder pour afficher le groupe même sans alignement (comme legacy)
            rows.add(new AlignmentAdminRow(conceptId, label, null, null, null, 0, null, true));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public int countAlignments(List<AlignmentAdminRow> rows) {
        if (rows == null) {
            return 0;
        }
        return (int) rows.stream().filter(row -> !row.isPlaceholder()).count();
    }

    @Transactional(readOnly = true)
    public int countAlignmentsForConcept(List<AlignmentAdminRow> rows, String conceptId) {
        if (rows == null || StringUtils.isBlank(conceptId)) {
            return 0;
        }
        return (int) rows.stream()
                .filter(row -> conceptId.equals(row.conceptId()) && !row.isPlaceholder())
                .count();
    }

    @Transactional
    public int checkUrlsForConcept(String thesaurusId, String conceptId, List<AlignmentAdminRow> rows) {
        if (rows == null || StringUtils.isAnyBlank(thesaurusId, conceptId)) {
            return 0;
        }
        int invalid = 0;
        for (AlignmentAdminRow row : rows) {
            if (row.isPlaceholder() || !conceptId.equals(row.conceptId()) || row.alignmentId() == null) {
                continue;
            }
            boolean reachable = AlignmentUrlProbe.isReachable(row.targetUri());
            if (!reachable) {
                invalid++;
            }
            if (reachable != row.urlAvailable()) {
                alignementRepository.findByInternalIdThesaurusAndInternalIdConceptAndId(
                                thesaurusId, conceptId, row.alignmentId())
                        .ifPresent(alignement -> {
                            alignement.setUrlAvailable(reachable);
                            alignementRepository.save(alignement);
                        });
            }
        }
        return invalid;
    }

    @Transactional(readOnly = true)
    public List<AlignmentSourceItem> listSourcesForManagement(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return List.of();
        }
        Set<Integer> selectedIds = new HashSet<>();
        alignementRepository.findSelectedAlignmentsByThesaurus(thesaurusId)
                .forEach(projection -> selectedIds.add(projection.getId_alignement_source()));

        return alignementSourceRepository.findByIsGlobalTrueOrIdThesaurusOwner(thesaurusId).stream()
                .map(source -> {
                    AlignmentSourceItem item = new AlignmentSourceItem(
                            source.getId(),
                            source.getSource(),
                            StringUtils.defaultString(source.getDescription()),
                            selectedIds.contains(source.getId()),
                            Boolean.TRUE.equals(source.getIsGlobal()),
                            StringUtils.defaultString(source.getSourceFilter()),
                            StringUtils.defaultString(source.getRequete())
                    );
                    item.setThesaurusOwner(source.getIdThesaurusOwner());
                    return item;
                })
                .toList();
    }

    @Transactional
    public void setSourceSelected(String thesaurusId, int sourceId, boolean selected) {
        if (StringUtils.isBlank(thesaurusId) || sourceId <= 0) {
            return;
        }
        if (selected) {
            thesaurusAlignementSourceRepository.save(ThesaurusAlignementSource.builder()
                    .idAlignementSource(sourceId)
                    .idThesaurus(thesaurusId)
                    .build());
        } else {
            thesaurusAlignementSourceRepository.deleteByIdThesaurusAndIdAlignementSource(thesaurusId, sourceId);
        }
    }

    /**
     * Retire une source d'alignement d'un thésaurus.
     * <ul>
     *   <li>Source globale ({@code is_global = true}) : elle reste disponible pour les autres thésaurus,
     *       seule son affectation à ce thésaurus est supprimée.</li>
     *   <li>Source locale : elle appartient au thésaurus {@code id_thesaurus_owner} ; seul ce thésaurus
     *       peut la supprimer, et elle est alors effacée avec ses affectations.</li>
     * </ul>
     *
     * @return {@code false} si la source n'existe pas ou appartient à un autre thésaurus
     */
    @Transactional
    public boolean removeSourceFromThesaurus(String thesaurusId, int sourceId) {
        if (StringUtils.isBlank(thesaurusId) || sourceId <= 0) {
            return false;
        }
        fr.cnrs.opentheso.entites.AlignementSource source =
                alignementSourceRepository.findById(sourceId).orElse(null);
        if (source == null) {
            return false;
        }
        if (Boolean.TRUE.equals(source.getIsGlobal())) {
            thesaurusAlignementSourceRepository.deleteByIdThesaurusAndIdAlignementSource(thesaurusId, sourceId);
            return true;
        }
        if (!thesaurusId.equals(source.getIdThesaurusOwner())) {
            return false;
        }
        // Retire d'abord les affectations de la source, sinon elles restent orphelines.
        thesaurusAlignementSourceRepository.deleteAllByAlignementSource(sourceId);
        return alignementSourceRepository.deleteByIdAlignementSource(sourceId) > 0;
    }

    @Transactional(readOnly = true)
    public List<AlignementSource> listActiveSources(String thesaurusId) {
        return doListActiveSources(thesaurusId);
    }

    private List<AlignementSource> doListActiveSources(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return List.of();
        }
        var projections = alignementSourceRepository.findAllByThesaurus(thesaurusId);
        if (CollectionUtils.isEmpty(projections)) {
            return List.of();
        }
        return projections.stream()
                .map(element -> AlignementSource.builder()
                        .id(element.getId())
                        .source(element.getSource())
                        .requete(element.getRequete())
                        .typeRequete(element.getTypeRequete())
                        .alignement_format(element.getAlignement_format())
                        .description(element.getDescription())
                        .source_filter(element.getSource_filter())
                        .isGps(element.getGps())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public AlignementSource findActiveSource(String thesaurusId, int sourceId) {
        return doListActiveSources(thesaurusId).stream()
                .filter(source -> source.getId() == sourceId)
                .findFirst()
                .orElse(null);
    }

    /**
     * Recherche automatique sur la branche (mode propositions), en parallèle.
     * L'enrichissement (traductions / notes / images) est différé à la validation.
     */
    public List<AlignmentProposition> searchPropositions(
            String thesaurusId,
            String lang,
            List<AlignmentAdminRow> summaryRows,
            AlignementSource source
    ) {
        if (source == null || summaryRows == null || StringUtils.isAnyBlank(thesaurusId, lang)) {
            return List.of();
        }
        Map<String, String> concepts = new LinkedHashMap<>();
        for (AlignmentAdminRow row : summaryRows) {
            concepts.putIfAbsent(row.conceptId(), row.conceptLabel());
        }
        if (concepts.isEmpty()) {
            return List.of();
        }

        int poolSize = Math.min(8, Math.max(1, concepts.size()));
        ExecutorService executor = Executors.newFixedThreadPool(poolSize);
        List<Callable<List<AlignmentProposition>>> tasks = new ArrayList<>();
        for (Map.Entry<String, String> entry : concepts.entrySet()) {
            String conceptId = entry.getKey();
            String label = entry.getValue();
            if (StringUtils.isBlank(label)) {
                continue;
            }
            tasks.add(() -> searchPropositionsForConcept(thesaurusId, lang, conceptId, label, source));
        }

        List<AlignmentProposition> propositions = new ArrayList<>();
        try {
            List<Future<List<AlignmentProposition>>> futures = executor.invokeAll(tasks);
            for (Future<List<AlignmentProposition>> future : futures) {
                propositions.addAll(future.get());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("Recherche automatique d'alignements interrompue", ex);
        } catch (Exception ex) {
            log.error("Recherche automatique d'alignements interrompue", ex);
        } finally {
            executor.shutdownNow();
        }
        return propositions;
    }

    /**
     * Persiste l'alignement choisi et les enrichissements cochés.
     */
    @Transactional
    public boolean acceptProposition(
            String thesaurusId,
            AlignmentProposition proposition,
            int userId,
            String contributorName
    ) {
        if (proposition == null
                || StringUtils.isAnyBlank(thesaurusId, proposition.getConceptId(), proposition.getTargetUri())) {
            return false;
        }

        int typeId = proposition.getAlignmentTypeId() > 0 ? proposition.getAlignmentTypeId() : 1;
        if (proposition.getSourceId() > 0) {
            if (!candidatAutoAlignmentPersistence.addAlignment(
                    new CandidatAutoAlignmentPersistence.AddAlignmentRequest(
                            userId,
                            proposition.getTargetLabel(),
                            proposition.getSourceName(),
                            proposition.getTargetUri(),
                            typeId,
                            proposition.getConceptId(),
                            thesaurusId,
                            proposition.getSourceId()))) {
                return false;
            }
        } else {
            MutationResult alignmentResult = conceptAlignmentMutationService.addManualAlignment(
                    new AddManualAlignmentCommand(
                            thesaurusId,
                            proposition.getConceptId(),
                            typeId,
                            proposition.getTargetUri(),
                            proposition.getSourceName(),
                            userId,
                            StringUtils.defaultString(contributorName)
                    )
            );
            if (alignmentResult == null || !alignmentResult.success()) {
                return false;
            }
        }

        if (!candidatAutoAlignmentPersistence.addSelectedTranslations(
                thesaurusId, proposition.getConceptId(), userId, proposition.getTraductions())) {
            return false;
        }
        if (!candidatAutoAlignmentPersistence.addSelectedDefinitions(
                proposition.getConceptId(),
                thesaurusId,
                userId,
                proposition.getSourceName(),
                proposition.getDefinitions())) {
            return false;
        }
        if (!candidatAutoAlignmentPersistence.addSelectedImages(
                proposition.getConceptId(),
                thesaurusId,
                userId,
                proposition.getLocalLabel(),
                proposition.getSourceName(),
                proposition.getImages())) {
            return false;
        }
        if ("GeoNames".equalsIgnoreCase(proposition.getSourceName())
                && hasGpsCoordinates(proposition)) {
            candidatAutoAlignmentPersistence.insertGpsCoordinates(
                    proposition.getConceptId(),
                    thesaurusId,
                    proposition.getLatitude(),
                    proposition.getLongitude());
        }
        candidatAutoAlignmentPersistence.touchConcept(thesaurusId, proposition.getConceptId(), userId);
        return true;
    }

    public List<AlignmentProposition> searchPropositionsForConcept(
            String thesaurusId,
            String lang,
            String conceptId,
            String label,
            AlignementSource source
    ) {
        var outcome = alignmentAutoExternalSearch.search(
                source,
                new AlignmentAutoExternalSearch.SearchContext(
                        thesaurusId, conceptId, label, lang, "", ""
                )
        );
        if (outcome.results() == null || outcome.results().isEmpty()) {
            return List.of();
        }
        List<AlignmentProposition> hits = new ArrayList<>();
        for (NodeAlignment hit : outcome.results()) {
            hits.add(AlignmentProposition.builder()
                    .conceptId(conceptId)
                    .localLabel(label)
                    .targetLabel(StringUtils.defaultString(hit.getConcept_target()))
                    .targetUri(StringUtils.defaultString(hit.getUri_target()))
                    .targetDefinition(StringUtils.defaultString(hit.getDef_target()))
                    .sourceName(source.getSource())
                    .sourceId(source.getId())
                    .alignmentTypeId(hit.getAlignement_id_type() > 0 ? hit.getAlignement_id_type() : 1)
                    .alreadyAligned(false)
                    .latitude(hit.getLat())
                    .longitude(hit.getLng())
                    .build());
        }
        return hits;
    }

    /**
     * Comparaison sur un concept : propositions distantes face aux alignements
     * déjà enregistrés vers la source (équivalent V1 {@code alignement-comparaison}).
     */
    public List<AlignmentProposition> searchComparisonsForConcept(
            String thesaurusId,
            String lang,
            String conceptId,
            String label,
            String localDefinition,
            List<ConceptAlignment> alignments,
            AlignementSource source
    ) {
        if (source == null || StringUtils.isAnyBlank(thesaurusId, lang, conceptId, label)) {
            return List.of();
        }
        List<ConceptAlignment> existing = alignmentsTowardSource(alignments, source);
        if (existing.isEmpty()) {
            return List.of();
        }
        var outcome = alignmentAutoExternalSearch.search(
                source,
                new AlignmentAutoExternalSearch.SearchContext(
                        thesaurusId, conceptId, label, lang, "", ""
                )
        );
        if (outcome.results() == null || outcome.results().isEmpty()) {
            return List.of();
        }
        Set<String> existingUris = new LinkedHashSet<>();
        for (ConceptAlignment alignment : existing) {
            String uri = StringUtils.trimToEmpty(alignment.uri());
            if (!uri.isEmpty()) {
                existingUris.add(uri);
            }
        }
        ConceptAlignment primary = existing.get(0);
        List<AlignmentProposition> hits = new ArrayList<>();
        int limit = Math.min(COMPARISON_HIT_LIMIT, outcome.results().size());
        for (int i = 0; i < limit; i++) {
            NodeAlignment hit = outcome.results().get(i);
            String targetUri = StringUtils.defaultString(hit.getUri_target());
            boolean sameUri = existingUris.stream().anyMatch(uri -> Strings.CI.equals(uri, targetUri));
            hits.add(AlignmentProposition.builder()
                    .conceptId(conceptId)
                    .localLabel(StringUtils.defaultString(label))
                    .localDefinition(StringUtils.defaultString(localDefinition))
                    .localUri(StringUtils.defaultString(primary.uri()))
                    .targetLabel(StringUtils.defaultString(hit.getConcept_target()))
                    .targetUri(targetUri)
                    .targetDefinition(StringUtils.defaultString(hit.getDef_target()))
                    .sourceName(source.getSource())
                    .sourceId(source.getId())
                    .alignmentTypeId(primary.typeId() > 0 ? primary.typeId() : 1)
                    .alreadyAligned(sameUri)
                    .latitude(hit.getLat())
                    .longitude(hit.getLng())
                    .build());
        }
        return hits;
    }

    public List<ConceptAlignment> alignmentsTowardSource(List<ConceptAlignment> alignments, AlignementSource source) {
        List<ConceptAlignment> matched = new ArrayList<>();
        if (alignments == null || source == null) {
            return matched;
        }
        String sourceHost = hostOf(source.getRequete());
        String sourceName = StringUtils.defaultString(source.getSource());
        for (ConceptAlignment alignment : alignments) {
            if (alignment == null) {
                continue;
            }
            boolean sameSource = Strings.CI.equals(sourceName, alignment.sourceName())
                    || (StringUtils.isNotBlank(sourceHost)
                    && sourceHost.equalsIgnoreCase(hostOf(alignment.uri())));
            if (sameSource) {
                matched.add(alignment);
            }
        }
        return matched;
    }

    private static boolean hasGpsCoordinates(AlignmentProposition proposition) {
        Double lat = proposition.getLatitude();
        Double lng = proposition.getLongitude();
        return lat != null && lng != null && (lat != 0 || lng != 0);
    }

    /**
     * Comparaison : concepts déjà alignés vers la source, avec proposition distante.
     */
    @Transactional(readOnly = true)
    public List<AlignmentProposition> searchComparisons(
            String thesaurusId,
            String lang,
            List<AlignmentAdminRow> summaryRows,
            AlignementSource source
    ) {
        if (source == null || summaryRows == null || StringUtils.isAnyBlank(thesaurusId, lang)) {
            return List.of();
        }
        List<AlignmentProposition> comparisons = new ArrayList<>();
        for (AlignmentAdminRow existing : indexExistingAlignments(summaryRows, source).values()) {
            comparisons.add(buildComparison(thesaurusId, lang, source, existing));
        }
        return comparisons;
    }

    private Map<String, AlignmentAdminRow> indexExistingAlignments(
            List<AlignmentAdminRow> summaryRows,
            AlignementSource source
    ) {
        String sourceHost = hostOf(source.getRequete());
        Map<String, AlignmentAdminRow> existingByConcept = new LinkedHashMap<>();
        for (AlignmentAdminRow row : summaryRows) {
            if (rowMatchesSource(row, source, sourceHost)) {
                existingByConcept.putIfAbsent(row.conceptId(), row);
            }
        }
        return existingByConcept;
    }

    private boolean rowMatchesSource(AlignmentAdminRow row, AlignementSource source, String sourceHost) {
        if (row.isPlaceholder()) {
            return false;
        }
        return Strings.CI.equals(row.sourceName(), source.getSource())
                || (StringUtils.isNotBlank(sourceHost) && sourceHost.equalsIgnoreCase(hostOf(row.targetUri())));
    }

    private AlignmentProposition buildComparison(
            String thesaurusId,
            String lang,
            AlignementSource source,
            AlignmentAdminRow existing
    ) {
        var outcome = alignmentAutoExternalSearch.search(
                source,
                new AlignmentAutoExternalSearch.SearchContext(
                        thesaurusId, existing.conceptId(), existing.conceptLabel(), lang, "", ""
                )
        );
        NodeAlignment best = firstSearchResult(outcome);
        return AlignmentProposition.builder()
                .conceptId(existing.conceptId())
                .localLabel(existing.conceptLabel())
                .localDefinition("")
                .targetLabel(best != null ? StringUtils.defaultString(best.getConcept_target()) : "")
                .targetUri(best != null
                        ? StringUtils.defaultString(best.getUri_target())
                        : StringUtils.defaultString(existing.targetUri()))
                .targetDefinition(best != null ? StringUtils.defaultString(best.getDef_target()) : "")
                .sourceName(source.getSource())
                .sourceId(source.getId())
                .alignmentTypeId(existing.typeId() > 0 ? existing.typeId() : 1)
                .alreadyAligned(true)
                .build();
    }

    private static NodeAlignment firstSearchResult(AlignmentAutoExternalSearch.SearchOutcome outcome) {
        if (outcome.results() == null || outcome.results().isEmpty()) {
            return null;
        }
        return outcome.results().get(0);
    }

    private Map<String, List<AlignmentAdminRow>> loadAlignmentsGrouped(
            String thesaurusId,
            List<String> conceptIds,
            Map<String, String> labels
    ) {
        Map<String, List<AlignmentAdminRow>> grouped = new LinkedHashMap<>();
        for (String conceptId : conceptIds) {
            var projections = alignementRepository.findAllAlignmentsByConceptAndThesaurus(conceptId, thesaurusId);
            if (projections.isEmpty()) {
                continue;
            }
            String label = labels.getOrDefault(conceptId, conceptId);
            List<AlignmentAdminRow> rows = new ArrayList<>();
            for (var projection : projections) {
                rows.add(new AlignmentAdminRow(
                        conceptId,
                        label,
                        projection.getId(),
                        projection.getUri_target(),
                        StringUtils.defaultIfBlank(projection.getLabel(), projection.getLabel_skos()),
                        projection.getAlignement_id_type(),
                        StringUtils.defaultString(projection.getThesaurus_target()),
                        projection.getUrl_available()
                ));
            }
            grouped.put(conceptId, rows);
        }
        return grouped;
    }

    @Transactional
    public boolean replaceAlignmentFromProposition(
            String thesaurusId,
            AlignmentProposition proposition,
            int userId,
            String contributorName
    ) {
        if (proposition == null || StringUtils.isAnyBlank(thesaurusId, proposition.getConceptId(), proposition.getTargetUri())) {
            return false;
        }
        // supprimer les alignements existants vers la même source (nom ou host)
        String sourceHost = hostOf(proposition.getTargetUri());
        var existing = alignementRepository.findAllAlignmentsByConceptAndThesaurus(
                proposition.getConceptId(), thesaurusId);
        for (var projection : existing) {
            boolean sameSource = Strings.CI.equals(
                    StringUtils.defaultString(projection.getThesaurus_target()),
                    StringUtils.defaultString(proposition.getSourceName()))
                    || (StringUtils.isNotBlank(sourceHost)
                    && sourceHost.equalsIgnoreCase(hostOf(projection.getUri_target())));
            if (sameSource) {
                alignementRepository.deleteByIdAndThesaurus(projection.getId(), thesaurusId);
            }
        }
        MutationResult result = conceptAlignmentMutationService.addManualAlignment(
                new AddManualAlignmentCommand(
                        thesaurusId,
                        proposition.getConceptId(),
                        proposition.getAlignmentTypeId() > 0 ? proposition.getAlignmentTypeId() : 1,
                        proposition.getTargetUri(),
                        proposition.getSourceName(),
                        userId,
                        contributorName
                )
        );
        return result != null && result.success();
    }

    @Transactional
    public String addOpenthesoSource(
            String thesaurusId,
            int userId,
            String sourceName,
            String sourceUri,
            String sourceThesaurusId,
            String description
    ) {
        String error = doValidateOpenthesoSource(sourceName, sourceUri, sourceThesaurusId);
        if (error != null) {
            return error;
        }
        String uri = normalizeOpenthesoUri(sourceUri);
        try {
            var saved = alignementSourceRepository.save(fr.cnrs.opentheso.entites.AlignementSource.builder()
                    .source(sourceName.trim())
                    .requete(uri + "/api/search?q=##value##&lang=##lang##&theso=" + sourceThesaurusId.trim())
                    .typeRqt("REST")
                    .alignementFormat("skos")
                    .description(StringUtils.defaultString(description))
                    .idUser(userId)
                    .gps(false)
                    .sourceFilter("Opentheso")
                    .isGlobal(false)
                    .idThesaurusOwner(thesaurusId)
                    .build());
            if (StringUtils.isNotBlank(thesaurusId) && saved.getId() != null) {
                thesaurusAlignementSourceRepository.save(ThesaurusAlignementSource.builder()
                        .idAlignementSource(saved.getId())
                        .idThesaurus(thesaurusId)
                        .build());
            }
        } catch (Exception ex) {
            log.error("Erreur lors de l'ajout de la source Opentheso", ex);
            return SOURCE_DB_ERROR;
        }
        return null;
    }

    @Transactional(readOnly = true)
    public String validateOpenthesoSource(String sourceName, String sourceUri, String sourceThesaurusId) {
        return doValidateOpenthesoSource(sourceName, sourceUri, sourceThesaurusId);
    }

    private String doValidateOpenthesoSource(String sourceName, String sourceUri, String sourceThesaurusId) {
        if (StringUtils.isBlank(sourceName)) {
            return SOURCE_NAME_REQUIRED;
        }
        if (StringUtils.isBlank(sourceUri)) {
            return SOURCE_URL_REQUIRED;
        }
        if (StringUtils.isBlank(sourceThesaurusId)) {
            return I18n.tr("java.svc.idThesaurusEstObligatoire");
        }
        if (!isPingOk(normalizeOpenthesoUri(sourceUri))) {
            return I18n.tr("java.svc.uriServeurNonValide");
        }
        return null;
    }

    @Transactional
    public String updateLocalSource(int sourceId, String sourceName, String requete, String description) {
        return doUpdateLocalSource(sourceId, sourceName, requete, description, null);
    }

    @Transactional
    public String updateLocalSource(
            int sourceId,
            String sourceName,
            String requete,
            String description,
            String sourceFilter
    ) {
        return doUpdateLocalSource(sourceId, sourceName, requete, description, sourceFilter);
    }

    private String doUpdateLocalSource(
            int sourceId,
            String sourceName,
            String requete,
            String description,
            String sourceFilter
    ) {
        if (sourceId <= 0) {
            return SOURCE_NOT_FOUND;
        }
        if (StringUtils.isBlank(sourceName)) {
            return SOURCE_NAME_REQUIRED;
        }
        if (StringUtils.isBlank(requete)) {
            return SOURCE_URL_REQUIRED;
        }
        var found = alignementSourceRepository.findById(sourceId);
        if (found.isEmpty()) {
            return SOURCE_NOT_FOUND;
        }
        found.get().setSource(sourceName.trim());
        found.get().setRequete(requete.trim());
        found.get().setDescription(StringUtils.defaultString(description));
        if (sourceFilter != null) {
            found.get().setSourceFilter(StringUtils.defaultString(sourceFilter).trim());
        }
        alignementSourceRepository.save(found.get());
        return null;
    }

    @Transactional
    public String addLocalSource(
            String thesaurusId,
            int userId,
            String sourceName,
            String requete,
            String description,
            String sourceFilter,
            boolean selected
    ) {
        return saveSource(thesaurusId, userId, sourceName, requete, description, sourceFilter, selected, false);
    }

    /**
     * Crée une source globale (super-administrateur) : proposée à tous les thésaurus,
     * activée dans aucun tant que chacun ne l'active pas.
     *
     * @return {@code null} si la source est créée, sinon le message d'erreur
     */
    @Transactional
    public String addGlobalSource(
            int userId,
            String sourceName,
            String requete,
            String description,
            String sourceFilter
    ) {
        return saveSource(null, userId, sourceName, requete, description, sourceFilter, false, true);
    }

    private String saveSource(
            String thesaurusId,
            int userId,
            String sourceName,
            String requete,
            String description,
            String sourceFilter,
            boolean selected,
            boolean global
    ) {
        if (StringUtils.isBlank(sourceName)) {
            return SOURCE_NAME_REQUIRED;
        }
        if (StringUtils.isBlank(requete)) {
            return SOURCE_URL_REQUIRED;
        }
        try {
            var saved = alignementSourceRepository.save(fr.cnrs.opentheso.entites.AlignementSource.builder()
                    .source(sourceName.trim())
                    .requete(requete.trim())
                    .typeRqt("REST")
                    .alignementFormat("skos")
                    .description(StringUtils.defaultString(description))
                    .idUser(userId)
                    .gps(false)
                    .sourceFilter(StringUtils.defaultIfBlank(sourceFilter, "Opentheso").trim())
                    .isGlobal(global)
                    .idThesaurusOwner(thesaurusId)
                    .build());
            if (selected && StringUtils.isNotBlank(thesaurusId) && saved.getId() != null) {
                thesaurusAlignementSourceRepository.save(ThesaurusAlignementSource.builder()
                        .idAlignementSource(saved.getId())
                        .idThesaurus(thesaurusId)
                        .build());
            }
        } catch (Exception ex) {
            log.error("Erreur lors de l'ajout de la source d'alignement", ex);
            return SOURCE_DB_ERROR;
        }
        return null;
    }

    /** Adresse de recherche d'une source de type Opentheso, construite à partir du serveur et du thésaurus distant. */
    public static String openthesoSearchUrl(String serverUri, String remoteThesaurusId) {
        String uri = StringUtils.trimToEmpty(serverUri);
        if (uri.endsWith("/")) {
            uri = uri.substring(0, uri.length() - 1);
        }
        return uri + "/api/search?q=##value##&lang=##lang##&theso=" + StringUtils.trimToEmpty(remoteThesaurusId);
    }

    private String normalizeOpenthesoUri(String sourceUri) {
        String uri = sourceUri.trim();
        if (uri.endsWith("/")) {
            return uri.substring(0, uri.length() - 1);
        }
        return uri;
    }

    private List<String> limitBranch(List<String> branchIds) {
        if (branchIds == null || branchIds.isEmpty()) {
            return List.of();
        }
        if (branchIds.size() <= BRANCH_LIMIT) {
            return branchIds;
        }
        return List.copyOf(branchIds.subList(0, BRANCH_LIMIT));
    }

    private boolean isPingOk(String baseUri) {
        try {
            URL url = URI.create(baseUri + "/openapi/v1/ping").toURL();
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            return connection.getResponseCode() == HttpURLConnection.HTTP_OK;
        } catch (Exception ex) {
            log.debug("Ping source échoué: {}", baseUri, ex);
            return false;
        }
    }

    private String hostOf(String urlString) {
        if (StringUtils.isBlank(urlString)) {
            return "";
        }
        try {
            return URI.create(urlString.trim()).toURL().getHost();
        } catch (Exception ex) {
            return "";
        }
    }
}
