package fr.cnrs.opentheso.concept.write.ui;

import fr.cnrs.opentheso.concept.io.csv.CsvListSkosReader;
import fr.cnrs.opentheso.concept.io.service.ImportIdentifiers;
import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.services.imports.csv.CsvImportHelper;
import fr.cnrs.opentheso.services.imports.csv.CsvReadHelper;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.write.policy.ConceptWritePolicy;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import jakarta.servlet.http.Part;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Import d'une liste tabulée sous le concept courant (équivalent legacy listImportCsv).
 */
@Getter
@Setter
@ViewScoped
@Named("conceptListCsvImportBean")
@RequiredArgsConstructor
public class ConceptListCsvImportBean implements Serializable {

    private final transient CsvImportHelper csvImportHelper;
    private final transient PreferencesRepository preferencesRepository;
    private final transient ConceptSelectionContext conceptSelectionContext;
    private final transient ThesaurusContext thesaurusContext;
    private final transient UserSession userSession;
    private final transient ConceptWritePolicy conceptWritePolicy;
    private final transient LocaleBean localeBean;
    private final transient ImportIdentifiers importIdentifiers;

    private final DialogRunState run = new DialogRunState();

    private int choiceDelimiter;
    private char delimiterCsv = ',';
    private boolean loadDone;
    private boolean importDone;
    private String uri;
    private int total;
    private int underParentCount;
    private int hierarchyCount;
    private int importedCount;
    private String info = "";
    private String warning = "";
    private String error = "";
    private String parentConceptLabel = "";
    private String parentConceptId = "";
    private String fileName = "";
    private List<String> sampleLabels = Collections.emptyList();
    /** Identifiants des nouveaux concepts : « generate » (règle du thésaurus) ou « keep » (ceux du fichier). */
    private String idMode = IDS_GENERATE;
    private ImportIdentifiers.Plan plan = ImportIdentifiers.Plan.empty();
    private int skippedCount;

    private static final String IDS_GENERATE = "generate";
    private static final String IDS_KEEP = "keep";
    private static final int MISSING_SHOWN = 8;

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
    private transient List<CsvReadHelper.ConceptObject> conceptObjects = new ArrayList<>();
    private transient Part csvUpload;
    private byte[] csvBytes;

    public boolean isImportAvailable() {
        return conceptWritePolicy.canMutateConcept(userSession)
                && conceptSelectionContext.hasSelection();
    }

    public boolean isImportReady() {
        return loadDone && !run.isDone();
    }

    public boolean isGenerateIds() {
        return !IDS_KEEP.equals(idMode);
    }

    /** Identifiants introuvables cités par le fichier (les premiers seulement). */
    public String getMissingShown() {
        List<String> missing = plan.missingIds();
        String shown = String.join(", ", missing.subList(0, Math.min(missing.size(), MISSING_SHOWN)));
        return missing.size() > MISSING_SHOWN ? shown + "…" : shown;
    }

    public void prepareImport() {
        init();
        parentConceptId = conceptSelectionContext.hasSelection()
                ? StringUtils.defaultString(conceptSelectionContext.getConceptId())
                : "";
        parentConceptLabel = conceptSelectionContext.hasSelection()
                && conceptSelectionContext.getSummary() != null
                ? StringUtils.defaultString(conceptSelectionContext.getSummary().preferredLabel())
                : "";
    }

    public void init() {
        choiceDelimiter = 0;
        delimiterCsv = ',';
        loadDone = false;
        importDone = false;
        uri = null;
        total = 0;
        underParentCount = 0;
        hierarchyCount = 0;
        importedCount = 0;
        info = "";
        warning = "";
        error = "";
        fileName = "";
        run.reset();
        sampleLabels = Collections.emptyList();
        idMode = IDS_GENERATE;
        plan = ImportIdentifiers.Plan.empty();
        skippedCount = 0;
        conceptObjects = new ArrayList<>();
        csvUpload = null;
        csvBytes = null;
    }

    public void actionChoice() {
        delimiterCsv = switch (choiceDelimiter) {
            case 1 -> ';';
            case 2 -> '\t';
            default -> ',';
        };
    }

    public void loadFromUpload() {
        actionChoice();
        initMessages();
        loadDone = false;
        importDone = false;
        run.reset();
        importedCount = 0;
        skippedCount = 0;
        plan = ImportIdentifiers.Plan.empty();
        try {
            if (csvUpload != null && csvUpload.getSize() > 0) {
                csvBytes = csvUpload.getInputStream().readAllBytes();
                fileName = submittedName(csvUpload);
            }
        } catch (Exception e) {
            error = StringUtils.defaultIfBlank(e.getMessage(), msg("concept.csvReadFailed", "La lecture du fichier a échoué"));
            loadDone = false;
            return;
        }
        if (csvBytes == null || csvBytes.length == 0) {
            error = msg("concept.csvNoFile", "Aucun fichier");
            if (StringUtils.isBlank(fileName)) {
                fileName = "";
            }
            return;
        }
        if (!isAllowedFileName(fileName)) {
            error = msg("concept.csvBadType", "Fichier non pris en charge (csv, tsv ou txt)");
            return;
        }
        try {
            loadFromBytes(csvBytes);
        } catch (Exception e) {
            error = StringUtils.defaultIfBlank(e.getMessage(), msg("concept.csvReadFailed", "La lecture du fichier a échoué"));
            loadDone = false;
        }
    }

    public boolean importUnderCurrentConcept() {
        error = "";
        if (!isImportAvailable()) {
            run.fail(unauthorized());
            error = run.getErrorMessage();
            return false;
        }
        if (CollectionUtils.isEmpty(conceptObjects)) {
            run.fail(msg("concept.csvNone", "Aucun concept à importer"));
            error = run.getErrorMessage();
            return false;
        }
        String thesaurusId = thesaurusContext.resolveThesaurusId();
        String parentId = StringUtils.defaultIfBlank(parentConceptId, conceptSelectionContext.getConceptId());
        Integer userId = userSession.getCurrentUserId();
        if (StringUtils.isAnyBlank(thesaurusId, parentId) || userId == null) {
            run.fail(msg("write.missingParams", "Erreur manque de paramètres"));
            error = run.getErrorMessage();
            return false;
        }
        var preferences = preferencesRepository.findByIdThesaurus(thesaurusId).orElse(null);
        if (preferences == null) {
            run.fail(msg("concept.csvNoPrefs", "Pas de préférences pour le thésaurus"));
            error = run.getErrorMessage();
            return false;
        }
        initMessages();
        try {
            boolean generateIds = isGenerateIds();
            List<ImportIdentifiers.LinkedRow> rows = linkedRows();
            List<String> newIds = importIdentifiers.prepareRows(rows, thesaurusId, generateIds);
            List<CsvReadHelper.ConceptObject> toImport = new ArrayList<>();
            int skipped = 0;
            for (int i = 0; i < conceptObjects.size(); i++) {
                CsvReadHelper.ConceptObject conceptObject = conceptObjects.get(i);
                if (generateIds) {
                    conceptObject.setIdConcept(newIds.get(i));
                } else if (importIdentifiers.exists(thesaurusId, StringUtils.trimToNull(conceptObject.getIdConcept()))) {
                    // Identifiant déjà dans le thésaurus : on n'écrase jamais un concept existant.
                    skipped++;
                    continue;
                }
                toImport.add(conceptObject);
            }
            int count = toImport.size();
            skippedCount = skipped;
            for (CsvReadHelper.ConceptObject conceptObject : toImport) {
                if (conceptObject.getBroaders() == null || conceptObject.getBroaders().isEmpty()) {
                    csvImportHelper.addSingleConcept(
                            thesaurusId, parentId, null, userId, conceptObject, preferences);
                } else {
                    csvImportHelper.addSingleConcept(
                            thesaurusId, null, null, userId, conceptObject, preferences);
                }
            }
            importedCount = count;
            loadDone = false;
            importDone = true;
            info = I18n.tr("java.ui.importReussi", StringUtils.defaultString(csvImportHelper.getMessage()));
            if (StringUtils.isNotBlank(csvImportHelper.getMessage())) {
                warning = csvImportHelper.getMessage();
            }
            conceptObjects = new ArrayList<>();
            run.succeed(importedCount == 1
                    ? msg("concept.csvImportedOne", "1 concept importé")
                    : msg("concept.csvImportedMany", "{0} concepts importés", importedCount));
            return true;
        } catch (Exception e) {
            run.fail(StringUtils.defaultIfBlank(e.getMessage(), msg("concept.csvFailed", "Import en échec")));
            error = run.getErrorMessage();
            return false;
        }
    }

    public boolean isWarningEmpty() {
        return StringUtils.isBlank(warning);
    }

    private void loadFromBytes(byte[] bytes) throws IOException {
        bytes = CsvListSkosReader.withoutBom(bytes);
        CsvReadHelper csvReadHelper = new CsvReadHelper(delimiterCsv);
        try (Reader reader1 = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
             Reader reader2 = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            if (!csvReadHelper.setLangs(reader1)) {
                error = csvReadHelper.getMessage();
            }
            if (!csvReadHelper.readListFile(reader2)) {
                error = StringUtils.defaultString(error) + csvReadHelper.getMessage();
            }
            warning = csvReadHelper.getMessage();
            conceptObjects = csvReadHelper.getConceptObjects() != null
                    ? new ArrayList<>(csvReadHelper.getConceptObjects())
                    : new ArrayList<>();
            total = conceptObjects.size();
            String thesaurusId = thesaurusContext.resolveThesaurusId();
            plan = total > 0 && StringUtils.isNotBlank(thesaurusId)
                    ? importIdentifiers.planRows(linkedRows(), thesaurusId, isGenerateIds())
                    : ImportIdentifiers.Plan.empty();
            countConceptsByHierarchy();
            sampleLabels = conceptObjects.stream()
                    .limit(3)
                    .map(this::firstLabel)
                    .filter(StringUtils::isNotBlank)
                    .toList();
            uri = "";
            if (!conceptObjects.isEmpty()
                    && conceptObjects.get(0).getPrefLabels() != null
                    && conceptObjects.get(0).getPrefLabels().isEmpty()) {
                error = msg("concept.csvSepFailed", "La lecture a échoué, vérifiez le séparateur des colonnes");
                loadDone = false;
            } else {
                loadDone = total > 0 && StringUtils.isBlank(error);
                if (loadDone) {
                    info = "File correctly loaded";
                } else if (total == 0 && StringUtils.isBlank(error)) {
                    error = msg("concept.csvEmptyFile", "Aucun concept lu dans le fichier");
                }
            }
        }
    }

    /** Lignes et listes de liens du fichier, pour le calcul des identifiants (les listes sont modifiées en place). */
    private List<ImportIdentifiers.LinkedRow> linkedRows() {
        List<ImportIdentifiers.LinkedRow> rows = new ArrayList<>();
        for (CsvReadHelper.ConceptObject conceptObject : conceptObjects) {
            List<List<String>> links = new ArrayList<>();
            for (List<String> list : java.util.Arrays.asList(
                    conceptObject.getBroaders(), conceptObject.getNarrowers(), conceptObject.getRelateds())) {
                if (list != null) {
                    links.add(list);
                }
            }
            rows.add(new ImportIdentifiers.LinkedRow(conceptObject.getIdConcept(), links));
        }
        return rows;
    }

    /** Une ligne dont tous les génériques sont introuvables sera placée sous le concept courant. */
    private void countConceptsByHierarchy() {
        underParentCount = 0;
        hierarchyCount = 0;
        List<String> missing = plan.missingIds();
        for (CsvReadHelper.ConceptObject conceptObject : conceptObjects) {
            if (conceptObject.getBroaders() == null
                    || conceptObject.getBroaders().stream().allMatch(b -> missing.contains(StringUtils.trimToEmpty(b)))) {
                underParentCount++;
            } else {
                hierarchyCount++;
            }
        }
    }

    private String firstLabel(CsvReadHelper.ConceptObject conceptObject) {
        if (conceptObject == null || CollectionUtils.isEmpty(conceptObject.getPrefLabels())) {
            return StringUtils.defaultString(conceptObject != null ? conceptObject.getIdConcept() : "");
        }
        return StringUtils.defaultString(conceptObject.getPrefLabels().get(0).getLabel());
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
        return lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".txt");
    }

    public void finishAfterClose() {
        run.reset();
    }


    private String unauthorized() {
        return WriteUiMessages.unauthorized(localeBean);
    }

    private String msg(String key, String fallback) {
        return WriteUiMessages.msg(localeBean, key, fallback);
    }

    private String msg(String key, String fallback, Object... args) {
        return WriteUiMessages.msg(localeBean, key, fallback, args);
    }

    private void initMessages() {
        info = "";
        warning = "";
        error = "";
    }
}
