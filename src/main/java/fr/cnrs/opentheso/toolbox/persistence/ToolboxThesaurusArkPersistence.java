package fr.cnrs.opentheso.toolbox.persistence;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.models.concept.NodeMetaData;
import fr.cnrs.opentheso.toolbox.exception.InvalidToolboxDataException;
import fr.cnrs.opentheso.utils.MessageUtils;
import fr.cnrs.opentheso.utils.ToolsHelper;
import fr.cnrs.opentheso.ws.ark.ArkHelper2;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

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
        if (preferences.isUseArk()) {
            return generateRemoteArk(preferences, thesaurusId, currentArk);
        }
        if (preferences.isUseArkLocal()) {
            return generateLocalArk(preferences, thesaurusId, currentArk);
        }
        return null;
    }

    private String generateRemoteArk(Preferences preferences, String thesaurusId, String currentArk) {
        ArkHelper2 arkHelper2 = new ArkHelper2(preferences);
        if (!arkHelper2.login()) {
            throw new InvalidToolboxDataException(StringUtils.defaultIfBlank(
                    arkHelper2.getMessage(), I18n.tr("java.ui.erreurConnexionAuServeurArk")));
        }
        if (StringUtils.isNotEmpty(currentArk)) {
            return currentArk;
        }
        var nodeMetaData = new NodeMetaData();
        nodeMetaData.setDcElementsList(new ArrayList<>());
        nodeMetaData.setTitle(thesaurusId);
        nodeMetaData.setSource(preferences.getPreferredName());
        nodeMetaData.setCreator("");
        if (!arkHelper2.addArk("?idt=" + thesaurusId, nodeMetaData)) {
            log.error("{} idThesaurus = {}", arkHelper2.getMessage(), thesaurusId);
            return null;
        }
        if (toolboxThesaurusPersistence.updateArkId(thesaurusId, arkHelper2.getIdArk())) {
            return null;
        }
        return arkHelper2.getIdArk();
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
