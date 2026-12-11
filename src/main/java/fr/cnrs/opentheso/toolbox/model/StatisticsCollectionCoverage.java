package fr.cnrs.opentheso.toolbox.model;

import java.io.Serializable;

/** {@code concepts} sans les candidats ; {@code candidates} = propositions en attente. */
public record StatisticsCollectionCoverage(
        String id,
        String label,
        int concepts,
        int candidates
) implements Serializable {
}
