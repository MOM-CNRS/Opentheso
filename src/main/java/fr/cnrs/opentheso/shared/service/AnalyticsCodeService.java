package fr.cnrs.opentheso.shared.service;

import fr.cnrs.opentheso.shared.repository.PlatformHomeQueryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * Code de suivi des visites (Matomo, Google Analytics…) saisi par le super-administrateur dans
 * Paramètres de l'instance › Préférences, et ajouté tel quel en bas de chaque page (colonne {@code info.googleanalytics}).
 * <p>
 * Le code est lu une fois puis gardé en mémoire : chaque page l'affiche sans interroger la base.
 * L'enregistrement remplace la valeur gardée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsCodeService {

    /** Au-delà, le texte n'est pas un code de suivi : refusé à l'enregistrement. */
    public static final int MAX_LENGTH = 20_000;

    private final PlatformHomeQueryRepository repository;

    private volatile String cached;

    /** Code à ajouter aux pages ; vide s'il n'y en a pas ou si la base est indisponible. */
    public String current() {
        String value = cached;
        if (value != null) {
            return value;
        }
        try {
            value = StringUtils.trimToEmpty(repository.findGoogleAnalyticsCode().orElse(""));
        } catch (DataAccessException | jakarta.persistence.PersistenceException e) {
            log.warn("Code de suivi des visites illisible : {}", e.getMessage());
            return "";
        }
        cached = value;
        return value;
    }

    /** Enregistre le code (vide : plus aucun suivi). */
    public void save(String code) {
        String value = StringUtils.trimToEmpty(code);
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Code de suivi trop long : " + value.length() + " caractères");
        }
        repository.saveGoogleAnalyticsCode(value);
        cached = value;
    }
}
