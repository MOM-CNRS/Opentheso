package fr.cnrs.opentheso.admin.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public record InstanceAdminAccount(
        int userId,
        String username,
        String email,
        String organization,
        LocalDateTime lastLogin,
        String appRoleKey,
        String appRoleLabel,
        boolean active,
        int projectCount,
        String projectsSummary
) implements Serializable {

    public static final String ROLE_SUPER_ADMIN = "super_admin";
    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_MANAGER = "manager";
    public static final String ROLE_CONTRIBUTOR = "contributor";
    public static final String ROLE_NONE = "none";

    /**
     * Rôle affiché pour un compte : super admin, sinon son rôle le plus élevé
     * (plus petit id_role de la table roles) sur l'ensemble de ses projets.
     */
    public static String appRoleKeyOf(boolean superAdmin, Integer bestRoleId) {
        if (superAdmin) {
            return ROLE_SUPER_ADMIN;
        }
        if (bestRoleId == null) {
            return ROLE_NONE;
        }
        return switch (bestRoleId) {
            case 1, 2 -> ROLE_ADMIN;
            case 3 -> ROLE_MANAGER;
            case 4 -> ROLE_CONTRIBUTOR;
            default -> ROLE_NONE;
        };
    }

    /** Rang pour le tri : du rôle le plus élevé au plus bas. */
    public static int appRoleRank(String roleKey) {
        if (roleKey == null) {
            return 9;
        }
        return switch (roleKey) {
            case ROLE_SUPER_ADMIN -> 0;
            case ROLE_ADMIN -> 1;
            case ROLE_MANAGER -> 2;
            case ROLE_CONTRIBUTOR -> 3;
            default -> 4;
        };
    }

    public int getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getOrganization() {
        return organization;
    }

    public LocalDateTime getLastLogin() {
        return lastLogin;
    }

    public String getAppRoleKey() {
        return appRoleKey;
    }

    public String getAppRoleLabel() {
        return appRoleLabel;
    }

    public boolean isActive() {
        return active;
    }

    public int getProjectCount() {
        return projectCount;
    }

    public String getProjectsSummary() {
        return projectsSummary;
    }
}
