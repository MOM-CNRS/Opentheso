package fr.cnrs.opentheso.toolbox.edition.ui;

import fr.cnrs.opentheso.models.skosapi.SKOSXmlDocument;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.shared.persistence.PersistentThesaurusPreferencesProvider;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.toolbox.model.LanguageOption;
import fr.cnrs.opentheso.toolbox.model.ProjectOption;
import fr.cnrs.opentheso.toolbox.policy.ToolboxAccessPolicy;
import fr.cnrs.opentheso.toolbox.service.NewThesaurusService;
import fr.cnrs.opentheso.toolbox.edition.service.ThesaurusEditionSkosImportService;
import fr.cnrs.opentheso.toolbox.ui.EditionBean;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.event.AjaxBehaviorEvent;
import jakarta.faces.event.PhaseId;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.Setter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.primefaces.PrimeFaces;
import org.primefaces.event.FileUploadEvent;

import java.io.InputStream;
import java.io.Serializable;
import java.util.Collections;
import java.util.List;

@Getter
@Setter
@ViewScoped
@Named("thesaurusEditionSkosImportBean")
@RequiredArgsConstructor
public class ThesaurusEditionSkosImportBean implements Serializable {

    private final transient ThesaurusEditionSkosImportService thesaurusEditionSkosImportService;
    private final transient NewThesaurusService newThesaurusService;
    private final transient UserSession userSession;
    private final transient ToolboxAccessPolicy toolboxAccessPolicy;
    private final transient PersistentThesaurusPreferencesProvider thesaurusPreferencesProvider;

    private int typeImport;
    private int total;
    private String uri;
    private String selectedLang;
    private String persistentNameThesaurus;
    private String formatDate = "yyyy-MM-dd";
    private String selectedIdentifier = "sans";
    private String prefixHandle = "";
    private String prefixDoi = "";
    private String selectedProjectId;
    private boolean loadDone;
    private int progressValue;
    /** true si un thésaurus du même titre existe déjà → l'utilisateur peut choisir maître/esclave. */
    private boolean existingThesaurusDetected;
    private String existingThesaurusId;
    /** true = maître ; false = esclave (défaut). */
    private boolean importAsMaster;

    private List<LanguageOption> allLangs = Collections.emptyList();
    private List<ProjectOption> projects = Collections.emptyList();
    private boolean superAdmin;
    private transient SKOSXmlDocument skosXmlDocument;

    public void init() {
        if (!toolboxAccessPolicy.canCreateOrImportThesaurus(userSession)) {
            return;
        }
        typeImport = 0;
        total = 0;
        uri = "";
        loadDone = false;
        progressValue = 0;
        skosXmlDocument = null;
        formatDate = "yyyy-MM-dd";
        selectedIdentifier = "sans";
        prefixHandle = "";
        prefixDoi = "";
        selectedProjectId = null;
        existingThesaurusDetected = false;
        existingThesaurusId = null;
        importAsMaster = false;

        var options = newThesaurusService.loadFormOptions(
                userSession.getCurrentUserId(),
                userSession.isSuperAdmin()
        );
        allLangs = options.languages();
        projects = options.projects();
        superAdmin = options.superAdmin();
        // fr si présent dans la liste, sinon première langue disponible
        selectedLang = resolveDefaultSourceLang();
        if (!superAdmin && projects.size() == 1) {
            selectedProjectId = String.valueOf(projects.get(0).id());
        }
    }

    private String resolveDefaultSourceLang() {
        if (allLangs == null || allLangs.isEmpty()) {
            return "fr";
        }
        return allLangs.stream()
                .map(LanguageOption::code)
                .filter("fr"::equalsIgnoreCase)
                .findFirst()
                .orElse(allLangs.get(0).code());
    }

    private void detectExistingThesaurus() {
        existingThesaurusDetected = false;
        existingThesaurusId = null;
        importAsMaster = false;
        if (skosXmlDocument == null) {
            return;
        }
        Integer projectId = null;
        if (StringUtils.isNotBlank(selectedProjectId)) {
            try {
                projectId = Integer.parseInt(selectedProjectId);
            } catch (NumberFormatException ignored) {
                projectId = null;
            }
        }
        var existing = thesaurusEditionSkosImportService.findExistingThesaurusId(
                skosXmlDocument, projectId, selectedLang);
        if (existing.isPresent()) {
            existingThesaurusDetected = true;
            existingThesaurusId = existing.get();
        }
    }

    public void onProjectChanged() {
        if (loadDone && skosXmlDocument != null) {
            detectExistingThesaurus();
        }
    }

    private EditionBean editionBean() {
        FacesContext context = FacesContext.getCurrentInstance();
        return context.getApplication().evaluateExpressionGet(context, "#{editionBean}", EditionBean.class);
    }
}
