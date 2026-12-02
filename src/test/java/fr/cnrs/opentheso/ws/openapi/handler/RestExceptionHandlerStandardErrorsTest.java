package fr.cnrs.opentheso.ws.openapi.handler;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Les erreurs ordinaires de Spring gardent leur statut au lieu de devenir des « 500 erreur interne ». */
class RestExceptionHandlerStandardErrorsTest {

    private final RestExceptionHandler handler = new RestExceptionHandler();

    @Test
    void missingSiteFileGoesToTheErrorPageAs404() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/favicon.ico");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ProblemDetail body = handler.handleGeneric(
                new NoHandlerFoundException("GET", "/favicon.ico", new HttpHeaders()), request, response);

        assertNull(body);
        assertEquals(404, response.getStatus());
    }

    @Test
    void missingApiRouteAnswersJson404() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/nexiste-pas");

        ProblemDetail body = handler.handleGeneric(
                new NoHandlerFoundException("GET", "/api/nexiste-pas", new HttpHeaders()), request, new MockHttpServletResponse());

        assertEquals(404, body.getStatus());
    }

    @Test
    void unsupportedMediaTypeOnTheApiIs415() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/concepts/history/thesaurus/purge");

        ProblemDetail body = handler.handleGeneric(
                new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)),
                request, new MockHttpServletResponse());

        assertEquals(415, body.getStatus());
    }

    @Test
    void realFailuresStayInternalServerErrors() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/x");

        ProblemDetail body = handler.handleGeneric(new IllegalStateException("panne"), request, new MockHttpServletResponse());

        assertEquals(500, body.getStatus());
        assertEquals("Une erreur interne est survenue", body.getDetail());
    }
}
