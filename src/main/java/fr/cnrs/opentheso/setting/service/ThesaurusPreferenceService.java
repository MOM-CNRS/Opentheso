package fr.cnrs.opentheso.setting.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.config.CacheConfig;
import fr.cnrs.opentheso.utils.SimpleCrypto;
import fr.cnrs.opentheso.setting.exception.InvalidSettingDataException;
import fr.cnrs.opentheso.setting.mapper.SettingMapper;
import fr.cnrs.opentheso.setting.model.IdentifierServerType;
import fr.cnrs.opentheso.setting.model.ThesaurusLanguage;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.shared.persistence.PreferencesEntity;
import fr.cnrs.opentheso.shared.repository.PreferencesJpaRepository;
import fr.cnrs.opentheso.shared.repository.ThesaurusSettingsQueryRepository;
import fr.cnrs.opentheso.shared.uri.BaseUrls;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
public class ThesaurusPreferenceService {

    private final PreferencesJpaRepository preferencesJpaRepository;
    private final ThesaurusSettingsQueryRepository thesaurusSettingsQueryRepository;
    private final SimpleCrypto crypto;

    public ThesaurusPreferenceService(
            PreferencesJpaRepository preferencesJpaRepository,
            ThesaurusSettingsQueryRepository thesaurusSettingsQueryRepository,
            @Value("${crypto.openark.key}") String secretKey
    ) {
        if (secretKey.length() != 32) {
            throw new IllegalStateException("La clé AES doit faire 32 caractères");
        }
        this.preferencesJpaRepository = preferencesJpaRepository;
        this.thesaurusSettingsQueryRepository = thesaurusSettingsQueryRepository;
        this.crypto = new SimpleCrypto(secretKey);
    }

    public boolean isPreferredNameExist(String idThesaurus, String preferredName) {
        return preferencesJpaRepository.existsInAnotherThesaurus(idThesaurus, preferredName);
    }

    @Transactional(readOnly = true)
    public ThesaurusPreferences loadPreferences(String thesaurusId, String workLang) {
        return toPreferences(thesaurusId, workLang);
    }

    /**
     * Same as {@link #loadPreferences(String, String)} but returns null instead of throwing
     * when the thesaurus has no preferences row configured yet (consultation read paths).
     * Cached because consultation pages (concept detail, thesaurus home, tree loading) call
     * this on every request while preferences change rarely; evicted by the save* methods
     * and after thesaurus language list changes.
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, key = "#thesaurusId + '|' + #workLang")
    public ThesaurusPreferences loadPreferencesOrNull(String thesaurusId, String workLang) {
        try {
            return toPreferences(thesaurusId, workLang);
        } catch (InvalidSettingDataException noPreferencesConfigured) {
            return null;
        }
    }

    /**
     * Langues du thésaurus ({@code thesaurus_label}) — non mis en cache, pour le sélecteur
     * de recherche qui doit refléter immédiatement un ajout / une suppression.
     */
    @Transactional(readOnly = true)
    public List<ThesaurusLanguage> loadUsedLanguages(String thesaurusId, String workLang) {
        return usedLanguages(thesaurusId, workLang);
    }

    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public void evictPreferencesCache() {
        // Intentional no-op: annotation drives cache eviction after language list changes.
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public ThesaurusPreferences savePreferences(String thesaurusId, ThesaurusPreferences preferences, String workLang) {
        return persistPreferences(thesaurusId, preferences, null, null, null, workLang);
    }

    /**
     * Persiste uniquement le tri de l'arbre (α / notation), sans toucher aux autres préférences.
     */
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public ThesaurusPreferences updateSortByNotation(String thesaurusId, boolean sortByNotation, String workLang) {
        PreferencesEntity entity = requirePreferences(thesaurusId);
        entity.setSortByNotation(sortByNotation);
        preferencesJpaRepository.save(entity);
        log.info("Tri par notation={} enregistré pour le thésaurus {}", sortByNotation, thesaurusId);
        return toPreferences(thesaurusId, workLang);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public ThesaurusPreferences savePreferences(
            String thesaurusId,
            ThesaurusPreferences preferences,
            String newPassHandle,
            String newDeeplApiKey,
            String newApiKeyOpenArk,
            String workLang
    ) {
        return persistPreferences(
                thesaurusId, preferences, newPassHandle, newDeeplApiKey, newApiKeyOpenArk, workLang);
    }

    private ThesaurusPreferences persistPreferences(
            String thesaurusId,
            ThesaurusPreferences preferences,
            String newPassHandle,
            String newDeeplApiKey,
            String newApiKeyOpenArk,
            String workLang
    ) {
        PreferencesEntity entity = requirePreferences(thesaurusId);
        String existingPassHandle = entity.getPassHandle();
        String existingDeeplApiKey = entity.getDeeplApiKey();
        String existingApiKeyOpenArk = entity.getApiKeyOpenArk();

        applyCheckedPreferences(entity, preferences);

        // Comme le legacy : ne pas écraser les secrets si aucun nouveau n'est saisi.
        entity.setPassHandle(StringUtils.isNotBlank(newPassHandle) ? newPassHandle : existingPassHandle);
        entity.setDeeplApiKey(StringUtils.isNotBlank(newDeeplApiKey) ? newDeeplApiKey : existingDeeplApiKey);
        if (StringUtils.isNotBlank(newApiKeyOpenArk)) {
            entity.setApiKeyOpenArk(crypto.encrypt(newApiKeyOpenArk));
        } else {
            entity.setApiKeyOpenArk(existingApiKeyOpenArk);
        }
        preferencesJpaRepository.save(entity);
        log.info("Préférences enregistrées pour le thésaurus {}", thesaurusId);
        return toPreferences(thesaurusId, workLang);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public ThesaurusPreferences updateIdentifierServer(
            String thesaurusId,
            IdentifierServerType serverType,
            String workLang
    ) {
        PreferencesEntity entity = requirePreferences(thesaurusId);
        SettingMapper.applyIdentifierServerType(entity, serverType);
        preferencesJpaRepository.save(entity);
        log.info("Serveur d'identifiants mis à jour pour le thésaurus {}", thesaurusId);
        return toPreferences(thesaurusId, workLang);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.THESAURUS_PREFERENCES_CACHE, allEntries = true)
    public ThesaurusPreferences saveIdentifierSettings(
            String thesaurusId,
            ThesaurusPreferences preferences,
            String newApiKeyOpenArk,
            String workLang
    ) {
        PreferencesEntity entity = requirePreferences(thesaurusId);
        applyCheckedPreferences(entity, preferences);
        if (StringUtils.isNotBlank(newApiKeyOpenArk)) {
            entity.setApiKeyOpenArk(crypto.encrypt(newApiKeyOpenArk));
        }
        preferencesJpaRepository.save(entity);
        log.info("Paramètres d'identifiants enregistrés pour le thésaurus {}", thesaurusId);
        return toPreferences(thesaurusId, workLang);
    }

    private ThesaurusPreferences toPreferences(String thesaurusId, String workLang) {
        PreferencesEntity entity = requirePreferences(thesaurusId);
        return SettingMapper.toPreferences(entity, usedLanguages(thesaurusId, workLang));
    }

    private List<ThesaurusLanguage> usedLanguages(String thesaurusId, String workLang) {
        return thesaurusSettingsQueryRepository.findUsedLanguages(thesaurusId, workLang).stream()
                .map(SettingMapper::toLanguage)
                .toList();
    }

    private PreferencesEntity requirePreferences(String thesaurusId) {
        return preferencesJpaRepository.findByIdThesaurus(thesaurusId)
                .orElseThrow(() -> new InvalidSettingDataException(
                        I18n.tr("java.svc.aucunParametreNEstTrouvePour", thesaurusId)
                ));
    }

    /**
     * Les deux adresses de base servent à construire tous les liens : une nouvelle valeur doit être
     * une adresse http(s) complète. Une valeur déjà enregistrée et inchangée ne bloque pas
     * l'enregistrement des autres paramètres. La mise en forme (« / » final) est faite par l'entité.
     */
    private void applyCheckedPreferences(PreferencesEntity entity, ThesaurusPreferences preferences) {
        requireValidUrl(BaseUrls.siteUrl(preferences.cheminSite()), entity.getCheminSite(), "set.ui.urlSiteLocal");
        requireValidUrl(BaseUrls.withoutTrailingSlash(preferences.originalUri()), entity.getOriginalUri(), "set.ui.uriExportation");
        SettingMapper.applyPreferences(entity, preferences);
    }

    private static void requireValidUrl(String value, String current, String labelKey) {
        if (StringUtils.isNotEmpty(value) && !value.equals(current) && !BaseUrls.isValid(value)) {
            throw new InvalidSettingDataException(I18n.tr("java.svc.adresseBaseInvalide", I18n.tr(labelKey)));
        }
    }
}
