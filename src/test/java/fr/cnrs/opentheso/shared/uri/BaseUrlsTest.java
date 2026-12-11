package fr.cnrs.opentheso.shared.uri;

import fr.cnrs.opentheso.entites.Preferences;
import fr.cnrs.opentheso.models.group.NodeGroupLabel;
import fr.cnrs.opentheso.shared.persistence.PreferencesEntity;
import fr.cnrs.opentheso.toolbox.edition.persistence.ThesaurusSkosUriSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseUrlsTest {

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8099", "http://localhost:8099/", "http://localhost:8099//", "  http://localhost:8099/ "})
    void everyInputGivesTheSameAddresses(String input) {
        assertEquals("http://localhost:8099/", BaseUrls.siteUrl(input));
        assertEquals("http://localhost:8099", BaseUrls.withoutTrailingSlash(input));

        // Valeur lue telle quelle en base (builder), puis valeur passée par le setter.
        var legacy = Preferences.builder().cheminSite(input).originalUri(input).build();
        assertEquals("http://localhost:8099/", legacy.getCheminSite());
        assertEquals("http://localhost:8099", legacy.getOriginalUri());
        var entity = new PreferencesEntity();
        entity.setCheminSite(input);
        entity.setOriginalUri(input);
        assertEquals("http://localhost:8099/", entity.getCheminSite());
        assertEquals("http://localhost:8099", entity.getOriginalUri());

        var group = new NodeGroupLabel();
        group.setIdGroup("G1");
        group.setIdThesaurus("th1");
        assertEquals("http://localhost:8099/?idg=G1&idt=th1",
                ThesaurusSkosUriSupport.uriFromGroup(group, legacy, legacy.getCheminSite()));
        assertEquals("http://localhost:8099/?idt=th1",
                ThesaurusSkosUriSupport.uriFromId("th1", legacy, legacy.getCheminSite()));
    }

    @Test
    void emptyValuesStayEmpty() {
        assertNull(BaseUrls.siteUrl(null));
        assertNull(BaseUrls.withoutTrailingSlash(null));
        assertEquals("", BaseUrls.siteUrl("  "));
        assertEquals("", BaseUrls.siteUrl("/"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8099/", "https://opentheso.mom.fr/opentheso", "https://ark.mom.fr/ark:",
            "http://mon_hote:8080", "HTTPS://Exemple.fr", "http://[::1]:8099"})
    void acceptsFullHttpAddresses(String value) {
        assertTrue(BaseUrls.isValid(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "localhost:8099", "opentheso.fr", "ftp://opentheso.fr", "javascript:alert(1)", "http://", "http:/hote",
            "http://:8099", "http://mon hote", "https://opentheso.fr/?idt=th1", "https://opentheso.fr/#a", "http://moi:secret@hote"})
    void rejectsUnusableAddresses(String value) {
        assertFalse(BaseUrls.isValid(value));
    }
}
