package fr.cnrs.opentheso.toolbox.model;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

/**
 * Traduction des définitions d'une langue de départ vers une langue de traduction, sur une période.
 *
 * @param sourceTotal concepts ayant une définition dans la langue de départ, à la fin de la période
 * @param before      concepts déjà traduits avant la période
 * @param added       concepts traduits pendant la période
 * @param months      tous les mois de la période, y compris ceux sans traduction
 */
public record DefinitionTranslationProgress(
        String source,
        String target,
        LocalDate from,
        LocalDate to,
        int sourceTotal,
        int before,
        int added,
        List<Month> months
) implements Serializable {

    /** @param key mois au format {@code yyyy-MM} */
    public record Month(String key, int added) implements Serializable {
    }
}
