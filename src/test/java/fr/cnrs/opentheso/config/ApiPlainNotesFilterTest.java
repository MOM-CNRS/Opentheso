package fr.cnrs.opentheso.config;

import fr.cnrs.opentheso.models.skosapi.SkosNotesMode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiPlainNotesFilterTest {

    private final ApiPlainNotesFilter filter = new ApiPlainNotesFilter();

    @Test
    void apiCallsGetPlainNotesByDefault() throws Exception {
        assertEquals(Boolean.TRUE, modeDuring("/api/all/theso", null));
        assertEquals(Boolean.TRUE, modeDuring("/openapi/v1/concept/x", null));
        assertFalse(SkosNotesMode.isPlain(), "le mode est retiré après la requête");
    }

    @Test
    void notesStructuredKeepsStructuredNotes() throws Exception {
        assertEquals(Boolean.FALSE, modeDuring("/api/all/theso", "structured"));
        assertEquals(Boolean.FALSE, modeDuring("/openapi/v2/public/thesauri/T1/concepts", "STRUCTURED"));
    }

    @Test
    void screenExportAndPagesAreNotFiltered() throws Exception {
        assertNull(modeDuring("/api/selection-export/file", null));
        assertNull(modeDuring("/index.xhtml", null));
        assertTrue(ApiPlainNotesFilter.isApiPath("/api/group"));
        assertFalse(ApiPlainNotesFilter.isApiPath("/apidoc"));
    }

    /** Vrai/faux : mode posé pendant la requête ; null : filtre non appliqué. */
    private Boolean modeDuring(String path, String notes) throws Exception {
        var request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        if (notes != null) {
            request.setParameter(ApiPlainNotesFilter.PARAM, notes);
        }
        AtomicReference<Boolean> seen = new AtomicReference<>();
        AtomicReference<Boolean> filtered = new AtomicReference<>(false);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            seen.set(SkosNotesMode.isPlain());
            filtered.set(true);
        });
        boolean applied = !ApiPlainNotesFilter.isApiPath(path) ? false : filtered.get();
        return applied ? seen.get() : null;
    }
}
