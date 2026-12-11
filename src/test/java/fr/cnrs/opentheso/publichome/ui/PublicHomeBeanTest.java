package fr.cnrs.opentheso.publichome.ui;

import fr.cnrs.opentheso.concept.model.ThesaurusPickerRow;
import fr.cnrs.opentheso.concept.search.service.InstanceConceptSearchService;
import fr.cnrs.opentheso.suggestion.model.InstanceFeatures;
import fr.cnrs.opentheso.shared.ui.LocaleBean;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicHomeBeanTest {

    @Test
    void domainFilter_isHiddenUntilHalfOfTheThesauriHaveADomain() {
        assertEquals(List.of(), beanWith("Histoire", "", "").getDomains());
        assertEquals(List.of("Histoire"), beanWith("Histoire", "").getDomains());
        assertEquals(List.of("Archéologie", "Histoire"), beanWith("Histoire", "histoire", "Archéologie", "").getDomains());
        assertEquals(List.of(), beanWith().getDomains());
    }

    private static PublicHomeBean beanWith(String... domains) {
        var search = mock(InstanceConceptSearchService.class);
        var locale = mock(LocaleBean.class);
        when(locale.getIdLangue()).thenReturn("fr");
        when(search.publicThesauri("fr")).thenReturn(IntStream.range(0, domains.length)
                .mapToObj(i -> new ThesaurusPickerRow("th" + i, "Nom " + i, "public", "", "", 0, null, "", "",
                        domains[i], "", List.of("fr"), false, true, false))
                .toList());
        return new PublicHomeBean(null, search, null, locale);
    }

    @Test
    void instanceFeatures_historicalConstructor_keepsPublicHomeOff() {
        InstanceFeatures features = new InstanceFeatures(true, true, true, true, true);
        assertFalse(features.publicHomeEnabled(), "mise à jour : l'accueil actuel est conservé");
        assertTrue(features.publicHomeOpensPublicFiche());
        assertFalse(InstanceFeatures.defaults().publicHomeEnabled());
    }
}
