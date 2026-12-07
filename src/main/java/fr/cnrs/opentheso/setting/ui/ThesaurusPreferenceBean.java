package fr.cnrs.opentheso.setting.ui;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.concept.write.ui.WriteUiMessages;
import fr.cnrs.opentheso.concept.ui.ThesaurusViewBean;
import fr.cnrs.opentheso.setting.exception.InvalidSettingDataException;
import fr.cnrs.opentheso.setting.exception.SettingAccessDeniedException;
import fr.cnrs.opentheso.setting.model.ThesaurusLanguage;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.setting.service.ThesaurusPreferenceService;
import fr.cnrs.opentheso.setting.service.ThesaurusSettingsPersistService;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Named("thesaurusPreferenceBean")
@ViewScoped
@RequiredArgsConstructor
public class ThesaurusPreferenceBean implements Serializable {

    private final transient SettingsAccess settingsAccess;
    private final transient ThesaurusContext thesaurusContext;
    private final transient ThesaurusPreferenceService thesaurusPreferenceService;
    private final transient ThesaurusSettingsPersistService persistService;
    private final transient ThesaurusCorpusBean corpusBean;
    private final transient ThesaurusAlignmentBean alignmentBean;
    private final transient ThesaurusViewBean thesaurusViewBean;

    private PreferenceEditor preference;
    private boolean preferenceLoaded;
    @Getter
    private String preferenceSaveMessage;
    @Getter
    private boolean preferenceSaveError;
    @Getter
    @Setter
    private String preferenceFlags;

    public void loadPage() {
        if (!settingsAccess.isLoggedIn()) {
            preference = new PreferenceEditor();
            preferenceLoaded = true;
            return;
        }
        preferenceLoaded = false;
        ensurePreferencesLoaded();
        corpusBean.load();
        alignmentBean.load();
        thesaurusViewBean.revealCurrentConceptInTree();
    }

    public PreferenceEditor getPreference() {
        ensurePreferencesLoaded();
        return preference;
    }

    public Integer getIdentifierAlphanumeric() {
        return 1;
    }

    public Integer getIdentifierNumeric() {
        return 2;
    }

    public String getPreferencePermalink() {
        PreferenceEditor editor = getPreference();
        if (editor == null || StringUtils.isBlank(editor.getPreferredName())) {
            return "";
        }
        return "/api/theso/" + editor.getPreferredName();
    }

    public String getSourceLanguageFlag() {
        PreferenceEditor editor = getPreference();
        return thesaurusViewBean.flagEmoji(editor != null ? editor.getSourceLang() : null);
    }

    public String getSourceLanguageLabel() {
        PreferenceEditor editor = getPreference();
        return sourceLanguageLabel(editor != null ? editor.getSourceLang() : null);
    }

    public String sourceLanguageLabel(String code) {
        if (StringUtils.isBlank(code)) {
            return "";
        }
        PreferenceEditor editor = getPreference();
        if (editor != null && editor.getLanguages() != null) {
            for (ThesaurusLanguage lang : editor.getLanguages()) {
                if (code.equalsIgnoreCase(lang.code()) && StringUtils.isNotBlank(lang.getValue())) {
                    return lang.getValue();
                }
            }
        }
        return thesaurusViewBean.languageLabel(code);
    }

    public boolean isSourceLanguageSelected(String code) {
        PreferenceEditor editor = getPreference();
        return editor != null
                && StringUtils.isNotBlank(code)
                && code.equalsIgnoreCase(StringUtils.defaultString(editor.getSourceLang()));
    }

    public void savePreferences() {
        preferenceSaveMessage = null;
        preferenceSaveError = false;
        if (!settingsAccess.isCanEdit()) {
            preferenceSaveError = true;
            preferenceSaveMessage = WriteUiMessages.UNAUTHORIZED_FALLBACK;
            return;
        }
        PreferenceEditor editor = getPreference();
        if (editor == null) {
            preferenceSaveError = true;
            preferenceSaveMessage = I18n.tr("java.ui.aucunePreferenceEnregistrer");
            return;
        }
        PreferenceFlagSnapshot.apply(editor, preferenceFlags);
        preferenceFlags = null;
        String thesaurusId = settingsAccess.getThesaurusId();
        if (thesaurusPreferenceService.isPreferredNameExist(thesaurusId, editor.getPreferredName())) {
            preferenceSaveError = true;
            preferenceSaveMessage = I18n.tr("java.ui.preferrednameExisteDejaVeuillezChoisirAutre");
            return;
        }
        if (editor.isUseOpenArk()) {
            String openArkError = validateOpenArkEditor(editor);
            if (openArkError != null) {
                preferenceSaveError = true;
                preferenceSaveMessage = openArkError;
                return;
            }
        }
        try {
            ThesaurusPreferences saved = persistService.saveAll(
                    thesaurusId,
                    settingsAccess.currentUserId(),
                    editor,
                    preferenceWorkLanguage(),
                    corpusBean.toPersistDraft(),
                    alignmentBean.toPersistDraft()
            );
            preference = PreferenceEditor.from(saved);
            preference.setNewPassArk(null);
            preference.setNewPassHandle(null);
            preference.setNewDeeplApiKey(null);
            preference.setNewApiKeyOpenArk(null);
            preferenceLoaded = true;
            corpusBean.load();
            alignmentBean.load();
            thesaurusViewBean.applyPreferenceTreeSort(preference.isSortByNotation());
            thesaurusViewBean.clearLanguageDisplayPreference();
            preferenceSaveMessage = I18n.tr("java.ui.parametresEnregistresAvecSucces");
        } catch (SettingAccessDeniedException | InvalidSettingDataException e) {
            preferenceSaveError = true;
            preferenceSaveMessage = e.getMessage();
        }
    }

    private void ensurePreferencesLoaded() {
        if (preferenceLoaded && preference != null) {
            return;
        }
        if (!settingsAccess.isLoggedIn()) {
            preference = new PreferenceEditor();
            preferenceLoaded = true;
            return;
        }
        String thesaurusId = settingsAccess.getThesaurusId();
        if (StringUtils.isBlank(thesaurusId)) {
            preference = new PreferenceEditor();
            return;
        }
        String workLang = preferenceWorkLanguage();
        ThesaurusPreferences prefs = thesaurusPreferenceService.loadPreferencesOrNull(thesaurusId, workLang);
        if (prefs == null) {
            preference = new PreferenceEditor();
            preference.setLanguages(new ArrayList<>(loadPreferenceLanguages(thesaurusId, workLang)));
            preferenceLoaded = true;
            return;
        }
        preference = PreferenceEditor.from(prefs);
        if (preference.getLanguages() == null || preference.getLanguages().isEmpty()) {
            preference.setLanguages(new ArrayList<>(loadPreferenceLanguages(thesaurusId, workLang)));
        }
        preferenceLoaded = true;
    }

    private String preferenceWorkLanguage() {
        return StringUtils.defaultIfBlank(thesaurusContext.resolveWorkLanguage(), "fr");
    }

    private List<ThesaurusLanguage> loadPreferenceLanguages(String thesaurusId, String workLang) {
        List<ThesaurusLanguage> loaded = thesaurusPreferenceService.loadUsedLanguages(thesaurusId, workLang);
        return loaded != null ? loaded : Collections.emptyList();
    }

    private String validateOpenArkEditor(PreferenceEditor editor) {
        String server = StringUtils.trimToEmpty(editor.getServerOpenArk());
        if (StringUtils.isBlank(server)) {
            return I18n.tr("java.ui.openarkUrlServeurObligatoireExHttp");
        }
        String serverLower = server.toLowerCase();
        if (!serverLower.startsWith("http://") && !serverLower.startsWith("https://")) {
            return I18n.tr("java.ui.openarkUrlServeurDoitCommencerPar");
        }
        String naan = StringUtils.trimToEmpty(editor.getNaanOpenArk());
        if (StringUtils.isBlank(naan)) {
            return "OpenArk : NAAN obligatoire";
        }
        try {
            Integer.parseInt(naan);
        } catch (NumberFormatException ex) {
            return "OpenArk : NAAN invalide (nombre attendu, ex. 66666)";
        }
        if (StringUtils.isBlank(editor.getPrefixOpenArk())) {
            return I18n.tr("java.ui.openarkPrefixeArkObligatoire");
        }
        ThesaurusPreferences current = thesaurusPreferenceService.loadPreferencesOrNull(
                settingsAccess.getThesaurusId(),
                preferenceWorkLanguage()
        );
        boolean hasExistingKey = current != null && StringUtils.isNotBlank(current.apiKeyOpenArk());
        if (!hasExistingKey && StringUtils.isBlank(editor.getNewApiKeyOpenArk())) {
            return I18n.tr("java.ui.openarkCleApiObligatoire");
        }
        return null;
    }
}
