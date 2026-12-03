package fr.cnrs.opentheso.setting.ui;

import fr.cnrs.opentheso.setting.service.ThesaurusWorkLanguageService;
import fr.cnrs.opentheso.shared.session.ThesaurusSelection;
import fr.cnrs.opentheso.shared.session.ThesaurusSelectionService;
import jakarta.faces.component.UIViewRoot;
import jakarta.faces.context.FacesContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Deux onglets de la même session gardent chacun leur thésaurus. */
class ThesaurusContextTabTest {

    private ThesaurusContext context;
    private final Map<String, Object> viewA = new HashMap<>();
    private final Map<String, Object> viewB = new HashMap<>();
    private final Map<String, Object> viewC = new HashMap<>();

    @BeforeEach
    void setUp() {
        ThesaurusSelectionService selections = mock(ThesaurusSelectionService.class);
        ThesaurusWorkLanguageService languages = mock(ThesaurusWorkLanguageService.class);
        when(selections.resolve("th102")).thenReturn(new ThesaurusSelection("th102", "Premier"));
        when(selections.resolve("th236")).thenReturn(new ThesaurusSelection("th236", "Second"));
        when(languages.resolveForThesaurus("th102")).thenReturn("fr");
        when(languages.resolveForThesaurus("th236")).thenReturn("en");
        context = new ThesaurusContext(selections, languages);
    }

    @AfterEach
    void tearDown() {
        Faces.use(null);
    }

    @Test
    void anotherTabChoosingAThesaurusDoesNotSwitchThisOne() {
        inView(viewA);
        context.selectThesaurus("th102");
        assertEquals("th102", context.resolveThesaurusId());

        // Onglet B ouvert par rebond sur un autre thésaurus
        inView(viewB);
        context.selectThesaurus("th236");
        assertEquals("th236", context.resolveThesaurusId());
        assertEquals("en", context.resolveWorkLanguage());

        // Retour sur l'onglet A : son arbre et sa fiche restent sur th102
        inView(viewA);
        assertEquals("th102", context.resolveThesaurusId());
        assertEquals("Premier", context.getCurrentThesaurusTitle());
        assertEquals("fr", context.resolveWorkLanguage());
    }

    @Test
    void aNewPageStartsFromTheLastChosenThesaurusAndOutsideJsfUsesTheSession() {
        inView(viewA);
        context.selectThesaurus("th102");
        inView(viewB);
        context.selectThesaurus("th236");

        inView(viewC);
        assertEquals("th236", context.resolveThesaurusId());

        Faces.use(null);
        assertEquals("th236", context.resolveThesaurusId());
    }

    @Test
    void titleInTheNewLanguageIsShownByThisTabWithoutReload() {
        inView(viewA);
        context.selectThesaurus("th102");
        context.changeWorkLanguage("en");
        context.setCurrentThesaurusTitle("First");

        assertEquals("First", context.getCurrentThesaurusTitle(), "le nom affiché suit la langue");
        assertEquals("en", context.resolveWorkLanguage());
        assertEquals("th102", context.resolveThesaurusId());
    }

    @Test
    void languageChangeStaysInItsTab() {
        inView(viewA);
        context.selectThesaurus("th102");
        inView(viewB);
        context.selectThesaurus("th236");
        context.changeWorkLanguage("de");

        inView(viewA);
        assertEquals("fr", context.resolveWorkLanguage());
        inView(viewB);
        assertEquals("de", context.resolveWorkLanguage());
    }

    private static void inView(Map<String, Object> viewMap) {
        FacesContext faces = mock(FacesContext.class);
        UIViewRoot root = mock(UIViewRoot.class);
        when(faces.getViewRoot()).thenReturn(root);
        when(root.getViewMap(true)).thenReturn(viewMap);
        Faces.use(faces);
    }

    /** Accès au FacesContext courant (méthode protégée de l'API). */
    private abstract static class Faces extends FacesContext {
        static void use(FacesContext faces) {
            setCurrentInstance(faces);
        }
    }
}
