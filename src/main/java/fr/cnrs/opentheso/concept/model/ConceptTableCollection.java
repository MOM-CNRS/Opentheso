package fr.cnrs.opentheso.concept.model;

import java.io.Serializable;

/** Collection citée par au moins une ligne du tableau. */
public record ConceptTableCollection(String id, String label) implements Serializable {
}
