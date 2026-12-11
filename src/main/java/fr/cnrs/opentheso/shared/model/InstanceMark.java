package fr.cnrs.opentheso.shared.model;

/**
 * Logo d'origine des bandeaux haut et bas, affiché tant qu'aucune image n'a été déposée
 * (colonnes {@code default_mark} de {@code picker_header} et {@code picker_footer}).
 * Opentheso depuis la 26.12.15, ministère de la Culture auparavant.
 */
public enum InstanceMark {
    MINISTERE("/resources/img/minist%C3%A8re%20de%20la%20culture.png"),
    OPENTHESO("/resources/img/Opentheso.png");

    private final String path;

    InstanceMark(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    /** Valeur inconnue ou absente : ministère, comme avant l'ajout de la colonne. */
    public static InstanceMark of(Object stored) {
        return stored != null && "opentheso".equalsIgnoreCase(String.valueOf(stored).trim()) ? OPENTHESO : MINISTERE;
    }
}
