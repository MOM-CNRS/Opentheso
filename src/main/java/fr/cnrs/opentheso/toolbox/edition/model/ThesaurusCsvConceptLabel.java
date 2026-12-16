package fr.cnrs.opentheso.toolbox.edition.model;

import lombok.Data;

import java.io.Serializable;

@Data
public class ThesaurusCsvConceptLabel implements Serializable {

    private String label;
    private String lang;
    /** Source d'une note (colonne {@code source(skos:definition)@fr}) ; vide pour un libellé. */
    private String source;
}
