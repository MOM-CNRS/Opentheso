package fr.cnrs.opentheso.config;

import fr.cnrs.opentheso.models.skosapi.SkosNotesMode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * API : les notes SKOS sont exportées en texte simple par défaut, pour ne pas casser les clients qui lisent
 * {@code skos:definition} comme un littéral. {@code ?notes=structured} donne les notes structurées
 * ({@code rdf:value} + {@code dcterms:source}, dates), comme l'écran d'export.
 */
@Component
public class ApiPlainNotesFilter extends OncePerRequestFilter {

    public static final String PARAM = "notes";
    public static final String STRUCTURED = "structured";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isApiPath(pathOf(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        SkosNotesMode.setPlain(!STRUCTURED.equalsIgnoreCase(request.getParameter(PARAM)));
        try {
            chain.doFilter(request, response);
        } finally {
            SkosNotesMode.clear();
        }
    }

    static boolean isApiPath(String path) {
        if (path == null) {
            return false;
        }
        // l'export de l'écran passe par /api/selection-export : il suit l'option choisie par l'utilisateur
        if (path.startsWith("/api/selection-export")) {
            return false;
        }
        return path.startsWith("/api/") || path.startsWith("/openapi/");
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}
