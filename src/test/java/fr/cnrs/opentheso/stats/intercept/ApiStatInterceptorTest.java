package fr.cnrs.opentheso.stats.intercept;

import fr.cnrs.opentheso.stats.service.ConsultationViewLogger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ApiStatInterceptorTest {

    @Test
    void pingIsNotCounted() {
        assertFalse(ApiStatInterceptor.isCounted("/openapi/v1/ping"));
        assertFalse(ApiStatInterceptor.isCounted("/opentheso/openapi/v1/ping/"));
        assertTrue(ApiStatInterceptor.isCounted("/openapi/v1/thesaurus/th1"));
        assertTrue(ApiStatInterceptor.isCounted("/openapi/v1/pingouin"));
        assertTrue(ApiStatInterceptor.isCounted("/api/v2/concept"));
        assertFalse(ApiStatInterceptor.isCounted("/index.xhtml"));
    }

    @Test
    void pingRequestIsNotLogged() {
        ConsultationViewLogger logger = mock(ConsultationViewLogger.class);
        var interceptor = new ApiStatInterceptor(logger);

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("GET", "/openapi/v1/ping"),
                new MockHttpServletResponse(), new Object()));

        verify(logger, never()).logApiCall(any());
    }
}
