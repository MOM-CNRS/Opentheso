package fr.cnrs.opentheso.stats.policy;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.rights.Permission;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.rights.ThesaurusReadAccess;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Droits sur les statistiques détaillées d'un thésaurus (page Statistiques du thésaurus).
 * <ul>
 *   <li>Qualité (complétude, traductions, définitions) : gestionnaire ou administrateur de ce thésaurus.</li>
 *   <li>Audience (vues, termes recherchés par les visiteurs) : administrateur de ce thésaurus.</li>
 * </ul>
 * Le super-administrateur a les deux. La lecture du thésaurus (privé) est aussi exigée.
 */
@Component
@RequiredArgsConstructor
public class ThesaurusStatsAccessPolicy {

    private final RightsService rightsService;
    private final ThesaurusReadAccess thesaurusReadAccess;

    public boolean canViewQuality(Integer userId, String thesaurusId) {
        return allowed(userId, thesaurusId, Permission.MANAGE_THESAURUS_STRUCTURE);
    }

    public boolean canViewUsage(Integer userId, String thesaurusId) {
        return allowed(userId, thesaurusId, Permission.MANAGE_THESAURUS);
    }

    public void requireQuality(Integer userId, String thesaurusId) {
        if (!canViewQuality(userId, thesaurusId)) {
            throw forbidden();
        }
    }

    public void requireUsage(Integer userId, String thesaurusId) {
        if (!canViewUsage(userId, thesaurusId)) {
            throw forbidden();
        }
    }

    private boolean allowed(Integer userId, String thesaurusId, Permission permission) {
        if (userId == null || userId <= 0 || StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        String id = thesaurusId.trim();
        return rightsService.canOnThesaurus(userId, permission, id) && thesaurusReadAccess.canRead(id);
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, I18n.tr("java.svc.statistiquesNonAccessiblesPourCeThesaurus"));
    }
}
