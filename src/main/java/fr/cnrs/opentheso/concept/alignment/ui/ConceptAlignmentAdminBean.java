package fr.cnrs.opentheso.concept.alignment.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.models.alignment.AlignementSource;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentAdminRow;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentProposition;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentSourceItem;
import fr.cnrs.opentheso.concept.alignment.model.AlignmentWorkbenchMode;
import fr.cnrs.opentheso.concept.alignment.service.ConceptAlignmentAdminService;
import fr.cnrs.opentheso.concept.model.ConceptAlignment;
import fr.cnrs.opentheso.concept.session.ConceptNavigationSupport;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.write.ui.ConceptAlignmentEditorBean;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.primefaces.PrimeFaces;
import org.springframework.beans.factory.ObjectProvider;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Atelier d'alignement du panneau droit V2 (équivalent legacy AlignmentBean / SetAlignmentSourceBean).
 */
@Getter
@Setter
@ViewScoped
@Named("conceptAlignmentAdminBean")
@RequiredArgsConstructor
public class ConceptAlignmentAdminBean implements Serializable {

    private static final String MESSAGE_INDEX = ":containerIndex:formRightTab :messageIndex";

    private final transient ConceptAlignmentAdminService conceptAlignmentAdminService;
    private final transient ConceptAlignmentEditorBean conceptAlignmentEditorBean;
    private final transient ObjectProvider<ConceptAlignmentSearchBean> conceptAlignmentSearchBean;
    private final transient ConceptNavigationSupport conceptNavigationSupport;
    private final transient ConceptSelectionContext conceptSelectionContext;
    private final transient ThesaurusContext thesaurusContext;
    private final transient UserSession userSession;

    private AlignmentWorkbenchMode mode = AlignmentWorkbenchMode.SUMMARY;
    private String rootConceptId;
    private List<AlignmentAdminRow> summaryRows = Collections.emptyList();
    private List<AlignmentAdminRow> filteredRows;
    private List<AlignmentSourceItem> sourceItems = Collections.emptyList();
    private List<AlignmentProposition> propositions = new ArrayList<>();
    /** Sélection unique (radio), comme le legacy. */
    private AlignmentProposition selectedProposition;
    /** Proposition en cours de validation (dialog enrichissement). */
    private AlignmentProposition propositionToValidate;
    private int activeSearchSourceId;
    private List<AlignmentSourceItem> selectableSources = Collections.emptyList();
    private Integer selectedSourceIdForSearch;
    private String pendingSearchMode;
    private String selectedSourceName;

    private String newSourceName;
    private String newSourceUri;
    private String newSourceThesaurusId;
    private String newSourceDescription;

    public void openForCurrentConcept() {
        if (!conceptSelectionContext.hasSelection() || conceptSelectionContext.getSummary() == null) {
            clear();
            return;
        }
        rootConceptId = conceptSelectionContext.getSummary().conceptId();
        reloadSummary();
        mode = AlignmentWorkbenchMode.SUMMARY;
        resetPropositionsState();
    }

    /**
     * Recharge le résumé en conservant la racine de branche courante
     * (ex. après ajout d'alignement depuis l'atelier).
     */
    public void reloadCurrentBranchSummary() {
        if (StringUtils.isBlank(rootConceptId)) {
            openForCurrentConcept();
            return;
        }
        reloadSummary();
        if (mode != AlignmentWorkbenchMode.PROPOSITIONS && mode != AlignmentWorkbenchMode.COMPARISON) {
            mode = AlignmentWorkbenchMode.SUMMARY;
        }
    }

    public void reloadBranchSummary(String branchRootConceptId) {
        if (StringUtils.isBlank(branchRootConceptId)) {
            reloadCurrentBranchSummary();
            return;
        }
        rootConceptId = branchRootConceptId;
        reloadCurrentBranchSummary();
    }

    public void clear() {
        rootConceptId = null;
        summaryRows = Collections.emptyList();
        filteredRows = null;
        sourceItems = Collections.emptyList();
        resetPropositionsState();
        mode = AlignmentWorkbenchMode.SUMMARY;
    }

    public boolean isSummaryMode() {
        return mode == AlignmentWorkbenchMode.SUMMARY;
    }

    public boolean isPropositionsMode() {
        return mode == AlignmentWorkbenchMode.PROPOSITIONS;
    }

    public boolean isComparisonMode() {
        return mode == AlignmentWorkbenchMode.COMPARISON;
    }

    public boolean isManageSourcesMode() {
        return mode == AlignmentWorkbenchMode.MANAGE_SOURCES;
    }

    public boolean isReady() {
        return StringUtils.isNotBlank(rootConceptId);
    }

    public void reloadSummary() {
        if (StringUtils.isBlank(rootConceptId)) {
            summaryRows = Collections.emptyList();
            return;
        }
        summaryRows = conceptAlignmentAdminService.loadBranchSummary(
                thesaurusContext.resolveThesaurusId(),
                rootConceptId,
                thesaurusContext.resolveWorkLanguage()
        );
        filteredRows = null;
    }

    public int getTotalAlignments() {
        return conceptAlignmentAdminService.countAlignments(summaryRows);
    }

    public int getTotalAlignmentsForConcept(String conceptId) {
        return conceptAlignmentAdminService.countAlignmentsForConcept(summaryRows, conceptId);
    }

    public int getPropositionCountForConcept(String conceptId) {
        if (StringUtils.isBlank(conceptId) || propositions == null) {
            return 0;
        }
        return (int) propositions.stream().filter(item -> conceptId.equals(item.getConceptId())).count();
    }

    public void checkUrls(String conceptId) {
        int invalid = conceptAlignmentAdminService.checkUrlsForConcept(
                thesaurusContext.resolveThesaurusId(), conceptId, summaryRows);
        reloadSummary();
        if (invalid > 0) {
            MessageUtils.showWarnMessage(I18n.tr("java.ui.ilExisteAuMoinsAlignementQui"));
        } else {
            MessageUtils.showInformationMessage(I18n.tr("java.ui.tousAlignementsSontOperationnels"));
        }
    }

    public void prepareEdit(AlignmentAdminRow row) {
        if (row == null || row.isPlaceholder()) {
            return;
        }
        conceptNavigationSupport.openConcept(row.conceptId());
        conceptAlignmentEditorBean.prepareEdit(toConceptAlignment(row));
    }

    public void prepareDelete(AlignmentAdminRow row) {
        if (row == null || row.isPlaceholder()) {
            return;
        }
        conceptNavigationSupport.openConcept(row.conceptId());
        conceptAlignmentEditorBean.prepareDelete(toConceptAlignment(row));
    }

    public void openManageSources() {
        sourceItems = conceptAlignmentAdminService.listSourcesForManagement(thesaurusContext.resolveThesaurusId());
        mode = AlignmentWorkbenchMode.MANAGE_SOURCES;
    }

    public void addOpenthesoSource() {
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            MessageUtils.showErrorMessage(WriteUiMessages.UNAUTHORIZED_FALLBACK);
            return;
        }
        String error = conceptAlignmentAdminService.addOpenthesoSource(
                thesaurusContext.resolveThesaurusId(),
                userId,
                newSourceName,
                newSourceUri,
                newSourceThesaurusId,
                newSourceDescription
        );
        if (error != null) {
            MessageUtils.showWarnMessage(error);
            return;
        }
        MessageUtils.showInformationMessage(I18n.tr("java.ui.sourceAjouteeAvecSucces"));
        openManageSources();
        PrimeFaces.current().executeScript("PF('addAlignmentSource').hide();");
    }

    private void startSearchFlow(String searchMode) {
        if (!isReady()) {
            MessageUtils.showWarnMessage(I18n.tr("java.ui.selectionnezAbordConceptDansArbre"));
            return;
        }
        List<AlignementSource> active = conceptAlignmentAdminService.listActiveSources(
                thesaurusContext.resolveThesaurusId());
        if (active.isEmpty()) {
            MessageUtils.showWarnMessage(I18n.tr("java.ui.veuillezSelectionnerSource"));
            return;
        }
        selectableSources = active.stream()
                .map(source -> new AlignmentSourceItem(
                        source.getId(),
                        source.getSource(),
                        StringUtils.defaultString(source.getDescription()),
                        true,
                        false,
                        StringUtils.defaultString(source.getSource_filter()),
                        StringUtils.defaultString(source.getRequete())
                ))
                .toList();
        pendingSearchMode = searchMode;
        if (selectableSources.size() == 1) {
            runSearch(selectableSources.get(0).getSourceId(), searchMode);
            return;
        }
        selectedSourceIdForSearch = null;
        PrimeFaces.current().executeScript("PF('selectAlignmentSource').show();");
    }

    private void runSearch(int sourceId, String searchMode) {
        AlignementSource source = conceptAlignmentAdminService.findActiveSource(
                thesaurusContext.resolveThesaurusId(), sourceId);
        if (source == null) {
            MessageUtils.showWarnMessage(I18n.tr("java.ui.veuillezSelectionnerSource"));
            return;
        }
        if (summaryRows == null || summaryRows.isEmpty()) {
            reloadSummary();
        }
        conceptAlignmentEditorBean.prepareManualAlignment();
        String lang = thesaurusContext.resolveWorkLanguage();
        String thesaurusId = thesaurusContext.resolveThesaurusId();
        activeSearchSourceId = source.getId();
        selectedSourceName = source.getSource();
        selectedProposition = null;
        propositionToValidate = null;

        if ("alignement-comparaison".equalsIgnoreCase(searchMode)) {
            propositions = new ArrayList<>(conceptAlignmentAdminService.searchComparisons(
                    thesaurusId, lang, summaryRows, source));
            mode = AlignmentWorkbenchMode.COMPARISON;
        } else {
            propositions = new ArrayList<>(conceptAlignmentAdminService.searchPropositions(
                    thesaurusId, lang, summaryRows, source));
            mode = AlignmentWorkbenchMode.PROPOSITIONS;
        }
        if (propositions.isEmpty()) {
            MessageUtils.showErrorMessage(I18n.tr("java.ui.aucunAlignementTrouve"));
            mode = AlignmentWorkbenchMode.SUMMARY;
        }
        PrimeFaces.current().ajax().update(MESSAGE_INDEX);
    }

    private void resetPropositionsState() {
        propositions = new ArrayList<>();
        selectedProposition = null;
        propositionToValidate = null;
        activeSearchSourceId = 0;
        selectedSourceName = null;
    }

    private AlignementSource resolveActiveSearchSource() {
        if (activeSearchSourceId <= 0) {
            return null;
        }
        return conceptAlignmentAdminService.findActiveSource(
                thesaurusContext.resolveThesaurusId(), activeSearchSourceId);
    }

    private ConceptAlignment toConceptAlignment(AlignmentAdminRow row) {
        return new ConceptAlignment(
                String.valueOf(row.alignmentId()),
                row.targetUri(),
                row.typeLabel(),
                row.sourceName(),
                row.urlAvailable(),
                row.typeId()
        );
    }
}
