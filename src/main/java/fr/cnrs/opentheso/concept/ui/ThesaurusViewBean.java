package fr.cnrs.opentheso.concept.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.shared.repository.FacetParentRow;
import fr.cnrs.opentheso.config.JsfPrettyUrlFilter;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.concept.model.BreadcrumbStep;
import fr.cnrs.opentheso.concept.model.ConceptCorpusLinkItem;
import fr.cnrs.opentheso.concept.model.ConceptDetail;
import fr.cnrs.opentheso.concept.model.ConceptGpsPoint;
import fr.cnrs.opentheso.concept.model.ConceptIdentifiers;
import fr.cnrs.opentheso.concept.model.ConceptLabel;
import fr.cnrs.opentheso.concept.model.ConceptNote;
import fr.cnrs.opentheso.concept.model.ConceptRelation;
import fr.cnrs.opentheso.concept.model.ConceptTreeNodeData;
import fr.cnrs.opentheso.concept.model.SourceLabelFallback;
import fr.cnrs.opentheso.concept.model.FacetDetailOverview;
import fr.cnrs.opentheso.concept.model.GroupTranslationItem;
import fr.cnrs.opentheso.concept.model.ConceptLinkItem;
import fr.cnrs.opentheso.concept.model.ThesaurusHomeOverview;
import fr.cnrs.opentheso.concept.model.ThesaurusMetadataItem;
import fr.cnrs.opentheso.repositories.ConceptDcTermRepository;
import fr.cnrs.opentheso.candidat.model.CandidatStatusCode;
import fr.cnrs.opentheso.stats.service.ConsultationViewLogger;
import fr.cnrs.opentheso.concept.model.ConceptHierarchicalRelation;
import fr.cnrs.opentheso.concept.service.ConceptFullReadService;
import fr.cnrs.opentheso.concept.service.ConceptReadService;
import fr.cnrs.opentheso.concept.session.ConceptSelectionContext;
import fr.cnrs.opentheso.concept.support.ConceptQrSvgSupport;
import fr.cnrs.opentheso.concept.service.ThesaurusHomeReadService;
import fr.cnrs.opentheso.concept.service.ThesaurusHomeWriteService;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.setting.model.CorpusSourceState;
import fr.cnrs.opentheso.setting.model.ThesaurusLanguage;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.setting.service.ThesaurusPreferenceService;
import fr.cnrs.opentheso.setting.service.ThesaurusSearchLanguageSync;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.toolbox.policy.ToolboxAccessPolicy;
import jakarta.faces.context.FacesContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.ObjectProvider;

import java.io.Serializable;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import fr.cnrs.opentheso.concept.model.ConceptTreeNodeKinds;
import fr.cnrs.opentheso.proposition.ui.PropositionBean;

/**
 * Façade de l'accueil thésaurus : lit / écrit {@link ThesaurusContext}.
 */
@Named("thesaurusViewBean")
@ViewScoped
@RequiredArgsConstructor
public class ThesaurusViewBean implements Serializable {

    private final transient ThesaurusContext thesaurusContext;
    private final transient ThesaurusHomeReadService thesaurusHomeReadService;
    private final transient ThesaurusPreferenceService thesaurusPreferenceService;
    private final transient ThesaurusHomeWriteService thesaurusHomeWriteService;
    private final transient ConceptReadService conceptReadService;
    private final transient ConceptFullReadService conceptFullReadService;
    private final transient UserSession userSession;
    private final transient RightsService rightsService;
    private final transient LocaleBean localeBean;
    private final transient ToolboxAccessPolicy toolboxAccessPolicy;
    private final transient ConceptSelectionContext conceptSelectionContext;
    private final transient ThesaurusSearchLanguageSync thesaurusSearchLanguageSync;
    private final transient ConsultationShellBean consultationShellBean;
    private final transient PropositionBean propositionBean;
    private final transient ConceptDcTermRepository conceptDcTermRepository;
    private final transient ConsultationViewLogger consultationViewLogger;
    private final transient ObjectProvider<ThesaurusBrowseBean> thesaurusBrowseBean;
    private ThesaurusHomeOverview homeOverview;
    private List<ThesaurusLanguage> languages;
    private String selectedLang;
    private boolean sessionReady;
    private boolean languageFromRequestApplied;
    private List<ThesaurusTreeNode> treeRoots;
    private Boolean canEdit;
    private Boolean conceptActionsVisible;
    private Boolean breadcrumbEnabled;
    private Boolean sortByNotation;
    private Boolean customRelationVisible;
    private Boolean suggestionEnabled;
    /** Préférences « Afficher la note historique / éditoriale » (visiteurs non connectés). */
    private Boolean visitorHistoryNoteVisible;
    private Boolean visitorEditorialNoteVisible;
    private Boolean languageCodes;
    @Getter
    private boolean showAllNoteLanguages;
    @Getter
    private List<ThesaurusMetadataItem> conceptMetadata = List.of();

    @Getter
    @Setter
    private String homeHtml;
    @Getter
    private boolean editing;
    @Getter
    private String saveMessage;
    @Getter
    private boolean saveError;
    @Getter
    @Setter
    private String openId;
    @Getter
    @Setter
    private String openType;
    @Getter
    @Setter
    private String revealId;
    @Getter
    private String revealedConceptId;
    @Getter
    private String selectedId;
    @Getter
    private String selectedKind;
    @Getter
    @Setter
    private String ficheEditCard;
    @Getter
    private ConceptDetail selectedConcept;
    private static final int RELATION_STEP = 10;
    private static final int NARROWER_STEP = 20;
    /** Au-delà de ce rang, les termes ajoutés apparaissent ensemble (délai d'animation plafonné). */
    private static final int RELATION_ANIMATION_MAX_STAGGER = 20;
    /** Plafond de lecture des NT dans la fiche (LIMIT 4000 de ConceptFullQueryRepository). */
    private static final int NARROWER_READ_LIMIT = 4000;
    private int broaderVisible = RELATION_STEP;
    private int narrowerVisible = NARROWER_STEP;
    private int relatedVisible = RELATION_STEP;
    private int broaderFreshFrom = RELATION_STEP;
    private int narrowerFreshFrom = NARROWER_STEP;
    /** Total des termes spécifiques du concept affiché, connu dès le chargement de la fiche. */
    private int narrowerTotal;
    private int relatedFreshFrom = RELATION_STEP;
    private boolean narrowerMore;
    private int narrowerOffset;
    private List<ConceptRelation> loadedNarrowers = List.of();
    @Getter
    private List<ConceptRelation> visibleBroaders = List.of();
    @Getter
    private List<ConceptRelation> visibleNarrowers = List.of();
    @Getter
    private List<ConceptRelation> visibleRelateds = List.of();
    @Getter
    private FacetDetailOverview selectedFacet;
    @Getter
    private String candidateBy = "";
    @Getter
    private String candidateOn = "";
    @Getter
    private boolean candidateRejected;
    @Getter
    private int conceptRevision;
    @Getter
    private boolean detailRequested;
    private boolean openedConceptFromRequest;
    @Getter
    private int branchConceptCount;
    @Getter
    private boolean corpusSearched;
    @Getter
    private List<ConceptCorpusLinkItem> displayedCorpusLinks = Collections.emptyList();
    private String corpusSourceStateFor;
    private CorpusSourceState corpusSourceState = CorpusSourceState.NONE;

    public void ensureSessionThesaurus() {
        sessionReady = true;
        applyThesaurusIdFromRequest();
        applyLanguageFromRequest();
    }

    /**
     * {@code ?lang=en} à l'ouverture de la page (lien d'un résultat de recherche) : les libellés, l'arbre
     * et la fiche s'affichent dans cette langue si le thésaurus la possède. Une seule fois par vue.
     */
    private void applyLanguageFromRequest() {
        if (languageFromRequestApplied) {
            return;
        }
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null || facesContext.isPostback()) {
            return;
        }
        languageFromRequestApplied = true;
        String lang = StringUtils.trimToNull(requestParameter("lang"));
        if (lang == null || "all".equalsIgnoreCase(lang) || StringUtils.isBlank(thesaurusContext.resolveThesaurusId())) {
            return;
        }
        ensureLanguagesLoaded();
        String code = languages.stream()
                .map(ThesaurusLanguage::code)
                .filter(item -> item.equalsIgnoreCase(lang))
                .findFirst()
                .orElse(null);
        if (code == null || code.equalsIgnoreCase(StringUtils.defaultString(selectedLang, thesaurusContext.resolveWorkLanguage()))) {
            return;
        }
        selectedLang = code;
        thesaurusSearchLanguageSync.applyConsultationLanguageFromConceptTranslation(code);
        onLanguageChange();
    }

    /**
     * Applique {@code ?idt=} même si les {@code f:viewAction} du template n'ont pas tourné.
     */
    private void applyThesaurusIdFromRequest() {
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null) {
            return;
        }
        String idt = StringUtils.trimToNull(requestParameter("idt"));
        if (idt == null) {
            return;
        }
        String current = thesaurusContext.resolveThesaurusId();
        if (idt.equalsIgnoreCase(StringUtils.defaultString(current))) {
            return;
        }
        if (!consultationShellBean.trySelectThesaurusForConsultation(idt)) {
            return;
        }
        conceptSelectionContext.clear();
        invalidateHomeOverview();
        invalidateTree();
        homeHtml = null;
        languages = null;
        selectedLang = null;
        canEdit = null;
        languageCodes = null;
    }

    public String getId() {
        ensureSessionThesaurus();
        return thesaurusContext.resolveThesaurusId();
    }

    public String getTitle() {
        ensureSessionThesaurus();
        return StringUtils.defaultString(thesaurusContext.getCurrentThesaurusTitle());
    }

    public int getConceptCount() {
        return home().conceptCount();
    }

    public String getConceptCountNumber() {
        return formatCount(getConceptCount());
    }

    public String getConceptCountLabel() {
        int count = getConceptCount();
        return formatCount(count) + (count > 1 ? " concepts" : " concept");
    }

    public String getProjectName() {
        return StringUtils.defaultString(home().projectName());
    }

    public boolean isProjectNamePresent() {
        return StringUtils.isNotBlank(getProjectName());
    }

    public String getLastModifiedLabel() {
        return StringUtils.firstNonBlank(home().lastModifiedRelative(), home().lastModifiedDate());
    }

    public String getLastModifiedExact() {
        return StringUtils.defaultString(home().lastModifiedDate());
    }

    public boolean isLastModifiedPresent() {
        return StringUtils.isNotBlank(getLastModifiedExact()) || StringUtils.isNotBlank(getLastModifiedLabel());
    }

    public String getPermalinkUrl() {
        return StringUtils.defaultString(home().permalinkUrl());
    }

    public String getPermalinkLabel() {
        return StringUtils.defaultString(home().permalinkLabel());
    }

    public boolean isPermalinkPresent() {
        return StringUtils.isNotBlank(getPermalinkUrl());
    }

    public boolean isIdentityPresent() {
        return isProjectNamePresent()
                || isLastModifiedPresent()
                || isPermalinkPresent()
                || isLastModifiedConceptsPresent()
                || isMetadataPresent();
    }

    /** Carte d'identité : visible dès qu'un thésaurus est sélectionné (visiteur et connecté). */
    public boolean isIdentityCardVisible() {
        return StringUtils.isNotBlank(getId());
    }

    public List<ConceptLinkItem> getLastModifiedConcepts() {
        List<ConceptLinkItem> concepts = home().lastModifiedConcepts();
        return concepts == null ? Collections.emptyList() : concepts;
    }

    public boolean isLastModifiedConceptsPresent() {
        return !getLastModifiedConcepts().isEmpty();
    }

    public List<ThesaurusMetadataItem> getMetadata() {
        List<ThesaurusMetadataItem> metadata = home().metadata();
        return metadata == null ? Collections.emptyList() : metadata;
    }

    public boolean isMetadataPresent() {
        return !getMetadata().isEmpty();
    }

    public boolean isWorkshopVisible() {
        return toolboxAccessPolicy.canAccessWorkshop(userSession)
                && StringUtils.isNotBlank(getId());
    }

    public boolean isSettingsVisible() {
        return isCanEdit();
    }

    public boolean isMaintenanceVisible() {
        return toolboxAccessPolicy.canAccessMaintenance(userSession, getId());
    }

    public boolean isStatisticsDetailVisible() {
        return toolboxAccessPolicy.canViewStatistics(userSession)
                && StringUtils.isNotBlank(getId());
    }

    /** KPIs accueil : réservés aux utilisateurs connectés. */
    public boolean isStatisticsBlockVisible() {
        return userSession.isLoggedIn() && StringUtils.isNotBlank(getId());
    }

    public List<ThesaurusLanguage> getLanguages() {
        ensureLanguagesLoaded();
        return languages;
    }

    public String getSelectedLang() {
        ensureLanguagesLoaded();
        String current = StringUtils.firstNonBlank(selectedLang, thesaurusContext.resolveWorkLanguage());
        if (languageExists(current)) {
            return current;
        }
        if (languages.isEmpty()) {
            return current;
        }
        String fallback = languages.get(0).code();
        thesaurusContext.changeWorkLanguage(fallback);
        return fallback;
    }

    public void setSelectedLang(String selectedLang) {
        this.selectedLang = selectedLang;
    }

    public String getSelectedLangLabel() {
        String code = getSelectedLang();
        if (languages == null || StringUtils.isBlank(code)) {
            return code;
        }
        return languages.stream()
                .filter(lang -> code.equalsIgnoreCase(lang.code()))
                .map(ThesaurusLanguage::getValue)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse(code);
    }

    public String getSelectedLangFlag() {
        return flagEmoji(getSelectedLang());
    }

    public String getSelectedLangCode() {
        return StringUtils.defaultString(getSelectedLang()).toUpperCase(Locale.ROOT);
    }

    public boolean currentWorkLangIs(String code) {
        return StringUtils.isNotBlank(code) && code.equalsIgnoreCase(getSelectedLang());
    }

    public boolean isWorkLanguageSwitchable() {
        return getLanguages().size() > 1;
    }

    public void onLanguageChange() {
        if (StringUtils.isNotBlank(selectedLang)) {
            thesaurusContext.changeWorkLanguage(selectedLang);
            applyTitleForWorkLanguage(selectedLang);
        }
        invalidateHomeOverview();
        invalidateTree();
        breadcrumbEnabled = null;
        customRelationVisible = null;
        suggestionEnabled = null;
        visitorHistoryNoteVisible = null;
        visitorEditorialNoteVisible = null;
        languageCodes = null;
        if (editing) {
            homeHtml = thesaurusHomeWriteService.loadHtml(getId(), thesaurusContext.resolveWorkLanguage());
        }
        if (detailRequested && StringUtils.isNotBlank(selectedId)) {
            openTreeNode(selectedId, selectedKind);
        }
    }

    /**
     * Comme le legacy : clic sur une traduction de la fiche → même concept
     * dans la langue choisie (sélecteur d'affichage + arbre + recherche).
     */
    public void openConceptInTranslationLanguage(String lang) {
        if (StringUtils.isBlank(lang) || "all".equalsIgnoreCase(lang)) {
            return;
        }
        selectedLang = lang.trim();
        thesaurusSearchLanguageSync.applyConsultationLanguageFromConceptTranslation(selectedLang);
        onLanguageChange();
    }

    public String getAlignmentSourcesUrl() {
        String conceptId = currentConceptId();
        if (StringUtils.isBlank(conceptId)) {
            return "setting/preference.xhtml?section=align";
        }
        return "setting/preference.xhtml?section=align&idc=" + conceptId;
    }

    public String getSettingsReturnUrl() {
        String conceptId = settingsConceptId();
        if (StringUtils.isBlank(conceptId)) {
            return "index.xhtml";
        }
        return "thesaurus/consultation.xhtml?id=" + conceptId;
    }

    public String getSettingsReturnTitle() {
        return StringUtils.isBlank(settingsConceptId())
                ? I18n.tr("projects.backHome")
                : "Retour au concept";
    }

    public void revealCurrentConceptInTree() {
        String conceptId = settingsConceptId();
        if (StringUtils.isBlank(conceptId)) {
            return;
        }
        revealId = conceptId;
        revealInTree();
    }

    public void restoreOpenedConcept() {
        ensureOpenedConceptFromRequest();
    }

    /**
     * La fiche est rendue après {@code showThesaurusHome}. On rouvre {@code idc}
     * au moment du rendu, quand les paramètres du chemin sont disponibles.
     */
    private void ensureOpenedConceptFromRequest() {
        if (openedConceptFromRequest || BrowseErrorRedirect.alreadyHandled()) {
            return;
        }
        openedConceptFromRequest = true;
        if (consultationShellBean.isThesaurusAccessDenied()) {
            return;
        }
        if (detailRequested && StringUtils.isNotBlank(selectedId)) {
            return;
        }
        String conceptId = firstNonBlank(requestParameter("idc"), requestParameter("id"));
        if (StringUtils.isBlank(conceptId)) {
            return;
        }
        restoreOpenedConcept(conceptId, requestParameter("type"));
        if (selectedConcept == null && selectedFacet == null) {
            detailRequested = false;
            selectedId = "";
            BrowseErrorRedirect.toConceptMissing(requestParameter("idt"), conceptId);
        }
    }

    public void restoreOpenedConcept(String conceptId, String nodeType) {
        if (detailRequested && StringUtils.isNotBlank(selectedId)) {
            return;
        }
        if (StringUtils.isBlank(conceptId)) {
            return;
        }
        openTreeNode(conceptId.trim(), StringUtils.trimToEmpty(nodeType));
        if (StringUtils.isBlank(selectedId)) {
            return;
        }
        revealId = selectedId;
        revealInTree();
    }

    private static String firstNonBlank(String first, String second) {
        if (StringUtils.isNotBlank(first)) {
            return first.trim();
        }
        return StringUtils.trimToEmpty(second);
    }

    public String currentConceptId() {
        if (selectedConcept != null && selectedConcept.getSummary() != null) {
            return StringUtils.trimToEmpty(selectedConcept.getSummary().getConceptId());
        }
        return StringUtils.trimToEmpty(conceptSelectionContext.getConceptId());
    }

    private String settingsConceptId() {
        String fromRequest = requestParameter("idc");
        if (StringUtils.isNotBlank(fromRequest)) {
            return fromRequest.trim();
        }
        return currentConceptId();
    }

    private String requestParameter(String name) {
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null || StringUtils.isBlank(name)) {
            return "";
        }
        String fromParameter = StringUtils.trimToNull(
                facesContext.getExternalContext().getRequestParameterMap().get(name));
        if (fromParameter != null) {
            return fromParameter;
        }
        String fromPath = JsfPrettyUrlFilter.rememberedPathParameter(
                facesContext.getExternalContext().getRequestMap(),
                name
        );
        return StringUtils.trimToEmpty(fromPath);
    }

    public List<ThesaurusTreeNode> getTreeRoots() {
        ensureTreeLoaded();
        return treeRoots;
    }

    public List<ThesaurusTreeNode> getVisibleTreeNodes() {
        List<ThesaurusTreeNode> visible = new ArrayList<>();
        appendVisibleNodes(getTreeRoots(), visible);
        return visible;
    }

    public boolean isTreeEmpty() {
        return getTreeRoots().isEmpty();
    }

    public void toggleTreeNode(String path) {
        ThesaurusTreeNode node = findTreeNodeByPath(getTreeRoots(), path);
        if (node == null || !node.isHasChildren()) {
            return;
        }
        node.setExpanded(!node.isExpanded());
        if (node.isExpanded() && !node.isChildrenLoaded()) {
            loadTreeChildren(node);
        }
    }

    /**
     * Nœud à surligner dans l'arbre : l'élément affiché dans la fiche (ouvert d'un clic dans l'arbre),
     * à défaut le concept révélé (lien, recherche). Sans cela, déplier un nœud — qui redessine l'arbre —
     * effaçait la surbrillance du concept ouvert.
     */
    public String getActiveTreeNodeId() {
        return StringUtils.isNotBlank(selectedId) ? selectedId : StringUtils.defaultString(revealedConceptId);
    }

    public void clearTreeReveal() {
        revealId = "";
        revealedConceptId = "";
    }

    public void revealInTree() {
        String id = StringUtils.trimToEmpty(revealId);
        revealedConceptId = id;
        if (StringUtils.isBlank(id)) {
            return;
        }
        ensureTreeLoaded();
        for (List<BreadcrumbStep> path : breadcrumbPathsForReveal(id)) {
            if (expandTreePath(idsOfPath(path, id))) {
                return;
            }
        }
        revealThroughFacets(id);
    }

    /** L'identifiant est une facette, ou un concept que seule une facette rattache à l'arbre. */
    private void revealThroughFacets(String id) {
        for (FacetParentRow link : conceptReadService.findFacetParents(getId(), id)) {
            for (List<BreadcrumbStep> path : breadcrumbPathsForReveal(link.parentId())) {
                List<String> ids = new ArrayList<>(idsOfPath(path, link.parentId()));
                ids.add(link.facetId());
                if (!id.equalsIgnoreCase(link.facetId())) {
                    ids.add(id);
                }
                if (expandTreePath(ids)) {
                    return;
                }
            }
        }
    }

    /**
     * Une facette n'a pas de fil d'Ariane concept : on déplie le concept parent,
     * puis la facette parmi ses fils.
     */
    public void revealFacet(String parentConceptId, String facetId) {
        String facet = StringUtils.trimToEmpty(facetId);
        String parent = StringUtils.trimToEmpty(parentConceptId);
        revealId = facet;
        revealedConceptId = facet;
        if (StringUtils.isBlank(facet)) {
            return;
        }
        ensureTreeLoaded();
        if (StringUtils.isNotBlank(parent)) {
            for (List<BreadcrumbStep> path : breadcrumbPathsForReveal(parent)) {
                List<String> ids = new ArrayList<>(idsOfPath(path, parent));
                ids.add(facet);
                if (expandTreePath(ids)) {
                    return;
                }
            }
        }
        revealInTree();
    }

    private List<List<BreadcrumbStep>> breadcrumbPathsForReveal(String id) {
        List<List<BreadcrumbStep>> paths = conceptReadService.loadBreadcrumbPaths(
                getId(),
                id,
                getSelectedLang()
        );
        if (paths != null && !paths.isEmpty()) {
            return paths;
        }
        List<BreadcrumbStep> fallback = conceptReadService.loadBreadcrumb(getId(), id, getSelectedLang());
        return fallback == null || fallback.isEmpty()
                ? List.of(List.of(new BreadcrumbStep(id, id, 0, true)))
                : List.of(fallback);
    }

    private static List<String> idsOfPath(List<BreadcrumbStep> path, String id) {
        List<String> ids = new ArrayList<>();
        if (path != null) {
            for (BreadcrumbStep step : path) {
                if (step != null && StringUtils.isNotBlank(step.getConceptId())) {
                    ids.add(step.getConceptId());
                }
            }
        }
        if (ids.isEmpty() || !ids.get(ids.size() - 1).equalsIgnoreCase(id)) {
            ids.add(id);
        }
        return ids;
    }

    public void openSelectedNode() {
        openTreeNode(openId, openType);
    }

    /**
     * Accueil détail du thésaurus (pas de concept ouvert) — utilisé depuis le picker.
     */
    public void showThesaurusHome() {
        if (BrowseErrorRedirect.alreadyHandled()) {
            return;
        }
        selectedConcept = null;
        selectedFacet = null;
        selectedKind = "";
        selectedId = "";
        detailRequested = false;
        openedConceptFromRequest = false;
        revealId = "";
        revealedConceptId = "";
        resetConceptExtras();
        conceptSelectionContext.clear();
        invalidateHomeOverview();
        invalidateTree();
        homeHtml = null;
        canEdit = null;
        languages = null;
        selectedLang = null;
        refreshPropositionBadge();
    }

    public void openTreeNode(String id, String nodeType) {
        if (propositionBean != null) {
            propositionBean.clearConsultation();
        }
        detailRequested = true;
        selectedId = StringUtils.trimToEmpty(id);
        selectedKind = "";
        selectedConcept = null;
        selectedFacet = null;
        ficheEditCard = null;
        candidateBy = "";
        candidateOn = "";
        candidateRejected = ConceptTreeNodeKinds.REJETE.equalsIgnoreCase(nodeType);
        resetConceptExtras();
        if (StringUtils.isBlank(id)) {
            conceptSelectionContext.clear();
            return;
        }
        if (ConceptTreeNodeKinds.FACET.equalsIgnoreCase(nodeType)) {
            conceptSelectionContext.clear();
            selectedFacet = conceptReadService.loadFacetDetail(getId(), id, getSelectedLang()).orElse(null);
            if (selectedFacet != null) {
                selectedKind = ConceptTreeNodeKinds.FACET;
                ThesaurusBrowseBean browse = thesaurusBrowseBean.getIfAvailable();
                if (browse != null) {
                    browse.logConceptView(selectedFacet);
                } else {
                    consultationViewLogger.logFacet(
                            selectedFacet.label(),
                            selectedFacet.lang(),
                            selectedFacet.facetId(),
                            getTitle(),
                            getId(),
                            getSelectedLang()
                    );
                }
            }
            return;
        }
        var loaded = conceptReadService.loadDetailWithSource(getId(), id, getSelectedLang(), true).orElse(null);
        selectedConcept = loaded == null ? null : loaded.detail();
        narrowerTotal = loaded == null || loaded.fullConcept() == null ? 0 : loaded.fullConcept().getNarrowerTotal();
        if (selectedConcept == null) {
            conceptSelectionContext.clear();
            return;
        }
        boolean candidate = ConceptTreeNodeKinds.CANDIDAT.equalsIgnoreCase(nodeType)
                || ConceptTreeNodeKinds.REJETE.equalsIgnoreCase(nodeType)
                || "CA".equalsIgnoreCase(selectedConcept.getSummary().getStatus());
        selectedKind = candidate ? ConceptTreeNodeKinds.CANDIDAT : ConceptTreeNodeKinds.CONCEPT;
        var summary = selectedConcept.getSummary();
        if (candidate) {
            applySelectedCandidateMeta(id);
            consultationViewLogger.logCandidate(
                    summary.getPreferredLabel(),
                    summary.getLang(),
                    summary.getConceptId(),
                    getTitle(),
                    getId(),
                    getSelectedLang()
            );
        } else {
            consultationViewLogger.logConcept(
                    summary.getPreferredLabel(),
                    summary.getLang(),
                    summary.getConceptId(),
                    getTitle(),
                    getId(),
                    getSelectedLang()
            );
        }
        loadConceptMetadata(id);
        prepareRelationWindows();
        conceptSelectionContext.update(getId(), selectedConcept);
    }

    public boolean isBroaderMoreVisible() {
        return hasMoreRelations(selectedConcept == null ? null : selectedConcept.getBroaderTerms(), broaderVisible);
    }

    public boolean isRelatedMoreVisible() {
        return hasMoreRelations(selectedConcept == null ? null : selectedConcept.getRelatedTerms(), relatedVisible);
    }

    public boolean isNarrowerMoreVisible() {
        return narrowerVisible < loadedNarrowers.size() || narrowerMore;
    }

    public void showMoreBroaders() {
        broaderFreshFrom = broaderVisible;
        broaderVisible += RELATION_STEP;
        refreshVisibleRelations();
    }

    public void showMoreRelateds() {
        relatedFreshFrom = relatedVisible;
        relatedVisible += RELATION_STEP;
        refreshVisibleRelations();
    }

    public void showMoreNarrowers() {
        narrowerFreshFrom = narrowerVisible;
        narrowerVisible += NARROWER_STEP;
        fillNarrowers();
        refreshVisibleRelations();
    }

    /** Libellé du bouton « Tout afficher », avec le total quand il est connu (ex. « Afficher les 872 »). */
    public String getNarrowerShowAllLabel() {
        if (narrowerTotal <= 0) {
            return localeBean.getMsg("concept.rel.showAll");
        }
        // La fiche plafonne la lecture à 4 000 NT : au-delà, le total exact n'est pas connu.
        String count = narrowerTotal >= NARROWER_READ_LIMIT ? NARROWER_READ_LIMIT + "+" : String.valueOf(narrowerTotal);
        return StringUtils.replace(localeBean.getMsg("concept.rel.showAllCount"), "{0}", count);
    }

    /**
     * « Tout afficher » : charge tous les termes spécifiques en une requête et les affiche
     * d'un coup, dans le même ordre que le chargement par lots.
     */
    public void showAllNarrowers() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return;
        }
        if (narrowerMore) {
            List<ConceptHierarchicalRelation> all = conceptFullReadService.loadNarrowerRows(
                    getId(),
                    selectedConcept.getSummary().getConceptId(),
                    getSelectedLang(),
                    userSession.isLoggedIn()
            );
            loadedNarrowers = new ArrayList<>();
            appendNarrowers(all);
            narrowerMore = false;
            narrowerOffset = 0;
        }
        narrowerFreshFrom = narrowerVisible;
        narrowerVisible = Math.max(narrowerVisible, loadedNarrowers.size());
        refreshVisibleRelations();
    }

    public String relationTermClass(String kind, int index) {
        return index >= freshFrom(kind) ? "rel-term is-new" : "rel-term";
    }

    public String relationTermDelay(String kind, int index) {
        int from = freshFrom(kind);
        if (index < from) {
            return "";
        }
        // Plafonné : avec « Tout afficher », des centaines de termes apparaîtraient sinon
        // pendant plusieurs dizaines de secondes (42 ms × rang).
        return "animation-delay:" + (Math.min(index - from, RELATION_ANIMATION_MAX_STAGGER) * 42) + "ms";
    }

    /**
     * Nature du lien stockée dans {@code hierarchical_relationship.role}.
     * Le sens de lecture dépend de la liste affichée : « partie de » côté TG, « partie » côté TS.
     * Relation standard (BT/NT) ou relation associative : rien.
     */
    public String relationNatureLabel(String kind, String role) {
        String code = StringUtils.trimToEmpty(role).toUpperCase(Locale.ROOT);
        String side = "bt".equals(kind) ? "bt" : "nt";
        String key = switch (code) {
            case "BTI", "NTI" -> "concept.rel.nature." + side + ".instance";
            case "BTP", "NTP", "RHP" -> "concept.rel.nature." + side + ".part";
            case "BTG", "NTG" -> "concept.rel.nature." + side + ".generic";
            default -> "";
        };
        if (key.isEmpty() || localeBean == null) {
            return "";
        }
        String label = StringUtils.trimToEmpty(localeBean.getMsg(key));
        return key.equals(label) ? "" : label;
    }

    /**
     * Reprend la sélection partagée (après mutation menu fil d'Ariane) et recharge arbre + fiche.
     */
    public void refreshFromSelectionContext() {
        reloadTree();
        if (conceptSelectionContext.hasSelection()) {
            String status = conceptSelectionContext.getSummary() != null
                    ? conceptSelectionContext.getSummary().getStatus()
                    : "";
            String kind = "CA".equalsIgnoreCase(status) ? ConceptTreeNodeKinds.CANDIDAT : ConceptTreeNodeKinds.CONCEPT;
            openTreeNode(conceptSelectionContext.getConceptId(), kind);
            return;
        }
        selectedConcept = null;
        selectedFacet = null;
        selectedKind = "";
        selectedId = "";
        detailRequested = false;
        resetConceptExtras();
    }

    /** Recharge la fiche ouverte après une mutation (libellé, etc.) sans changer de nœud. */
    public void reloadSelectedConcept() {
        if (StringUtils.isNotBlank(selectedId)) {
            openTreeNode(selectedId, selectedKind);
        }
    }

    public boolean isCorpusNoResult() {
        return corpusSearched && displayedCorpusLinks.isEmpty();
    }

    public boolean isCorpusSourceMissing() {
        return currentCorpusSourceState() == CorpusSourceState.NONE;
    }

    public boolean isCorpusSourceInactive() {
        return currentCorpusSourceState() == CorpusSourceState.INACTIVE;
    }

    public boolean isCorpusSourceActive() {
        return currentCorpusSourceState() == CorpusSourceState.ACTIVE;
    }

    private CorpusSourceState currentCorpusSourceState() {
        String thesaurusId = StringUtils.defaultString(getId());
        if (!thesaurusId.equals(corpusSourceStateFor)) {
            corpusSourceStateFor = thesaurusId;
            corpusSourceState = conceptReadService.corpusSourceState(thesaurusId);
        }
        return corpusSourceState;
    }

    public boolean isShowQrCode() {
        ConceptIdentifiers identifiers = selectedConcept == null ? null : selectedConcept.getIdentifiers();
        return identifiers != null && identifiers.isShowQrCode();
    }

    public String getQrSvg() {
        if (!isShowQrCode()) {
            return "";
        }
        return ConceptQrSvgSupport.toSvg(selectedConcept.getIdentifiers().getQrCodeValue());
    }

    /** Valeur du QR code : l'identifiant permanent, sinon l'ARK, sinon l'URI. */
    public String getQrPopupValue() {
        if (isShowQrCode()) {
            return StringUtils.trimToEmpty(selectedConcept.getIdentifiers().getQrCodeValue());
        }
        String ark = getArkIdentifier();
        if (StringUtils.isNotBlank(ark)) {
            return ark;
        }
        return StringUtils.trimToEmpty(getConceptUri());
    }

    public boolean isShowQrPopup() {
        return StringUtils.isNotBlank(getQrPopupSvg());
    }

    public String getQrPopupSvg() {
        return ConceptQrSvgSupport.toSvg(getQrPopupValue());
    }

    public String getGpsDisplay() {
        if (selectedConcept == null || selectedConcept.getGpsPoints() == null
                || selectedConcept.getGpsPoints().isEmpty()) {
            return "";
        }
        return selectedConcept.getGpsPoints().stream()
                .map(ThesaurusViewBean::formatGpsPoint)
                .collect(Collectors.joining(", "));
    }

    public List<String> getSelectedNoteTypeCodes() {
        return getDisplayedNotes().stream()
                .map(ConceptNote::typeCode)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.collectingAndThen(
                        Collectors.toCollection(LinkedHashSet::new),
                        ArrayList::new
                ));
    }

    public void toggleNoteLanguages() {
        showAllNoteLanguages = !showAllNoteLanguages;
    }

    public boolean isNoteLanguageToggleVisible() {
        if (selectedConcept == null || selectedConcept.getNotes() == null) {
            return false;
        }
        String lang = getSelectedLang();
        return readableNotes(selectedConcept.getNotes()).stream()
                .anyMatch(note -> !matchesNoteLang(note.lang(), lang));
    }

    public boolean hasDisplayedNotes() {
        return !getDisplayedNotes().isEmpty();
    }

    public String getCreatedDateLabel() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return "";
        }
        return formatSummaryDate(selectedConcept.getSummary().getCreated());
    }

    public String getModifiedDateLabel() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return "";
        }
        return formatSummaryDate(selectedConcept.getSummary().getModified());
    }

    private String formatSummaryDate(String raw) {
        String value = StringUtils.trimToEmpty(raw);
        if (value.isEmpty()) {
            return "";
        }
        LocalDate date = parseSummaryDate(value);
        if (date == null) {
            return value;
        }
        String lang = localeBean == null ? "fr" : StringUtils.defaultIfBlank(localeBean.getIdLangue(), "fr");
        return DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag(lang)).format(date);
    }

    private static LocalDate parseSummaryDate(String raw) {
        String day = raw.length() >= 10 ? raw.substring(0, 10) : raw;
        try {
            return LocalDate.parse(day);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public java.util.List<String> getContributorNames() {
        if (selectedConcept == null || StringUtils.isBlank(selectedConcept.getContributors())) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(selectedConcept.getContributors().split(";"))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    /** EL JSF : {@code #{bean.hasDisplayedNotes}} résout {@code isHasDisplayedNotes()}, pas {@code hasDisplayedNotes()}. */
    public boolean isHasDisplayedNotes() {
        return hasDisplayedNotes();
    }

    public List<ConceptNote> displayedNotes() {
        return getDisplayedNotes();
    }

    public List<ConceptNote> getDisplayedNotes() {
        if (selectedConcept == null || selectedConcept.getNotes() == null) {
            return Collections.emptyList();
        }
        List<ConceptNote> readable = readableNotes(selectedConcept.getNotes());
        if (showAllNoteLanguages) {
            return readable;
        }
        String lang = getSelectedLang();
        return readable.stream()
                .filter(note -> matchesNoteLang(note.lang(), lang))
                .toList();
    }

    /** Notes de la facette affichée, filtrées comme celles du concept (préférences des notes historique / éditoriale). */
    public List<ConceptNote> getVisibleFacetNotes() {
        return selectedFacet == null ? Collections.emptyList() : readableNotes(selectedFacet.getNotes());
    }

    /**
     * Notes que le lecteur courant peut voir : un membre connecté les voit toutes ; un visiteur
     * ne voit les notes historique et éditoriale que si les préférences du thésaurus l'autorisent.
     */
    private List<ConceptNote> readableNotes(List<ConceptNote> notes) {
        if (notes == null || notes.isEmpty()) {
            return Collections.emptyList();
        }
        boolean member = userSession.isLoggedIn();
        return notes.stream()
                .filter(note -> note != null && (member || noteVisibleToVisitor(note.typeCode())))
                .toList();
    }

    private boolean noteVisibleToVisitor(String typeCode) {
        if (visitorHistoryNoteVisible == null || visitorEditorialNoteVisible == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            visitorHistoryNoteVisible = ThesaurusPreferences.noteVisibleToVisitor(preferences, "historyNote");
            visitorEditorialNoteVisible = ThesaurusPreferences.noteVisibleToVisitor(preferences, "editorialNote");
        }
        return switch (StringUtils.defaultString(typeCode).trim()) {
            case "historyNote" -> visitorHistoryNoteVisible;
            case "editorialNote" -> visitorEditorialNoteVisible;
            default -> true;
        };
    }

    private static boolean matchesNoteLang(String noteLang, String selected) {
        String note = languagePrimary(noteLang);
        if (note.isEmpty()) {
            return true;
        }
        return Strings.CI.equals(note, languagePrimary(selected));
    }

    private static String languagePrimary(String lang) {
        String value = StringUtils.trimToEmpty(lang);
        if (value.isEmpty() || "null".equalsIgnoreCase(value)) {
            return "";
        }
        int dash = value.indexOf('-');
        int underscore = value.indexOf('_');
        int cut = dash > 0 ? dash : underscore;
        if (cut > 0) {
            value = value.substring(0, cut);
        }
        return value;
    }

    /** Libellés préférentiels des autres langues — structure {@code tr-list} de la maquette. */
    public List<ConceptLabel> getPreferredTranslations() {
        if (selectedConcept == null || selectedConcept.getTranslations() == null) {
            return Collections.emptyList();
        }
        return selectedConcept.getTranslations().stream()
                .filter(ConceptLabel::isPreferred)
                .toList();
    }

    /**
     * Traductions affichées sur la fiche : hors langue courante, pastille « à compléter »
     * si le libellé est vide (maquette EDT-9).
     */
    public List<TranslationViewItem> getTranslationViewItems() {
        String work = StringUtils.defaultString(getSelectedLang()).trim().toLowerCase(Locale.ROOT);
        List<TranslationViewItem> items = new ArrayList<>();
        for (ConceptLabel label : getPreferredTranslations()) {
            if (label == null || StringUtils.isBlank(label.lang())) {
                continue;
            }
            if (work.equals(label.lang().trim().toLowerCase(Locale.ROOT))) {
                continue;
            }
            items.add(new TranslationViewItem(
                    label.lang(),
                    StringUtils.defaultString(label.value()),
                    altTranslationsLabel(label.lang()),
                    StringUtils.isBlank(label.value())
            ));
        }
        return items;
    }

    /**
     * Traductions de la fiche facette : même présentation que le concept
     * (hors langue courante déjà filtrée à la lecture).
     */
    public List<TranslationViewItem> getFacetTranslationViewItems() {
        if (selectedFacet == null || selectedFacet.translations() == null) {
            return List.of();
        }
        String work = StringUtils.defaultString(getSelectedLang()).trim().toLowerCase(Locale.ROOT);
        List<TranslationViewItem> items = new ArrayList<>();
        for (GroupTranslationItem tr : selectedFacet.translations()) {
            if (tr == null || StringUtils.isBlank(tr.lang())) {
                continue;
            }
            if (work.equals(tr.lang().trim().toLowerCase(Locale.ROOT))) {
                continue;
            }
            items.add(new TranslationViewItem(
                    tr.lang(),
                    StringUtils.defaultString(tr.value()),
                    "",
                    StringUtils.isBlank(tr.value())
            ));
        }
        return items;
    }

    public boolean isLanguageCodes() {
        if (languageCodes == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            languageCodes = preferences != null && preferences.languageCodes();
        }
        return languageCodes;
    }

    public void clearLanguageDisplayPreference() {
        languageCodes = null;
    }

    public String languageMark(String lang) {
        if (isLanguageCodes()) {
            return "";
        }
        return flagEmoji(lang);
    }

    public boolean hasLanguageFlag(String lang) {
        if (isLanguageCodes()) {
            return false;
        }
        String emoji = flagEmoji(lang);
        return StringUtils.isNotBlank(emoji) && !"🏳️".equals(emoji);
    }

    public String textDirection(String lang) {
        String code = StringUtils.defaultString(lang).trim().toLowerCase(Locale.ROOT);
        if (code.contains("-")) {
            code = code.substring(0, code.indexOf('-'));
        }
        return switch (code) {
            case "ar", "he", "fa", "ur" -> "rtl";
            default -> "ltr";
        };
    }

    @Getter
    public static final class TranslationViewItem implements Serializable {
        private final String lang;
        private final String value;
        private final String alts;
        private final boolean todo;

        public TranslationViewItem(String lang, String value, String alts, boolean todo) {
            this.lang = lang;
            this.value = value;
            this.alts = alts;
            this.todo = todo;
        }
    }

    /** Formes alternatives d'une traduction, une par pastille (même présentation que le bloc Libellés). */
    public List<String> altTranslationList(String lang) {
        if (selectedConcept == null || selectedConcept.getTranslations() == null || StringUtils.isBlank(lang)) {
            return List.of();
        }
        return selectedConcept.getTranslations().stream()
                .filter(label -> !label.isPreferred() && !label.isHidden() && lang.equalsIgnoreCase(label.lang()))
                .map(ConceptLabel::value)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    public String altTranslationsLabel(String lang) {
        if (selectedConcept == null || selectedConcept.getTranslations() == null
                || StringUtils.isBlank(lang)) {
            return "";
        }
        return selectedConcept.getTranslations().stream()
                .filter(label -> !label.isPreferred() && !label.isHidden()
                        && lang.equalsIgnoreCase(label.lang()))
                .map(ConceptLabel::value)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining(", "));
    }

    public List<ConceptNote> notesOfType(String typeCode) {
        return getDisplayedNotes().stream()
                .filter(note -> Strings.CS.equals(note.typeCode(), typeCode))
                .toList();
    }

    public String flagEmoji(String lang) {
        String code = StringUtils.defaultString(lang).trim().toLowerCase(Locale.ROOT);
        if (code.contains("-")) {
            code = code.substring(0, code.indexOf('-'));
        }
        String region = switch (code) {
            case "en" -> "gb";
            case "ar" -> "sa";
            case "zh" -> "cn";
            case "ja" -> "jp";
            case "ko" -> "kr";
            case "el" -> "gr";
            case "uk" -> "ua";
            case "cs" -> "cz";
            case "da" -> "dk";
            case "sv" -> "se";
            case "nb", "nn", "no" -> "no";
            case "he" -> "il";
            case "fa" -> "ir";
            case "hi" -> "in";
            case "eu" -> "es";
            case "ca" -> "es";
            case "cy" -> "gb";
            default -> code.length() == 2 ? code : "";
        };
        if (region.length() != 2 || !region.chars().allMatch(ch -> ch >= 'a' && ch <= 'z')) {
            return "🏳️";
        }
        return new String(Character.toChars(0x1F1E6 + (region.charAt(0) - 'a')))
                + new String(Character.toChars(0x1F1E6 + (region.charAt(1) - 'a')));
    }

    public String languageLabel(String lang) {
        if (StringUtils.isBlank(lang)) {
            return "";
        }
        return getLanguages().stream()
                .filter(item -> lang.equalsIgnoreCase(item.code()))
                .map(ThesaurusLanguage::getValue)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse(lang);
    }

    public String skosExportUrl(String format) {
        return skosExportUrl(format, true);
    }

    /** Lien d'export SKOS : ancienne adresse /api tant que l'API V1 est active, sinon API V2. */
    public String skosExportUrl(String format, boolean apiV1Enabled) {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return "#";
        }
        String extension = switch (StringUtils.defaultString(format).toLowerCase(Locale.ROOT)) {
            case "json" -> "json";
            case "jsonld" -> "jsonld";
            case "turtle", "ttl" -> "ttl";
            default -> "rdf";
        };
        String contextPath = requestContextPath();
        String conceptId = selectedConcept.getSummary().getConceptId();
        if (!apiV1Enabled) {
            String v2Format = switch (extension) {
                case "json" -> "json";
                case "jsonld" -> "jsonld";
                case "ttl" -> "turtle";
                default -> "skos";
            };
            return contextPath + "/openapi/v2/public/thesauri/" + org.springframework.web.util.UriUtils.encodePathSegment(getId(), java.nio.charset.StandardCharsets.UTF_8)
                    + "/concepts/" + org.springframework.web.util.UriUtils.encodePathSegment(conceptId, java.nio.charset.StandardCharsets.UTF_8) + "/export?format=" + v2Format;
        }
        return contextPath + "/api/" + getId() + "." + conceptId + "." + extension;
    }

    public boolean isDetailVisible() {
        ensureOpenedConceptFromRequest();
        return selectedConcept != null || selectedFacet != null;
    }

    public boolean isConceptSelected() {
        return ConceptTreeNodeKinds.CONCEPT.equals(selectedKind) && selectedConcept != null;
    }

    public boolean isCandidateSelected() {
        return ConceptTreeNodeKinds.CANDIDAT.equals(selectedKind) && selectedConcept != null;
    }

    public boolean isRejectedSelected() {
        return isCandidateSelected() && candidateRejected;
    }

    /** Après réactivation : force le mode « en attente » côté sélection arbre/fiche. */
    public void markSelectedCandidatePending() {
        candidateRejected = false;
        if (selectedConcept != null) {
            selectedKind = ConceptTreeNodeKinds.CANDIDAT;
        }
    }

    /**
     * Après acceptation : la fiche ouverte est un concept, même si la lecture
     * du statut renvoie encore {@code CA} dans la même requête.
     */
    public void markSelectedAsConcept() {
        candidateRejected = false;
        candidateBy = "";
        candidateOn = "";
        if (selectedConcept != null) {
            selectedKind = ConceptTreeNodeKinds.CONCEPT;
        }
        touchOpenedConcept();
    }

    /** Après refus : la fiche ouverte reste un candidat, au statut rejeté. */
    public void markSelectedRejected() {
        candidateRejected = true;
        if (selectedConcept != null) {
            selectedKind = ConceptTreeNodeKinds.CANDIDAT;
        }
        touchOpenedConcept();
    }

    /** Force la fiche candidat à relire son statut au prochain affichage. */
    public void touchOpenedConcept() {
        conceptRevision++;
    }

    /**
     * Le nœud déjà chargé passe en « inséré » sans reconstruire l'arbre
     * (l'arbre de la vue reste en cache tant que la page n'est pas rechargée).
     * S'il n'est pas dans les nœuds chargés, l'arbre est invalidé pour le prochain rendu.
     */
    public void markTreeNodeInserted(String conceptId) {
        ThesaurusTreeNode node = loadedTreeNode(conceptId);
        if (node == null) {
            invalidateTree();
            return;
        }
        node.setNodeType(node.isHasChildren() ? "concept" : "file");
        node.setStatus("insere");
        node.setCandidateBy("");
        node.setCandidateOn("");
    }

    /** Même mise à jour immédiate pour un candidat refusé depuis la fiche. */
    public void markTreeNodeRejected(String conceptId) {
        ThesaurusTreeNode node = loadedTreeNode(conceptId);
        if (node == null) {
            invalidateTree();
            return;
        }
        node.setNodeType(ConceptTreeNodeKinds.REJETE);
        node.setStatus(ConceptTreeNodeKinds.REJETE);
    }

    private ThesaurusTreeNode loadedTreeNode(String conceptId) {
        if (StringUtils.isBlank(conceptId) || treeRoots == null) {
            return null;
        }
        return findLoadedTreeNode(treeRoots, conceptId);
    }

    private ThesaurusTreeNode findLoadedTreeNode(List<ThesaurusTreeNode> nodes, String conceptId) {
        if (nodes == null) {
            return null;
        }
        for (ThesaurusTreeNode node : nodes) {
            if (conceptId.equalsIgnoreCase(node.getId())) {
                return node;
            }
            ThesaurusTreeNode found = findLoadedTreeNode(node.getChildren(), conceptId);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public boolean isFacetSelected() {
        return ConceptTreeNodeKinds.FACET.equals(selectedKind) && selectedFacet != null;
    }

    public boolean isSelectedConceptDeprecated() {
        return selectedConcept != null && selectedConcept.isDeprecated();
    }

    /** Statut visuel aligné sur la maquette {@code target.html} : {@code valide} / {@code candidat} / {@code deprecie}. */
    public String getConceptDisplayStatus() {
        if (isRejectedSelected()) {
            return ConceptTreeNodeKinds.REJETE;
        }
        if (isCandidateSelected()) {
            return ConceptTreeNodeKinds.CANDIDAT;
        }
        if (isSelectedConceptDeprecated()) {
            return ConceptTreeNodeKinds.DEPRECIE;
        }
        return ConceptTreeNodeKinds.VALIDE;
    }

    public String getConceptUri() {
        if (selectedConcept == null || selectedConcept.getIdentifiers() == null) {
            return "";
        }
        ConceptIdentifiers identifiers = selectedConcept.getIdentifiers();
        if (identifiers.isShowOriginalUri() && StringUtils.isNotBlank(identifiers.getOriginalUri())) {
            return identifiers.getOriginalUri();
        }
        return StringUtils.defaultString(identifiers.getInternalPermalinkUrl());
    }

    /** Identifiant ARK du concept, sans préfixe de serveur. */
    public String getArkIdentifier() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return "";
        }
        return StringUtils.trimToEmpty(selectedConcept.getSummary().getArkId());
    }

    /** Adresse de cette instance : {base}/idt={thésaurus}&idc={concept}. */
    public String getLocalConceptUri() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            return "";
        }
        String thesaurusId = StringUtils.trimToEmpty(selectedConcept.getSummary().getThesaurusId());
        String conceptId = StringUtils.trimToEmpty(selectedConcept.getSummary().getConceptId());
        if (thesaurusId.isEmpty() || conceptId.isEmpty()) {
            return "";
        }
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null) {
            return "";
        }
        HttpServletRequest request = (HttpServletRequest) facesContext.getExternalContext().getRequest();
        String host = request.getHeader("host");
        if (StringUtils.isBlank(host)) {
            return "";
        }
        String protocol = request.isSecure() ? "https://" : "http://";
        String contextPath = StringUtils.defaultString(request.getContextPath());
        return protocol + host + contextPath + "/idt=" + thesaurusId + "&idc=" + conceptId;
    }

    public boolean isBreadcrumbEnabled() {
        if (breadcrumbEnabled == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            breadcrumbEnabled = preferences != null && preferences.breadcrumb();
        }
        return breadcrumbEnabled;
    }

    public boolean isCustomRelationVisible() {
        if (customRelationVisible == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            customRelationVisible = preferences != null && preferences.useCustomRelation();
        }
        return customRelationVisible;
    }

    /**
     * Préférence « Activer les propositions de modifications pour les concepts ».
     */
    public boolean isSuggestionEnabled() {
        if (suggestionEnabled == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            suggestionEnabled = preferences != null && preferences.suggestion();
        }
        return suggestionEnabled;
    }

    /**
     * Tri par défaut de l'arbre, d'après la préférence « Tri par défaut sur la notation ».
     * Le switch du menu contextuel peut le surcharger pour la vue courante (comme le legacy).
     */
    public boolean isSortByNotation() {
        if (sortByNotation == null) {
            ThesaurusPreferences preferences = loadThesaurusPreferences();
            sortByNotation = preferences != null && preferences.sortByNotation();
        }
        return sortByNotation;
    }

    public void setAlphabeticSort() {
        applyTreeSort(false);
    }

    public void setNotationSort() {
        applyTreeSort(true);
    }

    /**
     * Recharge le tri de l'arbre après enregistrement des préférences (même vue, sidebar visible).
     */
    public void applyPreferenceTreeSort(boolean byNotation) {
        applyTreeSort(byNotation);
    }

    private void applyTreeSort(boolean byNotation) {
        sortByNotation = byNotation;
        invalidateTree();
    }

    private ThesaurusPreferences loadThesaurusPreferences() {
        return thesaurusPreferenceService.loadPreferencesOrNull(
                getId(),
                thesaurusContext.resolveWorkLanguage()
        );
    }

    public String noteTypeLabel(String typeCode) {
        return switch (StringUtils.defaultString(typeCode)) {
            case "definition" -> I18n.tr("search.note");
            case "scopeNote" -> I18n.tr("java.noteType.scopeNote");
            case "example" -> I18n.tr("java.noteType.example");
            case "historyNote" -> I18n.tr("java.noteType.historyNote");
            case "editorialNote" -> I18n.tr("rightbody.concept.editorial_note");
            case "changeNote" -> I18n.tr("java.noteType.changeNote");
            default -> I18n.tr("java.noteType.note");
        };
    }

    public String dash(String value) {
        return StringUtils.isBlank(value) ? "—" : value;
    }

    private String labelDisplayKey = "";
    private String labelDisplay = "";
    private boolean labelFromSource;
    private String labelSourceName = "";
    private String labelSourceCode = "";
    private String treeSourceLangId = "";
    private String treeSourceLang = "";

    public String getDisplayedPreferredLabel() {
        refreshLabelDisplay();
        return labelDisplay;
    }

    public boolean isPreferredLabelFromSource() {
        refreshLabelDisplay();
        return labelFromSource;
    }

    public String getSourceLanguageName() {
        refreshLabelDisplay();
        return labelSourceName;
    }

    public String getSourceLanguageCode() {
        refreshLabelDisplay();
        return labelSourceCode;
    }

    public String getTreeSourceLanguageCode() {
        String thesaurusId = StringUtils.defaultString(getId());
        if (!thesaurusId.equals(treeSourceLangId)) {
            treeSourceLangId = thesaurusId;
            treeSourceLang = readSourceLanguageCode();
        }
        return treeSourceLang;
    }

    private void refreshLabelDisplay() {
        if (selectedConcept == null || selectedConcept.getSummary() == null) {
            labelDisplayKey = "";
            labelDisplay = "";
            labelFromSource = false;
            labelSourceName = "";
            labelSourceCode = "";
            return;
        }
        String conceptId = selectedConcept.getSummary().getConceptId();
        String preferred = selectedConcept.getSummary().getPreferredLabel();
        String key = StringUtils.defaultString(getId()) + "|" + conceptId + "|" + getSelectedLang() + "|" + preferred;
        if (key.equals(labelDisplayKey)) {
            return;
        }
        labelDisplayKey = key;
        if (!SourceLabelFallback.missing(preferred, conceptId)) {
            labelDisplay = preferred;
            labelFromSource = false;
            labelSourceName = "";
            labelSourceCode = "";
            return;
        }
        String sourceLang = readSourceLanguageCode();
        String source = conceptReadService.sourcePreferredLabel(getId(), conceptId, getSelectedLang());
        if (StringUtils.isNotBlank(source)) {
            labelDisplay = source;
            labelFromSource = true;
            labelSourceCode = sourceLang;
            labelSourceName = languageLabel(sourceLang);
            return;
        }
        labelDisplay = StringUtils.defaultIfBlank(conceptId, preferred);
        labelFromSource = false;
        labelSourceName = "";
        labelSourceCode = "";
    }

    private String readSourceLanguageCode() {
        ThesaurusPreferences preferences = loadThesaurusPreferences();
        return preferences == null ? "" : StringUtils.defaultString(preferences.sourceLang());
    }

    public String getCandidateTitle() {
        return selectedConcept == null ? "" : StringUtils.defaultString(selectedConcept.getSummary().getPreferredLabel());
    }

    public String getCandidatePath() {
        if (selectedConcept == null || selectedConcept.getBreadcrumb() == null) {
            return "";
        }
        return selectedConcept.getBreadcrumb().stream()
                .map(BreadcrumbStep::getLabel)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining(" › "));
    }

    public String getCandidateParentName() {
        if (selectedConcept == null || selectedConcept.getBroaderTerms() == null
                || selectedConcept.getBroaderTerms().isEmpty()) {
            return "";
        }
        return selectedConcept.getBroaderTerms().get(0).getDisplayLabel();
    }

    public boolean isCandidateUnderParent() {
        return StringUtils.isNotBlank(getCandidateParentName());
    }

    public String getCandidateAlts() {
        return selectedConcept == null ? "" : joinValues(selectedConcept.getSynonyms());
    }

    public String getCandidateCollections() {
        return selectedConcept == null ? "" : joinRelations(selectedConcept.getCollections());
    }

    public String getCandidateBroader() {
        return selectedConcept == null ? "" : joinRelations(selectedConcept.getBroaderTerms());
    }

    public String getCandidateNarrower() {
        return selectedConcept == null ? "" : joinRelations(selectedConcept.getNarrowerTerms());
    }

    public String getCandidateRelated() {
        return selectedConcept == null ? "" : joinRelations(selectedConcept.getRelatedTerms());
    }

    public String getCandidateTranslation(String lang) {
        if (selectedConcept == null || selectedConcept.getTranslations() == null || StringUtils.isBlank(lang)) {
            return "";
        }
        return selectedConcept.getTranslations().stream()
                .filter(item -> lang.equalsIgnoreCase(item.getLang()))
                .map(ConceptLabel::getValue)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse("");
    }

    public String getCandidateDefinition() {
        return firstNote("definition");
    }

    public String getCandidateScopeNote() {
        return firstNote("scopeNote");
    }

    private String firstNote(String typeCode) {
        if (selectedConcept == null || selectedConcept.getNotes() == null) {
            return "";
        }
        return selectedConcept.getNotes().stream()
                .filter(note -> typeCode.equals(note.getTypeCode()))
                .map(ConceptNote::getValue)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse("");
    }

    private static String joinValues(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().filter(StringUtils::isNotBlank).collect(Collectors.joining(", "));
    }

    private static String joinRelations(List<ConceptRelation> relations) {
        if (relations == null || relations.isEmpty()) {
            return "";
        }
        return relations.stream()
                .map(ConceptRelation::getDisplayLabel)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining(", "));
    }

    public String getHomePageHtml() {
        return StringUtils.defaultString(home().homePageHtml());
    }

    public boolean isHomePageHtmlPresent() {
        return StringUtils.isNotBlank(getHomePageHtml());
    }

    public boolean isCanEdit() {
        if (canEdit != null) {
            return canEdit;
        }
        Integer userId = userSession.getCurrentUserId();
        String thesaurusId = getId();
        if (userId == null || StringUtils.isBlank(thesaurusId)) {
            canEdit = false;
            return false;
        }
        canEdit = rightsService.canOnThesaurus(userId, Permission.MANAGE_THESAURUS, thesaurusId);
        return canEdit;
    }

    /**
     * Menu contextuel à côté du fil d'Ariane : rôle manager (comme {@code hasRoleAsManager} legacy).
     */
    public boolean isConceptActionsVisible() {
        if (isCandidateSelected()) {
            return false;
        }
        if (conceptActionsVisible != null) {
            return conceptActionsVisible;
        }
        Integer userId = userSession.getCurrentUserId();
        String thesaurusId = getId();
        if (userId == null || StringUtils.isBlank(thesaurusId)) {
            conceptActionsVisible = false;
            return false;
        }
        conceptActionsVisible = rightsService.canOnThesaurus(
                userId, Permission.MUTATE_CONCEPT_STRUCTURE, thesaurusId);
        return conceptActionsVisible;
    }

    public boolean isSuperAdmin() {
        return userSession.isSuperAdmin();
    }

    public void startEditing() {
        saveMessage = null;
        saveError = false;
        if (!isCanEdit()) {
            return;
        }
        homeHtml = thesaurusHomeWriteService.loadHtml(getId(), thesaurusContext.resolveWorkLanguage());
        editing = true;
    }

    public void cancelEditing() {
        editing = false;
        homeHtml = null;
        saveMessage = null;
        saveError = false;
    }

    public void saveHomeHtml() {
        saveMessage = null;
        saveError = false;
        if (!isCanEdit()) {
            saveError = true;
            saveMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }
        boolean ok = thesaurusHomeWriteService.saveHtml(
                getId(),
                thesaurusContext.resolveWorkLanguage(),
                homeHtml
        );
        if (!ok) {
            saveError = true;
            saveMessage = I18n.tr("java.ui.enregistrementEchoue");
            return;
        }
        editing = false;
        homeHtml = null;
        invalidateHomeOverview();
        saveMessage = I18n.tr("java.ui.descriptionEnregistree");
    }

    private ThesaurusHomeOverview home() {
        if (homeOverview == null) {
            homeOverview = thesaurusHomeReadService.loadOverview(
                    getId(),
                    thesaurusContext.resolveWorkLanguage(),
                    getTitle()
            );
        }
        return homeOverview;
    }

    public void refreshHomeOverview() {
        invalidateHomeOverview();
    }

    private void refreshPropositionBadge() {
        if (propositionBean != null) {
            propositionBean.refreshBadgeCount();
        }
    }

    private void invalidateHomeOverview() {
        homeOverview = null;
    }

    /** Après création ou suppression d'un concept : le compteur « N concepts » de l'en-tête est recalculé. */
    public void refreshConceptCount() {
        invalidateHomeOverview();
    }

    private void invalidateTree() {
        treeRoots = null;
    }

    public void reloadTree() {
        invalidateTree();
    }

    /** Recharge l'arbre et déplie le chemin du concept, comme après un glisser-déposer. */
    public void reloadTreeRevealing(String conceptId) {
        invalidateTree();
        if (StringUtils.isBlank(conceptId)) {
            return;
        }
        setRevealId(conceptId);
        revealInTree();
    }

    private void ensureTreeLoaded() {
        if (treeRoots != null) {
            return;
        }
        treeRoots = new ArrayList<>();
        if (StringUtils.isBlank(getId())) {
            return;
        }
        List<ConceptTreeNodeData> roots = conceptReadService.loadTreeRootNodes(
                getId(),
                getSelectedLang(),
                isSortByNotation()
        );
        if (roots == null) {
            return;
        }
        for (ConceptTreeNodeData data : roots) {
            treeRoots.add(toTreeNode(data, 0, ""));
        }
        applyCandidateMeta(treeRoots);
    }

    private void loadTreeChildren(ThesaurusTreeNode parent) {
        List<ConceptTreeNodeData> children = conceptReadService.loadTreeChildNodes(
                parent.getId(),
                parent.getNodeType(),
                getId(),
                getSelectedLang(),
                isSortByNotation()
        );
        parent.getChildren().clear();
        if (children != null) {
            for (ConceptTreeNodeData data : children) {
                parent.getChildren().add(toTreeNode(data, parent.getDepth() + 1, parent.getPath()));
            }
        }
        applyCandidateMeta(parent.getChildren());
        parent.setChildrenLoaded(true);
    }

    private ThesaurusTreeNode toTreeNode(ConceptTreeNodeData data, int depth, String parentPath) {
        ThesaurusTreeNode node = new ThesaurusTreeNode();
        node.setId(data.getNodeId());
        node.setLabel(data.getLabel());
        node.setSourceLabel(data.isSourceLabel());
        node.setNotation(data.getNotation());
        node.setNodeType(data.getNodeType());
        node.setHasChildren(data.isHasChildren());
        node.setDepth(depth);
        node.setPath(StringUtils.isBlank(parentPath) ? data.getLabel() : parentPath + "/" + data.getLabel());
        if (ConceptTreeNodeKinds.CANDIDAT.equals(data.getNodeType())) {
            node.setStatus(ConceptTreeNodeKinds.CANDIDAT);
        } else if ("insere".equals(data.getNodeType())) {
            node.setStatus("insere");
        } else if (ConceptTreeNodeKinds.REJETE.equals(data.getNodeType())) {
            node.setStatus(ConceptTreeNodeKinds.REJETE);
        } else if ("deprecated".equals(data.getNodeType())) {
            node.setStatus(ConceptTreeNodeKinds.DEPRECIE);
        } else {
            node.setStatus(ConceptTreeNodeKinds.VALIDE);
        }
        return node;
    }

    private void applySelectedCandidateMeta(String conceptId) {
        for (Object[] row : conceptReadService.loadCandidateMeta(getId(), List.of(conceptId))) {
            if (row == null || row.length < 3 || row[0] == null || !conceptId.equals(row[0].toString())) {
                continue;
            }
            candidateBy = row[1] == null ? "" : row[1].toString();
            candidateOn = row[2] == null ? "" : row[2].toString();
            if (row.length > 3 && row[3] != null) {
                candidateRejected = toCandidatStatus(row[3]) == CandidatStatusCode.REJECTED;
            }
            return;
        }
    }

    private void applyCandidateMeta(List<ThesaurusTreeNode> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }
        List<String> ids = nodes.stream()
                .filter(ThesaurusTreeNode::isCandidate)
                .map(ThesaurusTreeNode::getId)
                .filter(StringUtils::isNotBlank)
                .toList();
        if (ids.isEmpty()) {
            return;
        }
        for (Object[] row : conceptReadService.loadCandidateMeta(getId(), ids)) {
            String id = row[0] == null ? "" : row[0].toString();
            String by = row[1] == null ? "" : row[1].toString();
            String on = row[2] == null ? "" : row[2].toString();
            for (ThesaurusTreeNode node : nodes) {
                if (id.equals(node.getId())) {
                    node.setCandidateBy(by);
                    node.setCandidateOn(on);
                }
            }
        }
    }

    private void appendVisibleNodes(List<ThesaurusTreeNode> nodes, List<ThesaurusTreeNode> out) {
        if (nodes == null) {
            return;
        }
        for (ThesaurusTreeNode node : nodes) {
            out.add(node);
            if (node.isExpanded() && !node.getChildren().isEmpty()) {
                appendVisibleNodes(node.getChildren(), out);
            }
        }
    }

    private boolean expandTreePath(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        for (int start = 0; start < ids.size(); start++) {
            if (expandTreePathFrom(getTreeRoots(), ids, start)) {
                return true;
            }
        }
        return false;
    }

    private boolean expandTreePathFrom(List<ThesaurusTreeNode> siblings, List<String> ids, int index) {
        if (siblings == null || index >= ids.size()) {
            return index >= ids.size();
        }
        String targetId = ids.get(index);
        for (ThesaurusTreeNode node : siblings) {
            if (!targetId.equalsIgnoreCase(node.getId())) {
                continue;
            }
            boolean last = index == ids.size() - 1;
            if (!last && node.isHasChildren()) {
                node.setExpanded(true);
                if (!node.isChildrenLoaded()) {
                    loadTreeChildren(node);
                }
                return expandTreePathFrom(node.getChildren(), ids, index + 1);
            }
            return last;
        }
        return expandThroughFacet(siblings, ids, index);
    }

    /** Les membres d'une facette ne sont pas sous le concept parent dans l'arbre, mais sous la facette. */
    private boolean expandThroughFacet(List<ThesaurusTreeNode> siblings, List<String> ids, int index) {
        String targetId = ids.get(index);
        for (ThesaurusTreeNode facet : siblings) {
            if (!ConceptTreeNodeKinds.FACET.equalsIgnoreCase(facet.getNodeType()) || !facet.isHasChildren()) {
                continue;
            }
            if (!facet.isChildrenLoaded()) {
                loadTreeChildren(facet);
            }
            boolean holdsTarget = facet.getChildren().stream()
                    .anyMatch(child -> targetId.equalsIgnoreCase(child.getId()));
            if (holdsTarget && expandTreePathFrom(facet.getChildren(), ids, index)) {
                facet.setExpanded(true);
                return true;
            }
        }
        return false;
    }

    private ThesaurusTreeNode findTreeNodeByPath(List<ThesaurusTreeNode> nodes, String path) {
        if (nodes == null || StringUtils.isBlank(path)) {
            return null;
        }
        for (ThesaurusTreeNode node : nodes) {
            if (path.equals(node.getPath())) {
                return node;
            }
            ThesaurusTreeNode found = findTreeNodeByPath(node.getChildren(), path);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void applyTitleForWorkLanguage(String lang) {
        ensureLanguagesLoaded();
        if (languages == null || StringUtils.isBlank(lang)) {
            return;
        }
        languages.stream()
                .filter(item -> lang.equalsIgnoreCase(item.code()))
                .map(ThesaurusLanguage::labelTheso)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .ifPresent(thesaurusContext::setCurrentThesaurusTitle);
    }

    private void ensureLanguagesLoaded() {
        if (languages != null) {
            return;
        }
        if (StringUtils.isBlank(getId())) {
            languages = Collections.emptyList();
            return;
        }
        languages = thesaurusPreferenceService.loadUsedLanguages(getId(), localeBean.getIdLangue());
        if (languages == null) {
            languages = Collections.emptyList();
        }
    }

    private boolean languageExists(String lang) {
        return StringUtils.isNotBlank(lang)
                && languages.stream().anyMatch(item -> item.code().equalsIgnoreCase(lang));
    }

    private static int toCandidatStatus(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static String formatCount(int count) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(count);
    }

    private String requestContextPath() {
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext == null) {
            return "";
        }
        return StringUtils.defaultString(facesContext.getExternalContext().getRequestContextPath());
    }

    private void resetConceptExtras() {
        branchConceptCount = 0;
        narrowerTotal = 0;
        corpusSearched = false;
        displayedCorpusLinks = Collections.emptyList();
        conceptMetadata = List.of();
        broaderVisible = RELATION_STEP;
        narrowerVisible = NARROWER_STEP;
        relatedVisible = RELATION_STEP;
        broaderFreshFrom = RELATION_STEP;
        narrowerFreshFrom = NARROWER_STEP;
        relatedFreshFrom = RELATION_STEP;
        narrowerMore = false;
        narrowerOffset = 0;
        loadedNarrowers = List.of();
        visibleBroaders = List.of();
        visibleNarrowers = List.of();
        visibleRelateds = List.of();
    }

    private void prepareRelationWindows() {
        broaderVisible = RELATION_STEP;
        relatedVisible = RELATION_STEP;
        narrowerVisible = NARROWER_STEP;
        broaderFreshFrom = RELATION_STEP;
        relatedFreshFrom = RELATION_STEP;
        narrowerFreshFrom = NARROWER_STEP;
        loadedNarrowers = new ArrayList<>();
        if (selectedConcept != null && selectedConcept.getNarrowerTerms() != null) {
            loadedNarrowers.addAll(selectedConcept.getNarrowerTerms());
        }
        narrowerMore = conceptFullReadService.hasMoreFromBatch(loadedNarrowers);
        narrowerOffset = narrowerMore ? conceptFullReadService.nextNarrowerOffset(0) : 0;
        refreshVisibleRelations();
    }

    private void refreshVisibleRelations() {
        visibleBroaders = sliceRelations(
                selectedConcept == null ? null : selectedConcept.getBroaderTerms(), broaderVisible);
        visibleRelateds = sliceRelations(
                selectedConcept == null ? null : selectedConcept.getRelatedTerms(), relatedVisible);
        visibleNarrowers = sliceRelations(loadedNarrowers, narrowerVisible);
    }

    private void fillNarrowers() {
        while (narrowerMore && loadedNarrowers.size() < narrowerVisible) {
            if (selectedConcept == null || selectedConcept.getSummary() == null) {
                narrowerMore = false;
                return;
            }
            int before = loadedNarrowers.size();
            List<ConceptHierarchicalRelation> batch = conceptFullReadService.loadMoreNarrowers(
                    getId(),
                    selectedConcept.getSummary().getConceptId(),
                    getSelectedLang(),
                    narrowerOffset,
                    userSession.isLoggedIn()
            );
            if (batch == null || batch.isEmpty()) {
                narrowerMore = false;
                return;
            }
            appendNarrowers(batch);
            narrowerMore = conceptFullReadService.hasMoreFromBatch(batch);
            narrowerOffset = conceptFullReadService.nextNarrowerOffset(narrowerOffset);
            if (loadedNarrowers.size() == before) {
                narrowerMore = false;
            }
        }
    }

    private void appendNarrowers(List<ConceptHierarchicalRelation> batch) {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (ConceptRelation existing : loadedNarrowers) {
            seen.add(relationKey(existing.getConceptId(), existing.getRole()));
        }
        for (ConceptHierarchicalRelation relation : batch) {
            if (relation == null || StringUtils.isBlank(relation.conceptId())) {
                continue;
            }
            if (!seen.add(relationKey(relation.conceptId(), relation.role()))) {
                continue;
            }
            loadedNarrowers.add(new ConceptRelation(
                    relation.conceptId(),
                    StringUtils.defaultString(relation.label()),
                    StringUtils.defaultString(relation.uri()),
                    StringUtils.defaultString(relation.role())
            ));
        }
    }

    private static String relationKey(String conceptId, String role) {
        return StringUtils.trimToEmpty(conceptId) + "|" + StringUtils.trimToEmpty(role);
    }

    private static List<ConceptRelation> sliceRelations(List<ConceptRelation> values, int visible) {
        if (values == null || values.isEmpty() || visible <= 0) {
            return List.of();
        }
        return List.copyOf(values.subList(0, Math.min(visible, values.size())));
    }

    private static boolean hasMoreRelations(List<ConceptRelation> values, int visible) {
        return values != null && values.size() > visible;
    }

    private int freshFrom(String kind) {
        if ("nt".equals(kind)) {
            return narrowerFreshFrom;
        }
        if ("rt".equals(kind)) {
            return relatedFreshFrom;
        }
        return broaderFreshFrom;
    }

    private void loadConceptMetadata(String conceptId) {
        List<Object[]> rows = conceptDcTermRepository.findDisplayedMetadata(getId(), conceptId);
        if (rows == null || rows.isEmpty()) {
            conceptMetadata = List.of();
            return;
        }
        List<ThesaurusMetadataItem> items = new ArrayList<>();
        for (Object[] row : rows) {
            String name = metadataCell(row, 0);
            String value = metadataCell(row, 1);
            if (value.isEmpty() || "null".equalsIgnoreCase(value) || name.isEmpty() || "maitre".equalsIgnoreCase(name)) {
                continue;
            }
            if (replacementShownInForm(name)) {
                continue;
            }
            String language = metadataCell(row, 2);
            if ("null".equalsIgnoreCase(language)) {
                language = "";
            }
            items.add(new ThesaurusMetadataItem(0, name, value, language, metadataCell(row, 3)));
        }
        conceptMetadata = List.copyOf(items);
    }

    private static String metadataCell(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) {
            return "";
        }
        return StringUtils.trimToEmpty(row[index].toString());
    }

    private boolean replacementShownInForm(String name) {
        if (selectedConcept == null) {
            return false;
        }
        String key = dcLocalName(name).toLowerCase(Locale.ROOT);
        if ("replaces".equals(key)) {
            return selectedConcept.getReplaces() != null && !selectedConcept.getReplaces().isEmpty();
        }
        if ("isreplacedby".equals(key)) {
            return selectedConcept.getReplacedBy() != null && !selectedConcept.getReplacedBy().isEmpty();
        }
        return false;
    }

    public String metadataLabel(String name) {
        String key = dcLocalName(name);
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "creator" -> I18n.tr("java.ui.createur");
            case "contributor" -> I18n.tr("java.dc.contributor");
            case "subject" -> I18n.tr("java.dc.subject");
            case "description" -> I18n.tr("java.dc.description");
            case "publisher" -> I18n.tr("java.ui.editeur");
            case "date" -> I18n.tr("java.dc.date");
            case "type" -> I18n.tr("java.dc.type");
            case "format" -> I18n.tr("java.dc.format");
            case "identifier" -> I18n.tr("java.dc.identifier");
            case "source" -> I18n.tr("java.dc.source");
            case "language" -> I18n.tr("java.dc.language");
            case "relation" -> I18n.tr("java.dc.relation");
            case "coverage" -> I18n.tr("java.dc.coverage");
            case "rights" -> I18n.tr("java.dc.rights");
            case "rightsholder" -> I18n.tr("java.ui.titulaireDroits");
            case "conformsto" -> I18n.tr("java.ui.conforme");
            case "created" -> I18n.tr("java.dc.created");
            case "modified" -> I18n.tr("view.table.col.modified");
            case "license" -> I18n.tr("java.dc.license");
            case "replaces" -> I18n.tr("java.dc.replaces");
            case "isreplacedby" -> I18n.tr("rightbody.conceptdialog.is_replaced_by");
            case "alternative" -> I18n.tr("java.dc.alternative");
            case "title" -> I18n.tr("java.dc.title");
            case "maitre" -> I18n.tr("picker.sync.master");
            default -> key.isEmpty() ? StringUtils.defaultString(name) : key;
        };
    }

    private static String dcLocalName(String name) {
        String value = StringUtils.trimToEmpty(name);
        int cut = Math.max(value.lastIndexOf('#'), Math.max(value.lastIndexOf('/'), value.lastIndexOf(':')));
        if (cut >= 0 && cut < value.length() - 1) {
            value = value.substring(cut + 1);
        }
        return value;
    }

    private static String formatGpsPoint(ConceptGpsPoint point) {
        return formatGpsCoordinate(point.latitude()) + " " + formatGpsCoordinate(point.longitude());
    }

    private static String formatGpsCoordinate(double value) {
        return ConceptGpsPoint.formatCoordinate(value);
    }
}
