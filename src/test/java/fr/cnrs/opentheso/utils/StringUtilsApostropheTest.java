package fr.cnrs.opentheso.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Ce que l'utilisateur enregistre est gardé tel quel ; seule la saisie d'une recherche est normalisée. */
class StringUtilsApostropheTest {

    @Test
    void convertStringKeepsEveryApostropheAndBackslash() {
        assertEquals("Gouvernorat dʼIdlib", StringUtils.convertString("  Gouvernorat dʼIdlib "));
        assertEquals("boucle d’oreille", StringUtils.convertString("boucle d’oreille"));
        assertEquals("l'équipe", StringUtils.convertString("l'équipe"));
        assertEquals("برونز\\حديد", StringUtils.convertString("برونز\\حديد"));
        assertNull(StringUtils.convertString(null));
    }

    @Test
    void searchQueryKeepsTheLegacyNormalisationForRegexSearches() {
        assertEquals("d'oreille", StringUtils.searchQuery(" d’oreille "));
        assertEquals("a\\\\b", StringUtils.searchQuery("a\\b"));
        assertEquals("dʼIdlib", StringUtils.searchQuery("dʼIdlib"), "unaccent rend déjà ʼ équivalent à '");
        assertNull(StringUtils.searchQuery(null));
    }
}
