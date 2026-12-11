package fr.cnrs.opentheso.concept.export.model;

import fr.cnrs.opentheso.shared.ui.I18n;
public record SelectionExportStatus(
        String status,
        int progress,
        int done,
        int total,
        String message,
        String filename,
        String error,
        String phase,
        String phaseLabel,
        int phaseIndex,
        int phaseCount,
        long bytes,
        boolean downloadable,
        long startedAt,
        /* URI manquante, et l'utilisateur peut la renseigner dans les paramètres. */
        boolean openUriSettings
) {
    public static SelectionExportStatus idle() {
        return new SelectionExportStatus(
                "idle", 0, 0, 0, "", null, null, "resolve", I18n.tr("picker.export.progress.step.prepare"), 0, 4, 0, false, 0, false
        );
    }
}
