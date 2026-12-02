package fr.cnrs.opentheso.concept.io.model;

/** Rattachement des concepts d'un lot SKOS importé dans un thésaurus existant. */
public enum SkosLotAttachMode {
    /** Les têtes du lot deviennent spécifiques du concept courant. */
    PARENT,
    /** Les têtes du lot deviennent concepts de tête du thésaurus. */
    ROOT,
    /** Les génériques déclarés dans le fichier sont conservés quand ils existent. */
    FILE;

    public static SkosLotAttachMode of(String value) {
        if (value != null) {
            for (SkosLotAttachMode mode : values()) {
                if (mode.name().equalsIgnoreCase(value.trim())) {
                    return mode;
                }
            }
        }
        return PARENT;
    }
}
