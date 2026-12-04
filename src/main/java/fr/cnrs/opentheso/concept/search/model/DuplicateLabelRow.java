package fr.cnrs.opentheso.concept.search.model;

/**
 * Un concept qui porte un libellé partagé avec au moins un autre concept du thésaurus (même langue).
 *
 * @param key        libellé comparé (minuscules, espaces réduits) : identique pour tous les concepts du groupe
 * @param conceptId  concept qui porte le libellé
 * @param preferred  {@code true} si c'est son libellé préférentiel, {@code false} si c'est un synonyme
 * @param label      libellé tel qu'il est saisi sur ce concept
 */
public record DuplicateLabelRow(String key, String conceptId, boolean preferred, String label) {
}
