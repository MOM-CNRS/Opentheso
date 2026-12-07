package fr.cnrs.opentheso.project.service;

import fr.cnrs.opentheso.shared.ui.I18n;
import fr.cnrs.opentheso.user.service.AccountPasswordResetService;
import fr.cnrs.opentheso.project.exception.InvalidProjectDataException;
import fr.cnrs.opentheso.project.exception.ProjectAccessDeniedException;
import fr.cnrs.opentheso.project.model.CreatedProjectMember;
import fr.cnrs.opentheso.project.model.UserSearchResult;
import fr.cnrs.opentheso.project.policy.ProjectAccessPolicy;
import fr.cnrs.opentheso.shared.repository.ProjectAdminQueryRepository;
import fr.cnrs.opentheso.shared.repository.ProjectMembershipRepository;
import fr.cnrs.opentheso.shared.repository.UserCommandRepository;
import fr.cnrs.opentheso.rights.RightsService;
import fr.cnrs.opentheso.user.exception.UserNotFoundException;
import fr.cnrs.opentheso.user.service.UserLookupService;
import fr.cnrs.opentheso.user.service.UserProfileService;
import fr.cnrs.opentheso.user.validation.PasswordPolicy;
import fr.cnrs.opentheso.user.validation.ProfileValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectMemberService {

    private static final int SEARCH_LIMIT = 20;

    private final UserProfileService userProfileService;
    private final UserLookupService userLookupService;
    private final ProjectLookupService projectLookupService;
    private final ProjectAdminQueryRepository projectAdminQueryRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final UserCommandRepository userCommandRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountPasswordResetService accountPasswordResetService;
    private final RightsService rightsService;

    @Transactional(readOnly = true)
    public List<UserSearchResult> searchUsers(int callerId, boolean superAdmin, int projectId, String username) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        String pattern = StringUtils.trimToNull(username);
        if (pattern == null) {
            return List.of();
        }
        return userCommandRepository.searchByUsernameLike(pattern, SEARCH_LIMIT).stream()
                .map(row -> new UserSearchResult(row.userId(), row.username(), row.email()))
                .toList();
    }

    @Transactional
    public CreatedProjectMember createMember(CreateMemberRequest request) {
        AdminContext context = requireProjectAdmin(request.callerId(), request.superAdmin(), request.projectId());
        validateAssignableRole(context, request.roleId());
        String validUsername = ProfileValidator.requireUsername(request.username());
        String validEmail = ProfileValidator.requireEmail(request.email());
        ensureUsernameAvailable(validUsername);
        ensureEmailAvailable(validEmail);

        if (request.limitedOnThesaurus()) {
            requireThesaurusIds(request.projectId(), request.thesaurusIds());
        }

        int userId = createUserAccount(
                validUsername,
                validEmail,
                request.institution(),
                request.alertMail(),
                request.password(),
                request.passwordConfirmation(),
                request.creationMode()
        );
        assignMembership(userId, request.roleId(), request.projectId(), request.limitedOnThesaurus(), request.thesaurusIds());
        log.info("Utilisateur id={} créé et ajouté au projet id={} par l'utilisateur id={}", userId, request.projectId(), request.callerId());
        return new CreatedProjectMember(userId, validUsername, validEmail);
    }

    public record CreateMemberRequest(
            int callerId,
            boolean superAdmin,
            int projectId,
            String username,
            String email,
            String institution,
            boolean alertMail,
            int roleId,
            boolean limitedOnThesaurus,
            List<String> thesaurusIds,
            String password,
            String passwordConfirmation,
            String creationMode
    ) {
    }

    @Transactional
    public void addExistingMember(int callerId, boolean superAdmin, int projectId, int userId, int roleId) {
        addExistingMember(callerId, superAdmin, projectId, userId, roleId, false, null);
    }

    @Transactional
    public void addExistingMember(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            int roleId,
            boolean limitedOnThesaurus,
            List<String> thesaurusIds
    ) {
        AdminContext context = requireProjectAdmin(callerId, superAdmin, projectId);
        validateAssignableRole(context, roleId);
        ensureUserExists(userId);
        if (callerId == userId) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.vousNePouvezPasVousAjouter"));
        }
        if (projectAdminQueryRepository.isProjectAccessible(userId, projectId)) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.cetUtilisateurEstDejaMembreCe"));
        }
        if (limitedOnThesaurus) {
            requireThesaurusIds(projectId, thesaurusIds);
        }
        assignMembership(userId, roleId, projectId, limitedOnThesaurus, thesaurusIds);
        log.info("Utilisateur id={} ajouté au projet id={} par l'utilisateur id={}", userId, projectId, callerId);
    }

    /**
     * Ajoute un utilisateur existant avec un rôle limité à un thésaurus du projet.
     */
    @Transactional
    public void addLimitedExistingMember(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            int roleId,
            String thesaurusId
    ) {
        AdminContext context = requireProjectAdmin(callerId, superAdmin, projectId);
        validateAssignableRole(context, roleId);
        ensureUserExists(userId);
        requireThesaurusIds(projectId, List.of(thesaurusId));
        if (projectMembershipRepository.hasLimitedRoleOnThesaurus(userId, thesaurusId)) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.cetUtilisateurDejaRoleLimiteSur"));
        }
        boolean hasProjectWideRole = projectAdminQueryRepository.findMembersOfProject(
                        projectId, ProjectAccessPolicy.ROLE_ADMIN)
                .stream()
                .anyMatch(row -> row.userId() == userId);
        if (hasProjectWideRole) {
            throw new InvalidProjectDataException(
                    I18n.tr("java.svc.cetUtilisateurDejaAccesToutProjet"));
        }
        projectMembershipRepository.assignLimitedRole(userId, roleId, projectId, thesaurusId);
        rightsService.invalidate(userId);
        log.info("Utilisateur id={} ajouté en rôle limité sur thésaurus {} (projet id={})",
                userId, thesaurusId, projectId);
    }

    @Transactional
    public void updateMemberRole(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            int roleId,
            boolean limitedOnThesaurus,
            List<String> thesaurusIds
    ) {
        AdminContext context = requireProjectAdmin(callerId, superAdmin, projectId);
        validateAssignableRole(context, roleId);
        ensureUserExists(userId);
        if (limitedOnThesaurus) {
            requireThesaurusIds(projectId, thesaurusIds);
            projectMembershipRepository.deleteProjectRole(userId, projectId);
            projectMembershipRepository.replaceLimitedRoles(userId, roleId, projectId, thesaurusIds);
        } else {
            projectMembershipRepository.deleteAllLimitedRoles(userId, projectId);
            projectMembershipRepository.deleteProjectRole(userId, projectId);
            projectMembershipRepository.assignProjectRole(userId, roleId, projectId);
        }
        rightsService.invalidate(userId);
        log.info("Rôle mis à jour pour l'utilisateur id={} sur le projet id={}", userId, projectId);
    }

    @Transactional
    public void updateLimitedMemberRole(UpdateLimitedMemberRoleRequest request) {
        AdminContext context = requireProjectAdmin(request.callerId(), request.superAdmin(), request.projectId());
        validateAssignableRole(context, request.newRoleId());
        ensureUserExists(request.userId());
        if (request.limitedOnThesaurus()) {
            if (!projectMembershipRepository.isThesaurusInProject(request.thesaurusId(), request.projectId())) {
                throw new InvalidProjectDataException(I18n.tr("java.svc.thesaurusNAppartientPasCeProjet"));
            }
            projectMembershipRepository.deleteLimitedRole(
                    request.userId(), request.oldRoleId(), request.projectId(), request.thesaurusId());
            projectMembershipRepository.assignLimitedRole(
                    request.userId(), request.newRoleId(), request.projectId(), request.thesaurusId());
        } else {
            projectMembershipRepository.deleteAllLimitedRoles(request.userId(), request.projectId());
            projectMembershipRepository.assignProjectRole(request.userId(), request.newRoleId(), request.projectId());
        }
        rightsService.invalidate(request.userId());
        log.info("Rôle limité mis à jour pour l'utilisateur id={} sur le thésaurus {}", request.userId(), request.thesaurusId());
    }

    public record UpdateLimitedMemberRoleRequest(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            int oldRoleId,
            int newRoleId,
            String thesaurusId,
            boolean limitedOnThesaurus
    ) {
    }

    @Transactional
    public void removeMember(int callerId, boolean superAdmin, int projectId, int userId) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        ensureUserExists(userId);
        if (callerId == userId) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.vousNePouvezPasVousRetirer"));
        }
        projectMembershipRepository.deleteProjectRole(userId, projectId);
        projectMembershipRepository.deleteAllLimitedRoles(userId, projectId);
        rightsService.invalidate(userId);
        log.info("Utilisateur id={} retiré du projet id={}", userId, projectId);
    }

    @Transactional
    public void removeLimitedRole(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            int roleId,
            String thesaurusId
    ) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        ensureUserExists(userId);
        projectMembershipRepository.deleteLimitedRole(userId, roleId, projectId, thesaurusId);
        rightsService.invalidate(userId);
        log.info("Rôle limité supprimé pour l'utilisateur id={} sur le thésaurus {}", userId, thesaurusId);
    }

    @Transactional(readOnly = true)
    public String getMemberInstitution(int callerId, boolean superAdmin, int projectId, int userId) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        ensureUserExists(userId);
        return userCommandRepository.findInstitution(userId);
    }

    @Transactional
    public void updateMemberProfile(UpdateMemberProfileRequest request) {
        requireProjectAdmin(request.callerId(), request.superAdmin(), request.projectId());
        String validUsername = ProfileValidator.requireUsername(request.username());
        String validEmail = ProfileValidator.requireEmail(request.email());
        var current = userProfileService.getProfile(request.userId());
        if (!current.username().equalsIgnoreCase(validUsername)
                && userCommandRepository.existsByUsernameIgnoreCase(validUsername)) {
            throw new InvalidProjectDataException(I18n.tr("java.ui.cePseudoEstDejaUtilise"));
        }
        if (!current.email().equalsIgnoreCase(validEmail)
                && userCommandRepository.existsByMailIgnoreCase(validEmail)) {
            throw new InvalidProjectDataException(I18n.tr("java.ui.cetEmailEstDejaUtilise"));
        }
        userCommandRepository.updateUserProfile(
                request.userId(), validUsername, validEmail, request.alertMail(), request.institution(), request.active());
        log.info("Profil mis à jour pour l'utilisateur id={} par l'administrateur id={}", request.userId(), request.callerId());
    }

    public record UpdateMemberProfileRequest(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            String username,
            String email,
            boolean alertMail,
            String institution,
            boolean active
    ) {
    }

    @Transactional
    public void setMemberPassword(
            int callerId,
            boolean superAdmin,
            int projectId,
            int userId,
            String password,
            String confirmation
    ) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        ensureUserExists(userId);
        PasswordPolicy.validate(password, confirmation);
        userCommandRepository.updatePassword(userId, passwordEncoder.encode(password));
        log.info("Mot de passe mis à jour pour l'utilisateur id={} par l'administrateur id={}", userId, callerId);
    }

    @Transactional
    public void moveThesaurus(
            int callerId,
            boolean superAdmin,
            int projectId,
            String thesaurusId,
            int targetProjectId
    ) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        projectLookupService.requireEntity(targetProjectId);
        if (!projectMembershipRepository.isThesaurusInProject(thesaurusId, projectId)) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.thesaurusNAppartientPasCeProjet"));
        }
        if (!superAdmin) {
            projectLookupService.requireAccessibleProject(callerId, false, targetProjectId);
            Optional<Integer> targetRole = projectAdminQueryRepository.findCallerRoleOnProject(callerId, targetProjectId);
            if (!ProjectAccessPolicy.isProjectAdmin(false, targetRole.orElse(null))) {
                throw new ProjectAccessDeniedException();
            }
        }
        projectMembershipRepository.moveThesaurus(thesaurusId, targetProjectId);
        log.info("Thésaurus {} déplacé du projet id={} vers id={}", thesaurusId, projectId, targetProjectId);
    }

    @Transactional
    public void removeThesaurusFromProject(
            int callerId,
            boolean superAdmin,
            int projectId,
            String thesaurusId
    ) {
        requireProjectAdmin(callerId, superAdmin, projectId);
        if (!projectMembershipRepository.isThesaurusInProject(thesaurusId, projectId)) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.thesaurusNAppartientPasCeProjet"));
        }
        projectMembershipRepository.removeThesaurusFromProject(thesaurusId, projectId);
        log.info("Thésaurus {} retiré du projet id={}", thesaurusId, projectId);
    }

    private int createUserAccount(
            String username,
            String email,
            String institution,
            boolean alertMail,
            String password,
            String passwordConfirmation,
            String creationMode
    ) {
        try {
            return insertUserAccount(username, email, institution, alertMail, password, passwordConfirmation, creationMode);
        } catch (DataIntegrityViolationException e) {
            throw duplicateAccount(e);
        }
    }

    private int insertUserAccount(
            String username,
            String email,
            String institution,
            boolean alertMail,
            String password,
            String passwordConfirmation,
            String creationMode
    ) {
        if ("EMAIL".equalsIgnoreCase(creationMode)) {
            int userId = userCommandRepository.createUser(new UserCommandRepository.CreateUserRequest(
                    username, email, "", alertMail, institution, false, true, false
            ));
            try {
                accountPasswordResetService.requestPasswordReset(email, true);
            } catch (Exception e) {
                log.warn("Utilisateur id={} créé mais l'envoi du mail a échoué", userId, e);
            }
            return userId;
        }
        PasswordPolicy.validate(password, passwordConfirmation);
        return userCommandRepository.createUser(new UserCommandRepository.CreateUserRequest(
                username,
                email,
                passwordEncoder.encode(password),
                alertMail,
                institution,
                true,
                false,
                true
        ));
    }

    private static InvalidProjectDataException duplicateAccount(RuntimeException exception) {
        String text = exceptionText(exception);
        if (text.contains("username")) {
            return new InvalidProjectDataException(I18n.tr("java.ui.cePseudoEstDejaUtilise"));
        }
        if (text.contains("mail")) {
            return new InvalidProjectDataException(I18n.tr("java.ui.cetEmailEstDejaUtilise"));
        }
        return new InvalidProjectDataException(I18n.tr("java.svc.ceCompteExisteDeja"));
    }

    private static String exceptionText(Throwable exception) {
        StringBuilder text = new StringBuilder();
        Throwable current = exception;
        while (current != null && text.length() < 4000) {
            if (current.getMessage() != null) {
                text.append(current.getMessage()).append(' ');
            }
            current = current.getCause();
        }
        return text.toString().toLowerCase(java.util.Locale.ROOT);
    }

    private void assignMembership(
            int userId,
            int roleId,
            int projectId,
            boolean limitedOnThesaurus,
            List<String> thesaurusIds
    ) {
        if (limitedOnThesaurus) {
            projectMembershipRepository.replaceLimitedRoles(userId, roleId, projectId, thesaurusIds);
        } else {
            projectMembershipRepository.assignProjectRole(userId, roleId, projectId);
        }
        rightsService.invalidate(userId);
    }

    private AdminContext requireProjectAdmin(int callerId, boolean superAdmin, int projectId) {
        projectLookupService.requireAccessibleProject(callerId, superAdmin, projectId);
        if (superAdmin) {
            return new AdminContext(ProjectAccessPolicy.ROLE_SUPER_ADMIN, ProjectAccessPolicy.ROLE_SUPER_ADMIN);
        }
        int callerRoleId = projectAdminQueryRepository.findCallerRoleOnProject(callerId, projectId)
                .orElseThrow(ProjectAccessDeniedException::new);
        if (!ProjectAccessPolicy.isProjectAdmin(false, callerRoleId)) {
            throw new ProjectAccessDeniedException();
        }
        return new AdminContext(
                callerRoleId,
                ProjectAccessPolicy.minAssignableRoleId(false, callerRoleId)
        );
    }

    private static void validateAssignableRole(AdminContext context, int roleId) {
        if (roleId < context.minAssignableRoleId()) {
            throw new ProjectAccessDeniedException();
        }
        if (roleId == ProjectAccessPolicy.ROLE_SUPER_ADMIN && context.callerRoleId() != ProjectAccessPolicy.ROLE_SUPER_ADMIN) {
            throw new ProjectAccessDeniedException();
        }
    }

    private void ensureUserExists(int userId) {
        try {
            userLookupService.requireEntity(userId);
        } catch (UserNotFoundException e) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.utilisateurIntrouvable"));
        }
    }

    private void ensureUsernameAvailable(String username) {
        if (userCommandRepository.existsByUsernameIgnoreCase(username)) {
            throw new InvalidProjectDataException(I18n.tr("java.ui.cePseudoEstDejaUtilise"));
        }
    }

    private void ensureEmailAvailable(String email) {
        if (userCommandRepository.existsByMailIgnoreCase(email)) {
            throw new InvalidProjectDataException(I18n.tr("java.ui.cetEmailEstDejaUtilise"));
        }
    }

    private void requireThesaurusIds(int projectId, List<String> thesaurusIds) {
        if (CollectionUtils.isEmpty(thesaurusIds)) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.auMoinsThesaurusEstRequisPour"));
        }
        var missing = projectAdminQueryRepository.findThesauriNotInProject(thesaurusIds, projectId);
        if (!missing.isEmpty()) {
            throw new InvalidProjectDataException(I18n.tr("java.svc.thesaurusSuivantsNAppartiennentPasCe", missing));
        }
    }

    private record AdminContext(int callerRoleId, int minAssignableRoleId) {
    }
}
