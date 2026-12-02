package fr.cnrs.opentheso.ws.api;

import fr.cnrs.opentheso.suggestion.model.InstanceFeatures;
import fr.cnrs.opentheso.suggestion.service.InstanceFeatureService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicApiGateFilterTest {

    @Test
    void disabledV1AnswersGoneAndPointsToV2() throws Exception {
        var response = call(new InstanceFeatures(true, true, true, true, false), "/openapi/v1/thesaurus/th60");

        assertEquals(410, response.getStatus());
        assertTrue(response.getHeader("Cache-Control").contains("no-store"));
        assertTrue(response.getContentAsString().contains("/openapi/v2/public"));
    }

    @Test
    void disabledV1LeavesV2AndArkRedirectsOpen() throws Exception {
        var features = new InstanceFeatures(true, true, true, true, false);

        assertEquals(200, call(features, "/openapi/v2/public/thesauri/th60/export").getStatus());
        assertEquals(200, call(features, "/api/ark:/26678/x").getStatus());
        assertEquals(200, call(features, "/api/v2/thesaurus/th60/sync/concepts").getStatus());
    }

    @Test
    void v1IsOpenByDefaultAndWholeRestSwitchStillWins() throws Exception {
        assertEquals(200, call(InstanceFeatures.defaults(), "/api/th60.10.rdf").getStatus());
        var whole = call(new InstanceFeatures(true, true, false, true, true), "/openapi/v1/ping");
        assertEquals(404, whole.getStatus());
        assertTrue(whole.getHeader("Cache-Control").contains("no-store"));
    }

    private static MockHttpServletResponse call(InstanceFeatures features, String path) throws Exception {
        var service = mock(InstanceFeatureService.class);
        when(service.current()).thenReturn(features);
        var response = new MockHttpServletResponse();
        new PublicApiGateFilter(service).doFilter(new MockHttpServletRequest("GET", path), response, new MockFilterChain());
        return response;
    }
}
