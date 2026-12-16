package fr.cnrs.opentheso.admin.ui;

import fr.cnrs.opentheso.admin.exception.AdminAccessDeniedException;
import fr.cnrs.opentheso.admin.model.InstanceAlignmentSource;
import fr.cnrs.opentheso.admin.service.InstanceAlignmentSourceService;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import fr.cnrs.opentheso.shared.ui.UserSession;
import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Écran « Sources d'alignement » de l'administration de l'instance (super-administrateur) :
 * toutes les sources, leur portée, et les actions rendre globale / rendre locale / supprimer.
 * Chaque action est enregistrée dès sa confirmation.
 */
@ViewScoped
@Named("instanceAlignmentSourcesBean")
@RequiredArgsConstructor
public class InstanceAlignmentSourcesBean implements Serializable {

    public static final String SCOPE_ALL = "all";
    public static final String SCOPE_GLOBAL = "global";
    public static final String SCOPE_LOCAL = "local";
    public static final String MODE_GLOBAL = "global";
    public static final String MODE_LOCAL = "local";
    public static final String MODE_DELETE = "delete";
    public static final String MODE_CREATE = "create";
    public static final String MODE_USAGE = "usage";

    /** Thésaurus qui a activé une source : lien vers sa page Sources d'alignement. */
    public record ThesaurusRef(String id, String title) {
    }

    private final transient UserSession userSession;
    private final transient LocaleBean localeBean;
    private final transient InstanceAlignmentSourceService service;

    @Getter
    private List<InstanceAlignmentSource> sources = new ArrayList<>();
    private Map<String, String> thesaurusTitles = Map.of();

    @Getter
    @Setter
    private String scope = SCOPE_ALL;
    @Getter
    @Setter
    private String query = "";

    @Getter
    private String dialogMode;
    @Getter
    private InstanceAlignmentSource target;
    @Getter
    @Setter
    private String ownerChoice = "";
    @Getter
    private List<ThesaurusRef> usedBy = List.of();

    @Getter
    @Setter
    private String newName = "";
    @Getter
    @Setter
    private String newType = "";
    @Getter
    @Setter
    private String newUrl = "";
    @Getter
    @Setter
    private String newRemoteThesaurusId = "";
    @Getter
    @Setter
    private String newDescription = "";
    /** Message d'erreur affiché dans la fenêtre ouverte (le bandeau de la page garde les confirmations). */
    @Getter
    private String dialogError;

    @Getter
    private String message;
    @Getter
    private boolean error;

    public boolean isAccessAllowed() {
        return userSession.canAccessSuperAdminScreen();
    }

    @PostConstruct
    public void load() {
        if (!isAccessAllowed()) {
            return;
        }
        reload();
    }

    public List<InstanceAlignmentSource> getFilteredSources() {
        String needle = normalize(query);
        return sources.stream()
                .filter(s -> !SCOPE_GLOBAL.equals(scope) || s.global())
                .filter(s -> !SCOPE_LOCAL.equals(scope) || !s.global())
                .filter(s -> needle.isEmpty()
                        || normalize(s.label()).contains(needle)
                        || normalize(s.description()).contains(needle)
                        || normalize(s.sourceType()).contains(needle)
                        || normalize(s.ownerTitle()).contains(needle))
                .toList();
    }

    public long getGlobalCount() {
        return sources.stream().filter(InstanceAlignmentSource::global).count();
    }

    public long getLocalCount() {
        return sources.size() - getGlobalCount();
    }

    /** Thésaurus proposés comme propriétaire d'une source locale, triés par titre. */
    public List<Map.Entry<String, String>> getThesaurusOptions() {
        return thesaurusTitles.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, String> e) -> normalize(e.getValue()))
                        .thenComparing(Map.Entry::getKey))
                .toList();
    }

    /** Types déjà utilisés par les sources de l'instance, proposés à la saisie. */
    public List<String> getKnownTypes() {
        return sources.stream()
                .map(InstanceAlignmentSource::sourceType)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public void openCreate() {
        if (!isAccessAllowed()) {
            return;
        }
        closeDialog();
        message = null;
        error = false;
        dialogMode = MODE_CREATE;
    }

    public boolean isCreateDialog() {
        return MODE_CREATE.equals(dialogMode);
    }

    /** Le bloc « thésaurus distant » ne s'affiche que pour une source de type Opentheso (ou sans type). */
    public boolean isRemoteThesaurusVisible() {
        return isCreateDialog() && InstanceAlignmentSourceService.isOpenthesoType(newType);
    }

    public void openMakeGlobal(int sourceId) {
        openDialog(MODE_GLOBAL, sourceId);
    }

    public void openMakeLocal(int sourceId) {
        openDialog(MODE_LOCAL, sourceId);
        if (target != null) {
            ownerChoice = StringUtils.defaultString(target.ownerId());
        }
    }

    public void openDelete(int sourceId) {
        openDialog(MODE_DELETE, sourceId);
    }

    /** Liste des thésaurus qui ont activé la source, chacun menant à sa page Sources d'alignement. */
    public void openUsage(int sourceId) {
        openDialog(MODE_USAGE, sourceId);
    }

    public boolean isUsageDialog() {
        return MODE_USAGE.equals(dialogMode);
    }

    public List<ThesaurusRef> getUsedBy() {
        return usedBy;
    }

    public List<String> getUsedByTitles() {
        return usedBy.stream().map(ThesaurusRef::title).toList();
    }

    public void closeDialog() {
        dialogMode = null;
        target = null;
        ownerChoice = "";
        usedBy = List.of();
        dialogError = null;
        newName = "";
        newType = "";
        newUrl = "";
        newRemoteThesaurusId = "";
        newDescription = "";
    }

    public boolean isDialogOpen() {
        return isCreateDialog() || (dialogMode != null && target != null);
    }

    /** Thésaurus qui perdront la source si elle devient locale au propriétaire choisi. */
    public List<String> getLosingTitles() {
        if (target == null || !MODE_LOCAL.equals(dialogMode)) {
            return List.of();
        }
        String owner = StringUtils.defaultString(ownerChoice);
        return usedBy.stream().filter(t -> !t.id().equals(owner)).map(ThesaurusRef::title).toList();
    }

    public void confirm() {
        if (!isAccessAllowed() || !isDialogOpen() || isUsageDialog()) {
            closeDialog();
            return;
        }
        if (isCreateDialog()) {
            confirmCreate();
            return;
        }
        try {
            InstanceAlignmentSourceService.Result result = switch (dialogMode) {
                case MODE_GLOBAL -> service.makeGlobal(true, target.id());
                case MODE_LOCAL -> service.makeLocal(true, target.id(), ownerChoice);
                case MODE_DELETE -> service.delete(true, target.id());
                default -> InstanceAlignmentSourceService.Result.NOT_FOUND;
            };
            if (result == InstanceAlignmentSourceService.Result.OWNER_REQUIRED) {
                dialogError = localeBean.getMsg("admin.alignSources.error.owner");
                return;
            }
            if (result == InstanceAlignmentSourceService.Result.NOT_FOUND) {
                closeDialog();
                reload();
                fail("admin.alignSources.error.notFound");
                return;
            }
            String key = switch (dialogMode) {
                case MODE_GLOBAL -> "admin.alignSources.done.global";
                case MODE_LOCAL -> "admin.alignSources.done.local";
                default -> "admin.alignSources.done.delete";
            };
            String label = target.label();
            closeDialog();
            reload();
            error = false;
            message = localeBean.getMsg(key, label);
        } catch (AdminAccessDeniedException e) {
            closeDialog();
            fail("admin.accessDenied.title");
        }
    }

    private void confirmCreate() {
        try {
            String failure = service.createGlobal(true, userSession.getCurrentUserId(), newName, newType,
                    newUrl, newRemoteThesaurusId, newDescription);
            if (failure != null) {
                dialogError = failure;
                return;
            }
            String label = StringUtils.trimToEmpty(newName);
            closeDialog();
            reload();
            error = false;
            message = localeBean.getMsg("admin.alignSources.done.create", label);
        } catch (AdminAccessDeniedException e) {
            closeDialog();
            fail("admin.accessDenied.title");
        }
    }

    private void openDialog(String mode, int sourceId) {
        if (!isAccessAllowed()) {
            return;
        }
        message = null;
        error = false;
        target = sources.stream().filter(s -> s.id() == sourceId).findFirst().orElse(null);
        if (target == null) {
            closeDialog();
            return;
        }
        dialogMode = mode;
        usedBy = service.thesauriUsing(true, sourceId).stream()
                .map(id -> new ThesaurusRef(id, thesaurusTitles.getOrDefault(id, id)))
                .sorted(java.util.Comparator.comparing(ThesaurusRef::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private void reload() {
        thesaurusTitles = service.thesaurusTitles(true);
        sources = new ArrayList<>(service.listAll(true));
    }

    private void fail(String key) {
        error = true;
        message = localeBean.getMsg(key);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String folded = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return folded.toLowerCase(Locale.ROOT).trim();
    }
}
