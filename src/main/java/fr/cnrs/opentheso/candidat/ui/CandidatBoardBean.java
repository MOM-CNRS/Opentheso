package fr.cnrs.opentheso.candidat.ui;

import fr.cnrs.opentheso.models.candidats.CandidatDto;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.candidat.model.CandidatBoardItem;
import fr.cnrs.opentheso.candidat.model.CandidatStatusCode;
import fr.cnrs.opentheso.candidat.policy.CandidatAccessPolicy;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.candidat.service.CandidatExportService;
import fr.cnrs.opentheso.candidat.service.CandidatProcessService;
import fr.cnrs.opentheso.candidat.service.CandidatReadService;
import fr.cnrs.opentheso.concept.io.service.ImportIdentifiers;
import fr.cnrs.opentheso.candidat.service.CandidatSkosImportService;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.session.ThesaurusPreferencesProvider;
import fr.cnrs.opentheso.shared.time.Dates;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.models.skosapi.SKOSResource;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Tableau de bord V2 : propositions en cours, acceptées et rejetées.
 */
@Named("candidatBoardBean")
@ViewScoped
@RequiredArgsConstructor
public class CandidatBoardBean implements Serializable {

    private static final String TAB_PENDING = "attente";
    private static final String TAB_ACCEPTED = "insere";
    private static final String TAB_REJECTED = "rejete";
    private static final String IMPORT_SKOS = "skos";
    private static final String IMPORT_CSV = "csv";
    private static final String IMPORT_IDS_GENERATE = "generate";
    private static final String IMPORT_IDS_KEEP = "keep";
    private static final int IMPORT_MISSING_SHOWN = 8;
    private static final int IMPORT_SAMPLE_SIZE = 3;

    private final transient ThesaurusViewBean thesaurusViewBean;
    private final transient CandidatReadService candidatReadService;
    private final transient CandidatProcessService candidatProcessService;
    private final transient CandidatExportService candidatExportService;
    private final transient CandidatSkosImportService candidatSkosImportService;
    private final transient CandidatAccessPolicy candidatAccessPolicy;
    private final transient ThesaurusPreferencesProvider thesaurusPreferencesProvider;
    private final transient ThesaurusContext thesaurusContext;
    private final transient UserSession userSession;
    private final transient RightsService rightsService;
    private final transient LocaleBean localeBean;
    private boolean loaded;

    @Getter
    @Setter
    private String activeTab = TAB_PENDING;
    @Getter
    @Setter
    private String searchTerm = "";
    @Getter
    @Setter
    private boolean mineOnly;
    @Getter
    private final Set<String> selectedIds = new LinkedHashSet<>();
    @Getter
    @Setter
    private String selectId;
    @Getter
    @Setter
    private String batchMessage = "";
    @Getter
    @Setter
    private String exportFormat = "rdf";
    @Getter
    @Setter
    private transient Part importUpload;
    /** Fenêtre d'import : onglet « skos » ou « csv ». */
    @Getter
    @Setter
    private String importMode = IMPORT_SKOS;
    /** Séparateur CSV : 0 virgule, 1 point-virgule, 2 tabulation. */
    @Getter
    @Setter
    private int importDelimiter;
    private byte[] importBytes;
    @Getter
    private String importFileName = "";
    @Getter
    private int importCount;
    @Getter
    private int importIgnored;
    @Getter
    private List<String> importSample = Collections.emptyList();
    @Getter
    private String importError = "";
    @Getter
    private String importWarning = "";
    /** Identifiants des nouveaux candidats : « generate » (règle du thésaurus) ou « keep » (ceux du fichier). */
    @Getter
    @Setter
    private String importIdMode = IMPORT_IDS_GENERATE;
    @Getter
    private ImportIdentifiers.Plan importPlan = ImportIdentifiers.Plan.empty();
    @Getter
    @Setter
    private String adminBatchMessage = "";
    private List<CandidatBoardItem> pending = Collections.emptyList();
    private List<CandidatBoardItem> accepted = Collections.emptyList();
    private List<CandidatBoardItem> rejected = Collections.emptyList();
    private int pendingCount;
    private int acceptedCount;
    private int rejectedCount;
    private int pendingTotal;
    private int acceptedTotal;
    private int rejectedTotal;
    private static final List<Integer> PAGE_SIZE_OPTIONS = List.of(10, 20, 50, 100);
    private int pageSize = 20;
    private int pendingPage;
    private int acceptedPage;
    private int rejectedPage;
    @Getter
    private int badgeCount;
    private String notice = "";
    private boolean noticeError;
    private String noticeToken = "";
    private boolean noticeConsumed;

    public void load() {
        loaded = false;
        ensureLoaded();
        badgeCount = badgeFor(pendingTotal);
    }

    /**
     * Bouton du rail et accès à la vue : thésaurus ouvert, et administrateur du projet
     * ou membre qui peut contribuer (manager, contributeur), en lecture seule pour ces derniers.
     */
    public boolean isBoardLinkVisible() {
        return canViewBoard(currentThesaurusId());
    }

    private boolean canViewBoard(String thesaurusId) {
        return StringUtils.isNotBlank(thesaurusId)
                && (rightsService.isAdminOfThesaurusProject(userSession, thesaurusId)
                    || candidatAccessPolicy.canViewBoard(userSession, thesaurusId));
    }

    /** Le compteur du bouton signale les candidats à traiter : seulement pour ceux qui les traitent. */
    private int badgeFor(int pending) {
        return isCanProcess() ? pending : 0;
    }

    /**
     * Pré-rendu de la vue. Un ajax qui ne touche pas le badge ne relance pas le comptage.
     */
    public void refreshBadgeForRender() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces != null && faces.getPartialViewContext().isAjaxRequest()) {
            var renderIds = faces.getPartialViewContext().getRenderIds();
            boolean updatesBadge = renderIds == null || renderIds.isEmpty();
            if (renderIds != null) {
                for (String id : renderIds) {
                    if (id != null && ("@all".equals(id) || id.contains("previewCandBadge"))) {
                        updatesBadge = true;
                        break;
                    }
                }
            }
            if (!updatesBadge) {
                return;
            }
        }
        refreshBadgeCount();
    }

    /**
     * Compteur du bouton, sans charger les trois listes.
     */
    public void refreshBadgeCount() {
        if (loaded) {
            badgeCount = badgeFor(pendingTotal);
            return;
        }
        String thesaurusId = currentThesaurusId();
        if (!isBoardLinkVisible()) {
            badgeCount = 0;
            return;
        }
        if (!isCanProcess()) {
            badgeCount = 0;
            return;
        }
        try {
            badgeCount = candidatReadService.countByStatus(thesaurusId, CandidatStatusCode.PENDING);
        } catch (RuntimeException ex) {
            badgeCount = 0;
        }
    }

    public void openBoard() {
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null || facesContext.getResponseComplete()) {
            return;
        }
        ExternalContext context = facesContext.getExternalContext();
        String id = currentThesaurusId();
        StringBuilder url = new StringBuilder(context.getRequestContextPath())
                .append("/candidat/candidats.xhtml");
        if (StringUtils.isNotBlank(id)) {
            url.append("?idt=").append(URLEncoder.encode(id, StandardCharsets.UTF_8));
        }
        try {
            context.redirect(url.toString());
        } catch (IOException ignored) {
            // La page courante reste affichée.
        }
    }

    private void redirectWithNotice(String message, boolean error) {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null || faces.getResponseComplete()) {
            return;
        }
        ExternalContext context = faces.getExternalContext();
        context.getSessionMap().put("candBoardNotice", StringUtils.defaultString(message));
        context.getSessionMap().put("candBoardNoticeError", error);
        String id = currentThesaurusId();
        StringBuilder url = new StringBuilder(context.getRequestContextPath())
                .append("/candidat/candidats.xhtml");
        if (StringUtils.isNotBlank(id)) {
            url.append("?idt=").append(URLEncoder.encode(id, StandardCharsets.UTF_8));
        }
        try {
            context.redirect(url.toString());
        } catch (IOException ignored) {
            notice = StringUtils.defaultString(message);
            noticeError = error;
            noticeToken = String.valueOf(System.currentTimeMillis());
        }
    }

    /*
     * Message laissé en session avant la redirection (accepter, rejeter, réactiver, importer).
     * Lu au premier affichage : l'action de vue load(...) ne suffit pas, elle n'est pas toujours exécutée.
     */
    public String getNotice() {
        consumeBoardNoticeOnce();
        return notice;
    }

    public boolean isNoticeError() {
        consumeBoardNoticeOnce();
        return noticeError;
    }

    public String getNoticeToken() {
        consumeBoardNoticeOnce();
        return noticeToken;
    }

    private void consumeBoardNoticeOnce() {
        if (!noticeConsumed) {
            consumeBoardNotice();
        }
    }

    private void consumeBoardNotice() {
        noticeConsumed = true;
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null) {
            return;
        }
        var session = faces.getExternalContext().getSessionMap();
        Object message = session.remove("candBoardNotice");
        Object error = session.remove("candBoardNoticeError");
        if (message == null || StringUtils.isBlank(message.toString())) {
            return;
        }
        notice = message.toString().trim();
        noticeError = Boolean.TRUE.equals(error);
        noticeToken = String.valueOf(System.currentTimeMillis());
    }

    private String currentThesaurusId() {
        String fromView = thesaurusViewBean == null ? null : StringUtils.trimToNull(thesaurusViewBean.getId());
        if (fromView != null) {
            return fromView;
        }
        return StringUtils.trimToNull(thesaurusContext.resolveThesaurusId());
    }

    public void load(String thesaurusId) {
        loaded = false;
        reload(thesaurusId, thesaurusViewBean.getSelectedLang());
        loaded = true;
        badgeCount = badgeFor(pendingTotal);
        consumeBoardNotice();
    }

    public void search() {
        load();
    }

    public void toggleMine() {
        load();
    }

    public boolean isCanProcess() {
        return candidatAccessPolicy.canProcess(userSession, thesaurusViewBean.getId());
    }

    public boolean isCanImport() {
        return candidatAccessPolicy.canImport(userSession, thesaurusViewBean.getId());
    }

    public boolean isCanExport() {
        return candidatAccessPolicy.canExport(userSession, thesaurusViewBean.getId());
    }

    public void toggleSelect(String conceptId) {
        if (StringUtils.isBlank(conceptId)) {
            return;
        }
        if (!selectedIds.add(conceptId)) {
            selectedIds.remove(conceptId);
        }
    }

    public void toggleSelected() {
        toggleSelect(selectId);
        selectId = null;
    }

    public boolean isSelected(String conceptId) {
        return StringUtils.isNotBlank(conceptId) && selectedIds.contains(conceptId);
    }

    public boolean isHasSelection() {
        return !selectedIds.isEmpty();
    }

    public boolean isHasPendingSelection() {
        return selectedIn(pending);
    }

    public boolean isHasRejectedSelection() {
        return selectedIn(rejected);
    }

    public void acceptSelected() {
        if (!isCanProcess()) {
            return;
        }
        List<CandidatDto> candidates = loadSelectedPending();
        if (candidates.isEmpty()) {
            redirectWithNotice(localeBean.getMsg("candidat.board.acceptSelected"), true);
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            return;
        }
        String thesaurusId = thesaurusViewBean.getId();
        String lang = StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr");
        candidatProcessService.prepareCandidatesForAccept(candidates, thesaurusId, lang);
        var preferences = thesaurusPreferencesProvider.findPreferences(thesaurusId).orElse(null);
        CandidatDto failed = candidatProcessService.acceptCandidatesBatch(
                candidates,
                resolveBatchMessage(),
                userId,
                userSession.getCurrentUsername(),
                preferences
        );
        if (failed != null) {
            String detail = StringUtils.defaultIfBlank(failed.getNomPref(), failed.getIdConcepte());
            if (!candidatProcessService.hasDefinition(failed.getIdThesaurus(), failed.getIdConcepte())) {
                redirectWithNotice(localeBean.getMsg("candidat.validate.needDefinition")
                        + (StringUtils.isBlank(detail) ? "" : " : " + detail), true);
            } else {
                redirectWithNotice(localeBean.getMsg("candidat.insertError")
                        + " : " + detail, true);
            }
            return;
        }
        notifyCreatorsAccepted(candidates);
        selectedIds.clear();
        batchMessage = "";
        adminBatchMessage = "";
        redirectWithNotice(localeBean.getMsg("candidat.board.acceptOk"), false);
    }

    public void rejectSelected() {
        if (!isCanProcess()) {
            return;
        }
        List<CandidatDto> candidates = loadSelectedPending();
        if (candidates.isEmpty()) {
            redirectWithNotice(localeBean.getMsg("candidat.board.rejectSelected"), true);
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            return;
        }
        CandidatDto failed = candidatProcessService.rejectCandidatesBatch(
                candidates,
                resolveBatchMessage(),
                userId,
                userSession.getCurrentUsername()
        );
        if (failed != null) {
            redirectWithNotice(localeBean.getMsg("candidat.rejectError")
                    + " : " + failed.getNomPref(), true);
            return;
        }
        notifyCreatorsRejected(candidates);
        selectedIds.clear();
        batchMessage = "";
        adminBatchMessage = "";
        redirectWithNotice(localeBean.getMsg("candidat.board.rejectOk"), false);
    }

    public void reopenSelected() {
        if (!isCanProcess()) {
            return;
        }
        List<CandidatDto> candidates = loadSelectedRejected();
        if (candidates.isEmpty()) {
            MessageUtils.showWarnMessage(localeBean.getMsg("candidat.board.reopenSelected"));
            return;
        }
        CandidatDto failed = candidatProcessService.reactivateCandidatesBatch(candidates);
        selectedIds.clear();
        if (failed == null) {
            activeTab = TAB_PENDING;
        }
        load(thesaurusViewBean.getId());
        if (failed != null) {
            String detail = StringUtils.defaultIfBlank(failed.getNomPref(), failed.getIdConcepte());
            MessageUtils.showErrorMessage(localeBean.getMsg("candidat.reactivateError")
                    + (StringUtils.isBlank(detail) ? "" : " : " + detail));
            return;
        }
        MessageUtils.showInformationMessage(localeBean.getMsg("candidat.reactivateOk"));
    }

    public void exportCandidates() {
        if (!isCanExport()) {
            return;
        }
        List<CandidatDto> toExport = loadVisibleCandidates();
        if (toExport.isEmpty()) {
            MessageUtils.showWarnMessage(localeBean.getMsg("candidat.exportError"));
            return;
        }
        byte[] csv = candidatProcessService.exportProcessedCandidatesCsv(toExport);
        if (csv == null || csv.length == 0) {
            MessageUtils.showWarnMessage(localeBean.getMsg("candidat.exportError"));
            return;
        }
        try {
            FacesContext faces = FacesContext.getCurrentInstance();
            if (faces == null) {
                return;
            }
            HttpServletResponse response = (HttpServletResponse) faces.getExternalContext().getResponse();
            response.reset();
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("text/csv;charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=\"candidats.csv\"");
            try (OutputStream out = response.getOutputStream()) {
                out.write(csv);
                out.flush();
            }
            faces.responseComplete();
        } catch (Exception ex) {
            MessageUtils.showErrorMessage(
                    ex.getMessage() != null ? ex.getMessage() : localeBean.getMsg("candidat.exportError"));
        }
    }

    /** Fichier choisi dans la fenêtre d'import : lecture et comptage, sans rien écrire. */
    public void analyzeImport() {
        byte[] bytes = null;
        String name = "";
        try {
            if (importUpload != null && importUpload.getSize() > 0) {
                try (InputStream in = importUpload.getInputStream()) {
                    bytes = in.readAllBytes();
                }
                name = submittedName(importUpload);
            }
        } catch (IOException e) {
            clearImportAnalysis();
            importError = I18n.tr("candidat.import.readFailed", StringUtils.defaultString(e.getMessage()));
            return;
        }
        if (bytes == null) {
            analyzeImportBytes();
            return;
        }
        importBytes = bytes;
        importFileName = name;
        if (IMPORT_CSV.equals(importMode)) {
            importDelimiter = guessDelimiter(bytes);
        }
        analyzeImportBytes();
    }

    /** Relecture du fichier déjà choisi (changement d'onglet ou de séparateur). */
    public void reanalyzeImport() {
        analyzeImportBytes();
    }

    /** Changement d'onglet : le fichier choisi ne correspond plus au format attendu. */
    public void clearImportFile() {
        importBytes = null;
        importFileName = "";
        clearImportAnalysis();
    }

    public boolean isImportGenerateIds() {
        return !IMPORT_IDS_KEEP.equals(importIdMode);
    }

    /** Identifiants introuvables cités par le fichier, pour l'aperçu (les premiers seulement). */
    public String getImportMissingShown() {
        List<String> missing = importPlan.missingIds();
        String shown = String.join(", ", missing.subList(0, Math.min(missing.size(), IMPORT_MISSING_SHOWN)));
        return missing.size() > IMPORT_MISSING_SHOWN ? shown + "…" : shown;
    }

    public boolean isImportReady() {
        return importCount > 0 && StringUtils.isBlank(importError);
    }

    public void resetImport() {
        clearImportFile();
        importDelimiter = 0;
        importMode = IMPORT_SKOS;
        importIdMode = IMPORT_IDS_GENERATE;
    }

    /** Crée les candidats du fichier (statut en attente) puis recharge le tableau sur l'onglet « En attente ». */
    public void runImport() {
        String thesaurusId = currentThesaurusId();
        Integer userId = userSession == null ? null : userSession.getCurrentUserId();
        if (!isCanImport() || thesaurusId == null || userId == null) {
            redirectWithNotice(localeBean.getMsg("candidat.import.denied"), true);
            return;
        }
        SKOSXmlDocument document;
        clearImportAnalysis();
        try {
            document = readImportDocument();
        } catch (Exception e) {
            redirectWithNotice(I18n.tr("candidat.import.readFailed", StringUtils.defaultString(e.getMessage())), true);
            return;
        }
        if (StringUtils.isNotBlank(importError)) {
            redirectWithNotice(importError, true);
            return;
        }
        if (document == null || document.getConceptList() == null || document.getConceptList().isEmpty()) {
            redirectWithNotice(localeBean.getMsg("candidat.import.none"), true);
            return;
        }
        CandidatSkosImportService.ImportResult result;
        try {
            result = candidatSkosImportService.importCandidates(document, thesaurusId, userId,
                    importSourceLang(thesaurusId), isImportGenerateIds());
        } catch (Exception e) {
            redirectWithNotice(I18n.tr("candidat.import.failed", StringUtils.defaultString(e.getMessage())), true);
            return;
        }
        String message = result.created() == 1
                ? localeBean.getMsg("candidat.import.doneOne")
                : I18n.tr("candidat.import.doneMany", result.created());
        if (result.skipped() > 0) {
            message += " " + I18n.tr("candidat.import.skipped", result.skipped());
        }
        resetImport();
        activeTab = TAB_PENDING;
        loaded = false;
        redirectWithNotice(message, result.created() == 0);
    }

    void analyzeImportBytes() {
        clearImportAnalysis();
        if (importBytes == null || importBytes.length == 0) {
            return;
        }
        if (importFormat(importFileName) < 0) {
            importError = I18n.tr("candidat.import.badType", importFileName);
            return;
        }
        try {
            SKOSXmlDocument document = readImportDocument();
            List<SKOSResource> concepts = document == null || document.getConceptList() == null
                    ? List.of() : document.getConceptList();
            importCount = concepts.size();
            String lang = StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr");
            importSample = concepts.stream()
                    .map(r -> CandidatSkosImportService.preferredLabel(r, lang))
                    .filter(StringUtils::isNotBlank)
                    .limit(IMPORT_SAMPLE_SIZE)
                    .toList();
            if (importCount == 0 && StringUtils.isBlank(importError)) {
                importError = localeBean.getMsg("candidat.import.none");
            }
            String thesaurusId = currentThesaurusId();
            if (importCount > 0 && thesaurusId != null) {
                var plan = candidatSkosImportService.planImport(document, thesaurusId, isImportGenerateIds());
                importPlan = plan == null ? ImportIdentifiers.Plan.empty() : plan;
            }
        } catch (Exception e) {
            importCount = 0;
            importError = I18n.tr("candidat.import.readFailed", StringUtils.defaultString(e.getMessage()));
        }
    }

    void setImportFile(String fileName, byte[] bytes) {
        importFileName = StringUtils.defaultString(fileName);
        importBytes = bytes;
    }

    private SKOSXmlDocument readImportDocument() throws IOException {
        if (importBytes == null || importBytes.length == 0) {
            return null;
        }
        int format = importFormat(importFileName);
        if (format < 0) {
            throw new IOException(I18n.tr("candidat.import.badType", importFileName));
        }
        if (IMPORT_CSV.equals(importMode)) {
            var csv = candidatSkosImportService.loadCsvFile(importBytes, delimiterChar(importDelimiter));
            importIgnored = csv.ignoredRows();
            importWarning = csv.warning();
            if (csv.noLabels()) {
                importError = localeBean.getMsg("concept.csvSepFailed");
            } else if (StringUtils.isNotBlank(csv.error())) {
                importError = csv.error();
            }
            return csv.document();
        }
        StringBuilder errors = new StringBuilder();
        var skos = candidatSkosImportService.loadSkosFile(new ByteArrayInputStream(importBytes), format,
                StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr"), errors);
        if (errors.length() > 0) {
            importWarning = errors.toString().trim();
        }
        return skos.document();
    }

    /**
     * Format attendu selon l'onglet et l'extension : en SKOS 0 RDF/XML, 1 JSON-LD, 2 Turtle, 3 RDF/JSON ;
     * en CSV 0. -1 si le fichier ne correspond pas à l'onglet.
     */
    int importFormat(String fileName) {
        String name = StringUtils.defaultString(fileName).toLowerCase(Locale.ROOT);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
        if (IMPORT_CSV.equals(importMode)) {
            return Set.of("csv", "tsv", "txt").contains(ext) ? 0 : -1;
        }
        return switch (ext) {
            case "rdf", "xml", "owl" -> 0;
            case "jsonld", "json" -> 1;
            case "ttl" -> 2;
            case "rj" -> 3;
            default -> -1;
        };
    }

    /** Séparateur le plus fréquent sur la ligne d'en-tête. */
    static int guessDelimiter(byte[] bytes) {
        String text = new String(bytes, 0, Math.min(bytes.length, 4096), StandardCharsets.UTF_8);
        int end = text.indexOf('\n');
        String header = end < 0 ? text : text.substring(0, end);
        long commas = header.chars().filter(c -> c == ',').count();
        long semicolons = header.chars().filter(c -> c == ';').count();
        long tabs = header.chars().filter(c -> c == '\t').count();
        if (tabs > commas && tabs > semicolons) {
            return 2;
        }
        return semicolons > commas ? 1 : 0;
    }

    private static char delimiterChar(int delimiter) {
        return switch (delimiter) {
            case 1 -> ';';
            case 2 -> '\t';
            default -> ',';
        };
    }

    private String importSourceLang(String thesaurusId) {
        String lang = thesaurusPreferencesProvider.findPreferences(thesaurusId)
                .map(p -> p.getSourceLang())
                .orElse(null);
        return StringUtils.defaultIfBlank(lang, StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr"));
    }

    private void clearImportAnalysis() {
        importCount = 0;
        importIgnored = 0;
        importSample = Collections.emptyList();
        importError = "";
        importWarning = "";
        importPlan = ImportIdentifiers.Plan.empty();
    }

    private static String submittedName(Part part) {
        String name = StringUtils.defaultString(part.getSubmittedFileName());
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return slash >= 0 ? name.substring(slash + 1) : name;
    }

    public List<CandidatBoardItem> getPending() {
        ensureLoaded();
        return pending;
    }

    public List<CandidatBoardItem> getAccepted() {
        ensureLoaded();
        return accepted;
    }

    public List<CandidatBoardItem> getRejected() {
        ensureLoaded();
        return rejected;
    }

    public int getPendingCount() {
        ensureLoaded();
        return pendingCount;
    }

    public int getAcceptedCount() {
        ensureLoaded();
        return acceptedCount;
    }

    public int getRejectedCount() {
        ensureLoaded();
        return rejectedCount;
    }

    public int getPendingTotal() {
        ensureLoaded();
        return pendingTotal;
    }

    public int getAcceptedTotal() {
        ensureLoaded();
        return acceptedTotal;
    }

    public int getRejectedTotal() {
        ensureLoaded();
        return rejectedTotal;
    }

    public boolean isLoggedIn() {
        return userSession != null && userSession.isLoggedIn();
    }

    public boolean isCanCreate() {
        return candidatAccessPolicy.canCreate(userSession, thesaurusViewBean.getId());
    }

    public boolean isExportEnabled() {
        ensureLoaded();
        return switch (StringUtils.defaultString(activeTab)) {
            case TAB_ACCEPTED -> accepted != null && !accepted.isEmpty();
            case TAB_REJECTED -> rejected != null && !rejected.isEmpty();
            default -> pending != null && !pending.isEmpty();
        };
    }

    public boolean isCapped(String tab) {
        ensureLoaded();
        int shown = itemsFor(tab).size();
        int total = countFor(tab);
        return total > shown;
    }

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        reload(thesaurusViewBean.getId(), thesaurusViewBean.getSelectedLang());
        loaded = true;
    }

    private void reload(String thesaurusId, String lang) {
        pendingPage = 0;
        acceptedPage = 0;
        rejectedPage = 0;
        if (!canViewBoard(thesaurusId)) {
            pending = Collections.emptyList();
            accepted = Collections.emptyList();
            rejected = Collections.emptyList();
            pendingCount = 0;
            acceptedCount = 0;
            rejectedCount = 0;
            pendingTotal = 0;
            acceptedTotal = 0;
            rejectedTotal = 0;
            return;
        }
        lang = StringUtils.defaultIfBlank(lang, "fr");
        String query = StringUtils.trimToNull(searchTerm);

        Integer userId = mineOnly && isLoggedIn() ? userSession.getCurrentUserId() : null;
        pending = mapList(
                candidatReadService.searchAllByStatus(thesaurusId, lang, CandidatStatusCode.PENDING, query),
                "candidat",
                userId
        );
        accepted = mapList(
                candidatReadService.searchAllByStatus(thesaurusId, lang, CandidatStatusCode.ACCEPTED, query),
                "concept",
                userId
        );
        rejected = mapList(
                candidatReadService.searchAllByStatus(thesaurusId, lang, CandidatStatusCode.REJECTED, query),
                "candidat",
                userId
        );

        pendingCount = pending.size();
        acceptedCount = accepted.size();
        rejectedCount = rejected.size();
        if (StringUtils.isNotBlank(query) || mineOnly) {
            pendingTotal = pendingCount;
            acceptedTotal = acceptedCount;
            rejectedTotal = rejectedCount;
            return;
        }
        pendingTotal = candidatReadService.countByStatus(thesaurusId, CandidatStatusCode.PENDING);
        acceptedTotal = candidatReadService.countByStatus(thesaurusId, CandidatStatusCode.ACCEPTED);
        rejectedTotal = candidatReadService.countByStatus(thesaurusId, CandidatStatusCode.REJECTED);
    }

    private List<CandidatBoardItem> mapList(List<CandidatDto> source, String openType, Integer userId) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return source.stream()
                .filter(dto -> userId == null || dto.getCreatedById() == userId)
                .map(dto -> toItem(dto, openType))
                .toList();
    }

    private CandidatBoardItem toItem(CandidatDto dto, String openType) {
        String title = StringUtils.defaultIfBlank(dto.getNomPref(), dto.getIdConcepte());
        String author = StringUtils.defaultIfBlank(dto.getCreatedBy(), "—");
        String date = formatDate(Dates.toInstant(dto.getCreationDate()));
        String meta = StringUtils.isBlank(date) ? author : author + " · " + date;
        int up = Math.max(0, dto.getNbrVote());
        int down = Math.max(0, dto.getNbrDownVote());
        return new CandidatBoardItem(
                dto.getIdConcepte(),
                title,
                meta,
                "+" + up + " −" + down,
                openType
        );
    }

    private List<CandidatDto> loadVisibleCandidates() {
        String thesaurusId = thesaurusViewBean.getId();
        String lang = StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr");
        boolean pendingTab = !TAB_ACCEPTED.equals(activeTab) && !TAB_REJECTED.equals(activeTab);
        int status = switch (StringUtils.defaultString(activeTab)) {
            case TAB_ACCEPTED -> CandidatStatusCode.ACCEPTED;
            case TAB_REJECTED -> CandidatStatusCode.REJECTED;
            default -> CandidatStatusCode.PENDING;
        };
        List<CandidatDto> source = candidatReadService.searchAllByStatus(
                thesaurusId, lang, status, StringUtils.trimToNull(searchTerm));
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        Integer userId = mineOnly && isLoggedIn() ? userSession.getCurrentUserId() : null;
        return source.stream()
                .filter(dto -> userId == null || dto.getCreatedById() == userId)
                .filter(dto -> !pendingTab || selectedIds.isEmpty() || selectedIds.contains(dto.getIdConcepte()))
                .toList();
    }

    private List<CandidatDto> loadSelectedPending() {
        if (selectedIds.isEmpty()) {
            return List.of();
        }
        String thesaurusId = thesaurusViewBean.getId();
        String lang = StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr");
        List<CandidatDto> pendingCandidates = candidatReadService.loadByStatus(
                thesaurusId, lang, CandidatStatusCode.PENDING);
        List<CandidatDto> selected = new ArrayList<>();
        for (CandidatDto dto : pendingCandidates) {
            if (selectedIds.contains(dto.getIdConcepte())) {
                selected.add(dto);
            }
        }
        return selected;
    }

    private List<CandidatDto> loadSelectedRejected() {
        if (selectedIds.isEmpty()) {
            return List.of();
        }
        String thesaurusId = thesaurusViewBean.getId();
        String lang = StringUtils.defaultIfBlank(thesaurusViewBean.getSelectedLang(), "fr");
        List<CandidatDto> rejectedCandidates = candidatReadService.loadByStatus(
                thesaurusId, lang, CandidatStatusCode.REJECTED);
        if (rejectedCandidates == null || rejectedCandidates.isEmpty()) {
            return List.of();
        }
        List<CandidatDto> selected = new ArrayList<>();
        for (CandidatDto dto : rejectedCandidates) {
            if (selectedIds.contains(dto.getIdConcepte())) {
                selected.add(dto);
            }
        }
        return selected;
    }

    private boolean selectedIn(List<CandidatBoardItem> items) {
        if (selectedIds.isEmpty() || items == null || items.isEmpty()) {
            return false;
        }
        for (CandidatBoardItem item : items) {
            if (item != null && selectedIds.contains(item.conceptId())) {
                return true;
            }
        }
        return false;
    }

    private void notifyCreatorsAccepted(List<CandidatDto> candidates) {
        var alertMails = candidatProcessService.resolveAlertMails(candidates);
        String message = resolveBatchMessage();
        String title = resolveThesaurusTitle();
        String baseUrl = resolveAppBaseUrl();
        for (CandidatDto candidate : candidates) {
            String mail = alertMails.get(candidate.getCreatedById());
            if (mail != null) {
                candidatProcessService.sendAcceptedMailLater(mail, candidate, message, title, baseUrl);
            }
        }
    }

    private void notifyCreatorsRejected(List<CandidatDto> candidates) {
        var alertMails = candidatProcessService.resolveAlertMails(candidates);
        String message = resolveBatchMessage();
        String title = resolveThesaurusTitle();
        String baseUrl = resolveAppBaseUrl();
        for (CandidatDto candidate : candidates) {
            String mail = alertMails.get(candidate.getCreatedById());
            if (mail != null) {
                candidatProcessService.sendRejectedMailLater(mail, candidate, message, title, baseUrl);
            }
        }
    }

    private String resolveBatchMessage() {
        return StringUtils.defaultIfBlank(adminBatchMessage, batchMessage);
    }

    private String resolveThesaurusTitle() {
        String title = thesaurusContext.getCurrentThesaurusTitle();
        return title != null ? title : thesaurusViewBean.getId();
    }

    private String resolveAppBaseUrl() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null) {
            return "";
        }
        var ext = faces.getExternalContext();
        String origin = ext.getRequestHeaderMap().get("origin");
        if (origin == null) {
            origin = "";
        }
        return origin + ext.getRequestContextPath();
    }

    private String formatDate(Instant instant) {
        if (instant == null) {
            return "";
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault()).format(instant);
    }

    public List<Integer> getPageSizeOptions() {
        return PAGE_SIZE_OPTIONS;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        if (PAGE_SIZE_OPTIONS.contains(pageSize)) {
            this.pageSize = pageSize;
        }
    }

    public void onPageSizeChange() {
        pendingPage = 0;
        acceptedPage = 0;
        rejectedPage = 0;
    }

    public void showPrevious(String tab) {
        setPage(tab, pageIndex(tab) - 1);
    }

    public void showNext(String tab) {
        setPage(tab, pageIndex(tab) + 1);
    }

    public List<CandidatBoardItem> getPendingPage() {
        ensureLoaded();
        return slice(pending, pageIndex(TAB_PENDING));
    }

    public List<CandidatBoardItem> getAcceptedPage() {
        ensureLoaded();
        return slice(accepted, pageIndex(TAB_ACCEPTED));
    }

    public List<CandidatBoardItem> getRejectedPage() {
        ensureLoaded();
        return slice(rejected, pageIndex(TAB_REJECTED));
    }

    public int pageFrom(String tab) {
        ensureLoaded();
        int size = itemsFor(tab).size();
        if (size == 0) {
            return 0;
        }
        return pageIndex(tab) * pageSize + 1;
    }

    public int pageTo(String tab) {
        ensureLoaded();
        return Math.min(itemsFor(tab).size(), (pageIndex(tab) + 1) * pageSize);
    }

    public int pageNumber(String tab) {
        ensureLoaded();
        return pageIndex(tab) + 1;
    }

    public int pageCount(String tab) {
        ensureLoaded();
        return rawPageCount(itemsFor(tab).size());
    }

    public int itemsCount(String tab) {
        ensureLoaded();
        return itemsFor(tab).size();
    }

    public boolean hasPrevious(String tab) {
        ensureLoaded();
        return pageIndex(tab) > 0;
    }

    public boolean hasNext(String tab) {
        ensureLoaded();
        return pageIndex(tab) + 1 < rawPageCount(itemsFor(tab).size());
    }

    private List<CandidatBoardItem> slice(List<CandidatBoardItem> items, int page) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, page) * pageSize;
        if (from >= items.size()) {
            return List.of();
        }
        return List.copyOf(items.subList(from, Math.min(from + pageSize, items.size())));
    }

    private int pageIndex(String tab) {
        int stored = switch (StringUtils.defaultString(tab)) {
            case TAB_ACCEPTED -> acceptedPage;
            case TAB_REJECTED -> rejectedPage;
            default -> pendingPage;
        };
        int last = rawPageCount(itemsFor(tab).size()) - 1;
        return Math.max(0, Math.min(stored, last));
    }

    private void setPage(String tab, int page) {
        int next = Math.max(0, Math.min(page, rawPageCount(itemsFor(tab).size()) - 1));
        switch (StringUtils.defaultString(tab)) {
            case TAB_ACCEPTED -> acceptedPage = next;
            case TAB_REJECTED -> rejectedPage = next;
            default -> pendingPage = next;
        }
    }

    private int rawPageCount(int size) {
        if (size <= 0 || pageSize <= 0) {
            return 1;
        }
        return (size + pageSize - 1) / pageSize;
    }

    private List<CandidatBoardItem> itemsFor(String tab) {
        return switch (StringUtils.defaultString(tab)) {
            case TAB_ACCEPTED -> accepted;
            case TAB_REJECTED -> rejected;
            default -> pending;
        };
    }

    private int countFor(String tab) {
        return switch (StringUtils.defaultString(tab)) {
            case TAB_ACCEPTED -> acceptedTotal;
            case TAB_REJECTED -> rejectedTotal;
            default -> pendingTotal;
        };
    }
}
