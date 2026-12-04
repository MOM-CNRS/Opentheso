package fr.cnrs.opentheso.concept.search.repository;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConceptSearchWordsTest {

    @Test
    void splitsOnPunctuationAndLowercases() {
        assertEquals(List.of("contre", "réforme"), ConceptSearchQueryRepository.searchWords("Contre-Réforme"));
        assertEquals(List.of("act", "bio"), ConceptSearchQueryRepository.searchWords("  act   bio "));
    }

    @Test
    void dropsElidedLettersWhenOtherWordsRemain() {
        assertEquals(List.of("action"), ConceptSearchQueryRepository.searchWords("l'action"));
        assertEquals(List.of("a"), ConceptSearchQueryRepository.searchWords("a"));
    }

    @Test
    void noWordForPunctuationOnly() {
        assertEquals(List.of(), ConceptSearchQueryRepository.searchWords("--"));
        assertEquals(List.of(), ConceptSearchQueryRepository.searchWords(null));
    }
}
