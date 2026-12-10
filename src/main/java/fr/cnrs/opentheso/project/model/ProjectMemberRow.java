package fr.cnrs.opentheso.project.model;

import fr.cnrs.opentheso.project.policy.ProjectAccessPolicy;

import java.io.Serializable;
import java.util.List;

/**
 * Une ligne de la matrice des droits d'un projet : un membre, son rôle sur tout
 * le projet (ou rien s'il est limité), puis une cellule par thésaurus du projet.
 * Un membre a soit un rôle sur tout le projet, soit des rôles limités à certains
 * thésaurus, jamais les deux.
 */
public record ProjectMemberRow(
        int userId,
        String username,
        boolean active,
        Cell projectCell,
        List<Cell> thesaurusCells,
        boolean limited,
        List<String> limitedThesaurusIds,
        boolean mixedLimitedRoles
) implements Serializable {

    /** Cellule de la matrice ; {@code roleId} nul = aucun droit. */
    public record Cell(Integer roleId, String roleName, boolean inherited) implements Serializable {

        public static final Cell EMPTY = new Cell(null, null, false);

        public boolean isEmpty() {
            return roleId == null;
        }

        /** Suffixe de la clé de traduction {@code admin.users.role.*}, ou nul. */
        public String getRoleKey() {
            if (roleId == null) {
                return null;
            }
            return switch (roleId) {
                case ProjectAccessPolicy.ROLE_ADMIN -> "admin";
                case ProjectAccessPolicy.ROLE_MANAGER -> "manager";
                case ProjectAccessPolicy.ROLE_CONTRIBUTOR -> "contributor";
                default -> null;
            };
        }

        public String getRoleClass() {
            if (roleId == null) {
                return "";
            }
            return switch (roleId) {
                case ProjectAccessPolicy.ROLE_ADMIN -> "is-admin";
                case ProjectAccessPolicy.ROLE_MANAGER -> "is-manager";
                case ProjectAccessPolicy.ROLE_CONTRIBUTOR -> "is-contributor";
                default -> "is-other";
            };
        }
    }

    /** Rôle unique pour l'édition : rôle projet, ou premier rôle limité. */
    public Integer editRoleId() {
        if (!limited) {
            return projectCell.roleId();
        }
        return thesaurusCells.stream()
                .filter(cell -> !cell.isEmpty())
                .map(Cell::roleId)
                .findFirst()
                .orElse(null);
    }
}
