package fr.cnrs.opentheso.publichome.ui;

import fr.cnrs.opentheso.shared.session.SessionAuthenticatedUserSource;
import fr.cnrs.opentheso.suggestion.service.InstanceFeatureService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Accueil grand public activé : un visiteur qui ouvre l'accueil professionnel ({@code /}, {@code /thesauri})
 * est conduit vers {@code /accueil}.
 * <ul>
 *   <li>{@code ?vue=pro} (lien « Espace professionnel ») : l'accueil professionnel est retenu pour la visite.</li>
 *   <li>Une personne connectée n'est jamais redirigée.</li>
 * </ul>
 * Un filtre plutôt qu'un {@code f:viewAction} : ceux déclarés dans le gabarit commun ne s'exécutent pas.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class PublicHomeRedirectFilter extends OncePerRequestFilter {

    /** Choix d'accueil gardé en session : {@code public} ou {@code pro}. */
    public static final String SESSION_CHOICE = "opentheso.publicHome.choice";
    static final String PRO = "pro";
    static final String PUBLIC = "public";

    private static final Set<String> PRO_HOME_PATHS = Set.of("/", "/thesauri", "/thesauri.xhtml", "/v2");

    private final InstanceFeatureService instanceFeatureService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return !PRO_HOME_PATHS.contains(applicationPath(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (shouldRedirect(request)) {
            String context = request.getContextPath() == null ? "" : request.getContextPath();
            response.sendRedirect(context + "/accueil");
            return;
        }
        chain.doFilter(request, response);
    }

    boolean shouldRedirect(HttpServletRequest request) {
        if (!instanceFeatureService.current().publicHomeEnabled()) {
            return false;
        }
        String requested = request.getParameter("vue");
        String view = requested == null ? null : requested.trim().toLowerCase(Locale.ROOT);
        HttpSession session = request.getSession(false);
        if (PRO.equals(view) || PUBLIC.equals(view)) {
            session = session != null ? session : request.getSession(true);
            session.setAttribute(SESSION_CHOICE, view);
        }
        if (session != null && session.getAttribute(SessionAuthenticatedUserSource.SESSION_USER_ID_KEY) != null) {
            return false;
        }
        Object choice = session == null ? null : session.getAttribute(SESSION_CHOICE);
        return !PRO.equals(choice);
    }

    private static String applicationPath(HttpServletRequest request) {
        String uri = request.getRequestURI() == null ? "" : request.getRequestURI();
        String context = request.getContextPath() == null ? "" : request.getContextPath();
        String path = uri.startsWith(context) ? uri.substring(context.length()) : uri;
        int semicolon = path.indexOf(';');
        if (semicolon >= 0) {
            path = path.substring(0, semicolon);
        }
        return path.isEmpty() ? "/" : path;
    }
}
