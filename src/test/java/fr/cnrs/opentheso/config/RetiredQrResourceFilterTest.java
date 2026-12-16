package fr.cnrs.opentheso.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetiredQrResourceFilterTest {

    private static final String DYNAMIC = "/jakarta.faces.resource/dynamiccontent.properties.xhtml";

    @Test
    void matchesOnlyQrDynamicContent() {
        assertTrue(RetiredQrResourceFilter.isRetiredQrRequest(DYNAMIC, "qr"));
        assertTrue(RetiredQrResourceFilter.isRetiredQrRequest(DYNAMIC + ";jsessionid=E357F7534B5E", "QR"));
        assertTrue(RetiredQrResourceFilter.isRetiredQrRequest(
                "/opentheso/javax.faces.resource/dynamiccontent.properties.xhtml", "qr"));
        assertFalse(RetiredQrResourceFilter.isRetiredQrRequest(DYNAMIC, "sc"));
        assertFalse(RetiredQrResourceFilter.isRetiredQrRequest(DYNAMIC, null));
        assertFalse(RetiredQrResourceFilter.isRetiredQrRequest("/jakarta.faces.resource/theme.css.xhtml", "qr"));
        assertFalse(RetiredQrResourceFilter.isRetiredQrRequest(null, "qr"));
    }

    @Test
    void answersGoneWithoutCallingTheChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", DYNAMIC);
        request.setParameter("pfdrt", "qr");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new RetiredQrResourceFilter().doFilter(request, response, chain);

        assertEquals(410, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void letsOtherDynamicContentThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", DYNAMIC);
        request.setParameter("pfdrt", "sc");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new RetiredQrResourceFilter().doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }
}
