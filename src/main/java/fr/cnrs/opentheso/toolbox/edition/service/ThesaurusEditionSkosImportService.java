package fr.cnrs.opentheso.toolbox.edition.service;

import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.models.nodes.DcElement;
import fr.cnrs.opentheso.models.skosapi.SKOSLabel;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.repositories.ThesaurusLabelRepository;
import fr.cnrs.opentheso.concept.io.rdf.parser.ReadRdf4jDocument;
import fr.cnrs.opentheso.concept.service.ImportCancelledException;
import fr.cnrs.opentheso.concept.service.ThesaurusPickerImportProgressContext;
import fr.cnrs.opentheso.shared.io.SkosRdfFormatSupport;
import fr.cnrs.opentheso.toolbox.edition.io.skos.ThesaurusEditionSkosImportEngine;
import fr.cnrs.opentheso.toolbox.edition.support.ThesaurusImportAbort;
import fr.cnrs.opentheso.toolbox.edition.support.ThesaurusImportBatchSupport;
import fr.cnrs.opentheso.toolbox.model.NewThesaurusFormOptions;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import fr.cnrs.opentheso.toolbox.service.NewThesaurusService;
import fr.cnrs.opentheso.shared.time.Dates;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ThesaurusEditionSkosImportService {

    /** Début du fichier relu pour reconnaître le format JSON. */
    private static final int HEAD_BYTES = 8192;

    private final ThesaurusEditionSkosImportEngine thesaurusEditionSkosImportEngine;
    private final NewThesaurusService newThesaurusService;
    private final ThesaurusImportBatchSupport importBatchSupport;
    private final ThesaurusLabelRepository thesaurusLabelRepository;
    private final ToolboxPreferencePersistence toolboxPreferencePersistence;
    private final ThesaurusImportAbort importAbort;

    public SkosLoadResult loadSkosFile(
            InputStream inputStream,
            int typeImport,
            String selectedLang,
            StringBuilder errorBuffer
    ) throws IOException {
        String lang = StringUtils.isBlank(selectedLang) ? "fr" : selectedLang;
        var input = new BufferedInputStream(inputStream, HEAD_BYTES);
        input.mark(HEAD_BYTES);
        String head = new String(input.readNBytes(HEAD_BYTES), StandardCharsets.UTF_8);
        input.reset();
        var document = new ReadRdf4jDocument().readRdfFlux(
                input,
                SkosRdfFormatSupport.correctJsonFormat(SkosRdfFormatSupport.resolveImportFormat(typeImport), head),
                lang,
                errorBuffer
        );
        return new SkosLoadResult(
                document,
                document.getTitle(),
                document.getConceptList() == null ? 0 : document.getConceptList().size()
        );
    }

    /**
     * Détecte si un thésaurus portant le même titre existe déjà (dans le projet, ou globalement).
     */
    public Optional<String> findExistingThesaurusId(
            SKOSXmlDocument document,
            Integer projectGroupId,
            String sourceLang
    ) {
        String title = resolveConceptSchemeTitle(document, sourceLang);
        if (StringUtils.isBlank(title)) {
            return Optional.empty();
        }
        List<String> matches;
        if (projectGroupId != null && projectGroupId > 0) {
            matches = thesaurusLabelRepository.findThesaurusIdsByProjectAndTitle(projectGroupId, title);
        } else {
            matches = thesaurusLabelRepository.findThesaurusIdsByTitle(title);
        }
        if (matches == null || matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.get(0));
    }

    public String resolveConceptSchemeTitle(SKOSXmlDocument document, String sourceLang) {
        if (document == null || document.getConceptScheme() == null) {
            return null;
        }
        SKOSResource conceptScheme = document.getConceptScheme();
        String fromLabels = findTitleFromLabels(conceptScheme, StringUtils.defaultIfBlank(sourceLang, "fr"));
        if (fromLabels != null) {
            return fromLabels;
        }
        return findTitleFromThesaurus(conceptScheme);
    }

    private String findTitleFromLabels(SKOSResource conceptScheme, String lang) {
        if (conceptScheme.getLabelsList() == null) {
            return null;
        }
        for (SKOSLabel label : conceptScheme.getLabelsList()) {
            if (StringUtils.isNotBlank(label.getLabel())
                    && lang.equalsIgnoreCase(StringUtils.defaultString(label.getLanguage()))) {
                return label.getLabel().trim();
            }
        }
        for (SKOSLabel label : conceptScheme.getLabelsList()) {
            if (StringUtils.isNotBlank(label.getLabel())) {
                return label.getLabel().trim();
            }
        }
        return null;
    }

    private String findTitleFromThesaurus(SKOSResource conceptScheme) {
        if (conceptScheme.getThesaurus() == null) {
            return null;
        }
        if (StringUtils.isNotBlank(conceptScheme.getThesaurus().getTitle())) {
            return conceptScheme.getThesaurus().getTitle().trim();
        }
        if (conceptScheme.getThesaurus().getDcElement() == null) {
            return null;
        }
        for (DcElement dcElement : conceptScheme.getThesaurus().getDcElement()) {
            if ("title".equalsIgnoreCase(dcElement.getName()) && StringUtils.isNotBlank(dcElement.getValue())) {
                return dcElement.getValue().trim();
            }
        }
        return null;
    }

    public String importNewThesaurus(
            SKOSXmlDocument document,
            String formatDate,
            int userId,
            boolean superAdmin,
            Integer projectGroupId,
            String sourceLang,
            SkosImportOptions options
    ) {
        var preferences = new Preferences();
        preferences.setSourceLang(StringUtils.defaultIfBlank(sourceLang, "fr"));
        preferences.setPreferredName(options.persistentNameThesaurus());

        Integer groupId = resolveProjectGroup(userId, superAdmin, projectGroupId);
        boolean asMaster = options.importAsMaster()
                && findExistingThesaurusId(document, groupId, sourceLang).isPresent();

        String thesaurusId = importSkosDocument(
                document,
                StringUtils.defaultIfBlank(formatDate, "yyyy-MM-dd"),
                userId,
                groupId,
                StringUtils.defaultIfBlank(sourceLang, "fr"),
                new SkosDocumentImportOptions(
                        StringUtils.defaultIfBlank(options.selectedIdentifier(), "sans"),
                        StringUtils.defaultIfBlank(options.prefixHandle(), ""),
                        StringUtils.defaultIfBlank(options.prefixDoi(), ""),
                        preferences,
                        asMaster
                )
        );

        if (thesaurusId == null) {
            throw new IllegalStateException(getLastErrorMessage());
        }
        return thesaurusId;
    }

    private Integer resolveProjectGroup(int userId, boolean superAdmin, Integer projectGroupId) {
        Integer groupId = projectGroupId;
        if (!superAdmin && groupId == null) {
            NewThesaurusFormOptions formOptions = newThesaurusService.loadFormOptions(userId, false);
            if (formOptions.projects().size() == 1) {
                groupId = formOptions.projects().get(0).id();
            }
        }
        return groupId;
    }

    private String importSkosDocument(
            SKOSXmlDocument document,
            String formatDate,
            int userId,
            Integer projectGroupId,
            String sourceLang,
            SkosDocumentImportOptions options
    ) {
        configureEngine(document, formatDate, userId, projectGroupId, sourceLang, options);
        ThesaurusPickerImportProgressContext.reportPhase("create");
        String thesaurusId = importBatchSupport.inTransaction(thesaurusEditionSkosImportEngine::addThesaurus);
        if (thesaurusId == null) {
            return null;
        }
        try {
            importConcepts(document, thesaurusId);
            ThesaurusPickerImportProgressContext.ensureActive();
            importRelatedResources(document, thesaurusId);
        } catch (ImportCancelledException ex) {
            importAbort.deleteCreatedThesaurus(thesaurusId);
            throw ex;
        }
        return thesaurusId;
    }

    private void configureEngine(
            SKOSXmlDocument document,
            String formatDate,
            int userId,
            Integer projectGroupId,
            String sourceLang,
            SkosDocumentImportOptions options
    ) {
        int groupId = projectGroupId == null ? -1 : projectGroupId;
        thesaurusEditionSkosImportEngine.setInfos(formatDate, userId, groupId, sourceLang);
        thesaurusEditionSkosImportEngine.setSelectedIdentifier(options.selectedIdentifier());
        thesaurusEditionSkosImportEngine.setPrefixHandle(options.prefixHandle());
        thesaurusEditionSkosImportEngine.setPrefixDoi(options.prefixDoi());
        thesaurusEditionSkosImportEngine.setNodePreference(options.preferences());
        thesaurusEditionSkosImportEngine.setImportAsMaster(options.importAsMaster());
        thesaurusEditionSkosImportEngine.setRdf4jThesaurus(document);
    }

    private void importConcepts(SKOSXmlDocument document, String thesaurusId) {
        var concepts = document.getConceptList();
        if (concepts == null || concepts.isEmpty()) {
            return;
        }
        List<SKOSResource> withLabels = new ArrayList<>();
        for (SKOSResource resource : concepts) {
            if (!resource.getLabelsList().isEmpty()) {
                withLabels.add(resource);
            }
        }
        int total = withLabels.size();
        java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
        ThesaurusPickerImportProgressContext.report(0, total, "concepts");
        importBatchSupport.forEachBatched(withLabels, (batch, ignored) -> {
            for (SKOSResource resource : batch) {
                thesaurusEditionSkosImportEngine.addConceptV2(resource, thesaurusId);
            }
            ThesaurusPickerImportProgressContext.report(done.addAndGet(batch.size()), total, "concepts");
        });
    }

    private void importRelatedResources(SKOSXmlDocument document, String thesaurusId) {
        importBatchSupport.inTransaction(() -> {
            var facets = document.getFacetList();
            if (facets != null) {
                ThesaurusPickerImportProgressContext.reportPhase("finalize.facets");
                thesaurusEditionSkosImportEngine.addFacetsV2(new ArrayList<>(facets), thesaurusId);
            }
            var groups = document.getGroupList();
            if (groups != null) {
                ThesaurusPickerImportProgressContext.reportPhase("finalize.groups");
                thesaurusEditionSkosImportEngine.addGroups(new ArrayList<>(groups), thesaurusId);
            }
            ThesaurusPickerImportProgressContext.reportPhase("finalize.langs");
            thesaurusEditionSkosImportEngine.addLangsToThesaurus(thesaurusId);
            var foafImages = document.getFoafImage();
            if (foafImages != null) {
                ThesaurusPickerImportProgressContext.reportPhase("finalize.images");
                thesaurusEditionSkosImportEngine.addFoafImages(new ArrayList<>(foafImages), thesaurusId);
            }
            importBatchSupport.flushAndClear();
            toolboxPreferencePersistence.updateLastSyncAt(thesaurusId, Dates.nowDateTime());
        });
        ThesaurusPickerImportProgressContext.ensureActive();
    }

    private String getLastErrorMessage() {
        return thesaurusEditionSkosImportEngine.getMessage() == null
                ? ""
                : thesaurusEditionSkosImportEngine.getMessage().toString();
    }

    public record SkosLoadResult(SKOSXmlDocument document, String uri, int totalConcepts) {
    }

    public record SkosImportOptions(
            String selectedIdentifier,
            String prefixHandle,
            String prefixDoi,
            String persistentNameThesaurus,
            boolean importAsMaster
    ) {
    }

    private record SkosDocumentImportOptions(
            String selectedIdentifier,
            String prefixHandle,
            String prefixDoi,
            Preferences preferences,
            boolean importAsMaster
    ) {
    }
}
