package fr.cnrs.opentheso.concept.io.model;

import java.io.Serializable;
import java.util.List;

/** Bilan d'un import de lot SKOS. */
public record SkosLotImportResult(List<SkosLotRow> imported, int skipped) implements Serializable {
}
