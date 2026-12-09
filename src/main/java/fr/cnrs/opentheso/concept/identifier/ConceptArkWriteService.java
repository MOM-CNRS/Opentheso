package fr.cnrs.opentheso.concept.identifier;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.client.ArkApiClient;
import fr.cnrs.opentheso.client.ArkApiException;
import fr.cnrs.opentheso.entites.Concept;
import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.entites.User;
import fr.cnrs.opentheso.models.nodes.NodeIdValue;
import fr.cnrs.opentheso.repositories.ConceptRepository;
import fr.cnrs.opentheso.repositories.PreferencesRepository;
import fr.cnrs.opentheso.repositories.UserRepository;
import fr.cnrs.opentheso.utils.SimpleCrypto;
import fr.cnrs.opentheso.utils.ToolsHelper;
import fr.cnrs.opentheso.concept.write.persistence.ConceptLexicalWriteRepository;
import fr.cnrs.opentheso.ws.dto.ArkRequest;
import fr.cnrs.opentheso.ws.dto.ArkResponse;
import fr.cnrs.opentheso.ws.dto.DeleteArkRequest;
import fr.cnrs.opentheso.ws.dto.DeleteArkResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import fr.cnrs.opentheso.shared.time.Dates;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ConceptArkWriteService {

    private final ArkApiClient arkApiClient;
    private final ConceptRepository conceptRepository;
    private final PreferencesRepository preferencesRepository;
    private final ConceptLexicalWriteRepository conceptLexicalWriteRepository;
    private final UserRepository userRepository;
    private final SimpleCrypto crypto;

    public ConceptArkWriteService(
            ArkApiClient arkApiClient,
            ConceptRepository conceptRepository,
            PreferencesRepository preferencesRepository,
            ConceptLexicalWriteRepository conceptLexicalWriteRepository,
            UserRepository userRepository,
            @Value("${crypto.openark.key}") String secretKey
    ) {
        if (secretKey.length() != 32) {
            throw new IllegalStateException("La clé AES doit faire 32 caractères");
        }
        this.arkApiClient = arkApiClient;
        this.conceptRepository = conceptRepository;
        this.preferencesRepository = preferencesRepository;
        this.conceptLexicalWriteRepository = conceptLexicalWriteRepository;
        this.userRepository = userRepository;
        this.crypto = new SimpleCrypto(secretKey);
    }

    public void assignIdentifiersOnCreation(String thesaurusId, String conceptId, String lang) {
        Preferences preferences = preferencesRepository.findByIdThesaurus(thesaurusId).orElse(null);
        if (preferences == null) {
            return;
        }
        if (preferences.isUseOpenArk()) {
            String configError = validateOpenArkPreferences(preferences);
            if (configError != null) {
                log.warn("Création concept : OpenArk ignoré ({})", configError);
                return;
            }
            generateOpenArkIds(thesaurusId, List.of(conceptId), lang, preferences);
        }
        if (preferences.isUseArkLocal() && !generateLocalArkIds(thesaurusId, List.of(conceptId))) {
            throw new IllegalStateException(I18n.tr("java.svc.creationArkLocalEchouee"));
        }
    }

    public List<NodeIdValue> generateArkIds(String thesaurusId, List<String> conceptIds, String lang) {
        Preferences preferences = preferencesRepository.findByIdThesaurus(thesaurusId).orElse(null);
        if (preferences == null) {
            return List.of(errorValue("", I18n.tr("java.svc.pasPreferencesPourThesaurus")));
        }
        if (preferences.isUseOpenArk()) {
            String configError = validateOpenArkPreferences(preferences);
            if (configError != null) {
                return List.of(errorValue("", configError));
            }
            return generateOpenArkIds(thesaurusId, conceptIds, lang, preferences);
        }
        return generateLocalArkResult(thesaurusId, conceptIds, preferences);
    }

    public boolean deleteOpenArkIds(String thesaurusId, List<String> conceptIds) {
        Preferences preferences = preferencesRepository.findByIdThesaurus(thesaurusId).orElse(null);
        if (preferences == null || !preferences.isUseOpenArk()) {
            return false;
        }
        if (validateOpenArkPreferences(preferences) != null) {
            return false;
        }
        String apiKey = decryptApiKey(preferences.getApiKeyOpenArk());
        if (StringUtils.isBlank(apiKey)) {
            return false;
        }
        String serverUrl = normalizeOpenArkServerUrl(preferences.getServerOpenArk());
        for (String conceptId : conceptIds) {
            Concept concept = conceptRepository.findByIdConceptAndIdThesaurus(conceptId, thesaurusId).orElse(null);
            if (concept == null || StringUtils.isBlank(concept.getIdArk())) {
                continue;
            }
            try {
                DeleteArkRequest deleteRequest = new DeleteArkRequest();
                deleteRequest.setArk(concept.getIdArk());
                deleteRequest.setNaan(preferences.getNaanOpenArk().trim());
                DeleteArkResponse response = arkApiClient.deleteArk(deleteRequest, serverUrl, apiKey);
                if (response == null) {
                    return false;
                }
                updateArkId(conceptId, thesaurusId, "");
            } catch (ArkApiException ex) {
                log.warn("Échec suppression ARK : {}", ex.getMessage());
                return false;
            }
        }
        return true;
    }

    /**
     * @return message d'erreur, ou {@code null} si la config OpenArk est utilisable
     */
    public String validateOpenArkPreferences(Preferences preferences) {
        if (preferences == null || !preferences.isUseOpenArk()) {
            return I18n.tr("java.svc.openarkNEstPasActivePour");
        }
        String server = StringUtils.trimToEmpty(preferences.getServerOpenArk());
        if (StringUtils.isBlank(server)) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsUrlServeurObligatoire");
        }
        if (!hasHttpScheme(server)) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsUrlServeurDoit");
        }
        String naan = StringUtils.trimToEmpty(preferences.getNaanOpenArk());
        if (StringUtils.isBlank(naan)) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsNaanObligatoire");
        }
        try {
            Integer.parseInt(naan);
        } catch (NumberFormatException ex) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsNaanInvalideNombre");
        }
        if (StringUtils.isBlank(preferences.getPrefixOpenArk())) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsPrefixeArkObligatoire");
        }
        if (StringUtils.isBlank(decryptApiKey(preferences.getApiKeyOpenArk()))) {
            return I18n.tr("java.svc.parametresOpenarkIncompletsCleApiObligatoire");
        }
        return null;
    }

    private List<NodeIdValue> generateOpenArkIds(
            String thesaurusId,
            List<String> conceptIds,
            String lang,
            Preferences preferences
    ) {
        String apiKey = decryptApiKey(preferences.getApiKeyOpenArk());
        String serverUrl = normalizeOpenArkServerUrl(preferences.getServerOpenArk());
        int naan = Integer.parseInt(preferences.getNaanOpenArk().trim());
        List<NodeIdValue> errors = new ArrayList<>();

        for (String conceptId : conceptIds) {
            try {
                Concept concept = requireConcept(conceptId, thesaurusId);
                String cheminSite = StringUtils.defaultString(preferences.getCheminSite());
                String url = cheminSite + "?idc=" + conceptId + "&idt=" + thesaurusId;
                String title = resolvePreferredLabel(conceptId, thesaurusId, lang);
                String creator = resolveCreatorName(concept);
                String idArk = concept.getIdArk();
                OpenArkCall call = new OpenArkCall(naan, url, title, creator, preferences, serverUrl, apiKey);
                if (StringUtils.isBlank(idArk)) {
                    createOrRecoverOpenArk(conceptId, thesaurusId, call, errors);
                } else {
                    updateOrPushOpenArk(idArk, call);
                }
            } catch (ArkApiException | IllegalStateException | IllegalArgumentException ex) {
                log.warn("Échec génération OpenArk pour {} : {}", conceptId, ex.getMessage());
                errors.add(errorValue(conceptId, StringUtils.defaultIfBlank(ex.getMessage(), I18n.tr("java.svc.echecOpenark"))));
            }
        }
        return errors.isEmpty() ? null : errors;
    }

    private void createOrRecoverOpenArk(
            String conceptId,
            String thesaurusId,
            OpenArkCall call,
            List<NodeIdValue> errors
    ) {
        if (arkApiClient.arkExistsByUrl(call.naan(), call.url(), call.serverUrl())) {
            ArkResponse arkResponse = arkApiClient.getArkByNaanAndUrlWithApiKey(
                    call.naan(), call.url(), call.serverUrl(), call.apiKey());
            if (arkResponse != null && arkResponse.getArk() != null) {
                updateArkId(conceptId, thesaurusId, arkResponse.getArk().getArkId());
            } else {
                errors.add(errorValue(conceptId, I18n.tr("java.svc.impossibleRecupererArkExistantSurOpenark")));
            }
            return;
        }
        ArkResponse response = arkApiClient.createArk(
                openArkRequest("", call.naan(), call.preferences(), call.url(), call.title(), call.creator()),
                call.serverUrl(),
                call.apiKey());
        if (response == null || response.getArk() == null) {
            errors.add(errorValue(conceptId, I18n.tr("java.svc.creationOpenarkNRenvoyeAucunIdentifiant")));
            return;
        }
        updateArkId(conceptId, thesaurusId, response.getArk().getArkId());
    }

    private void updateOrPushOpenArk(String idArk, OpenArkCall call) {
        if (arkApiClient.arkExistsById(idArk, call.naan(), call.serverUrl())) {
            arkApiClient.updateArk(
                    openArkRequest(idArk, call.naan(), call.preferences(), call.url(), call.title(), call.creator()),
                    call.serverUrl(),
                    call.apiKey());
            return;
        }
        String arkIdWithoutNaan = idArk.contains("/") ? idArk.split("/", 2)[1] : idArk;
        arkApiClient.createArk(
                openArkRequest(arkIdWithoutNaan, call.naan(), call.preferences(), call.url(), call.title(), call.creator()),
                call.serverUrl(),
                call.apiKey());
    }

    private static ArkRequest openArkRequest(
            String ark,
            int naan,
            Preferences preferences,
            String url,
            String title,
            String creator
    ) {
        ArkRequest request = new ArkRequest();
        request.setArk(ark);
        request.setNaan(naan);
        request.setType(preferences.getPrefixOpenArk());
        request.setUrlTarget(url);
        request.setTitle(title);
        request.setCreator(creator);
        return request;
    }

    private String decryptApiKey(String encryptedApiKey) {
        if (StringUtils.isBlank(encryptedApiKey)) {
            return "";
        }
        try {
            return StringUtils.defaultString(crypto.decrypt(encryptedApiKey));
        } catch (Exception ex) {
            log.warn("Impossible de déchiffrer la clé API OpenArk : {}", ex.getMessage());
            return "";
        }
    }

    private static String normalizeOpenArkServerUrl(String serverUrl) {
        return Strings.CS.removeEnd(StringUtils.trimToEmpty(serverUrl), "/");
    }

    private static boolean hasHttpScheme(String serverUrl) {
        String value = StringUtils.lowerCase(StringUtils.trimToEmpty(serverUrl));
        return value.startsWith("http://") || value.startsWith("https://");
    }

    private List<NodeIdValue> generateLocalArkResult(
            String thesaurusId,
            List<String> conceptIds,
            Preferences preferences
    ) {
        if (!preferences.isUseArkLocal()) {
            return List.of();
        }
        if (!generateLocalArkIds(thesaurusId, conceptIds)) {
            return List.of(errorValue("", I18n.tr("java.svc.creationArkLocalEchoue")));
        }
        return List.of();
    }

    private boolean generateLocalArkIds(String thesaurusId, List<String> conceptIds) {
        Preferences preferences = preferencesRepository.findByIdThesaurus(thesaurusId).orElse(null);
        if (preferences == null || !preferences.isUseArkLocal()) {
            return false;
        }
        for (String conceptId : conceptIds) {
            Concept concept = requireConcept(conceptId, thesaurusId);
            String idArk = concept.getIdArk();
            if (StringUtils.isBlank(idArk)) {
                idArk = ToolsHelper.getNewId(preferences.getSizeIdArkLocal(), preferences.isUppercaseForArk(), true);
                idArk = preferences.getNaanArkLocal() + "/" + preferences.getPrefixArkLocal() + idArk;
            }
            updateArkId(conceptId, thesaurusId, idArk);
        }
        return true;
    }

    private void updateArkId(String conceptId, String thesaurusId, String arkId) {
        conceptRepository.setIdArk(arkId, Dates.nowUtilDate(), conceptId, thesaurusId);
    }

    private record OpenArkCall(
            int naan,
            String url,
            String title,
            String creator,
            Preferences preferences,
            String serverUrl,
            String apiKey
    ) {
    }

    private Concept requireConcept(String conceptId, String thesaurusId) {
        return conceptRepository.findByIdConceptAndIdThesaurus(conceptId, thesaurusId)
                .orElseThrow(() -> new IllegalStateException(I18n.tr("java.svc.conceptIntrouvable", conceptId)));
    }

    private String resolvePreferredLabel(String conceptId, String thesaurusId, String lang) {
        return conceptLexicalWriteRepository.findPreferredLabel(conceptId, thesaurusId, lang).orElse("");
    }

    private String resolveCreatorName(Concept concept) {
        if (concept.getContributor() == null) {
            return "";
        }
        return userRepository.findById(concept.getContributor())
                .map(User::getUsername)
                .orElse("");
    }

    private static NodeIdValue errorValue(String id, String message) {
        NodeIdValue nodeIdValue = new NodeIdValue();
        nodeIdValue.setId(id);
        nodeIdValue.setValue(message);
        return nodeIdValue;
    }
}
