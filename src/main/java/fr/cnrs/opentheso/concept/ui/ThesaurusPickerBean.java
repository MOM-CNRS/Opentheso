package fr.cnrs.opentheso.concept.ui;

import fr.cnrs.opentheso.config.JsfPrettyUrlFilter;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.concept.model.ThesaurusPickerRow;
import fr.cnrs.opentheso.concept.service.ConsultationCatalogService;
import fr.cnrs.opentheso.setting.service.ThesaurusAccessService;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.NavigationBean;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.toolbox.model.LanguageOption;
import fr.cnrs.opentheso.toolbox.model.ProjectOption;
import fr.cnrs.opentheso.toolbox.service.EditionThesaurusService;
import fr.cnrs.opentheso.toolbox.service.ModifyThesaurusService;
import fr.cnrs.opentheso.toolbox.service.NewThesaurusService;
import fr.cnrs.opentheso.toolbox.ui.NewThesaurusEditor;
import jakarta.annotation.PostConstruct;
import jakarta.faces.component.EditableValueHolder;
import jakarta.faces.component.visit.VisitContext;
import jakarta.faces.component.visit.VisitResult;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.io.IOException;
import java.io.Serializable;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Getter
@Setter
@ViewScoped
@Named("thesaurusPickerBean")
@RequiredArgsConstructor
public class ThesaurusPickerBean implements Serializable {

    public static final String TAB_ALL = "all";
    public static final String TAB_MEMBER = "member";
    public static final String TAB_PUBLIC = "public";

    private static final List<ColumnDef> COLUMN_DEFS = List.of(
            new ColumnDef("name", "picker.col.name", true, true, true),
            new ColumnDef("terms", "picker.col.terms", false, false, true),
            new ColumnDef("created", "picker.col.created", false, false, true),
            new ColumnDef("access", "picker.col.access", false, false, true),
            new ColumnDef("role", "picker.col.role", false, false, true),
            new ColumnDef("domain", "picker.col.domain", true, false, false),
            new ColumnDef("projects", "picker.col.projects", true, false, false),
            new ColumnDef("org", "picker.col.org", true, false, false),
            new ColumnDef("chrono", "picker.col.chrono", false, false, false),
            new ColumnDef("lang", "picker.col.lang", false, false, true)
    );

    private final transient ConsultationCatalogService consultationCatalogService;
    private final transient ConsultationShellBean consultationShellBean;
    private final transient UserSession userSession;
    private final transient LocaleBean localeBean;
    private final transient NavigationBean navigationBean;
    private final transient NewThesaurusService newThesaurusService;
    private final transient ThesaurusPickerImportBean thesaurusPickerImportBean;
    private final transient ThesaurusPickerExportBean thesaurusPickerExportBean;
    private final transient ThesaurusAccessService thesaurusAccessService;
    private final transient ModifyThesaurusService modifyThesaurusService;
    private final transient EditionThesaurusService editionThesaurusService;

    private List<ThesaurusPickerRow> rows = List.of();
    private String query = "";
    private String activeTab = TAB_ALL;
    private String sortColumn = "created";
    private boolean sortAscending = false;
    private boolean listLoading;

    private transient List<ThesaurusPickerRow> filteredRowsCache;
    private transient String filterCacheKey;
    private int cachedMemberCount = -1;
    private int cachedPublicCount = -1;
    private int cachedQueryMatchCount = -1;

    private List<ColumnCfg> columnCfg = defaultColumnCfg();
    private boolean columnsMenuOpen;
    private String filterName = "";
    private String filterDomain = "";
    private String filterProjects = "";
    private String filterOrg = "";
    private String filterLang = "";

    private boolean createMode;
    private NewThesaurusEditor createEditor = NewThesaurusEditor.empty();
    private List<LanguageOption> createLanguages = Collections.emptyList();
    private List<ProjectOption> createProjects = Collections.emptyList();
    private boolean createSuperAdmin;

    private boolean editMode;
    private String editThesaurusId;
    private String editThesaurusNewId;
    private String editArkId;
    private String editNotice;
    private String editTitle;
    /** Domaine du thésaurus (ex. Archéologie), modifiable comme à la création. */
    private String editSubject;
    private String editLanguage;
    private List<LanguageOption> editLanguages = Collections.emptyList();
    private List<String> editPossibleLanguages = new ArrayList<>();
    private String editTitlesEncoded = "";
    private List<EditLanguageTitle> editLanguageTitleRows = List.of();
    private boolean editPrivateThesaurus;
    private String editError;

    private String deleteThesaurusId;
    private String deleteThesaurusTitle;
    private boolean deletePerennialIdentifiers;

    /** Toast ponctuel sur la liste (import / suppression / actions). */
    private String listFlashMessage;
    private String listFlashToken;
    private boolean listFlashError;
    private boolean listFlashReport;

    @PostConstruct
    public void init() {
        if (!userSession.isLoggedIn()) {
            activeTab = TAB_PUBLIC;
            applyGuestColumnDefaults();
        } else if (!userSession.isSuperAdmin()) {
            activeTab = TAB_MEMBER;
        }
        load();
    }

    public void load() {
        listLoading = true;
        try {
            consultationShellBean.clearThesaurusAccessDenied();
            rows = consultationCatalogService.listPickerThesauri(
                    userSession.isLoggedIn() ? userSession.getCurrentUserId() : null,
                    userSession.isSuperAdmin(),
                    localeBean.getIdLangue()
            );
            invalidateFilterCache();
        } finally {
            listLoading = false;
        }
    }

    public List<ThesaurusPickerRow> getFilteredRows() {
        String key = buildFilterCacheKey();
        if (filteredRowsCache != null && Strings.CS.equals(key, filterCacheKey)) {
            return filteredRowsCache;
        }
        String needle = normalize(query);
        filteredRowsCache = getCatalogRows().stream()
                .filter(this::matchesColumnFilters)
                .filter(row -> matchesQuery(row, needle))
                .filter(row -> matchesTab(row, activeTab))
                .toList();
        filterCacheKey = key;
        cachedQueryMatchCount = (int) rows.stream().filter(row -> matchesQuery(row, needle)).count();
        return filteredRowsCache;
    }

    /**
     * Toutes les lignes triées (filtres colonnes / recherche / onglet côté client).
     */
    public List<ThesaurusPickerRow> getCatalogRows() {
        return rows.stream()
                .sorted(comparator())
                .toList();
    }

    public boolean isCatalogEmpty() {
        return rows == null || rows.isEmpty();
    }

    /** Texte indexé pour le filtre de recherche client (liste des thésaurus). */
    public String searchText(ThesaurusPickerRow row) {
        if (row == null) {
            return "";
        }
        return normalize(row.name())
                + " "
                + normalize(row.id())
                + " "
                + normalize(row.projects())
                + " "
                + normalize(row.domain())
                + " "
                + normalize(row.organization())
                + " "
                + normalize(row.chronology())
                + " "
                + (row.master() ? "maitre master" : "copie copy");
    }

    public String colFilterName(ThesaurusPickerRow row) {
        if (row == null) {
            return "";
        }
        return normalize(row.name()) + " " + normalize(row.id());
    }

    public String colFilterDomain(ThesaurusPickerRow row) {
        return row == null ? "" : normalize(row.domain());
    }

    public String colFilterProjects(ThesaurusPickerRow row) {
        return row == null ? "" : normalize(row.projects());
    }

    public String colFilterOrg(ThesaurusPickerRow row) {
        return row == null ? "" : normalize(row.organization());
    }

    public String colFilterLangs(ThesaurusPickerRow row) {
        if (row == null || row.languages() == null || row.languages().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String lang : row.languages()) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(normalize(lang));
        }
        return sb.toString();
    }

    public int getMemberCount() {
        if (cachedMemberCount < 0) {
            cachedMemberCount = (int) rows.stream().filter(ThesaurusPickerRow::isMember).count();
        }
        return cachedMemberCount;
    }

    public int getPublicCount() {
        if (cachedPublicCount < 0) {
            cachedPublicCount = (int) rows.stream().filter(ThesaurusPickerRow::isPublicAccess).count();
        }
        return cachedPublicCount;
    }

    /** Nombre de lignes après recherche, tous onglets confondus (badge « Tous »). */
    public int getQueryMatchCount() {
        String key = buildFilterCacheKey();
        if (cachedQueryMatchCount < 0 || !Strings.CS.equals(key, filterCacheKey)) {
            getFilteredRows();
        }
        if (cachedQueryMatchCount < 0) {
            String needle = normalize(query);
            cachedQueryMatchCount = (int) rows.stream().filter(row -> matchesQuery(row, needle)).count();
        }
        return cachedQueryMatchCount;
    }

    private void invalidateFilterCache() {
        filteredRowsCache = null;
        filterCacheKey = null;
        cachedMemberCount = -1;
        cachedPublicCount = -1;
        cachedQueryMatchCount = -1;
    }

    private String buildFilterCacheKey() {
        return System.identityHashCode(rows)
                + "|" + StringUtils.defaultString(query)
                + "|" + StringUtils.defaultString(activeTab)
                + "|" + StringUtils.defaultString(filterName)
                + "|" + StringUtils.defaultString(filterDomain)
                + "|" + StringUtils.defaultString(filterProjects)
                + "|" + StringUtils.defaultString(filterOrg)
                + "|" + StringUtils.defaultString(filterLang)
                + "|" + StringUtils.defaultString(sortColumn)
                + "|" + sortAscending;
    }

    public int getFilteredCount() {
        return getFilteredRows().size();
    }

    public int getEmptyColspan() {
        // cfg + colonnes + actions, seulement si au moins une ligne a un bouton
        return getColumnCfg().size() + 1 + (isActionsColumnVisible() ? 1 : 0);
    }

    /** Colonne des actions : absente quand aucune ligne n'a de bouton pour cet utilisateur. */
    public boolean isActionsColumnVisible() {
        if (!isLoggedIn() || rows == null || rows.isEmpty()) {
            return false;
        }
        if (userSession.isSuperAdmin()) {
            return true;
        }
        return rows.stream().anyMatch(row -> row.canManage() || row.canExport());
    }

    public String getAriaSort(String column) {
        if (!isSortedBy(column)) {
            return "none";
        }
        return sortAscending ? "ascending" : "descending";
    }

    public boolean isLoggedIn() {
        return userSession.isLoggedIn();
    }

    public boolean isCanCreateThesaurus() {
        return userSession.isLoggedIn();
    }

    public boolean isCanImportThesaurus() {
        return thesaurusPickerImportBean != null && thesaurusPickerImportBean.isCanImportThesaurus();
    }

    public boolean isCanAddThesaurus() {
        return isCanCreateThesaurus() || isCanImportThesaurus();
    }

    public boolean isImportMode() {
        return thesaurusPickerImportBean != null && thesaurusPickerImportBean.isImportMode();
    }

    public boolean isExportMode() {
        return thesaurusPickerExportBean != null && thesaurusPickerExportBean.isExportMode();
    }

    public boolean isListMode() {
        return !createMode && !editMode && !isImportMode() && !isExportMode();
    }

    public boolean canManageRow(ThesaurusPickerRow row) {
        if (row == null || !userSession.isLoggedIn()) {
            return false;
        }
        if (userSession.isSuperAdmin()) {
            return true;
        }
        return row.canManage();
    }

    /**
     * Export du tableau : super-admin sur toutes les lignes, admin de projet
     * seulement pour un thésaurus rattaché à son projet.
     */
    public boolean canExportRow(ThesaurusPickerRow row) {
        if (row == null || !userSession.isLoggedIn()) {
            return false;
        }
        if (userSession.isSuperAdmin()) {
            return true;
        }
        return row.canExport();
    }

    private boolean assertCanManage(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        Integer userId = userSession.getCurrentUserId();
        if (userId == null) {
            return false;
        }
        return thesaurusAccessService.canManageThesaurus(userId, userSession.isSuperAdmin(), thesaurusId.trim());
    }

    public void openImportThesaurus() {
        if (!isCanImportThesaurus()) {
            return;
        }
        cancelCreateThesaurus();
        cancelEditThesaurus();
        cancelExportThesaurus();
        columnsMenuOpen = false;
        thesaurusPickerImportBean.open();
    }

    public void cancelImportThesaurus() {
        if (thesaurusPickerImportBean != null) {
            thesaurusPickerImportBean.cancel();
        }
    }

    public void openExportThesaurus() {
        FacesContext faces = FacesContext.getCurrentInstance();
        String thesaurusId = faces != null
                ? faces.getExternalContext().getRequestParameterMap().get("exportThesaurusId")
                : null;
        openExportThesaurus(thesaurusId);
    }

    public void openExportThesaurus(String thesaurusId) {
        if (!isLoggedIn() || StringUtils.isBlank(thesaurusId) || thesaurusPickerExportBean == null) {
            return;
        }
        String id = thesaurusId.trim();
        ThesaurusPickerRow match = rows == null ? null : rows.stream()
                .filter(row -> Strings.CS.equals(row.id(), id))
                .findFirst()
                .orElse(null);
        if (!userSession.isSuperAdmin() && (match == null || !match.canExport())) {
            MessageUtils.showErrorMessage(localeBean.getMsg("picker.export.denied"));
            return;
        }
        String title = match != null ? match.name() : id;
        long terms = match != null ? match.terms() : 0L;
        cancelCreateThesaurus();
        cancelEditThesaurus();
        cancelImportThesaurus();
        columnsMenuOpen = false;
        thesaurusPickerExportBean.open(id, title, terms);
    }

    public void cancelExportThesaurus() {
        if (thesaurusPickerExportBean != null) {
            thesaurusPickerExportBean.cancel();
        }
    }

    public List<ColumnCfg> getColumnCfg() {
        if (isLoggedIn()) {
            return columnCfg;
        }
        return columnCfg.stream()
                .filter(c -> !isGuestHiddenColumn(c.getKey()))
                .toList();
    }

    public List<ColumnCfg> getVisibleColumns() {
        return columnCfg.stream()
                .filter(ColumnCfg::isOn)
                .filter(c -> isLoggedIn() || !isGuestHiddenColumn(c.getKey()))
                .toList();
    }

    public boolean isColumnVisible(String key) {
        if (!isLoggedIn() && isGuestHiddenColumn(key)) {
            return false;
        }
        return columnCfg.stream().anyMatch(c -> c.isOn() && Strings.CS.equals(c.getKey(), key));
    }

    public String getColumnLabel(String key) {
        return COLUMN_DEFS.stream()
                .filter(d -> Strings.CS.equals(d.key(), key))
                .map(def -> {
                    String msg = localeBean.getMsg(def.labelKey());
                    return StringUtils.isNotBlank(msg) ? msg : key;
                })
                .findFirst()
                .orElse(key);
    }

    public boolean isColumnFilterable(String key) {
        return COLUMN_DEFS.stream()
                .anyMatch(d -> Strings.CS.equals(d.key(), key) && d.filterable());
    }

    public boolean isColumnGrow(String key) {
        return COLUMN_DEFS.stream()
                .anyMatch(d -> Strings.CS.equals(d.key(), key) && d.grow());
    }

    public List<String> getAvailableLanguages() {
        Set<String> langs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ThesaurusPickerRow row : rows) {
            if (row.languages() != null) {
                langs.addAll(row.languages());
            }
        }
        return List.copyOf(langs);
    }

    /** Drapeau emoji pour un code langue (affichage tableau / filtre). */
    public String languageFlag(String lang) {
        String code = normalizeLangCode(lang);
        if (code.isEmpty()) {
            return "🏳️";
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
            case "eu", "ca", "gl" -> "es";
            case "cy" -> "gb";
            case "pt" -> "pt";
            case "la" -> "va";
            default -> code.length() == 2 ? code : "";
        };
        if (region.length() != 2 || !region.chars().allMatch(ch -> ch >= 'a' && ch <= 'z')) {
            return "🏳️";
        }
        return new String(Character.toChars(0x1F1E6 + (region.charAt(0) - 'a')))
                + new String(Character.toChars(0x1F1E6 + (region.charAt(1) - 'a')));
    }

    /** Endonyme / libellé pour le tooltip. */
    public String languageLabel(String lang) {
        String code = normalizeLangCode(lang);
        if (code.isEmpty()) {
            return "";
        }
        Locale ui = Locale.forLanguageTag(StringUtils.defaultIfBlank(localeBean.getIdLangue(), "fr"));
        Locale langLocale = Locale.forLanguageTag(code);
        String display = langLocale.getDisplayLanguage(ui);
        return StringUtils.isNotBlank(display) ? StringUtils.capitalize(display) : code.toUpperCase(Locale.ROOT);
    }

    /** Libellé du filtre : 🇫🇷 Français */
    public String languageOptionLabel(String lang) {
        String code = normalizeLangCode(lang);
        if (code.isEmpty()) {
            return "";
        }
        return languageFlag(code) + " " + languageLabel(code);
    }

    /** Langues tenues sur une seule ligne avant le bouton +N. */
    private static final int LANG_ONE_LINE = 3;

    /** Premières langues affichées en chips (le reste passe dans +N). */
    public List<String> visibleLanguages(List<String> languages) {
        if (languages == null || languages.isEmpty()) {
            return List.of();
        }
        if (languages.size() <= LANG_ONE_LINE + 1) {
            return languages;
        }
        return languages.subList(0, LANG_ONE_LINE);
    }

    /** Langue masquée tant que le +N n'a pas été déplié. */
    public boolean isCollapsedLanguage(List<String> languages, int index) {
        if (languages == null || languages.size() <= LANG_ONE_LINE + 1) {
            return false;
        }
        return index >= LANG_ONE_LINE;
    }

    public int hiddenLanguageCount(List<String> languages) {
        if (languages == null || languages.size() <= LANG_ONE_LINE + 1) {
            return 0;
        }
        return languages.size() - LANG_ONE_LINE;
    }

    public String languagesTitle(List<String> languages) {
        if (languages == null || languages.isEmpty()) {
            return "";
        }
        StringBuilder title = new StringBuilder();
        for (String lang : languages) {
            if (!title.isEmpty()) {
                title.append(", ");
            }
            title.append(languageLabel(lang)).append(" (").append(normalizeLangCode(lang)).append(")");
        }
        return title.toString();
    }

    private static String normalizeLangCode(String lang) {
        if (StringUtils.isBlank(lang)) {
            return "";
        }
        String code = lang.trim().toLowerCase(Locale.ROOT);
        int dash = code.indexOf('-');
        if (dash > 0) {
            code = code.substring(0, dash);
        }
        return code;
    }

    public void selectTab(String tab) {
        if (TAB_MEMBER.equals(tab) || TAB_PUBLIC.equals(tab) || TAB_ALL.equals(tab)) {
            activeTab = tab;
            invalidateFilterCache();
        }
    }

    public void clearQuery() {
        query = "";
        invalidateFilterCache();
    }

    public void toggleSort(String column) {
        if (Strings.CS.equals(sortColumn, column)) {
            sortAscending = !sortAscending;
            invalidateFilterCache();
            return;
        }
        sortColumn = column;
        sortAscending = true;
        invalidateFilterCache();
    }

    public boolean isSortedBy(String column) {
        return Strings.CS.equals(sortColumn, column);
    }

    public void toggleColumnsMenu() {
        columnsMenuOpen = !columnsMenuOpen;
    }

    public void closeColumnsMenu() {
        columnsMenuOpen = false;
    }

    public void toggleColumn(String key) {
        if ("name".equals(key)) {
            return;
        }
        for (ColumnCfg cfg : columnCfg) {
            if (Strings.CS.equals(cfg.getKey(), key)) {
                cfg.setOn(!cfg.isOn());
                return;
            }
        }
    }

    public void moveColumnUp(String key) {
        moveColumn(key, -1);
    }

    public void moveColumnDown(String key) {
        moveColumn(key, 1);
    }

    public void resetColumns() {
        columnCfg = defaultColumnCfg();
        if (!isLoggedIn()) {
            applyGuestColumnDefaults();
        }
        invalidateFilterCache();
    }

    private void applyGuestColumnDefaults() {
        for (ColumnCfg cfg : columnCfg) {
            if (isGuestHiddenColumn(cfg.getKey())) {
                cfg.setOn(false);
            }
        }
        if (isGuestHiddenColumn(sortColumn)) {
            sortColumn = "name";
            sortAscending = true;
        }
    }

    private static boolean isGuestHiddenColumn(String key) {
        return "access".equals(key) || "role".equals(key);
    }

    public void showListFlash(String message) {
        showListFlash(message, false);
    }

    public void showListFlash(String message, boolean error) {
        showListFlash(message, error, false);
    }

    public void showListFlash(String message, boolean error, boolean report) {
        if (StringUtils.isBlank(message)) {
            return;
        }
        listFlashMessage = message.trim();
        listFlashToken = Long.toString(System.currentTimeMillis());
        listFlashError = error;
        listFlashReport = report;
    }

    public void clearListFlash() {
        listFlashMessage = null;
        listFlashToken = null;
        listFlashError = false;
        listFlashReport = false;
    }

    public void openThesaurus() throws IOException {
        FacesContext faces = FacesContext.getCurrentInstance();
        String thesaurusId = faces != null
                ? faces.getExternalContext().getRequestParameterMap().get("openThesaurusId")
                : null;
        openThesaurus(thesaurusId);
    }

    public void openThesaurus(String thesaurusId) throws IOException {
        if (StringUtils.isBlank(thesaurusId)) {
            return;
        }
        consultationShellBean.setSelectedThesaurusId(thesaurusId.trim());
        consultationShellBean.onThesaurusChange();
    }

    /** Lien GET absolu vers l'accueil détail du thésaurus. */
    public String browseUrl(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return "#";
        }
        FacesContext faces = FacesContext.getCurrentInstance();
        String ctx = faces != null ? faces.getExternalContext().getRequestContextPath() : "";
        String path = JsfPrettyUrlFilter.conceptBrowserPath(thesaurusId.trim(), null);
        return path == null ? "#" : ctx + path;
    }

    public void createThesaurus() {
        if (!isCanCreateThesaurus()) {
            return;
        }
        cancelImportThesaurus();
        cancelEditThesaurus();
        cancelExportThesaurus();
        if (newThesaurusService == null) {
            MessageUtils.showErrorMessage("Service de création indisponible — rechargez la page.");
            return;
        }
        Integer userId = userSession.getCurrentUserId();
        var options = newThesaurusService.loadFormOptions(
                userId != null ? userId : -1,
                userSession.isSuperAdmin()
        );
        createEditor = NewThesaurusEditor.empty();
        createLanguages = options.languages() != null ? options.languages() : Collections.emptyList();
        createProjects = options.projects() != null ? options.projects() : Collections.emptyList();
        createSuperAdmin = options.superAdmin();
        if (!createLanguages.isEmpty()) {
            String uiLang = localeBean.getIdLangue();
            boolean uiFound = createLanguages.stream().anyMatch(l -> Strings.CI.equals(l.code(), uiLang));
            createEditor.setSelectedLanguage(uiFound ? uiLang : createLanguages.get(0).code());
        }
        if (!createSuperAdmin && createProjects.size() == 1) {
            createEditor.setSelectedProjectId(String.valueOf(createProjects.get(0).id()));
        }
        createMode = true;
        columnsMenuOpen = false;
    }

    public String getCreateSelectedProjectLabel() {
        String empty = createSuperAdmin ? "Aucun projet" : "Choisir un projet…";
        if (createEditor == null || StringUtils.isBlank(createEditor.getSelectedProjectId())) {
            return empty;
        }
        String id = createEditor.getSelectedProjectId().trim();
        return createProjects.stream()
                .filter(project -> String.valueOf(project.id()).equals(id))
                .map(ProjectOption::name)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse(empty);
    }

    public boolean isCreateProjectSelected(String projectId) {
        String selected = createEditor == null ? "" : StringUtils.trimToEmpty(createEditor.getSelectedProjectId());
        return Strings.CS.equals(selected, StringUtils.trimToEmpty(projectId));
    }

    public void cancelCreateThesaurus() {
        createMode = false;
        createEditor = NewThesaurusEditor.empty();
        createLanguages = Collections.emptyList();
        createProjects = Collections.emptyList();
    }

    public void openEditThesaurus() {
        FacesContext faces = FacesContext.getCurrentInstance();
        String thesaurusId = faces != null
                ? faces.getExternalContext().getRequestParameterMap().get("editThesaurusId")
                : null;
        openEditThesaurus(thesaurusId);
    }

    public void openEditThesaurus(String thesaurusId) {
        editError = null;
        if (StringUtils.isBlank(thesaurusId) || !assertCanManage(thesaurusId)) {
            MessageUtils.showErrorMessage(localeBean.getMsg("picker.edit.denied"));
            return;
        }
        try {
            var details = modifyThesaurusService.loadDetails(thesaurusId.trim());
            cancelCreateThesaurus();
            cancelImportThesaurus();
            cancelExportThesaurus();
            editThesaurusId = details.id();
            editThesaurusNewId = details.id();
            editArkId = StringUtils.trimToNull(details.arkId());
            editNotice = null;
            editLanguage = StringUtils.defaultIfBlank(details.sourceLang(), localeBean.getIdLangue());
            editLanguages = modifyThesaurusService.loadAllLanguages();
            editPossibleLanguages = new ArrayList<>();
            editTitlesEncoded = "";
            editLanguageTitleRows = List.of();
            var loadedLanguages = modifyThesaurusService.loadLanguages(editThesaurusId);
            loadedLanguages.stream()
                    .map(language -> language.code())
                    .filter(StringUtils::isNotBlank)
                    .forEach(this::includeEditPossible);
            editTitle = principalTitle(loadedLanguages, details.title());
            editLanguageTitleRows = editLanguageTitleRows(loadedLanguages);
            editTitlesEncoded = encodeEditTitles(loadedLanguages);
            editPrivateThesaurus = details.privateThesaurus();
            editSubject = modifyThesaurusService.loadSubject(editThesaurusId, editLanguage);
            editMode = true;
            columnsMenuOpen = false;
            clearSubmittedEditValues();
        } catch (InvalidToolboxDataException ex) {
            MessageUtils.showErrorMessage(StringUtils.defaultIfBlank(
                    ex.getMessage(), localeBean.getMsg("picker.edit.failed")));
        }
    }

    public void cancelEditThesaurus() {
        editMode = false;
        editThesaurusId = null;
        editThesaurusNewId = null;
        editArkId = null;
        editNotice = null;
        editTitle = null;
        editSubject = null;
        editLanguage = null;
        editLanguages = Collections.emptyList();
        editPossibleLanguages = new ArrayList<>();
        editTitlesEncoded = "";
        editLanguageTitleRows = List.of();
        editPrivateThesaurus = false;
        editError = null;
    }

    public void chooseEditPublicVisibility() {
        editPrivateThesaurus = false;
    }

    public void chooseEditPrivateVisibility() {
        editPrivateThesaurus = true;
    }

    public void generateEditArk() {
        editError = null;
        editNotice = null;
        if (!editMode || StringUtils.isBlank(editThesaurusId) || !assertCanManage(editThesaurusId)) {
            editError = localeBean.getMsg("picker.edit.denied");
            return;
        }
        var preferences = modifyThesaurusService.loadPreferences(editThesaurusId);
        if (preferences == null || (!preferences.isUseArk() && !preferences.isUseArkLocal())) {
            editError = localeBean.getMsg("picker.edit.ark.disabled");
            return;
        }
        boolean alreadyAssigned = StringUtils.isNotBlank(editArkId);
        String generated;
        try {
            generated = modifyThesaurusService.generateArkId(editThesaurusId);
        } catch (InvalidToolboxDataException ex) {
            editError = StringUtils.defaultIfBlank(ex.getMessage(), localeBean.getMsg("picker.edit.ark.failed"));
            return;
        }
        if (StringUtils.isBlank(generated)) {
            editError = localeBean.getMsg("picker.edit.ark.failed");
            return;
        }
        editArkId = generated;
        editNotice = localeBean.getMsg(alreadyAssigned ? "picker.edit.ark.exists" : "picker.edit.ark.done");
    }

    public void submitEditThesaurus() {
        editError = null;
        editNotice = null;
        applyPostedEditLanguages();
        if (!editMode || StringUtils.isBlank(editThesaurusId) || !assertCanManage(editThesaurusId)) {
            editError = localeBean.getMsg("picker.edit.denied");
            return;
        }
        if (StringUtils.isBlank(editTitle)) {
            editError = localeBean.getMsg("picker.edit.titleRequired");
            return;
        }
        String thesaurusId = editThesaurusId;
        String requestedId = StringUtils.trimToEmpty(editThesaurusNewId);
        try {
            if (!requestedId.equals(thesaurusId)) {
                modifyThesaurusService.changeIdentifier(thesaurusId, requestedId);
                thesaurusId = fr.cnrs.opentheso.utils.StringUtils.convertString(requestedId);
                if (consultationShellBean != null
                        && Strings.CS.equals(consultationShellBean.getSelectedThesaurusId(), editThesaurusId)) {
                    consultationShellBean.setSelectedThesaurusId(thesaurusId);
                }
            }
            String creator = StringUtils.defaultIfBlank(userSession.getCurrentUsername(), "user");
            modifyThesaurusService.updateLanguages(
                    thesaurusId,
                    StringUtils.defaultIfBlank(editLanguage, localeBean.getIdLangue()),
                    editPossibleLanguages,
                    editTitle.trim(),
                    creator,
                    editTitles()
            );
            modifyThesaurusService.changeVisibility(thesaurusId, editPrivateThesaurus);
            modifyThesaurusService.changeSubject(thesaurusId, editSubject,
                    StringUtils.defaultIfBlank(editLanguage, localeBean.getIdLangue()));
            String ok = localeBean.getMsg("picker.edit.success");
            MessageUtils.showInformationMessage(ok);
            showListFlash(ok);
            cancelEditThesaurus();
            load();
        } catch (InvalidToolboxDataException ex) {
            editError = StringUtils.defaultIfBlank(ex.getMessage(), localeBean.getMsg("picker.edit.failed"));
        }
    }

    public void prepareDeleteThesaurus() {
        FacesContext faces = FacesContext.getCurrentInstance();
        String thesaurusId = faces != null
                ? faces.getExternalContext().getRequestParameterMap().get("deleteThesaurusId")
                : null;
        prepareDeleteThesaurus(thesaurusId);
    }

    public void prepareDeleteThesaurus(String thesaurusId) {
        deleteThesaurusId = null;
        deleteThesaurusTitle = null;
        deletePerennialIdentifiers = false;
        if (StringUtils.isBlank(thesaurusId) || !assertCanManage(thesaurusId)) {
            MessageUtils.showErrorMessage(localeBean.getMsg("picker.delete.denied"));
            return;
        }
        String id = thesaurusId.trim();
        deleteThesaurusId = id;
        deleteThesaurusTitle = rows.stream()
                .filter(row -> Strings.CS.equals(row.id(), id))
                .map(ThesaurusPickerRow::name)
                .filter(StringUtils::isNotBlank)
                .findFirst()
                .orElse(id);
        try {
            var details = modifyThesaurusService.loadDetails(id);
            if (StringUtils.isNotBlank(details.title())) {
                deleteThesaurusTitle = details.title();
            }
        } catch (InvalidToolboxDataException ignored) {
            // keep list title / id
        }
    }

    public void deleteThesaurus() {
        if (StringUtils.isBlank(deleteThesaurusId) || !assertCanManage(deleteThesaurusId)) {
            String denied = localeBean.getMsg("picker.delete.denied");
            MessageUtils.showErrorMessage(denied);
            showListFlash(denied, true);
            clearDeleteState();
            return;
        }
        String id = deleteThesaurusId;
        String title = StringUtils.defaultIfBlank(deleteThesaurusTitle, id);
        try {
            editionThesaurusService.deleteThesaurus(id, deletePerennialIdentifiers);
            if (consultationShellBean != null
                    && Strings.CS.equals(consultationShellBean.getSelectedThesaurusId(), id)) {
                consultationShellBean.setSelectedThesaurusId(null);
            }
            String ok = localeBean.getMsg("picker.delete.success") + " (« " + title + " »)";
            MessageUtils.showInformationMessage(ok);
            showListFlash(ok, false);
            clearDeleteState();
            if (editMode && Strings.CS.equals(editThesaurusId, id)) {
                cancelEditThesaurus();
            }
            load();
        } catch (InvalidToolboxDataException ex) {
            String fail = StringUtils.defaultIfBlank(
                    ex.getMessage(), localeBean.getMsg("picker.delete.failed"));
            MessageUtils.showErrorMessage(fail);
            showListFlash(fail, true);
            clearDeleteState();
        }
    }

    public void cancelDeleteThesaurus() {
        clearDeleteState();
    }

    private void clearDeleteState() {
        deleteThesaurusId = null;
        deleteThesaurusTitle = null;
        deletePerennialIdentifiers = false;
    }

    public boolean isDeleteReady() {
        return StringUtils.isNotBlank(deleteThesaurusId);
    }

    public void submitCreateThesaurus() throws IOException {
        if (!isCanCreateThesaurus()) {
            return;
        }
        applyPostedCreateChoices();
        if (createEditor == null || StringUtils.isBlank(createEditor.getTitle())) {
            MessageUtils.showErrorMessage(localeBean.getMsg("picker.create.nameRequired"));
            return;
        }
        try {
            String thesaurusId = newThesaurusService.create(
                    createEditor.toRequest(),
                    StringUtils.defaultIfBlank(userSession.getCurrentUsername(), "user"),
                    userSession.getCurrentUserId()
            );
            String ok = localeBean.getMsg("picker.create.success");
            MessageUtils.showInformationMessage(ok);
            showListFlash(ok);
            createMode = false;
            load();
            openThesaurus(thesaurusId);
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void chooseMasterRole() {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setMaster(true);
    }

    public void chooseCopyRole() {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setMaster(false);
    }

    public void choosePublicVisibility() {
        createEditor.setPrivateThesaurus(false);
    }

    public void choosePrivateVisibility() {
        createEditor.setPrivateThesaurus(true);
    }

    public String getCreateVisibility() {
        return createEditor != null && createEditor.isPrivateThesaurus() ? "private" : "public";
    }

    public void setCreateVisibility(String visibility) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setPrivateThesaurus(Strings.CI.equals(visibility, "private"));
    }

    public void selectCreateLanguage() {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        FacesContext faces = FacesContext.getCurrentInstance();
        String code = faces != null
                ? faces.getExternalContext().getRequestParameterMap().get("createLangCode")
                : null;
        createEditor.setSelectedLanguage(StringUtils.defaultString(code));
    }

    public void selectCreateLanguage(String code) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setSelectedLanguage(StringUtils.defaultString(code));
    }

    public List<LanguageOption> getCreatePossibleChoices() {
        String principal = createEditor == null ? "" : createEditor.getSelectedLanguage();
        return createLanguages.stream()
                .filter(language -> !Strings.CI.equals(language.code(), principal))
                .toList();
    }

    public boolean isCreateLanguagePossible(String code) {
        return createEditor != null && createEditor.isPossible(code);
    }

    public String getCreatePossibleLanguagesCsv() {
        if (createEditor == null || createEditor.getPossibleLanguages().isEmpty()) {
            return "";
        }
        return String.join(",", createEditor.getPossibleLanguages());
    }

    public void setCreatePossibleLanguagesCsv(String csv) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.replacePossible(splitLanguageCodes(csv));
    }

    public String getCreateMasterValue() {
        return createEditor == null || createEditor.isMaster() ? "true" : "false";
    }

    public void setCreateMasterValue(String value) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setMaster(!"false".equalsIgnoreCase(StringUtils.trimToEmpty(value)));
    }

    public String getCreatePrivateValue() {
        return createEditor != null && createEditor.isPrivateThesaurus() ? "true" : "false";
    }

    public void setCreatePrivateValue(String value) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setPrivateThesaurus("true".equalsIgnoreCase(StringUtils.trimToEmpty(value)));
    }

    public String getCreateTitlesEncoded() {
        return createEditor == null ? "" : createEditor.getTitlesEncoded();
    }

    public void setCreateTitlesEncoded(String encoded) {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        createEditor.setTitlesEncoded(encoded);
    }

    /**
     * Relit les choix faits dans la page (type, visibilité, langues, traductions)
     * sans dépendre d'un rechargement intermédiaire.
     */
    private void applyPostedCreateChoices() {
        if (createEditor == null) {
            createEditor = NewThesaurusEditor.empty();
        }
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null) {
            return;
        }
        var params = faces.getExternalContext().getRequestParameterMap();
        if (params.containsKey("tpCreateSourceLang")) {
            createEditor.setSelectedLanguage(params.get("tpCreateSourceLang"));
        }
        if (params.containsKey("tpCreateMaster")) {
            setCreateMasterValue(params.get("tpCreateMaster"));
        }
        if (params.containsKey("tpCreatePrivate")) {
            setCreatePrivateValue(params.get("tpCreatePrivate"));
        }
        if (params.containsKey("tpCreateLangs")) {
            createEditor.replacePossible(splitLanguageCodes(params.get("tpCreateLangs")));
        }
        if (params.containsKey("tpCreateTitles")) {
            createEditor.setTitlesEncoded(params.get("tpCreateTitles"));
        }
    }

    public List<LanguageOption> getEditPossibleChoices() {
        return editLanguages.stream()
                .filter(language -> !Strings.CI.equals(language.code(), editLanguage))
                .toList();
    }

    public void selectEditLanguage() {
        String code = requestParam("editLangCode");
        if (StringUtils.isBlank(code)) {
            return;
        }
        String previous = editLanguage;
        editLanguage = code.trim();
        if (StringUtils.isNotBlank(previous) && !previous.equalsIgnoreCase(editLanguage)) {
            includeEditPossible(previous);
        }
        editPossibleLanguages.removeIf(lang -> lang.equalsIgnoreCase(editLanguage));
    }

    public boolean isEditLanguageSelected(String code) {
        return Strings.CI.equals(editLanguage, code);
    }

    public boolean isEditLanguagePossible(String code) {
        return editPossibleLanguages.stream().anyMatch(lang -> lang.equalsIgnoreCase(StringUtils.defaultString(code)));
    }

    public String getEditPossibleLanguagesCsv() {
        return editPossibleLanguages.stream()
                .filter(StringUtils::isNotBlank)
                .filter(code -> !code.equalsIgnoreCase(StringUtils.defaultString(editLanguage)))
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    public void setEditPossibleLanguagesCsv(String csv) {
        editPossibleLanguages = new ArrayList<>();
        splitLanguageCodes(csv).forEach(this::includeEditPossible);
    }

    private void applyPostedEditLanguages() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null) {
            return;
        }
        var params = faces.getExternalContext().getRequestParameterMap();
        if (params.containsKey("tpEditSourceLang") && StringUtils.isNotBlank(params.get("tpEditSourceLang"))) {
            editLanguage = params.get("tpEditSourceLang").trim();
        }
        if (params.containsKey("tpEditLangs")) {
            setEditPossibleLanguagesCsv(params.get("tpEditLangs"));
        }
        if (params.containsKey("tpEditTitles")) {
            editTitlesEncoded = StringUtils.defaultString(params.get("tpEditTitles"));
        }
        if (params.containsKey("tpEditPrivate")) {
            setEditPrivateValue(params.get("tpEditPrivate"));
        }
    }

    public String getEditPrivateValue() {
        return editPrivateThesaurus ? "true" : "false";
    }

    public void setEditPrivateValue(String value) {
        editPrivateThesaurus = "true".equalsIgnoreCase(StringUtils.trimToEmpty(value));
    }

    private String principalTitle(List<fr.cnrs.opentheso.toolbox.model.EditionThesaurusLanguage> languages, String fallback) {
        if (languages != null) {
            for (var language : languages) {
                if (language != null
                        && StringUtils.isNotBlank(language.label())
                        && language.code() != null
                        && language.code().equalsIgnoreCase(StringUtils.defaultString(editLanguage))) {
                    return language.label().trim();
                }
            }
        }
        return StringUtils.defaultString(fallback).trim();
    }

    private List<EditLanguageTitle> editLanguageTitleRows(
            List<fr.cnrs.opentheso.toolbox.model.EditionThesaurusLanguage> languages
    ) {
        if (languages == null || languages.isEmpty()) {
            return List.of();
        }
        List<EditLanguageTitle> rows = new ArrayList<>();
        for (var language : languages) {
            if (language == null
                    || StringUtils.isBlank(language.code())
                    || StringUtils.isBlank(language.label())
                    || language.code().equalsIgnoreCase(StringUtils.defaultString(editLanguage))) {
                continue;
            }
            rows.add(new EditLanguageTitle(
                    language.code().trim(),
                    language.label().replace('\n', ' ').replace('\r', ' ').trim()
            ));
        }
        return List.copyOf(rows);
    }

    private String encodeEditTitles(List<fr.cnrs.opentheso.toolbox.model.EditionThesaurusLanguage> languages) {
        StringBuilder encoded = new StringBuilder();
        for (EditLanguageTitle row : editLanguageTitleRows(languages)) {
            if (!encoded.isEmpty()) {
                encoded.append("||");
            }
            encoded.append(row.code()).append('=').append(row.title());
        }
        return encoded.toString();
    }

    private void clearSubmittedEditValues() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null || faces.getViewRoot() == null) {
            return;
        }
        faces.getViewRoot().visitTree(VisitContext.createVisitContext(faces), (context, target) -> {
            if (target instanceof EditableValueHolder holder
                    && ("tpEditTitle".equals(target.getId())
                    || "tpEditSourceLang".equals(target.getId())
                    || "tpEditLangs".equals(target.getId())
                    || "tpEditTitles".equals(target.getId())
                    || "tpEditPrivate".equals(target.getId()))) {
                holder.resetValue();
            }
            return VisitResult.ACCEPT;
        });
    }

    public record EditLanguageTitle(String code, String title) implements Serializable {
        public String getCode() {
            return code;
        }

        public String getTitle() {
            return title;
        }
    }

    private Map<String, String> editTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        if (StringUtils.isBlank(editTitlesEncoded)) {
            return titles;
        }
        for (String line : editTitlesEncoded.split("\\R|\\|\\|")) {
            int split = line.indexOf('=');
            if (split <= 0) {
                continue;
            }
            String code = line.substring(0, split).trim();
            String value = line.substring(split + 1).trim();
            if (code.isEmpty()
                    || value.isEmpty()
                    || code.equalsIgnoreCase(StringUtils.defaultString(editLanguage))) {
                continue;
            }
            titles.put(code, value);
        }
        return titles;
    }

    public String getEditSelectedLanguageFlag() {
        return languageFlag(editLanguage);
    }

    public String getEditSelectedLanguageLabel() {
        return languageLabel(editLanguage);
    }

    private void includeEditPossible(String code) {
        String normalized = StringUtils.trimToEmpty(code);
        if (normalized.isEmpty()
                || normalized.equalsIgnoreCase(StringUtils.defaultString(editLanguage))
                || isEditLanguagePossible(normalized)) {
            return;
        }
        editPossibleLanguages.add(normalized);
    }

    private List<String> splitLanguageCodes(String csv) {
        if (StringUtils.isBlank(csv)) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
    }

    private String requestParam(String name) {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (faces == null) {
            return "";
        }
        return StringUtils.defaultString(faces.getExternalContext().getRequestParameterMap().get(name));
    }

    public boolean isCreateLanguageSelected(String code) {
        return createEditor != null && Strings.CI.equals(createEditor.getSelectedLanguage(), code);
    }

    public String getCreateSelectedLanguageFlag() {
        return languageFlag(createEditor != null ? createEditor.getSelectedLanguage() : null);
    }

    public String getCreateSelectedLanguageLabel() {
        return languageLabel(createEditor != null ? createEditor.getSelectedLanguage() : null);
    }

    public String languageOptionForCreate(LanguageOption lang) {
        if (lang == null) {
            return "";
        }
        return languageOptionLabel(lang.code());
    }

    private void moveColumn(String key, int delta) {
        int index = -1;
        for (int i = 0; i < columnCfg.size(); i++) {
            if (Strings.CS.equals(columnCfg.get(i).getKey(), key)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return;
        }
        int target = index + delta;
        if (target < 0 || target >= columnCfg.size()) {
            return;
        }
        ColumnCfg item = columnCfg.remove(index);
        columnCfg.add(target, item);
    }

    private boolean matchesTab(ThesaurusPickerRow row, String tab) {
        if (TAB_MEMBER.equals(tab)) {
            return row.isMember();
        }
        if (TAB_PUBLIC.equals(tab)) {
            return row.isPublicAccess();
        }
        return true;
    }

    private boolean matchesQuery(ThesaurusPickerRow row, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        return normalize(row.name()).contains(needle)
                || normalize(row.id()).contains(needle)
                || normalize(row.projects()).contains(needle)
                || normalize(row.domain()).contains(needle)
                || normalize(row.organization()).contains(needle)
                || normalize(row.chronology()).contains(needle);
    }

    private boolean matchesColumnFilters(ThesaurusPickerRow row) {
        // Le filtre Nom remplace l'ancienne barre de recherche des thésaurus : mêmes champs.
        if (!matchesQuery(row, normalize(filterName))) {
            return false;
        }
        if (!normalize(row.domain()).contains(normalize(filterDomain))) {
            return false;
        }
        if (!normalize(row.projects()).contains(normalize(filterProjects))) {
            return false;
        }
        if (!normalize(row.organization()).contains(normalize(filterOrg))) {
            return false;
        }
        if (StringUtils.isNotBlank(filterLang)) {
            List<String> langs = row.languages() == null ? List.of() : row.languages();
            boolean any = langs.stream().anyMatch(lang -> Strings.CI.equals(lang, filterLang));
            if (!any) {
                return false;
            }
        }
        return true;
    }

    private Comparator<ThesaurusPickerRow> comparator() {
        Comparator<ThesaurusPickerRow> base = switch (StringUtils.defaultString(sortColumn)) {
            case "terms" -> Comparator.comparingLong(ThesaurusPickerRow::terms);
            case "created" -> Comparator.comparing(
                    ThesaurusPickerRow::created, Comparator.nullsLast(createdOrder()));
            case "projects" -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.projects()), String.CASE_INSENSITIVE_ORDER);
            case "access" -> Comparator.comparing(ThesaurusPickerRow::isPrivateThesaurus);
            case "role" -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.roleLabel()), String.CASE_INSENSITIVE_ORDER);
            case "domain" -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.domain()), String.CASE_INSENSITIVE_ORDER);
            case "org" -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.organization()), String.CASE_INSENSITIVE_ORDER);
            case "chrono" -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.chronology()), String.CASE_INSENSITIVE_ORDER);
            case "lang" -> Comparator.comparing(
                    row -> String.join(",", row.languages() == null ? List.of() : row.languages()),
                    String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(
                    row -> StringUtils.defaultString(row.name()), String.CASE_INSENSITIVE_ORDER);
        };
        if ("created".equals(sortColumn)) {
            return base;
        }
        return sortAscending ? base : base.reversed();
    }

    private Comparator<java.time.LocalDate> createdOrder() {
        if (sortAscending) {
            return Comparator.naturalOrder();
        }
        return Comparator.reverseOrder();
    }

    private static List<ColumnCfg> defaultColumnCfg() {
        List<ColumnCfg> cfg = new ArrayList<>();
        for (ColumnDef def : COLUMN_DEFS) {
            cfg.add(new ColumnCfg(def.key(), def.defaultOn()));
        }
        return cfg;
    }

    private static String normalize(String value) {
        return StringUtils.defaultString(value).toLowerCase(Locale.ROOT).trim();
    }

    private record ColumnDef(String key, String labelKey, boolean filterable, boolean grow, boolean defaultOn) {
    }

    @Getter
    @Setter
    public static class ColumnCfg implements Serializable {
        private String key;
        private boolean on;
        private boolean defaultOn;

        public ColumnCfg() {
        }

        public ColumnCfg(String key, boolean on) {
            this.key = key;
            this.on = on;
            this.defaultOn = on;
        }

        public boolean isDefaultOn() {
            return defaultOn;
        }

        public void setOn(boolean on) {
            if ("name".equals(key)) {
                this.on = true;
                return;
            }
            this.on = on;
        }

        public boolean isNameLocked() {
            return "name".equals(key);
        }
    }
}
