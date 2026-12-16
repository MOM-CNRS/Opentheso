package fr.cnrs.opentheso.admin.persistence;

import fr.cnrs.opentheso.admin.model.InstanceAlignmentSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture et mise à jour de toutes les sources d'alignement de l'instance (écran super-administrateur).
 */
@Repository
public class InstanceAlignmentSourceQueryRepository {

    private static final String LIST_SQL = """
            SELECT a.id, a.source, COALESCE(a.description, '') AS description,
                   COALESCE(a.source_filter, '') AS source_filter, COALESCE(a.requete, '') AS requete,
                   COALESCE(a.is_global, true) AS is_global, a.id_thesaurus_owner,
                   (SELECT COUNT(*) FROM thesaurus_alignement_source t
                     WHERE t.id_alignement_source = a.id) AS usage_count
            FROM alignement_source a
            ORDER BY lower(a.source), a.id
            """;

    /** Un titre par thésaurus : celui de la langue source si elle existe, sinon le premier par langue. */
    private static final String TITLES_SQL = """
            SELECT DISTINCT ON (l.id_thesaurus) l.id_thesaurus, l.title
            FROM thesaurus_label l
            LEFT JOIN preferences p ON p.id_thesaurus = l.id_thesaurus
            ORDER BY l.id_thesaurus, (l.lang = p.source_lang) DESC NULLS LAST, l.lang
            """;

    private final JdbcTemplate jdbcTemplate;

    public InstanceAlignmentSourceQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<InstanceAlignmentSource> findAll(Map<String, String> titles) {
        return jdbcTemplate.query(LIST_SQL, (rs, i) -> {
            String owner = rs.getString("id_thesaurus_owner");
            return new InstanceAlignmentSource(
                    rs.getInt("id"),
                    rs.getString("source"),
                    rs.getString("description"),
                    rs.getString("source_filter"),
                    rs.getString("requete"),
                    rs.getBoolean("is_global"),
                    owner,
                    owner == null ? null : titles.getOrDefault(owner, owner),
                    rs.getInt("usage_count"));
        });
    }

    public Map<String, String> findThesaurusTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        jdbcTemplate.query(TITLES_SQL, rs -> {
            titles.put(rs.getString("id_thesaurus"), rs.getString("title"));
        });
        return titles;
    }

    public List<String> findThesauriUsing(int sourceId) {
        return jdbcTemplate.queryForList(
                "SELECT id_thesaurus FROM thesaurus_alignement_source WHERE id_alignement_source = ? ORDER BY id_thesaurus",
                String.class, sourceId);
    }

    public boolean exists(int sourceId) {
        Integer n = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM alignement_source WHERE id = ?", Integer.class, sourceId);
        return n != null && n > 0;
    }

    public int makeGlobal(int sourceId) {
        return jdbcTemplate.update("UPDATE alignement_source SET is_global = true WHERE id = ?", sourceId);
    }

    /** Rend la source locale au thésaurus {@code ownerId} et la retire des autres thésaurus. */
    public int makeLocal(int sourceId, String ownerId) {
        jdbcTemplate.update(
                "DELETE FROM thesaurus_alignement_source WHERE id_alignement_source = ? AND id_thesaurus <> ?",
                sourceId, ownerId);
        int updated = jdbcTemplate.update(
                "UPDATE alignement_source SET is_global = false, id_thesaurus_owner = ? WHERE id = ?",
                ownerId, sourceId);
        if (updated > 0) {
            // le propriétaire garde la source activée : elle lui est désormais réservée
            jdbcTemplate.update("""
                    INSERT INTO thesaurus_alignement_source (id_thesaurus, id_alignement_source)
                    VALUES (?, ?) ON CONFLICT DO NOTHING""", ownerId, sourceId);
        }
        return updated;
    }

    /** Supprime la source et toutes ses affectations aux thésaurus. */
    public int delete(int sourceId) {
        jdbcTemplate.update("DELETE FROM thesaurus_alignement_source WHERE id_alignement_source = ?", sourceId);
        return jdbcTemplate.update("DELETE FROM alignement_source WHERE id = ?", sourceId);
    }
}
