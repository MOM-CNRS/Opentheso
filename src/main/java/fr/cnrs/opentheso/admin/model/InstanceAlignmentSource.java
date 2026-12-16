package fr.cnrs.opentheso.admin.model;

/**
 * Source d'alignement vue par le super-administrateur : portée (globale ou locale),
 * thésaurus propriétaire et nombre de thésaurus qui l'ont activée.
 */
public record InstanceAlignmentSource(
        int id,
        String label,
        String description,
        String sourceType,
        String url,
        boolean global,
        String ownerId,
        String ownerTitle,
        int usageCount
) {
}
