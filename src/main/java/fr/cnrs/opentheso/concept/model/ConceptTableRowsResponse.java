package fr.cnrs.opentheso.concept.model;

import java.util.List;
import java.io.Serializable;

/**
 * @param truncated   thésaurus trop volumineux : seules les premières lignes sont renvoyées
 * @param collections collections des lignes renvoyées, triées par libellé
 */
public record ConceptTableRowsResponse(
        List<ConceptTableRow> rows,
        boolean truncated,
        List<ConceptTableCollection> collections
) implements Serializable {

    public ConceptTableRowsResponse(List<ConceptTableRow> rows, boolean truncated) {
        this(rows, truncated, List.of());
    }
}
