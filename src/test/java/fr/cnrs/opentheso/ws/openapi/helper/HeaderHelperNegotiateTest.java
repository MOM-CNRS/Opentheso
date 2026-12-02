package fr.cnrs.opentheso.ws.openapi.helper;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** L'en-tête Accept brut ne peut pas servir de type de réponse : on choisit un format produit, JSON par défaut. */
class HeaderHelperNegotiateTest {

    @Test
    void missingOrWildcardAcceptGivesJson() {
        assertEquals("application/json", HeaderHelper.negotiate(null));
        assertEquals("application/json", HeaderHelper.negotiate(""));
        assertEquals("application/json", HeaderHelper.negotiate("*/*"));
        assertEquals("application/json", HeaderHelper.negotiate("text/html,application/xhtml+xml,*/*;q=0.8"));
        assertEquals("application/json", HeaderHelper.negotiate("n'importe quoi"));
    }

    @Test
    void aSupportedFormatIsKeptWithoutItsCharset() {
        assertEquals("application/rdf+xml", HeaderHelper.negotiate("application/rdf+xml"));
        assertEquals("application/ld+json", HeaderHelper.negotiate("application/ld+json;charset=UTF-8"));
        assertEquals("text/turtle", HeaderHelper.negotiate("TEXT/TURTLE"));
    }

    @Test
    void theBestRatedSupportedFormatWins() {
        assertEquals("application/rdf+xml",
                HeaderHelper.negotiate("application/json;q=0.5, application/rdf+xml;q=0.9, */*;q=0.1"));
        assertEquals("text/turtle", HeaderHelper.negotiate("text/html, text/turtle;q=0.8"));
    }
}
