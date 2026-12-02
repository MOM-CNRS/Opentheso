package fr.cnrs.opentheso.config;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppErrorControllerTest {

    private final AppErrorController controller = new AppErrorController();

    private static MockHttpServletRequest failed(int status, String uri, String accept) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, status);
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, uri);
        request.setAttribute(RequestDispatcher.ERROR_EXCEPTION,
                new IllegalStateException("org.apache.el.parser.ParseException: secret detail"));
        request.addHeader("Accept", accept);
        request.addPreferredLocale(Locale.FRENCH);
        return request;
    }

    @Test
    void browserGetsAFriendlyPageWithoutTechnicalDetails() {
        ResponseEntity<?> response = controller.error(failed(500, "/setting/preference.xhtml", "text/html,*/*"));

        assertEquals(500, response.getStatusCode().value());
        String html = (String) response.getBody();
        assertTrue(html.contains("Oups, une branche a cassé"));
        assertTrue(html.contains("Retour à l'accueil"));
        assertTrue(html.contains("href=\"/\""));
        assertTrue(html.contains("Référence"));
        assertFalse(html.contains("secret detail"));
        assertFalse(html.contains("ParseException"));
    }

    @Test
    void notFoundHasItsOwnWording() {
        String html = (String) controller.error(failed(404, "/setting/index.xhtml", "text/html")).getBody();

        assertTrue(html.contains("Cette page n'a pas de terme préféré"));
        assertTrue(html.contains("404"));
    }

    @Test
    void apiCallsGetJsonWithoutTheExceptionMessage() {
        ResponseEntity<?> response = controller.error(failed(500, "/api/concepts/history", "application/json"));

        Map<?, ?> body = assertInstanceOf(Map.class, response.getBody());
        assertEquals(500, body.get("status"));
        assertEquals("/api/concepts/history", body.get("path"));
        assertTrue(body.containsKey("reference"));
        assertFalse(body.toString().contains("secret detail"));
    }

    @Test
    void missingStatusIsTreatedAsAServerError() {
        assertEquals(500, AppErrorController.statusOf(new MockHttpServletRequest()));
    }

    @Test
    void englishBrowsersGetEnglish() {
        MockHttpServletRequest request = failed(404, "/x", "text/html");
        request.addPreferredLocale(Locale.ENGLISH);

        assertTrue(((String) controller.error(request).getBody()).contains("This page has no preferred label"));
    }
}
