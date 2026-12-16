package fr.cnrs.opentheso.admin.service;

import fr.cnrs.opentheso.admin.model.InstanceAlignmentSource;
import fr.cnrs.opentheso.admin.persistence.InstanceAlignmentSourceQueryRepository;
import fr.cnrs.opentheso.admin.policy.SuperAdminAccessPolicy;
import fr.cnrs.opentheso.concept.alignment.service.ConceptAlignmentAdminService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Gestion des sources d'alignement à l'échelle de l'instance, réservée au super-administrateur.
 * <p>Une source globale est proposée à tous les thésaurus ; une source locale n'est visible
 * que de son thésaurus propriétaire ({@code id_thesaurus_owner}).</p>
 */
@Service
@RequiredArgsConstructor
public class InstanceAlignmentSourceService {

    public enum Result { OK, NOT_FOUND, OWNER_REQUIRED }

    private final InstanceAlignmentSourceQueryRepository repository;
    private final ConceptAlignmentAdminService conceptAlignmentAdminService;

    /**
     * Crée une source globale. Le type « Opentheso » (ou vide) désigne un autre serveur Opentheso :
     * le serveur est vérifié et l'adresse de recherche construite avec l'identifiant du thésaurus distant.
     *
     * @return {@code null} si la source est créée, sinon le message d'erreur à afficher
     */
    @Transactional
    public String createGlobal(boolean superAdmin, Integer userId, String name, String type,
                               String url, String remoteThesaurusId, String description) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        String requete = StringUtils.trimToEmpty(url);
        String sourceType = StringUtils.defaultIfBlank(StringUtils.trimToNull(type), "Opentheso");
        if (isOpenthesoType(type)) {
            String error = conceptAlignmentAdminService.validateOpenthesoSource(name, url, remoteThesaurusId);
            if (error != null) {
                return error;
            }
            requete = ConceptAlignmentAdminService.openthesoSearchUrl(url, remoteThesaurusId);
        }
        return conceptAlignmentAdminService.addGlobalSource(
                userId == null ? 0 : userId, name, requete, StringUtils.trimToEmpty(description), sourceType);
    }

    public static boolean isOpenthesoType(String type) {
        return StringUtils.isBlank(type) || "opentheso".equalsIgnoreCase(type.trim());
    }

    @Transactional(readOnly = true)
    public List<InstanceAlignmentSource> listAll(boolean superAdmin) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        return repository.findAll(repository.findThesaurusTitles());
    }

    @Transactional(readOnly = true)
    public Map<String, String> thesaurusTitles(boolean superAdmin) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        return repository.findThesaurusTitles();
    }

    @Transactional(readOnly = true)
    public List<String> thesauriUsing(boolean superAdmin, int sourceId) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        return repository.findThesauriUsing(sourceId);
    }

    /** Rend la source disponible pour tous les thésaurus ; le propriétaire d'origine est conservé. */
    @Transactional
    public Result makeGlobal(boolean superAdmin, int sourceId) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        return repository.makeGlobal(sourceId) > 0 ? Result.OK : Result.NOT_FOUND;
    }

    /** Réserve la source au thésaurus {@code ownerId}, qui l'a activée ; les autres thésaurus ne l'utilisent plus. */
    @Transactional
    public Result makeLocal(boolean superAdmin, int sourceId, String ownerId) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        String owner = StringUtils.trimToNull(ownerId);
        if (owner == null || !repository.findThesaurusTitles().containsKey(owner)) {
            return Result.OWNER_REQUIRED;
        }
        if (!repository.exists(sourceId)) {
            return Result.NOT_FOUND;
        }
        repository.makeLocal(sourceId, owner);
        return Result.OK;
    }

    /** Suppression définitive de la source et de toutes ses affectations. */
    @Transactional
    public Result delete(boolean superAdmin, int sourceId) {
        SuperAdminAccessPolicy.requireResolvedSuperAdmin(superAdmin);
        return repository.delete(sourceId) > 0 ? Result.OK : Result.NOT_FOUND;
    }
}
