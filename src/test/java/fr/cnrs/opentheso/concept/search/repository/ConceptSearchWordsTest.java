package fr.cnrs.opentheso.concept.search.repository;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void definitionWordsAreSplitLikeLabels_sixAtMost() {
        assertEquals(List.of("art", "nouveau"), ConceptSearchQueryRepository.definitionWords("l'Art  nouveau"));
        assertEquals(6, ConceptSearchQueryRepository.definitionWords("un deux trois quatre cinq six sept").size());
        assertEquals(List.of(), ConceptSearchQueryRepository.definitionWords(" "));
    }

    @Test
    void definitionWordsMustStartAWord() {
        String sql = ConceptSearchQueryRepository.definitionConditions(List.of("art", "nouveau"));
        assertTrue(sql.contains("~ (" + ConceptSearchQueryRepository.WORD_START + " || f_unaccent(lower(:word0)))"), sql);
        assertTrue(sql.contains("~ (" + ConceptSearchQueryRepository.WORD_START + " || f_unaccent(lower(:word1)))"), sql);
    }

    @Test
    void shortWordsDoNotUseTheTextIndex() {
        String shortWord = ConceptSearchQueryRepository.wordStart("t.norm", ":w0", "or");
        assertTrue(shortWord.contains("(t.norm || '') ~ (" + ConceptSearchQueryRepository.WORD_START + " || :w0)"), shortWord);
        assertTrue(!shortWord.contains("LIKE"), shortWord);

        String longWord = ConceptSearchQueryRepository.wordStart("t.norm", ":w0", "art");
        assertTrue(longWord.contains("t.norm LIKE '%' || :w0 || '%'"), longWord);
        assertTrue(longWord.contains("t.norm ~ (" + ConceptSearchQueryRepository.WORD_START + " || :w0)"), longWord);
    }
}
