package fr.cnrs.opentheso.publichome.ui;

import fr.cnrs.opentheso.suggestion.model.InstanceFeatures;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicHomeBeanTest {

    @Test
    void splitDomains_handlesSeveralDomainsAndBlanks() {
        assertEquals(List.of("Archéologie", "Histoire de l'art"), PublicHomeBean.splitDomains(" Archéologie ,  Histoire de l'art;"));
        assertEquals(List.of(), PublicHomeBean.splitDomains(null));
    }

    @Test
    void instanceFeatures_historicalConstructor_keepsPublicHomeOff() {
        InstanceFeatures features = new InstanceFeatures(true, true, true, true, true);
        assertFalse(features.publicHomeEnabled(), "mise à jour : l'accueil actuel est conservé");
        assertTrue(features.publicHomeOpensPublicFiche());
        assertFalse(InstanceFeatures.defaults().publicHomeEnabled());
    }
}
