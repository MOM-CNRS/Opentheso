package fr.cnrs.opentheso.publicapi.reconciliation.api;

import fr.cnrs.opentheso.publicapi.reconciliation.service.ReconciliationPublicService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReconciliationPublicControllerTest {

    @Mock
    private ReconciliationPublicService reconciliationPublicService;
    @Mock
    private HttpServletRequest request;

    private ReconciliationPublicController controller;

    @BeforeEach
    void setUp() {
        controller = new ReconciliationPublicController(reconciliationPublicService);
        lenient().when(request.getScheme()).thenReturn("http");
        lenient().when(request.getServerName()).thenReturn("localhost");
        lenient().when(request.getServerPort()).thenReturn(8080);
        lenient().when(request.getContextPath()).thenReturn("/opentheso");
    }

    @Test
    void manifest_resolvesBaseUrlFromRequest() {
        var expected = Map.<String, Object>of("name", "Opentheso Reconciliation Service");
        when(reconciliationPublicService.metadata("http://localhost:8080/opentheso", "TH1", "fr")).thenReturn(expected);

        var response = controller.manifest("TH1", "fr", request);

        assertEquals(expected, response);
    }

    @Test
    void manifest_omitsDefaultHttpPortFromBaseUrl() {
        when(request.getServerPort()).thenReturn(80);
        var expected = Map.<String, Object>of("name", "Opentheso Reconciliation Service");
        when(reconciliationPublicService.metadata("http://localhost/opentheso", "TH1", "fr")).thenReturn(expected);

        var response = controller.manifest("TH1", "fr", request);

        assertEquals(expected, response);
    }

    @Test
    void reconcilePost_withQueries_reconciles() throws Exception {
        var expected = Map.<String, Object>of("q0", Map.of("result", java.util.List.of()));
        when(reconciliationPublicService.reconcile("http://localhost:8080/opentheso", "TH1", "fr", "{}"))
                .thenReturn(expected);

        assertEquals(expected, controller.reconcilePost("TH1", "fr", "{}", null, request));
    }

    @Test
    void reconcilePost_withExtend_extends() throws Exception {
        var expected = Map.<String, Object>of("rows", Map.of());
        when(reconciliationPublicService.extend("http://localhost:8080/opentheso", "TH1", "fr", "{}")).thenReturn(expected);

        assertEquals(expected, controller.reconcilePost("TH1", "fr", null, "{}", request));
    }

    @Test
    void reconcilePost_withoutParameters_returnsManifest() throws Exception {
        var expected = Map.<String, Object>of("name", "Opentheso Reconciliation Service");
        when(reconciliationPublicService.metadata("http://localhost:8080/opentheso", "TH1", "fr")).thenReturn(expected);

        assertEquals(expected, controller.reconcilePost("TH1", "fr", null, null, request));
    }

    @Test
    void reconcileGet_isTheOpenRefineServiceUrl() throws Exception {
        var manifest = Map.<String, Object>of("name", "Opentheso Reconciliation Service");
        var results = Map.<String, Object>of("q0", Map.of());
        when(reconciliationPublicService.metadata("http://localhost:8080/opentheso", "TH1", "fr")).thenReturn(manifest);
        when(reconciliationPublicService.reconcile("http://localhost:8080/opentheso", "TH1", "fr", "{\"q0\":{}}"))
                .thenReturn(results);

        assertEquals(manifest, controller.reconcileGet("TH1", "fr", null, request));
        assertEquals(results, controller.reconcileGet("TH1", "fr", "{\"q0\":{}}", request));
    }

    @Test
    void baseUrl_followsReverseProxyHeaders() throws Exception {
        when(request.getHeader("X-Forwarded-Host")).thenReturn("opentheso.example.org");
        when(request.getHeader("X-Forwarded-Proto")).thenReturn("https");
        var expected = Map.<String, Object>of("name", "x");
        when(reconciliationPublicService.metadata("https://opentheso.example.org/opentheso", "TH1", "fr")).thenReturn(expected);

        assertEquals(expected, controller.reconcileGet("TH1", "fr", null, request));
    }

    @Test
    void suggestEntity_delegatesWithResolvedBaseUrl() {
        var expected = Map.<String, Object>of("result", java.util.List.of());
        when(reconciliationPublicService.suggestEntity("http://localhost:8080/opentheso", "TH1", "fr", "cha"))
                .thenReturn(expected);

        var response = controller.suggestEntity("TH1", "fr", "cha", request);

        assertEquals(expected, response);
    }

    @Test
    void suggestProperties_delegatesToService() {
        var expected = Map.<String, Object>of("result", java.util.List.of());
        when(reconciliationPublicService.suggestProperties()).thenReturn(expected);

        var response = controller.suggestProperties();

        assertEquals(expected, response);
    }

    @Test
    void proposeProperties_delegatesToService() {
        var expected = Map.<String, Object>of("type", Map.of("id", "concept"));
        when(reconciliationPublicService.proposeProperties()).thenReturn(expected);

        var response = controller.proposeProperties();

        assertEquals(expected, response);
    }

    @Test
    void preview_returnsHtmlResponseWithSecurityHeader() {
        when(reconciliationPublicService.preview("TH1", "C1", "fr")).thenReturn("<html></html>");

        var response = controller.preview("TH1", "C1", "fr");

        assertEquals("<html></html>", response.getBody());
        assertEquals("frame-ancestors 'self' *", response.getHeaders().getFirst("Content-Security-Policy"));
    }
}
