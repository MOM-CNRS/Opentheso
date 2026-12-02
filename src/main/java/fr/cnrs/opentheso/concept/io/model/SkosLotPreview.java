package fr.cnrs.opentheso.concept.io.model;

import lombok.Value;

import java.io.Serializable;
import java.util.List;

/** Résultat de l'analyse d'un lot SKOS, avant toute écriture. */
@Value
public class SkosLotPreview implements Serializable {

    List<SkosLotRow> rows;
    int total;
    int conflicts;
    /** Concepts sans générique à l'intérieur du lot. */
    int lotRoots;
    int broaderInTheso;
    int broaderMissing;

    public static SkosLotPreview empty() {
        return new SkosLotPreview(List.of(), 0, 0, 0, 0, 0);
    }

    public int getImportable() {
        return total - conflicts;
    }
}
