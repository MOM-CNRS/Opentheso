package fr.cnrs.opentheso.shared.model;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThesaurusDomainsTest {

    @Test
    void encodedDomains_areReadBackWithoutTheEmptyOnes() {
        Map<String, String> domains = Map.of("en", "Philosophy, ethics and religion");

        assertEquals(domains, ThesaurusDomains.decode(ThesaurusDomains.encode(domains)));
        assertEquals(domains, ThesaurusDomains.decode("EN= Philosophy,  ethics and religion \r\nes= \nsans signe"));
        assertEquals(Map.of(), ThesaurusDomains.decode(null));
    }
}
