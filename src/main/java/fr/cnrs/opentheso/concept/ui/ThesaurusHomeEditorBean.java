package fr.cnrs.opentheso.concept.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.utils.ToolsHelper;
import fr.cnrs.opentheso.concept.service.ThesaurusHomeWriteService;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.setting.ui.ThesaurusContext;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;

import java.io.Serializable;

/**
 * Édition de la page d'accueil du thésaurus (équivalent legacy {@code viewEditorThesaurusHomeBean}).
 */
@Getter
@Setter
@ViewScoped
@Named("thesaurusHomeEditorBean")
@RequiredArgsConstructor
public class ThesaurusHomeEditorBean implements Serializable {

    private final transient ThesaurusHomeWriteService thesaurusHomeWriteService;
    private final transient ThesaurusContext thesaurusContext;
    private final transient UserSession userSession;
    private final transient RightsService rightsService;
    private final transient ObjectProvider<ThesaurusBrowseBean> thesaurusBrowseBean;

    private boolean editing;
    private boolean plainTextView;
    private String text;

    public boolean isCanEdit() {
        Integer userId = userSession.getCurrentUserId();
        String thesaurusId = thesaurusContext.resolveThesaurusId();
        if (userId == null || StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        return rightsService.canOnThesaurus(userId, Permission.MANAGE_THESAURUS, thesaurusId);
    }

    public void reset() {
        editing = false;
        plainTextView = false;
        text = null;
    }

    public void startEditing() {
        if (!isCanEdit()) {
            return;
        }
        text = new ToolsHelper().normalizeHtml(thesaurusHomeWriteService.loadHtml(
                thesaurusContext.resolveThesaurusId(),
                thesaurusContext.resolveWorkLanguage()
        ));
        editing = true;
        plainTextView = false;
    }

    public void setViewPlainTextTo(boolean status) {
        plainTextView = status;
    }

    public void cancel() {
        reset();
    }

    public void save() {
        if (!isCanEdit()) {
            MessageUtils.showErrorMessage(WriteUiMessages.UNAUTHORIZED_FALLBACK);
            return;
        }
        boolean ok = thesaurusHomeWriteService.saveHtml(
                thesaurusContext.resolveThesaurusId(),
                thesaurusContext.resolveWorkLanguage(),
                text
        );
        if (!ok) {
            MessageUtils.showErrorMessage(I18n.tr("java.ui.ajoutEchoue"));
            return;
        }
        MessageUtils.showInformationMessage(I18n.tr("java.ui.texteAjouteAvecSucces"));
        reset();
        ThesaurusBrowseBean browseBean = thesaurusBrowseBean.getIfAvailable();
        if (browseBean != null) {
            browseBean.reloadThesaurusHomeAfterEdit();
        }
    }
}
