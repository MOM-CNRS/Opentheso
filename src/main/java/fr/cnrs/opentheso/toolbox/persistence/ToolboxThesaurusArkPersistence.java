package fr.cnrs.opentheso.toolbox.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.utils.ToolsHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@RequiredArgsConstructor
public class ToolboxThesaurusArkPersistence {

    private final ToolboxPreferencePersistence toolboxPreferencePersistence;
    private final ToolboxThesaurusPersistence toolboxThesaurusPersistence;

    public String generateArkIdForThesaurus(String thesaurusId) {
        Preferences preferences = toolboxPreferencePersistence.findPreferences(thesaurusId);
        if (preferences == null) {
            log.error("Erreur: Veuillez paramétrer les préférences pour ce thésaurus !!");
            return null;
        }
        String currentArk = toolboxThesaurusPersistence.findArkId(thesaurusId);
        if (preferences.isUseArkLocal()) {
            return generateLocalArk(preferences, thesaurusId, currentArk);
        }
        return null;
    }

    private String generateLocalArk(Preferences preferences, String thesaurusId, String currentArk) {
        if (StringUtils.isNotEmpty(currentArk)) {
            MessageUtils.showInformationMessage(I18n.tr("java.svc.arkExisteDejaPasChangement"));
            return currentArk;
        }
        String idArk = ToolsHelper.getNewId(preferences.getSizeIdArkLocal(), preferences.isUppercaseForArk(), true);
        idArk = preferences.getNaanArkLocal() + "/" + preferences.getPrefixArkLocal() + idArk;
        if (toolboxThesaurusPersistence.updateArkId(thesaurusId, idArk)) {
            return null;
        }
        MessageUtils.showInformationMessage(I18n.tr("java.svc.identifiantArkBienEteGenere"));
        return StringUtils.isEmpty(idArk) ? "" : idArk;
    }
}
