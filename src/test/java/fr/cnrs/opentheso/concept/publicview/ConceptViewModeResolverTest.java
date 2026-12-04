package fr.cnrs.opentheso.concept.publicview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConceptViewModeResolverTest {

    @Test
    void visitor_getsThesaurusDefault() {
        assertTrue(ConceptViewModeResolver.isPublic(false, "public", true, null));
        assertFalse(ConceptViewModeResolver.isPublic(false, "pro", true, null));
        assertFalse(ConceptViewModeResolver.isPublic(false, null, true, null), "sans réglage : fiche pro (comportement historique)");
        assertFalse(ConceptViewModeResolver.isPublic(false, "n'importe quoi", true, null));
    }

    @Test
    void visitor_choiceWinsOnlyWhenSwitchAllowed() {
        assertFalse(ConceptViewModeResolver.isPublic(false, "public", true, "pro"));
        assertTrue(ConceptViewModeResolver.isPublic(false, "pro", true, "public"));
        assertTrue(ConceptViewModeResolver.isPublic(false, "public", false, "pro"), "bascule interdite : le défaut s'impose");
        assertFalse(ConceptViewModeResolver.isPublic(false, "pro", false, "public"));
    }

    @Test
    void connectedUser_keepsProUnlessPreviewingPublic() {
        assertFalse(ConceptViewModeResolver.isPublic(true, "public", false, null), "connecté : fiche pro même si le défaut est public");
        assertFalse(ConceptViewModeResolver.isPublic(true, "public", true, null));
        assertTrue(ConceptViewModeResolver.isPublic(true, "pro", false, "public"), "prévisualisation, même bascule interdite");
        assertFalse(ConceptViewModeResolver.isPublic(true, "public", true, "pro"));
    }

    @Test
    void canSwitch_forConnectedUsersAlways_forVisitorsWhenAllowed() {
        assertTrue(ConceptViewModeResolver.canSwitch(true, false));
        assertTrue(ConceptViewModeResolver.canSwitch(false, true));
        assertFalse(ConceptViewModeResolver.canSwitch(false, false));
    }

    @Test
    void normalize_acceptsOnlyKnownValues() {
        assertEquals("public", ConceptViewModeResolver.normalize(" PUBLIC "));
        assertEquals("pro", ConceptViewModeResolver.normalize("Pro"));
        assertNull(ConceptViewModeResolver.normalize("admin"));
        assertNull(ConceptViewModeResolver.normalize(null));
    }
}
