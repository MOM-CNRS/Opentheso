package fr.cnrs.opentheso.concept.io.model;

import lombok.Value;

import java.io.Serializable;

/**
 * Une ligne de prévisualisation d'un lot SKOS (classe à getters pour EL).
 */
@Value
public class SkosLotRow implements Serializable {

    /** Identifiant local qui sera utilisé. */
    String conceptId;
    /** Libellé préféré (langue de travail, sinon le premier). */
    String label;
    /** L'identifiant est déjà pris dans le thésaurus : le concept sera ignoré. */
    boolean exists;
    /** Un générique déclaré fait partie du lot. */
    boolean broaderInLot;
    /** Un générique déclaré existe déjà dans le thésaurus (hors lot). */
    boolean broaderInTheso;
    /** Un générique déclaré est introuvable (ni lot, ni thésaurus). */
    boolean broaderMissing;
}
