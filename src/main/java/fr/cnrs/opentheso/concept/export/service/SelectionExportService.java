package fr.cnrs.opentheso.concept.export.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import com.itextpdf.text.DocumentException;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.models.thesaurus.NodeLangTheso;
import fr.cnrs.opentheso.concept.export.model.SelectionExportJob;
import fr.cnrs.opentheso.concept.export.model.SelectionExportRequest;
import fr.cnrs.opentheso.shared.io.SkosRdfFormatSupport;
import fr.cnrs.opentheso.shared.repository.ConceptQueryRepository;
import fr.cnrs.opentheso.toolbox.edition.io.csv.ThesaurusCsvWriter;
import fr.cnrs.opentheso.toolbox.edition.io.pdf.ThesaurusPdfExportType;
import fr.cnrs.opentheso.toolbox.edition.io.pdf.ThesaurusPdfWriter;
import fr.cnrs.opentheso.toolbox.edition.model.ThesaurusEditionExportOptions;
import fr.cnrs.opentheso.toolbox.edition.persistence.ThesaurusEditionCsvStructuredExportPersistence;
import fr.cnrs.opentheso.toolbox.edition.persistence.ThesaurusSkosDocumentBuilder;
import fr.cnrs.opentheso.toolbox.edition.service.ThesaurusEditionZipExportService;
import fr.cnrs.opentheso.toolbox.edition.support.CsvDelimiterSupport;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxPreferencePersistence;
import fr.cnrs.opentheso.toolbox.persistence.ToolboxThesaurusPersistence;
import fr.cnrs.opentheso.toolbox.exception.MissingExportUriException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.primefaces.model.StreamedContent;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SelectionExportService {

    private static final String FORMAT_CSV_ID = "csv-id";
    private static final String FORMAT_CSV_DEPRECATED = "csv-deprecated";
    private static final String FORMAT_CSV_STRUCTURED = "csv-structured";
    private static final String FORMAT_JSONLD = "jsonld";
    private static final String FORMAT_TURTLE = "turtle";
    private static final String PHASE_LOAD_PREFIX = "Chargement de ";
    private static final String PHASE_LOAD_SUFFIX = " en base…";
    private static final String PHASE_BUILD = "build";
    private static final String PHASE_BUILD_LABEL = "Construire";
    private static final String PHASE_WRITE = "write";
    private static final String PHASE_FILE = "Fichier";


    private final ConceptSkosExportService conceptSkosExportService;
    private final ConceptQueryRepository conceptQueryRepository;
    private final ThesaurusSkosDocumentBuilder thesaurusSkosDocumentBuilder;
    private final ThesaurusCsvWriter thesaurusCsvWriter;
    private final ThesaurusPdfWriter thesaurusPdfWriter;
    private final ThesaurusEditionCsvStructuredExportPersistence csvStructuredPersistence;
    private final ThesaurusEditionZipExportService zipExportService;
    private final ToolboxThesaurusPersistence toolboxThesaurusPersistence;
    private final ToolboxPreferencePersistence toolboxPreferencePersistence;

    public void export(SelectionExportRequest request, SelectionExportJob job) {
        try {
            throwIfCancelled(job);
            String thesaurusId = request == null ? null : request.thesaurusId();
            if (StringUtils.isBlank(thesaurusId)) {
                throw new IllegalStateException(I18n.tr("java.svc.thesaurusManquant"));
            }
            String format = normalizeFormat(request.format());
            job.start(1, I18n.tr("java.svc.preparationExport"));
            throwIfCancelled(job);
            validateOptions(request);

            if (request.exportByGroup() && isSkosOrCsvFull(format)) {
                if (!request.wholeThesaurus()) {
                    throw new IllegalStateException(I18n.tr("java.svc.larchiveParCollectionSappliqueAuThesaurus"));
                }
                exportZipByCollection(request, format, job);
                return;
            }
            if (request.wholeThesaurus() && !isSelectionDocumentFormat(format)) {
                exportWholeSpecial(request, thesaurusId, format, job);
                return;
            }
            if (request.wholeThesaurus()) {
                exportWholeThesaurus(request, thesaurusId, format, job);
                return;
            }
            exportSelection(request, thesaurusId, format, job);
        } catch (ExportCancelledException ex) {
            job.cancel();
        } catch (Exception ex) {
            if (job.isCancelRequested() || Thread.currentThread().isInterrupted()) {
                job.cancel();
                return;
            }
            MissingExportUriException missingUri = ExceptionUtils.throwableOfType(ex, MissingExportUriException.class);
            if (missingUri != null) {
                job.failMissingUri(missingUri.getMessage());
                return;
            }
            job.fail(publicError(ex));
        }
    }

    private void exportSelection(SelectionExportRequest request, String thesaurusId, String format, SelectionExportJob job)
            throws DocumentException, IOException {
        int selectedCount = countIds(request.conceptIds());
        job.enterPhase(0, "resolve", I18n.tr("picker.export.progress.step.prepare"), request.includeDescendants()
                ? I18n.tr("java.svc.rechercheTermesSpecifiques", conceptsLabel(selectedCount))
                : I18n.tr("java.svc.preparation", conceptsLabel(selectedCount)));
        List<String> ids = resolveConceptIds(thesaurusId, request.conceptIds(), request.includeDescendants());
        ids = applyGroupFilter(thesaurusId, ids, request);
        if (ids.isEmpty()) {
            throw new IllegalStateException(I18n.tr("java.svc.aucunConceptExporter"));
        }
        int extra = Math.max(0, ids.size() - selectedCount);
        String selectedLabel = I18n.tr(selectedCount > 1 ? "java.svc.selected.many" : "java.svc.selected.one", selectedCount);
        String extraLabel = I18n.tr(extra > 1 ? "java.svc.descendant.many" : "java.svc.descendant.one", extra);
        String progressLabel = extra > 0
                ? selectedLabel + " + " + extraLabel + " → " + conceptsLabel(ids.size())
                : I18n.tr("java.svc.exporter", conceptsLabel(ids.size()));
        job.progress(1, 1, progressLabel);
        throwIfCancelled(job);

        if (FORMAT_CSV_ID.equals(format) || FORMAT_CSV_DEPRECATED.equals(format) || FORMAT_CSV_STRUCTURED.equals(format)) {
            exportSpecialCsv(request, thesaurusId, format, ids, job);
            return;
        }

        job.enterPhase(1, "read", "Lire", PHASE_LOAD_PREFIX + conceptsLabel(ids.size()) + PHASE_LOAD_SUFFIX);
        job.progress(0, ids.size(), PHASE_LOAD_PREFIX + conceptsLabel(ids.size()) + PHASE_LOAD_SUFFIX);
        var document = buildSelectionDocument(thesaurusId, ids, request.clearHtml(), job);
        throwIfCancelled(job);
        writeDocument(request, thesaurusId, format, document, ids.size(), false, job);
    }

    private void exportWholeThesaurus(SelectionExportRequest request, String thesaurusId, String format, SelectionExportJob job)
            throws Exception {
        job.enterPhase(0, "resolve", I18n.tr("picker.export.progress.step.prepare"), I18n.tr("java.svc.preparationExportThesaurus"));
        job.progress(1, 1, I18n.tr("java.svc.thesaurusEntier", formatLabel(format)));
        job.enterPhase(1, "read", "Lire", I18n.tr("java.svc.lectureThesaurusEntierBase"));
        throwIfCancelled(job);
        var options = new ThesaurusEditionExportOptions(
                request.filterByGroup(),
                request.groupIds(),
                request.clearHtml()
        );
        var document = thesaurusSkosDocumentBuilder.buildDocument(thesaurusId, options, (done, total) -> {
            throwIfCancelled(job);
            int safeTotal = Math.max(0, total);
            if (done <= 0) {
                job.progress(0, safeTotal, "Lecture de " + conceptsLabel(safeTotal) + "…");
                return;
            }
            if (job.getPhaseIndex() < 2) {
                job.enterPhase(2, PHASE_BUILD, PHASE_BUILD_LABEL, "Construction SKOS de " + conceptsLabel(safeTotal) + "…");
            }
            job.progress(done, safeTotal, "Concept " + done + " / " + safeTotal);
        });
        throwIfCancelled(job);
        int conceptCount = document.getConceptList() == null ? 0 : document.getConceptList().size();
        if (job.getPhaseIndex() < 2) {
            job.enterPhase(2, PHASE_BUILD, PHASE_BUILD_LABEL, "Assemblage SKOS de " + conceptsLabel(conceptCount) + "…");
        }
        job.progress(conceptCount, Math.max(conceptCount, 1), I18n.tr("java.svc.assemblageSkosTermine", conceptsLabel(conceptCount)));
        throwIfCancelled(job);
        writeDocument(request, thesaurusId, format, document, conceptCount, true, job);
    }

    private void exportWholeSpecial(SelectionExportRequest request, String thesaurusId, String format, SelectionExportJob job) {
        exportSpecialCsv(request, thesaurusId, format, List.of(), job);
    }

    private void exportSpecialCsv(
            SelectionExportRequest request,
            String thesaurusId,
            String format,
            List<String> selectionIds,
            SelectionExportJob job
    ) {
        String lang = firstLanguage(request, thesaurusId);
        char delimiter = CsvDelimiterSupport.resolveDelimiter(request.csvDelimiter());
        boolean whole = request.wholeThesaurus() || selectionIds.isEmpty();
        job.enterPhase(1, "read", "Lire", I18n.tr("java.svc.lectureDonneesCsv"));
        job.progress(0, 1, I18n.tr("java.svc.lectureDonneesCsv"));
        throwIfCancelled(job);
        job.enterPhase(2, PHASE_BUILD, PHASE_BUILD_LABEL, I18n.tr("java.svc.constructionTableau"));
        byte[] csv;
        String ext = ".csv";
        if (FORMAT_CSV_ID.equals(format)) {
            List<String> groups = request.filterByGroup() ? request.groupIds() : null;
            csv = thesaurusCsvWriter.writeCsvById(thesaurusId, lang, groups, delimiter, whole ? null : selectionIds);
        } else if (FORMAT_CSV_DEPRECATED.equals(format)) {
            csv = thesaurusCsvWriter.writeCsvByDeprecated(thesaurusId, lang, delimiter, whole ? null : selectionIds);
        } else {
            String[][] matrix = csvStructuredPersistence.buildStructuredMatrix(thesaurusId, lang);
            csv = thesaurusCsvWriter.importTreeCsv(matrix, delimiter);
        }
        if (csv == null || csv.length == 0) {
            throw new IllegalStateException("Export CSV vide");
        }
        job.enterPhase(3, PHASE_WRITE, PHASE_FILE, I18n.tr("java.svc.ecritureCsv"));
        job.complete(
                csv,
                filename(request, thesaurusId, whole, ext),
                "text/csv",
                I18n.tr("java.svc.fichierCsvPret")
        );
    }

    private void exportZipByCollection(SelectionExportRequest request, String format, SelectionExportJob job)
            throws IOException {
        String thesaurusId = request.thesaurusId();
        job.enterPhase(1, "read", "Lire", I18n.tr("java.svc.exportArchiveParCollection"));
        job.progress(0, 1, I18n.tr("java.svc.lectureCollections"));
        StreamedContent streamed;
        List<String> groupIds = request.filterByGroup() ? request.groupIds() : List.of();
        if ("csv".equals(format)) {
            streamed = zipExportService.exportEachGroupAsCsvZip(
                    thesaurusId,
                    request.thesaurusTitle(),
                    CsvDelimiterSupport.resolveDelimiter(request.csvDelimiter()),
                    request.languageCodes(),
                    request.clearHtml(),
                    groupIds
            );
        } else {
            streamed = zipExportService.exportEachGroupAsSkosZip(
                    thesaurusId,
                    request.thesaurusTitle(),
                    format,
                    request.clearHtml(),
                    groupIds,
                    request.plainNotes()
            );
        }
        throwIfCancelled(job);
        job.enterPhase(3, PHASE_WRITE, PHASE_FILE, I18n.tr("java.svc.ecritureArchiveZip"));
        byte[] zip = readStreamed(streamed);
        job.complete(
                zip,
                filename(request, thesaurusId, true, ".zip"),
                "application/zip",
                I18n.tr("java.svc.archiveZipPrete")
        );
    }

    private void writeDocument(
            SelectionExportRequest request,
            String thesaurusId,
            String format,
            SKOSXmlDocument document,
            int conceptCount,
            boolean whole,
            SelectionExportJob job
    ) throws DocumentException, IOException {
        job.enterPhase(3, PHASE_WRITE, PHASE_FILE, I18n.tr("java.svc.ecriture", formatLabel(format), conceptsLabel(conceptCount)));
        throwIfCancelled(job);
        if (conceptCount > 0) {
            job.progress(conceptCount, conceptCount, I18n.tr("java.svc.ecriture", formatLabel(format), conceptsLabel(conceptCount)));
        } else {
            job.progress(0, 0, I18n.tr("java.svc.ecriture2", formatLabel(format)));
        }
        if ("csv".equals(format)) {
            completeCsv(request, thesaurusId, document, job, conceptCount, whole);
            return;
        }
        if ("pdf".equals(format)) {
            completePdf(request, thesaurusId, document, job, conceptCount, whole);
            return;
        }
        var resolved = SkosRdfFormatSupport.resolveExportFormat(format);
        document.setPlainNotes(request.plainNotes());
        var result = conceptSkosExportService.serialize(document, thesaurusId, List.of(), format);
        job.complete(
                result.content(),
                filename(request, thesaurusId, whole, resolved.extension()),
                result.contentType(),
                "Fichier " + formatLabel(format) + " prêt · " + conceptsLabel(conceptCount)
        );
    }

    private SKOSXmlDocument buildSelectionDocument(
            String thesaurusId,
            List<String> ids,
            boolean clearHtml,
            SelectionExportJob job
    ) {
        return conceptSkosExportService.buildDocument(thesaurusId, ids, (done, total) -> {
            throwIfCancelled(job);
            int safeTotal = Math.max(1, total);
            if (done <= 0) {
                job.progress(0, safeTotal, PHASE_LOAD_PREFIX + conceptsLabel(safeTotal) + PHASE_LOAD_SUFFIX);
                return;
            }
            if (job.getPhaseIndex() < 2) {
                job.enterPhase(2, PHASE_BUILD, PHASE_BUILD_LABEL, "Construction SKOS de " + conceptsLabel(safeTotal) + "…");
            }
            String currentId = done <= ids.size() ? ids.get(done - 1) : "";
            job.progress(done, safeTotal, "Concept " + done + " / " + safeTotal
                    + (StringUtils.isBlank(currentId) ? "" : " · " + currentId));
        }, clearHtml);
    }

    private void completeCsv(
            SelectionExportRequest request,
            String thesaurusId,
            SKOSXmlDocument document,
            SelectionExportJob job,
            int conceptCount,
            boolean whole
    ) {
        List<NodeLangTheso> languages = resolveCsvLanguages(thesaurusId, request.languageCodes());
        if (languages.isEmpty()) {
            throw new IllegalStateException(I18n.tr("java.svc.aucuneLangueDisponiblePourExportCsv"));
        }
        char delimiter = CsvDelimiterSupport.resolveDelimiter(request.csvDelimiter());
        byte[] csv = thesaurusCsvWriter.writeCsv(document, languages, delimiter);
        if (csv == null || csv.length == 0) {
            throw new IllegalStateException("Export CSV vide");
        }
        job.complete(
                csv,
                filename(request, thesaurusId, whole, ".csv"),
                "text/csv",
                I18n.tr("java.svc.fichierCsvPret2", conceptsLabel(conceptCount))
        );
    }

    private void completePdf(
            SelectionExportRequest request,
            String thesaurusId,
            SKOSXmlDocument document,
            SelectionExportJob job,
            int conceptCount,
            boolean whole
    ) throws DocumentException, IOException {
        String lang1 = StringUtils.defaultIfBlank(request.language1(), firstLanguage(request, thesaurusId));
        if (StringUtils.isBlank(lang1)) {
            throw new IllegalStateException("Langue principale manquante");
        }
        boolean hierarchical = !"alphabetical".equalsIgnoreCase(request.pdfType())
                && !"alphabétique".equalsIgnoreCase(request.pdfType());
        ThesaurusPdfExportType type = hierarchical
                ? ThesaurusPdfExportType.HIERARCHIQUE
                : ThesaurusPdfExportType.ALPHABETIQUE;
        byte[] pdf = thesaurusPdfWriter.createPdfFile(
                document,
                lang1,
                StringUtils.defaultString(request.language2()),
                type,
                request.includeImages()
        );
        if (pdf == null || pdf.length == 0) {
            throw new IllegalStateException("Export PDF vide");
        }
        job.complete(
                pdf,
                filename(request, thesaurusId, whole, ".pdf"),
                "application/pdf",
                I18n.tr("java.svc.fichierPdfPret", conceptsLabel(conceptCount))
        );
    }

    List<String> resolveConceptIds(String thesaurusId, List<String> selectedIds, boolean includeDescendants) {
        Set<String> ids = new LinkedHashSet<>();
        if (selectedIds != null) {
            selectedIds.stream().filter(StringUtils::isNotBlank).forEach(ids::add);
        }
        if (includeDescendants && !ids.isEmpty()) {
            ids.addAll(conceptQueryRepository.findDescendantConceptIds(thesaurusId, ids));
        }
        return new ArrayList<>(ids);
    }

    private static void validateOptions(SelectionExportRequest request) {
        if (request.filterByGroup() && request.groupIds().isEmpty()) {
            throw new IllegalStateException(I18n.tr("java.svc.choisissezAuMoinsCollection"));
        }
    }

    private List<String> applyGroupFilter(String thesaurusId, List<String> ids, SelectionExportRequest request) {
        if (!request.filterByGroup()) {
            return ids;
        }
        List<String> inGroups = conceptQueryRepository.findConceptIdsInGroups(thesaurusId, request.groupIds());
        if (inGroups.isEmpty()) {
            return List.of();
        }
        Set<String> allowed = new LinkedHashSet<>(inGroups);
        return ids.stream().filter(allowed::contains).toList();
    }

    private List<NodeLangTheso> resolveCsvLanguages(String thesaurusId, List<String> selectedCodes) {
        String workLang = toolboxPreferencePersistence.getWorkLanguage(thesaurusId);
        List<NodeLangTheso> used = toolboxThesaurusPersistence.loadUsedLanguages(thesaurusId, workLang);
        if (used == null || used.isEmpty()) {
            return List.of();
        }
        if (selectedCodes == null || selectedCodes.isEmpty()) {
            return used;
        }
        Set<String> wanted = new LinkedHashSet<>();
        selectedCodes.stream().filter(StringUtils::isNotBlank).map(code -> code.toLowerCase(Locale.ROOT)).forEach(wanted::add);
        List<NodeLangTheso> filtered = used.stream()
                .filter(lang -> lang.getCode() != null && wanted.contains(lang.getCode().toLowerCase(Locale.ROOT)))
                .toList();
        return filtered.isEmpty() ? used : filtered;
    }

    private String firstLanguage(SelectionExportRequest request, String thesaurusId) {
        if (StringUtils.isNotBlank(request.language1())) {
            return request.language1();
        }
        if (!request.languageCodes().isEmpty()) {
            return request.languageCodes().get(0);
        }
        String workLang = toolboxPreferencePersistence.getWorkLanguage(thesaurusId);
        var langs = toolboxThesaurusPersistence.loadUsedLanguages(thesaurusId, workLang);
        if (langs != null && !langs.isEmpty() && langs.get(0).getCode() != null) {
            return langs.get(0).getCode();
        }
        return workLang;
    }

    private static String filename(SelectionExportRequest request, String thesaurusId, boolean whole, String extension) {
        return SelectionExportFileNames.build(request.thesaurusTitle(), thesaurusId, whole, extension);
    }

    private static byte[] readStreamed(StreamedContent streamed) throws IOException {
        if (streamed == null || streamed.getStream() == null) {
            throw new IllegalStateException("Export ZIP vide");
        }
        try (InputStream input = streamed.getStream().get();
             var output = new ByteArrayOutputStream()) {
            input.transferTo(output);
            return output.toByteArray();
        }
    }

    private static void throwIfCancelled(SelectionExportJob job) {
        if (job.isCancelRequested() || Thread.currentThread().isInterrupted()) {
            throw new ExportCancelledException();
        }
    }

    static int countIds(List<String> ids) {
        if (ids == null) {
            return 0;
        }
        return (int) ids.stream().filter(StringUtils::isNotBlank).distinct().count();
    }

    static String conceptsLabel(int count) {
        return count + " concept" + (count > 1 ? "s" : "");
    }

    static String normalizeFormat(String formatCode) {
        String code = formatCode == null ? "" : formatCode.trim().toLowerCase(Locale.ROOT);
        return switch (code) {
            case FORMAT_JSONLD, "json-ld" -> FORMAT_JSONLD;
            case "json" -> "json";
            case FORMAT_TURTLE, "ttl" -> FORMAT_TURTLE;
            case "csv", "csv-full" -> "csv";
            case FORMAT_CSV_ID, "csv_id", "csvid" -> FORMAT_CSV_ID;
            case FORMAT_CSV_STRUCTURED, "csv_struc", "csv-struc" -> FORMAT_CSV_STRUCTURED;
            case FORMAT_CSV_DEPRECATED, "deprecated" -> FORMAT_CSV_DEPRECATED;
            case "pdf" -> "pdf";
            default -> "rdf";
        };
    }

    static String formatLabel(String format) {
        return switch (format == null ? "" : format) {
            case FORMAT_JSONLD -> "JSON-LD";
            case "json" -> "JSON";
            case FORMAT_TURTLE -> "Turtle";
            case "csv" -> "CSV";
            case FORMAT_CSV_ID -> I18n.tr("java.svc.csvReduit");
            case FORMAT_CSV_STRUCTURED -> I18n.tr("picker.import.csvStructured");
            case FORMAT_CSV_DEPRECATED -> I18n.tr("java.svc.csvDeprecies");
            case "pdf" -> "PDF";
            default -> "RDF/XML";
        };
    }

    static String publicError(Throwable ex) {
        String message = ex == null ? null : ex.getMessage();
        if (StringUtils.isBlank(message)) {
            return I18n.tr("java.svc.exportImpossible");
        }
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("thésaurus")
                || lower.contains("concept")
                || lower.contains("langue")
                || lower.contains("collection")
                || lower.contains("préférence")
                || lower.contains("uri")
                || lower.contains("csv")
                || lower.contains("pdf")
                || lower.contains("vide")
                || lower.contains("zip")) {
            return message;
        }
        return I18n.tr("java.svc.exportImpossible");
    }

    private static boolean isSkosOrCsvFull(String format) {
        return "csv".equals(format) || "rdf".equals(format) || FORMAT_JSONLD.equals(format)
                || "json".equals(format) || FORMAT_TURTLE.equals(format);
    }

    private static boolean isSelectionDocumentFormat(String format) {
        return isSkosOrCsvFull(format) || "pdf".equals(format);
    }

    static final class ExportCancelledException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
