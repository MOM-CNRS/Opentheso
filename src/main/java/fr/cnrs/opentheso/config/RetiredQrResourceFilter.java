package fr.cnrs.opentheso.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Anciennes images de QR code PrimeFaces ({@code p:barcode}, {@code pfdrt=qr}) : le QR code est désormais
 * dessiné en SVG dans la page, mais les moteurs de recherche rappellent encore ces adresses. Sans ce filtre,
 * PrimeFaces journalise « No dynamic resource handler registered for: [qr] » à chaque passage.
 * On répond 410 Gone, sans journaliser, pour que les robots finissent par oublier ces adresses.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RetiredQrResourceFilter extends OncePerRequestFilter {

    private static final String DYNAMIC_CONTENT = "dynamiccontent.properties";
    private static final String RESOURCE_TYPE_PARAM = "pfdrt";
    private static final String RETIRED_TYPE = "qr";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isRetiredQrRequest(request.getRequestURI(), request.getParameter(RESOURCE_TYPE_PARAM))) {
            response.setStatus(HttpServletResponse.SC_GONE);
            response.setHeader("Cache-Control", "public, max-age=86400");
            response.setHeader("X-Robots-Tag", "noindex");
            return;
        }
        chain.doFilter(request, response);
    }

    /** Vrai pour une ressource dynamique PrimeFaces de type QR (préfixe jakarta.faces ou ancien javax.faces). */
    static boolean isRetiredQrRequest(String uri, String resourceType) {
        return uri != null
                && RETIRED_TYPE.equalsIgnoreCase(resourceType == null ? "" : resourceType.trim())
                && (uri.contains("/jakarta.faces.resource/") || uri.contains("/javax.faces.resource/"))
                && uri.contains(DYNAMIC_CONTENT);
    }
}
