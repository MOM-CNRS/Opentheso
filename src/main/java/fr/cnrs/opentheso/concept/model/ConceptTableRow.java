package fr.cnrs.opentheso.concept.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.io.Serializable;
import java.util.List;

/**
 * Ligne du tableau plat. Les champs vides sont absents du JSON, pour alléger les gros thésaurus.
 *
 * @param altLabels    synonymes dans la langue, joints par « · »
 * @param hiddenLabels synonymes cachés (utilisateur connecté seulement), joints par « · »
 * @param translations langues ayant un libellé préférentiel sur les langues du thésaurus, ex. {@code 5/7}
 * @param missingLangs langues du thésaurus sans libellé préférentiel, ex. {@code de, it}
 * @param definition   définition dans la langue, sans HTML, tronquée
 * @param alignments   nombre d'alignements
 * @param collections  identifiants des collections du concept, libellés dans {@link ConceptTableRowsResponse#collections()}
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ConceptTableRow(
        String id,
        String label,
        String status,
        String statusLabel,
        String type,
        String notation,
        String path,
        String candidateBy,
        String candidateOn,
        String altLabels,
        String hiddenLabels,
        String ark,
        String created,
        String modified,
        String modifiedBy,
        String translations,
        String missingLangs,
        String definition,
        int alignments,
        List<String> collections
) implements Serializable {

    public ConceptTableRow(String id, String label, String status, String statusLabel, String type,
                           String notation, String path, String candidateBy, String candidateOn) {
        this(id, label, status, statusLabel, type, notation, path, candidateBy, candidateOn,
                "", "", "", "", "", "", "", "", "", 0, List.of());
    }
}
