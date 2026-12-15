package fr.cnrs.opentheso.concept.io.ui;

import fr.cnrs.opentheso.concept.io.model.SkosLotAttachMode;
import fr.cnrs.opentheso.concept.io.model.SkosLotPreview;
import fr.cnrs.opentheso.concept.io.model.SkosLotRow;
import fr.cnrs.opentheso.concept.io.service.ConceptSkosImportService;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.concept.write.ui.DialogRunState;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.Part;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Import SKOS « à la volée » d'un ou plusieurs concepts depuis la fiche (menu d'actions → Importer).
 * Source : fichier ou texte collé ; analyse sans écriture, puis import et rattachement.
 */
@Slf4j
@Getter
@Setter
@ViewScoped
@Named("conceptSkosImportBean")
@RequiredArgsConstructor
public class ConceptSkosImportBean implements Serializable {

    /** Lignes affichées dans la prévisualisation / le bilan. */
    public static final int PREVIEW_LIMIT = 60;
    private static final String SOURCE_PASTE = "paste";
    private static final String IDS_KEEP = "keep";

    private final transient ConceptSkosImportService conceptSkosImportService;
    private final transient ConceptSelectionContext conceptSelectionContext;
    private final transient ThesaurusContext thesaurusContext;
    private final transient UserSession userSession;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient LocaleBean localeBean;

    private final DialogRunState run = new DialogRunState();

    private String source = "file";
    private String attachMode = SkosLotAttachMode.PARENT.name();
    /** Identifiants des nouveaux concepts : « generate » (règle du thésaurus) ou « keep » (ceux du fichier). */
    private String idMode = "generate";
    private String pasteText = "";
    private String fileName = "";
    private String formatName = "";
    private String parentConceptId = "";
    private String parentConceptLabel = "";
    private String error = "";
    private boolean loadDone;
    private boolean importDone;
    private int importedCount;
    private int skippedCount;
    private SkosLotPreview preview = SkosLotPreview.empty();
    private List<SkosLotRow> importedRows = List.of();

    private transient Part upload;
    private transient SKOSXmlDocument document;
    private byte[] content;

    public String getRunState() {
        return run.getState();
    }

    public void setRunState(String state) {
        run.setState(state);
    }

    public String getFlashMessage() {
        return run.getFlashMessage();
    }

    public void setFlashMessage(String flashMessage) {
        run.setFlashMessage(flashMessage);
    }

    public String getFlashToken() {
        return run.getFlashToken();
    }

    public void setFlashToken(String flashToken) {
        run.setFlashToken(flashToken);
    }

    public boolean isImportAvailable() {
        return conceptWritePolicy.canMutateConcept(userSession) && conceptSelectionContext.hasSelection();
    }

    public boolean isImportReady() {
        return loadDone && !run.isDone() && getImportableCount() > 0;
    }

    public boolean isGenerateIds() {
        return !IDS_KEEP.equals(idMode);
    }

    /** Concepts qui seront créés : tous en mode « générer », sinon ceux dont l'identifiant est libre. */
    public int getImportableCount() {
        return isGenerateIds() ? preview.getTotal() : preview.getImportable();
    }

    /** Déjà présents (non importés) : seulement quand on garde les identifiants du fichier. */
    public int getConflictCount() {
        return isGenerateIds() ? 0 : preview.getConflicts();
    }

    public boolean skipped(SkosLotRow row) {
        return row != null && row.isExists() && !isGenerateIds();
    }

    /** Changement du choix des identifiants : met à jour l'aperçu sans relire le fichier. */
    public void applyIdMode() {
        refreshAllExistError();
    }

    public boolean isPasteSource() {
        return SOURCE_PASTE.equals(source);
    }

    public List<SkosLotRow> getPreviewRows() {
        return preview.getRows().size() > PREVIEW_LIMIT ? preview.getRows().subList(0, PREVIEW_LIMIT) : preview.getRows();
    }

    public int getPreviewHidden() {
        return Math.max(0, preview.getRows().size() - PREVIEW_LIMIT);
    }

    public List<SkosLotRow> getImportedPreviewRows() {
        return importedRows.size() > PREVIEW_LIMIT ? importedRows.subList(0, PREVIEW_LIMIT) : importedRows;
    }

    public int getImportedHidden() {
        return Math.max(0, importedRows.size() - PREVIEW_LIMIT);
    }

    public void prepareImport() {
        init();
        if (conceptSelectionContext.hasSelection()) {
            parentConceptId = StringUtils.defaultString(conceptSelectionContext.getConceptId());
            parentConceptLabel = conceptSelectionContext.getSummary() != null
                    ? StringUtils.defaultString(conceptSelectionContext.getSummary().preferredLabel())
                    : "";
        }
    }

    public void init() {
        source = "file";
        attachMode = SkosLotAttachMode.PARENT.name();
        idMode = "generate";
        pasteText = "";
        fileName = "";
        formatName = "";
        parentConceptId = "";
        parentConceptLabel = "";
        error = "";
        loadDone = false;
        importDone = false;
        importedCount = 0;
        skippedCount = 0;
        preview = SkosLotPreview.empty();
        importedRows = List.of();
        upload = null;
        document = null;
        content = null;
        run.reset();
    }

    /** Lit la source courante (fichier ou texte collé) et prépare la prévisualisation. */
    public void analyze() {
        error = "";
        loadDone = false;
        importDone = false;
        run.reset();
        preview = SkosLotPreview.empty();
        document = null;
        if (!isImportAvailable()) {
            error = WriteUiMessages.unauthorized(localeBean);
            return;
        }
        if (isPasteSource()) {
            content = StringUtils.isBlank(pasteText) ? null : pasteText.getBytes(StandardCharsets.UTF_8);
            fileName = "";
        } else if (upload != null && upload.getSize() > 0) {
            if (upload.getSize() > ConceptSkosImportService.MAX_BYTES) {
                error = msg("concept.skosTooBig", "Contenu trop volumineux (5 Mo maximum)");
                return;
            }
            try {
                fileName = submittedName(upload);
                if (!isAllowedFileName(fileName)) {
                    error = msg("concept.skosBadType", "Fichier non pris en charge (rdf, xml, ttl, json, jsonld)");
                    content = null;
                    return;
                }
                content = upload.getInputStream().readAllBytes();
            } catch (Exception e) {
                error = msg("concept.skosReadFailed", "La lecture du contenu SKOS a échoué");
                return;
            }
        }
        if (content == null || content.length == 0) {
            error = isPasteSource()
                    ? msg("concept.skosNoText", "Collez un extrait SKOS")
                    : msg("concept.skosNoFile", "Aucun fichier");
            return;
        }
        if (content.length > ConceptSkosImportService.MAX_BYTES) {
            error = msg("concept.skosTooBig", "Contenu trop volumineux (5 Mo maximum)");
            return;
        }
        runAnalysis();
    }

    public void importLot() {
        error = "";
        if (!isImportAvailable()) {
            run.fail(WriteUiMessages.unauthorized(localeBean));
            error = run.getErrorMessage();
            return;
        }
        if (document == null && content != null) {
            runAnalysis();
        }
        if (document == null || getImportableCount() <= 0) {
            run.fail(msg("concept.skosNone", "Aucun concept à importer"));
            error = run.getErrorMessage();
            return;
        }
        String thesaurusId = thesaurusContext.resolveThesaurusId();
        Integer userId = userSession.getCurrentUserId();
        SkosLotAttachMode mode = SkosLotAttachMode.of(attachMode);
        String parentId = StringUtils.defaultIfBlank(parentConceptId, conceptSelectionContext.getConceptId());
        if (StringUtils.isBlank(thesaurusId) || userId == null
                || (mode == SkosLotAttachMode.PARENT && StringUtils.isBlank(parentId))) {
            run.fail(msg("write.missingParams", "Erreur manque de paramètres"));
            error = run.getErrorMessage();
            return;
        }
        try {
            var result = conceptSkosImportService.importLot(document, thesaurusId, userId,
                    thesaurusContext.resolveWorkLanguage(), mode, parentId, isGenerateIds());
            importedRows = List.copyOf(result.imported());
            importedCount = importedRows.size();
            skippedCount = result.skipped();
            importDone = true;
            loadDone = false;
            document = null;
            content = null;
            run.succeed(importedCount == 1
                    ? msg("concept.skosImportedOne", "1 concept importé")
                    : msg("concept.skosImportedMany", "{0} concepts importés", importedCount));
        } catch (Exception e) {
            log.warn("Import SKOS ponctuel en échec (thésaurus {})", thesaurusId, e);
            run.fail(StringUtils.defaultIfBlank(e.getMessage(), msg("concept.skosFailed", "Import en échec")));
            error = run.getErrorMessage();
        }
    }

    public void finishAfterClose() {
        run.reset();
    }

    private void runAnalysis() {
        var analysis = conceptSkosImportService.analyze(content, fileName,
                thesaurusContext.resolveWorkLanguage(), thesaurusContext.resolveThesaurusId());
        formatName = StringUtils.defaultString(analysis.format());
        if (StringUtils.isNotBlank(analysis.error())) {
            error = msg("concept.skosParseFailed", "Contenu SKOS illisible ({0})", formatName)
                    + " — " + StringUtils.abbreviate(analysis.error(), 300);
            return;
        }
        document = analysis.document();
        preview = analysis.preview();
        if (preview.getTotal() == 0) {
            error = msg("concept.skosEmpty", "Aucun concept SKOS (skos:Concept avec libellé) trouvé");
            return;
        }
        loadDone = true;
        refreshAllExistError();
    }

    private void refreshAllExistError() {
        String allExist = msg("concept.skosAllExist", "Tous ces concepts existent déjà dans le thésaurus");
        if (loadDone && !isGenerateIds() && preview.getImportable() == 0) {
            error = allExist;
        } else if (allExist.equals(error)) {
            error = "";
        }
    }

    private static String submittedName(Part part) {
        String name = part.getSubmittedFileName();
        if (StringUtils.isBlank(name)) {
            return "";
        }
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return slash >= 0 ? name.substring(slash + 1) : name;
    }

    private static boolean isAllowedFileName(String name) {
        String lower = StringUtils.defaultString(name).toLowerCase(Locale.ROOT);
        return lower.endsWith(".rdf") || lower.endsWith(".xml") || lower.endsWith(".owl")
                || lower.endsWith(".ttl") || lower.endsWith(".json") || lower.endsWith(".jsonld");
    }

    private String msg(String key, String fallback) {
        return WriteUiMessages.msg(localeBean, key, fallback);
    }

    private String msg(String key, String fallback, Object... args) {
        return WriteUiMessages.msg(localeBean, key, fallback, args);
    }
}
