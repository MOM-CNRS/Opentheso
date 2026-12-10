package fr.cnrs.opentheso.shared.repository;

import fr.cnrs.opentheso.admin.model.InstanceAdminAccount;
import fr.cnrs.opentheso.shared.repository.projection.AdminThesaurusRow;
import fr.cnrs.opentheso.shared.repository.projection.AdminUserRow;
import fr.cnrs.opentheso.shared.time.Dates;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class AdminQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @SuppressWarnings("unchecked")
    public List<AdminUserRow> findAllUsers() {
        String sql = """
                SELECT id_user, username, id_group, label_group, id_role, role_name
                FROM (
                    SELECT u.id_user, u.username, g.id_group, g.label_group, r.id AS id_role, r.name AS role_name
                    FROM user_role_group urg
                    JOIN users u ON urg.id_user = u.id_user
                    JOIN user_group_label g ON urg.id_group = g.id_group
                    JOIN roles r ON urg.id_role = r.id
                    UNION ALL
                    SELECT u.id_user, u.username, -1, '', 0, ''
                    FROM users u
                    WHERE COALESCE(u.issuperadmin, false) = false
                      AND NOT EXISTS (SELECT 1 FROM user_role_group urg WHERE urg.id_user = u.id_user)
                    UNION ALL
                    SELECT u.id_user, u.username, -1, '', 1, 'superAdmin'
                    FROM users u
                    WHERE COALESCE(u.issuperadmin, false) = true
                ) all_users
                ORDER BY LOWER(username)
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(this::toAdminUserRow).toList();
    }

    @SuppressWarnings("unchecked")
    public List<AdminUserRow> searchUsersByMailAndUsername(String mail, String username) {
        String sql = """
                SELECT id_user, username, id_group, label_group, id_role, role_name
                FROM (
                    SELECT u.id_user, u.username, g.id_group, g.label_group, r.id AS id_role, r.name AS role_name
                    FROM user_role_group urg
                    JOIN users u ON urg.id_user = u.id_user
                    JOIN user_group_label g ON urg.id_group = g.id_group
                    JOIN roles r ON urg.id_role = r.id
                    WHERE LOWER(u.mail) LIKE LOWER(CONCAT('%', :mail, '%'))
                      AND LOWER(u.username) LIKE LOWER(CONCAT('%', :username, '%'))
                    UNION ALL
                    SELECT u.id_user, u.username, -1, '', 0, ''
                    FROM users u
                    WHERE COALESCE(u.issuperadmin, false) = false
                      AND NOT EXISTS (SELECT 1 FROM user_role_group urg WHERE urg.id_user = u.id_user)
                      AND LOWER(u.mail) LIKE LOWER(CONCAT('%', :mail, '%'))
                      AND LOWER(u.username) LIKE LOWER(CONCAT('%', :username, '%'))
                    UNION ALL
                    SELECT u.id_user, u.username, -1, '', 1, 'superAdmin'
                    FROM users u
                    WHERE COALESCE(u.issuperadmin, false) = true
                      AND LOWER(u.mail) LIKE LOWER(CONCAT('%', :mail, '%'))
                      AND LOWER(u.username) LIKE LOWER(CONCAT('%', :username, '%'))
                ) all_users
                ORDER BY LOWER(username)
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("mail", mail)
                .setParameter(NativeQueryParams.USERNAME, username)
                .getResultList();
        return rows.stream().map(this::toAdminUserRow).toList();
    }

    /**
     * Comptes uniques de l'instance (écran Administration de l'instance / Utilisateurs).
     */
    @SuppressWarnings("unchecked")
    public List<InstanceAdminAccount> findInstanceAccounts() {
        // Rôles réels de chaque compte : rôle sur tout le projet (user_role_group)
        // et rôles limités à des thésaurus (user_role_only_on).
        String sql = """
                WITH user_project_roles AS (
                    SELECT id_user, id_group, id_role FROM user_role_group
                    UNION ALL
                    SELECT id_user, id_group, id_role FROM user_role_only_on
                )
                SELECT
                    u.id_user,
                    u.username,
                    COALESCE(u.mail, '') AS mail,
                    COALESCE(u.institution, '') AS organization,
                    u.last_login,
                    COALESCE(u.issuperadmin, false) AS is_super_admin,
                    COALESCE(u.active, true) AS active,
                    (SELECT COUNT(DISTINCT r.id_group)::int
                     FROM user_project_roles r
                     WHERE r.id_user = u.id_user) AS project_count,
                    (SELECT string_agg(ugl.label_group, ', ' ORDER BY LOWER(ugl.label_group))
                     FROM user_group_label ugl
                     WHERE ugl.id_group IN (SELECT r.id_group FROM user_project_roles r
                                            WHERE r.id_user = u.id_user)) AS projects_summary,
                    (SELECT MIN(r.id_role)
                     FROM user_project_roles r
                     WHERE r.id_user = u.id_user) AS best_role_id
                FROM users u
                ORDER BY LOWER(u.username)
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(this::toInstanceAdminAccount).toList();
    }

    @SuppressWarnings("unchecked")
    public List<AdminThesaurusRow> findAllThesauri(String lang) {
        String sql = """
                SELECT
                    t.id_thesaurus,
                    COALESCE(tl_sub.title, t.id_thesaurus) AS thesaurus_title,
                    COALESCE(grp.id_group, -1) AS id_group,
                    COALESCE(grp.label_group, '') AS label_group,
                    COALESCE(t."private", false) AS is_private,
                    t.created
                FROM thesaurus t
                LEFT JOIN LATERAL (
                    SELECT ugt.id_group, ugl.label_group
                    FROM user_group_thesaurus ugt
                    LEFT JOIN user_group_label ugl ON ugl.id_group = ugt.id_group
                    WHERE LOWER(BTRIM(ugt.id_thesaurus)) = LOWER(BTRIM(t.id_thesaurus))
                      AND ugt.id_group > 0
                    ORDER BY ugt.id_group
                    LIMIT 1
                ) grp ON true
                LEFT JOIN LATERAL (
                    SELECT tl.title
                    FROM thesaurus_label tl
                    LEFT JOIN preferences p ON p.id_thesaurus = tl.id_thesaurus
                    WHERE tl.id_thesaurus = t.id_thesaurus
                      AND tl.lang = COALESCE(p.source_lang, :lang)
                    LIMIT 1
                ) tl_sub ON true
                ORDER BY t.created DESC NULLS LAST, LOWER(t.id_thesaurus)
                """;
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("lang", lang)
                .getResultList();
        return rows.stream().map(this::toAdminThesaurusRow).toList();
    }

    private AdminUserRow toAdminUserRow(Object[] row) {
        return new AdminUserRow(
                ((Number) row[0]).intValue(),
                (String) row[1],
                ((Number) row[2]).intValue(),
                row[3] != null ? (String) row[3] : "",
                ((Number) row[4]).intValue(),
                row[5] != null ? (String) row[5] : ""
        );
    }

    private InstanceAdminAccount toInstanceAdminAccount(Object[] row) {
        boolean superAdmin = row[5] instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(row[5]));
        boolean active = row[6] instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(row[6]));
        int projectCount = row[7] instanceof Number number ? number.intValue() : 0;
        Integer bestRoleId = row.length > 9 && row[9] instanceof Number number ? number.intValue() : null;
        String roleKey = InstanceAdminAccount.appRoleKeyOf(superAdmin, bestRoleId);
        return new InstanceAdminAccount(
                ((Number) row[0]).intValue(),
                StringUtils.defaultString((String) row[1]),
                StringUtils.defaultString((String) row[2]),
                StringUtils.defaultString((String) row[3]),
                toLocalDateTime(row[4]),
                roleKey,
                roleKey,
                active,
                projectCount,
                StringUtils.defaultString((String) row[8])
        );
    }

    private AdminThesaurusRow toAdminThesaurusRow(Object[] row) {
        LocalDateTime createdAt = toLocalDateTime(row[5]);
        return new AdminThesaurusRow(
                (String) row[0],
                (String) row[1],
                ((Number) row[2]).intValue(),
                row[3] != null ? (String) row[3] : "",
                row[4] != null && (Boolean) row[4],
                createdAt
        );
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        return Dates.toLocalDateTime(value);
    }
}
