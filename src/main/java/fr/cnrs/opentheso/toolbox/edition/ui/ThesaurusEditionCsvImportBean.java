package fr.cnrs.opentheso.toolbox.edition.ui;

import fr.cnrs.opentheso.toolbox.edition.model.ThesaurusCsvConceptObject;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.toolbox.edition.service.ThesaurusEditionCsvImportService;
import fr.cnrs.opentheso.toolbox.edition.support.CsvDelimiterSupport;
import fr.cnrs.opentheso.toolbox.model.LanguageOption;
import fr.cnrs.opentheso.toolbox.model.ProjectOption;
import fr.cnrs.opentheso.toolbox.policy.ToolboxAccessPolicy;
import fr.cnrs.opentheso.toolbox.service.NewThesaurusService;
import fr.cnrs.opentheso.toolbox.ui.EditionBean;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.event.PhaseId;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.primefaces.PrimeFaces;
import org.primefaces.event.FileUploadEvent;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Getter
@Setter
@ViewScoped
@Named("thesaurusEditionCsvImportBean")
@RequiredArgsConstructor
public class ThesaurusEditionCsvImportBean implements Serializable {

    private final transient ThesaurusEditionCsvImportService thesaurusEditionCsvImportService;
    private final transient NewThesaurusService newThesaurusService;
    private final transient UserSession userSession;
    private final transient ToolboxAccessPolicy toolboxAccessPolicy;

    private String thesaurusName;
    private String selectedLang;
    private String persistentNameThesaurus;
    private String formatDate = "yyyy-MM-dd";
    private int choiceDelimiter;
    private String selectedProjectId;
    private boolean loadDone;
    private int total;
    private String warning;

    private List<LanguageOption> allLangs = Collections.emptyList();
    private List<ProjectOption> projects = Collections.emptyList();
    private List<String> detectedLangs = Collections.emptyList();
    private boolean superAdmin;

    private List<ThesaurusCsvConceptObject> conceptObjects = Collections.emptyList();

    public void init() {
        if (!toolboxAccessPolicy.canCreateOrImportThesaurus(userSession)) {
            return;
        }
        resetForm();
        var options = newThesaurusService.loadFormOptions(
                userSession.getCurrentUserId(),
                userSession.isSuperAdmin()
        );
        allLangs = options.languages();
        projects = options.projects();
        superAdmin = options.superAdmin();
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

    private void resetForm() {
        thesaurusName = "";
        formatDate = "yyyy-MM-dd";
        choiceDelimiter = 0;
        selectedProjectId = null;
        loadDone = false;
        total = 0;
        warning = null;
        conceptObjects = Collections.emptyList();
        detectedLangs = Collections.emptyList();
    }

    private EditionBean editionBean() {
        FacesContext context = FacesContext.getCurrentInstance();
        return context.getApplication().evaluateExpressionGet(context, "#{editionBean}", EditionBean.class);
    }
}
