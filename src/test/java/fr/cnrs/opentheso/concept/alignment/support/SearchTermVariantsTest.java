package fr.cnrs.opentheso.concept.alignment.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchTermVariantsTest {

    @Test
    void frenchPluralsAndQualifiers() {
        assertEquals(List.of("marbre"), SearchTermVariants.of("marbres", "fr"));
        assertEquals(List.of("cheval"), SearchTermVariants.of("chevaux", "fr"));
        assertEquals(List.of("vase grec"), SearchTermVariants.of("vases grecs", "fr"));
        assertEquals(List.of("bateau"), SearchTermVariants.of("bateaux", "fr"));
        assertEquals(List.of("Mercure"), SearchTermVariants.of("Mercure (dieu)", "fr"));
        assertEquals(List.of("Amphores", "Amphore"), SearchTermVariants.of("Amphores (Gaule)", "fr"));
    }

    @Test
    void leavesSingularsAndTrickyEndingsAlone() {
        assertTrue(SearchTermVariants.of("marbre", "fr").isEmpty());
        assertTrue(SearchTermVariants.of("virus", "fr").isEmpty());
        assertTrue(SearchTermVariants.of("glass", "en").isEmpty());
        assertTrue(SearchTermVariants.of("oasis", "fr").isEmpty());
        assertTrue(SearchTermVariants.of("os", "fr").isEmpty());
        assertTrue(SearchTermVariants.of("", "fr").isEmpty());
    }
}
