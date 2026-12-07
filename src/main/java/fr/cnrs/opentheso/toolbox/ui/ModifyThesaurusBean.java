package fr.cnrs.opentheso.toolbox.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.concept.ui.ConsultationShellBean;
import fr.cnrs.opentheso.setting.service.ThesaurusAccessService;
import fr.cnrs.opentheso.setting.service.ThesaurusSearchLanguageSync;
import fr.cnrs.opentheso.shared.ui.UserSession;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.toolbox.model.EditionCollectionNode;
import fr.cnrs.opentheso.toolbox.model.EditionMetadata;
import fr.cnrs.opentheso.toolbox.model.EditionThesaurusDetails;
import fr.cnrs.opentheso.toolbox.model.EditionThesaurusLanguage;
import fr.cnrs.opentheso.toolbox.model.LanguageOption;
import fr.cnrs.opentheso.toolbox.service.ModifyThesaurusService;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.primefaces.PrimeFaces;
import org.primefaces.event.RowEditEvent;
import org.primefaces.model.DefaultTreeNode;
import org.primefaces.model.TreeNode;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Getter
@Setter
@ViewScoped
@Named("modifyThesaurusBean")
public class ModifyThesaurusBean implements Serializable {

    private final transient UserSession userSession;
    private final transient ThesaurusAccessService thesaurusAccessService;
    private final transient ModifyThesaurusService modifyThesaurusService;
    private final transient ThesaurusSearchLanguageSync thesaurusSearchLanguageSync;

    private String thesaurusId;
    private EditionThesaurusDetails details;
    private String sourceLang;
    private boolean privateThesaurus;
    private String arkId;
    private int activeTabIndex;

    private List<EditionThesaurusLanguage> languages = Collections.emptyList();
    private List<LanguageOption> allLanguages = Collections.emptyList();
    private List<EditionMetadata> metadata = new ArrayList<>();
    private List<String> dcmiResources = Collections.emptyList();
    private List<String> dcmiTypes = Collections.emptyList();
    private transient TreeNode<EditionCollectionNode> collectionRoot = new DefaultTreeNode<>(null, null);
    /** true = maître, false = esclave */
    private boolean masterThesaurus;

    private AddLanguageEditor addLanguageEditor = AddLanguageEditor.empty();
    private EditLanguageEditor editLanguageEditor = EditLanguageEditor.empty();
    private ChangeThesaurusIdEditor changeIdEditor = ChangeThesaurusIdEditor.empty();

    public ModifyThesaurusBean(
            UserSession userSession,
            ThesaurusAccessService thesaurusAccessService,
            ModifyThesaurusService modifyThesaurusService,
            ThesaurusSearchLanguageSync thesaurusSearchLanguageSync
    ) {
        this.userSession = userSession;
        this.thesaurusAccessService = thesaurusAccessService;
        this.modifyThesaurusService = modifyThesaurusService;
        this.thesaurusSearchLanguageSync = thesaurusSearchLanguageSync;
    }

    public boolean isFormAvailable() {
        return StringUtils.isNotBlank(thesaurusId) && canManage();
    }

    public void load(String thesaurusId) {
        this.thesaurusId = thesaurusId;
        activeTabIndex = 0;
        if (!canManage()) {
            clearState();
            return;
        }
        refreshAll();
    }

    public void changeSourceLanguage() {
        if (!canManage()) {
            return;
        }
        try {
            modifyThesaurusService.changeSourceLanguage(thesaurusId, sourceLang);
            thesaurusSearchLanguageSync.applyAfterSourceLanguageChange(thesaurusId, sourceLang);
            refreshAll();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.langueSourceModifieeAvecSucces"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void changeVisibility() {
        if (!canManage()) {
            return;
        }
        try {
            modifyThesaurusService.changeVisibility(thesaurusId, privateThesaurus);
            refreshDetails();
            refreshMenuThesaurusList();
            MessageUtils.showInformationMessage(privateThesaurus
                    ? I18n.tr("java.ui.thesaurusEstMaintenantPrive")
                    : I18n.tr("java.ui.thesaurusEstMaintenantPublic"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void generateArkId() {
        if (!canManage()) {
            return;
        }
        try {
            String generated = modifyThesaurusService.generateArkId(thesaurusId);
            if (StringUtils.isNotBlank(generated)) {
                arkId = generated;
            }
            refreshDetails();
        } catch (InvalidToolboxDataException ex) {
            MessageUtils.showErrorMessage(StringUtils.defaultIfBlank(
                    ex.getMessage(), I18n.tr("java.ui.erreurConnexionAuServeurArk")));
        }
    }

    public void changeThesaurusId() {
        if (!canManage()) {
            return;
        }
        try {
            String newId = modifyThesaurusService.changeThesaurusId(thesaurusId, changeIdEditor.getNewId());
            thesaurusId = newId;
            changeIdEditor = ChangeThesaurusIdEditor.forThesaurus(newId);
            refreshAll();
            refreshMenuThesaurusList();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.changementIdentifiantReussiVeuillezRechargerThesaurus"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void addLanguage() {
        if (!canManage()) {
            return;
        }
        try {
            modifyThesaurusService.addLanguage(
                    thesaurusId,
                    addLanguageEditor.getTitle(),
                    addLanguageEditor.getSelectedLanguage(),
                    userSession.getCurrentUsername()
            );
            thesaurusSearchLanguageSync.applyAfterLanguageListChange(thesaurusId, null);
            addLanguageEditor = AddLanguageEditor.empty();
            refreshLanguages();
            refreshMenuThesaurusList();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.langueAjouteeAvecSucces"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void updateLanguage() {
        if (!canManage()) {
            return;
        }
        try {
            modifyThesaurusService.updateLanguage(
                    thesaurusId,
                    editLanguageEditor.getCode(),
                    editLanguageEditor.getLabel(),
                    userSession.getCurrentUsername()
            );
            refreshLanguages();
            refreshMenuThesaurusList();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.langueModifieeAvecSucces"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void deleteLanguage(String languageCode) {
        if (!canManage()) {
            return;
        }
        try {
            modifyThesaurusService.deleteLanguage(thesaurusId, languageCode);
            thesaurusSearchLanguageSync.applyAfterLanguageListChange(thesaurusId, languageCode);
            refreshAll();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.langueSupprimeeAvecSucces"));
        } catch (InvalidToolboxDataException e) {
            MessageUtils.showErrorMessage(e.getMessage());
        }
    }

    public void deleteMetadata(EditionMetadata metadataRow) {
        if (!canManage() || metadataRow == null) {
            return;
        }
        activeTabIndex = 1;
        if (metadataRow.getId() == -1) {
            ensureMutableMetadataList();
            metadata.remove(metadataRow);
            return;
        }
        try {
            modifyThesaurusService.deleteMetadata(thesaurusId, metadataRow.getId());
            refreshMetadata();
            MessageUtils.showInformationMessage(I18n.tr("java.ui.metadonneeSupprimee"));
        } catch (RuntimeException e) {
            MessageUtils.showErrorMessage(I18n.tr("java.ui.erreurLorsSuppressionMetadonnee"));
        }
    }

    private void ensureMutableMetadataList() {
        if (!(metadata instanceof ArrayList)) {
            metadata = metadata == null ? new ArrayList<>() : new ArrayList<>(metadata);
        }
    }

    public void backToList() {
        editionBean().showList();
    }

    private void refreshAll() {
        refreshDetails();
        refreshLanguages();
        allLanguages = modifyThesaurusService.loadAllLanguages();
        refreshMetadata();
        dcmiResources = modifyThesaurusService.loadDcmiResources();
        dcmiTypes = modifyThesaurusService.loadDcmiTypes();
        collectionRoot = modifyThesaurusService.loadCollectionTree(thesaurusId);
    }

    private void refreshDetails() {
        details = modifyThesaurusService.loadDetails(thesaurusId);
        sourceLang = details.sourceLang();
        privateThesaurus = details.privateThesaurus();
        arkId = details.arkId();
        masterThesaurus = modifyThesaurusService.isMasterThesaurus(thesaurusId);
    }

    private void refreshLanguages() {
        languages = modifyThesaurusService.loadLanguages(thesaurusId);
    }

    private void refreshMetadata() {
        metadata = new ArrayList<>(modifyThesaurusService.loadMetadata(thesaurusId));
    }

    private void clearState() {
        thesaurusId = null;
        details = null;
        sourceLang = null;
        arkId = null;
        masterThesaurus = false;
        languages = Collections.emptyList();
        allLanguages = Collections.emptyList();
        metadata = new ArrayList<>();
        dcmiResources = Collections.emptyList();
        dcmiTypes = Collections.emptyList();
        collectionRoot = new DefaultTreeNode<>(null, null);
        addLanguageEditor = AddLanguageEditor.empty();
        editLanguageEditor = EditLanguageEditor.empty();
        changeIdEditor = ChangeThesaurusIdEditor.empty();
    }

    private boolean canManage() {
        if (!userSession.isLoggedIn() || StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        return thesaurusAccessService.canManageThesaurus(
                userSession.getCurrentUserId(),
                userSession.isSuperAdmin(),
                thesaurusId
        );
    }

    private void refreshMenuThesaurusList() {
        FacesContext context = FacesContext.getCurrentInstance();
        ConsultationShellBean shellBean = context.getApplication().evaluateExpressionGet(
                context, "#{consultationShellBean}", ConsultationShellBean.class);
        shellBean.refreshHeaderCatalog();
        PrimeFaces.current().ajax().update("containerIndex:header");
    }

    private EditionBean editionBean() {
        FacesContext context = FacesContext.getCurrentInstance();
        return context.getApplication().evaluateExpressionGet(context, "#{editionBean}", EditionBean.class);
    }

    private TreeNode<EditionCollectionNode> findCollectionNode(TreeNode<EditionCollectionNode> parent, String groupId) {
        if (parent == null || groupId == null) {
            return null;
        }
        if (parent.getData() != null && groupId.equalsIgnoreCase(parent.getData().getId())) {
            return parent;
        }
        for (TreeNode<EditionCollectionNode> child : parent.getChildren()) {
            TreeNode<EditionCollectionNode> found = findCollectionNode(child, groupId);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void collectDescendantIds(TreeNode<EditionCollectionNode> node, List<String> groupIds) {
        for (TreeNode<EditionCollectionNode> child : node.getChildren()) {
            if (child.getData() != null) {
                groupIds.add(child.getData().getId());
            }
            if (CollectionUtils.isNotEmpty(child.getChildren())) {
                collectDescendantIds(child, groupIds);
            }
        }
    }

    private void applyPrivateStatusToDescendants(TreeNode<EditionCollectionNode> node, boolean isPrivate) {
        for (TreeNode<EditionCollectionNode> child : node.getChildren()) {
            if (child.getData() != null) {
                child.getData().setPrivateCollection(isPrivate);
            }
            if (CollectionUtils.isNotEmpty(child.getChildren())) {
                applyPrivateStatusToDescendants(child, isPrivate);
            }
        }
    }
}
