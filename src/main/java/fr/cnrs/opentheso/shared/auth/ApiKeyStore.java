package fr.cnrs.opentheso.shared.auth;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/** Accès aux clés API de la table {@code users} pour {@link ApiKeyLookupService}. */
@Repository
public class ApiKeyStore {

    private static final String COLUMNS = """
            SELECT id_user, username, apikey, COALESCE(key_never_expire, false), key_expires_at
            FROM users
            """;

    @PersistenceContext
    private EntityManager entityManager;

    /** Comptes dont l'empreinte est celle donnée (un seul en pratique). */
    public List<Row> findByFingerprint(String fingerprint) {
        return rows(entityManager.createNativeQuery(COLUMNS + " WHERE apikey_hash = :fingerprint")
                .setParameter("fingerprint", fingerprint)
                .getResultList());
    }

    /** Clés sans empreinte : antérieures à l'index, ou changées par un chemin qui ne la pose pas. */
    public List<Row> findWithoutFingerprint() {
        return rows(entityManager.createNativeQuery(COLUMNS
                        + " WHERE apikey IS NOT NULL AND apikey <> '' AND apikey_hash IS NULL")
                .getResultList());
    }

    /** Pose l'empreinte si la clé chiffrée n'a pas changé entre-temps. */
    public void saveFingerprint(int userId, String encryptedKey, String fingerprint) {
        entityManager.createNativeQuery("""
                        UPDATE users SET apikey_hash = :fingerprint
                        WHERE id_user = :userId AND apikey = :encryptedKey
                        """)
                .setParameter("fingerprint", fingerprint)
                .setParameter("userId", userId)
                .setParameter("encryptedKey", encryptedKey)
                .executeUpdate();
    }

    @SuppressWarnings("unchecked")
    private static List<Row> rows(List<?> result) {
        return ((List<Object[]>) result).stream().map(r -> new Row(
                ((Number) r[0]).intValue(),
                (String) r[1],
                (String) r[2],
                Boolean.TRUE.equals(r[3]),
                r[4] instanceof Date d ? d.toLocalDate() : (LocalDate) r[4]
        )).toList();
    }

    public record Row(int userId, String username, String encryptedKey, boolean keyNeverExpire, LocalDate keyExpiresAt) {
    }
}
