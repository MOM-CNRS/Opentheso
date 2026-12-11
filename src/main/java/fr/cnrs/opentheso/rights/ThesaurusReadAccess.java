package fr.cnrs.opentheso.rights;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.repositories.ThesaurusRepository;
import fr.cnrs.opentheso.shared.session.AuthenticatedUserSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lecture d'un thésaurus par les routes internes de l'interface ({@code /api/...}) : public pour tous,
 * privé pour un membre de son projet ou un super-administrateur. Même règle que la fiche concept et le graphe.
 * Ces routes échappent aux filtres de l'API publique : sans ce contrôle, un thésaurus privé était lisible sans connexion.
 */
@Component
@RequiredArgsConstructor
public class ThesaurusReadAccess {

    private final ThesaurusRepository thesaurusRepository;
    private final RightsService rightsService;
    private final AuthenticatedUserSource authenticatedUserSource;

    public boolean canRead(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        String id = thesaurusId.trim();
        Boolean isPrivate = thesaurusRepository.isPrivateThesaurus(id);
        if (isPrivate == null) {
            return false;
        }
        if (!isPrivate) {
            return true;
        }
        Integer userId = authenticatedUserSource.getUserId().orElse(null);
        if (userId == null) {
            return false;
        }
        return rightsService.can(userId, Permission.SUPER_ADMIN)
                || rightsService.roleOnThesaurus(userId, id).isPresent();
    }

    /** Peut modifier les paramètres du thésaurus : même règle que la page Paramètres. */
    public boolean canManage(String thesaurusId) {
        if (StringUtils.isBlank(thesaurusId)) {
            return false;
        }
        Integer userId = authenticatedUserSource.getUserId().orElse(null);
        return userId != null
                && rightsService.canOnThesaurus(userId, Permission.MANAGE_THESAURUS, thesaurusId.trim());
    }

    /** Sans identifiant, rien n'est vérifié : la route renvoie alors son résultat vide habituel. */
    public void require(String thesaurusId) {
        if (StringUtils.isNotBlank(thesaurusId) && !canRead(thesaurusId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, I18n.tr("java.svc.vousNAvezPasAccesCe"));
        }
    }
}
