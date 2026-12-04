package fr.cnrs.opentheso.publichome.model;

/**
 * Un résultat de la recherche grand public.
 *
 * @param thesaurusId   thésaurus du concept
 * @param thesaurusName nom du thésaurus (pastille)
 * @param conceptId     identifiant du concept
 * @param label         libellé préférentiel
 * @param path          termes plus généraux, du plus général au plus proche (« Mobilier · Céramique »)
 * @param match         où le mot a été trouvé : {@code pref}, {@code alt} ou {@code def}
 * @param via           synonyme trouvé (si {@code match = alt})
 * @param definition    début de la définition, texte brut (peut être vide)
 * @param image         adresse de la première image (peut être vide)
 * @param deprecated    concept déprécié
 */
public record PublicSearchHit(
        String thesaurusId,
        String thesaurusName,
        String conceptId,
        String label,
        String path,
        String match,
        String via,
        String definition,
        String image,
        boolean deprecated
) {
}
